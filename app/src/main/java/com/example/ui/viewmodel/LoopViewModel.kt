package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.database.SongEntity
import com.example.data.repository.SongRepository
import com.example.ui.components.PlayerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException

// Quick Preset Songs to allow instant testing out of the box!
data class PresetSong(
    val title: String,
    val description: String,
    val videoId: String
)

// YouTube Built-in Search Result Item
data class YouTubeSearchResult(
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String
)

class LoopViewModel(private val repository: SongRepository) : ViewModel() {

    private val okHttpClient = OkHttpClient()

    // Interactive Pre-configured tracks for study, sleep or test looping
    val presetTracks = listOf(
        PresetSong("Rick Astley - Never Gonna Give You Up", "The ultimate loop-test classic!", "dQw4w9WgXcQ"),
        PresetSong("Lofi Girl - Study Beats", "Chill relaxing lo-fi hip hop stream", "5qap5aO4i9A"),
        PresetSong("Deep Ambient Rain", "Relaxing rainstorm sounds for sleeping/focus", "vPhg6sc1Mk4"),
        PresetSong("Retro Synthwave Overdrive", "Relaxing synthwave retro driving beats", "4xDzrJKXOOY"),
        PresetSong("Binaural Alpha Waves", "Pure acoustic brainwave frequency for studying", "WPni755-Krg")
    )

    // UI Input field
    private val _inputUrl = MutableStateFlow("")
    val inputUrl: StateFlow<String> = _inputUrl.asStateFlow()

    // Active loaded video
    private val _currentVideoId = MutableStateFlow("")
    val currentVideoId: StateFlow<String> = _currentVideoId.asStateFlow()

    private val _currentTitle = MutableStateFlow("")
    val currentTitle: StateFlow<String> = _currentTitle.asStateFlow()

    // Local file playback states
    private val _isLocalPlayback = MutableStateFlow(false)
    val isLocalPlayback: StateFlow<Boolean> = _isLocalPlayback.asStateFlow()

    private val _localFileUri = MutableStateFlow<String?>(null)
    val localFileUri: StateFlow<String?> = _localFileUri.asStateFlow()

    private val _localFileName = MutableStateFlow("")
    val localFileName: StateFlow<String> = _localFileName.asStateFlow()

    private val _localSeekRequest = MutableStateFlow(0)
    val localSeekRequest: StateFlow<Int> = _localSeekRequest.asStateFlow()

    // Interactive Loop controls (Default to true for infinite looping!)
    private val _isLooping = MutableStateFlow(true)
    val isLooping: StateFlow<Boolean> = _isLooping.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    // Player WebView status states
    private val _isPlayerReady = MutableStateFlow(false)
    val isPlayerReady: StateFlow<Boolean> = _isPlayerReady.asStateFlow()

    private val _rawPlayerState = MutableStateFlow(PlayerState.UNSTARTED)
    val rawPlayerState: StateFlow<PlayerState> = _rawPlayerState.asStateFlow()

    // Validation validation helper
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isMetadataLoading = MutableStateFlow(false)
    val isMetadataLoading: StateFlow<Boolean> = _isMetadataLoading.asStateFlow()

    private val _isCurrentFavorite = MutableStateFlow(false)
    val isCurrentFavorite: StateFlow<Boolean> = _isCurrentFavorite.asStateFlow()

    // Reactive streams from Database
    val favoriteSongs: StateFlow<List<SongEntity>> = repository.favoriteSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSongs: StateFlow<List<SongEntity>> = repository.recentSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Direct YouTube Search Flows
    private val _searchResults = MutableStateFlow<List<YouTubeSearchResult>>(emptyList())
    val searchResults: StateFlow<List<YouTubeSearchResult>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    fun updateInputUrl(newUrl: String) {
        _inputUrl.value = newUrl
        _errorMessage.value = null
    }

    fun toggleLoop() {
        _isLooping.value = !_isLooping.value
    }

    fun setSpeed(speed: Float) {
        _playbackSpeed.value = speed
    }

