package com.example.data.repository

import com.example.data.database.SongDao
import com.example.data.database.SongEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class SongRepository(private val songDao: SongDao) {
    val favoriteSongs: Flow<List<SongEntity>> = songDao.getFavoriteSongs()
    val recentSongs: Flow<List<SongEntity>> = songDao.getRecentSongs()

    suspend fun insertSong(song: SongEntity) = withContext(Dispatchers.IO) {
        songDao.insertSong(song)
    }

    suspend fun updateFavoriteStatus(videoId: String, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        songDao.updateFavoriteStatus(videoId, isFavorite)
    }

    suspend fun markAsPlayed(videoId: String, title: String) = withContext(Dispatchers.IO) {
        val existing = songDao.getSongByVideoId(videoId)
        if (existing != null) {
            songDao.updateLastPlayed(videoId, System.currentTimeMillis())
        } else {
            songDao.insertSong(
                SongEntity(
                    videoId = videoId,
                    title = title,
                    isFavorite = false,
                    lastPlayedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun getSong(videoId: String): SongEntity? = withContext(Dispatchers.IO) {
        songDao.getSongByVideoId(videoId)
    }

    suspend fun deleteSong(videoId: String) = withContext(Dispatchers.IO) {
        songDao.deleteSongByVideoId(videoId)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        songDao.clearHistoryOnly()
    }
}