    fun togglePlayPause() {
        _isPlaying.value = !_isPlaying.value
    }

    fun play() {
        _isPlaying.value = true
    }

    fun pause() {
        _isPlaying.value = false
    }

    fun updatePlayerState(state: PlayerState) {
        _rawPlayerState.value = state
        if (state == PlayerState.PLAYING) {
            _isPlaying.value = true
        } else if (state == PlayerState.PAUSED) {
            _isPlaying.value = false
        }
    }

    fun setPlayerReady(ready: Boolean) {
        _isPlayerReady.value = ready
        if (ready) {
            _isPlaying.value = true
        }
    }

    fun loadPreset(preset: PresetSong) {
        stopLocalPlayback()
        _searchResults.value = emptyList() // clear search list
        loadVideoIdAndInsert(preset.videoId, preset.title)
    }

    fun clearSearchResults() {
        _searchResults.value = emptyList()
    }

    fun playSearchResult(result: YouTubeSearchResult) {
        stopLocalPlayback()
        _searchResults.value = emptyList()
        loadVideoIdAndInsert(result.videoId, result.title)
    }

    // Parse pasted input and play or search
    fun handleSearchOrLoadPasted() {
        stopLocalPlayback()
        val query = _inputUrl.value.trim()
        if (query.isEmpty()) {
            _errorMessage.value = "Please enter a search query or paste a URL"
            return
        }

        val videoId = extractYoutubeVideoId(query)
        if (videoId != null) {
            _searchResults.value = emptyList()
            fetchMetaDataAndPlay(videoId)
        } else {
            // Treat as pure search query
            searchYouTube(query)
        }
    }

    // Perform direct scrape-free search via YT public web endpoint
    fun searchYouTube(query: String) {
        _isSearching.value = true
        _errorMessage.value = null
        _searchResults.value = emptyList()

        val encodedQuery = try {
            java.net.URLEncoder.encode(query, "UTF-8")
        } catch (e: Exception) {
            query
        }
        val url = "https://www.youtube.com/results?search_query=$encodedQuery&sp=EgIQAQ%253D%253D"
        
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36")
            .build()

        okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                viewModelScope.launch {
                    _isSearching.value = false
                    _errorMessage.value = "Search failed, check your network connection."
                }
            }

            override fun onResponse(call: Call, response: Response) {
                viewModelScope.launch {
                    _isSearching.value = false
                    response.use { resp ->
                        if (resp.isSuccessful) {
                            try {
                                val html = resp.body?.string() ?: ""
                                val parsed = parseYouTubeSearchHtml(html)
                                if (parsed.isEmpty()) {
                                    _errorMessage.value = "No direct search video results found for '$query'"
                                } else {
                                    _searchResults.value = parsed
                                }
                            } catch (e: Exception) {
                                _errorMessage.value = "Failed to parse search results: ${e.message}"
                            }
                        } else {
                            _errorMessage.value = "Search returned HTTP error status ${resp.code}."
                        }
                    }
                }
            }
        })
    }

    private fun parseYouTubeSearchHtml(html: String): List<YouTubeSearchResult> {
        val list = mutableListOf<YouTubeSearchResult>()
        val chunks = html.split("\"videoRenderer\":")
        for (i in 1 until chunks.size) {
            if (list.size >= 12) break
            val chunk = chunks[i]

            // extract videoId
            val videoIdStart = chunk.indexOf("\"videoId\":\"")
            if (videoIdStart == -1) continue
            val idStart = videoIdStart + 11
            val idEnd = chunk.indexOf("\"", idStart)
            if (idEnd == -1) continue
            val videoId = chunk.substring(idStart, idEnd)

            // extract title
            val titleIndex = chunk.indexOf("\"title\":")
            var title = ""
            if (titleIndex != -1) {
                val textIdx = chunk.indexOf("\"text\":\"", titleIndex)
                if (textIdx != -1) {
                    val start = textIdx + 8
                    val end = chunk.indexOf("\"", start)
                    if (end != -1) {
                        title = decodeUnicodeEscapes(chunk.substring(start, end))
                    }
                }
            }
            if (title.isEmpty()) {
                title = "Video ($videoId)"
            }

            // extract channelTitle
            var channelTitle = ""
            val bylineIndex = chunk.indexOf("\"longBylineText\":")
            val targetIndex = if (bylineIndex != -1) bylineIndex else chunk.indexOf("\"shortBylineText\":")
            if (targetIndex != -1) {
                val textIdx = chunk.indexOf("\"text\":\"", targetIndex)
                if (textIdx != -1) {
                    val start = textIdx + 8
                    val end = chunk.indexOf("\"", start)
                    if (end != -1) {
                        channelTitle = decodeUnicodeEscapes(chunk.substring(start, end))
                    }
                }
            }
            if (channelTitle.isEmpty()) {
                channelTitle = "YouTube Creator"
            }

            val thumbnailUrl = "https://img.youtube.com/vi/$videoId/mqdefault.jpg"
            list.add(YouTubeSearchResult(videoId, title, channelTitle, thumbnailUrl))
        }
        return list
    }

    private fun decodeUnicodeEscapes(input: String): String {
        var text = input
            .replace("\\u0026", "&")
            .replace("\\u0027", "'")
            .replace("\\u0022", "\"")
            .replace("\\u003c", "<")
            .replace("\\u003e", ">")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        val regex = Regex("\\\\u([0-9a-fA-F]{4})")
        return regex.replace(text) { matchResult ->
            val hex = matchResult.groupValues[1]
            try {
                hex.toInt(16).toChar().toString()
            } catch (e: Exception) {
                matchResult.value
            }
        }
    }

    private fun fetchMetaDataAndPlay(videoId: String) {
        _isMetadataLoading.value = true
        _errorMessage.value = null

        val embedUrl = "https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=$videoId&format=json"
        val request = Request.Builder().url(embedUrl).build()

        okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                // Fallback title in case of offline/network limits
                viewModelScope.launch {
                    _isMetadataLoading.value = false
                    loadVideoIdAndInsert(videoId, "YouTube Audio Track ($videoId)")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                viewModelScope.launch {
                    _isMetadataLoading.value = false
                    response.use { resp ->
                        if (resp.isSuccessful) {
                            try {
                                val body = resp.body?.string() ?: ""
                                val json = JSONObject(body)
                                val title = json.optString("title", "YouTube Track ($videoId)")
                                loadVideoIdAndInsert(videoId, title)
                            } catch (e: Exception) {
                                loadVideoIdAndInsert(videoId, "YouTube Track ($videoId)")
                            }
                        } else {
                            loadVideoIdAndInsert(videoId, "YouTube Track ($videoId)")
                        }
                    }
                }
            }
        })
    }

    private fun loadVideoIdAndInsert(videoId: String, title: String) {
        _isLocalPlayback.value = false
        _localFileUri.value = null
        _localFileName.value = ""
        _currentVideoId.value = videoId
        _currentTitle.value = title
        _inputUrl.value = "" // clear input after load
        _isPlayerReady.value = false // reset status
        _isPlaying.value = true // starts playing right away
        _errorMessage.value = null

        viewModelScope.launch {
            // Check favorite status of existing or create history entry
            val song = repository.getSong(videoId)
            _isCurrentFavorite.value = song?.isFavorite ?: false
            repository.markAsPlayed(videoId, title)
        }
    }

    // Toggle Favorite status of currently playing
    fun toggleFavoriteCurrent() {
        val videoId = if (_isLocalPlayback.value) _localFileUri.value ?: return else _currentVideoId.value
        val title = if (_isLocalPlayback.value) _localFileName.value else _currentTitle.value
        if (videoId.isEmpty()) return

        viewModelScope.launch {
            val isFav = !_isCurrentFavorite.value
            _isCurrentFavorite.value = isFav

            val song = repository.getSong(videoId)
            if (song != null) {
                repository.updateFavoriteStatus(videoId, isFav)
            } else {
                repository.insertSong(
                    SongEntity(
                        videoId = videoId,
                        title = title,
                        isFavorite = isFav,
                        lastPlayedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun toggleFavorite(videoId: String, isFav: Boolean) {
        viewModelScope.launch {
            repository.updateFavoriteStatus(videoId, isFav)
            if (videoId == _currentVideoId.value || videoId == _localFileUri.value) {
                _isCurrentFavorite.value = isFav
            }
        }
    }

    fun deleteSong(videoId: String) {
        viewModelScope.launch {
            repository.deleteSong(videoId)
            if (videoId == _currentVideoId.value || videoId == _localFileUri.value) {
                _isCurrentFavorite.value = false
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    fun loadLocalFile(uri: String, fileName: String) {
        _isLocalPlayback.value = true
        _localFileUri.value = uri
        _localFileName.value = fileName
        _currentVideoId.value = ""
        _currentTitle.value = ""
        _inputUrl.value = ""
        _isPlayerReady.value = true
        _isPlaying.value = true
        _errorMessage.value = null

        viewModelScope.launch {
            val song = repository.getSong(uri)
            _isCurrentFavorite.value = song?.isFavorite ?: false
            repository.markAsPlayed(uri, fileName)
        }
    }

    fun triggerLocalSeek() {
        _localSeekRequest.value++
    }

    fun stopLocalPlayback() {
        _isLocalPlayback.value = false
        _localFileUri.value = null
        _localFileName.value = ""
    }

    fun playSongDirect(song: SongEntity) {
        _searchResults.value = emptyList()
        if (song.videoId.startsWith("content://")) {
            _isLocalPlayback.value = true
            _localFileUri.value = song.videoId
            _localFileName.value = song.title
            _currentVideoId.value = ""
            _currentTitle.value = ""
            _isPlayerReady.value = true
            _isPlaying.value = true
            _isCurrentFavorite.value = song.isFavorite
            _errorMessage.value = null
        } else {
            _isLocalPlayback.value = false
            _localFileUri.value = null
            _localFileName.value = ""
            _currentVideoId.value = song.videoId
            _currentTitle.value = song.title
            _isCurrentFavorite.value = song.isFavorite
            _isPlayerReady.value = false
            _isPlaying.value = true
            _errorMessage.value = null
        }
        viewModelScope.launch {
            repository.markAsPlayed(song.videoId, song.title)
        }
    }

    private fun extractYoutubeVideoId(url: String): String? {
        val trimmed = url.trim()
        // Check if just simple videoId entered (11 characters alphanum)
        if (trimmed.length == 11 && trimmed.matches(Regex("[a-zA-Z0-9_-]{11}"))) {
            return trimmed
        }

        val rules = listOf(
            "(?:https?:\\/\\/)?(?:www\\.)?youtube\\.com\\/watch\\?v=([a-zA-Z0-9_-]{11})",
            "(?:https?:\\/\\/)?youtu\\.be\\/([a-zA-Z0-9_-]{11})",
            "(?:https?:\\/\\/)?(?:www\\.)?youtube\\.com\\/shorts\\/([a-zA-Z0-9_-]{11})",
            "(?:https?:\\/\\/)?m\\.youtube\\.com\\/watch\\?v=([a-zA-Z0-9_-]{11})",
            "(?:https?:\\/\\/)?(?:www\\.)?youtube\\.com\\/embed\\/([a-zA-Z0-9_-]{11})",
            "(?:https?:\\/\\/)?(?:www\\.)?youtube\\.com\\/v\\/([a-zA-Z0-9_-]{11})"
        )

        for (rule in rules) {
            val matched = Regex(rule, RegexOption.IGNORE_CASE).find(trimmed)
            if (matched != null && matched.groupValues.size > 1) {
                return matched.groupValues[1]
            }
        }
        return null
    }
}

class LoopViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LoopViewModel::class.java)) {
            val database = AppDatabase.getDatabase(context)
            val repository = SongRepository(database.songDao())
            @Suppress("UNCHECKED_CAST")
            return LoopViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
