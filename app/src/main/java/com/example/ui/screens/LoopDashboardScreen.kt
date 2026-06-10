package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.database.SongEntity
import com.example.ui.theme.*
import com.example.ui.components.LocalAudioPlayer
import com.example.ui.components.PlayerState
import com.example.ui.components.YouTubePlayerController
import com.example.ui.components.YouTubeWebView
import com.example.ui.viewmodel.LoopViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoopDashboardScreen(
    viewModel: LoopViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val inputUrl by viewModel.inputUrl.collectAsStateWithLifecycle()
    val currentVideoId by viewModel.currentVideoId.collectAsStateWithLifecycle()
    val currentTitle by viewModel.currentTitle.collectAsStateWithLifecycle()
    val isLooping by viewModel.isLooping.collectAsStateWithLifecycle()
    val playbackSpeed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isPlayerReady by viewModel.isPlayerReady.collectAsStateWithLifecycle()
    val rawPlayerState by viewModel.rawPlayerState.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val isMetadataLoading by viewModel.isMetadataLoading.collectAsStateWithLifecycle()
    val isCurrentFavorite by viewModel.isCurrentFavorite.collectAsStateWithLifecycle()

    val favoriteSongs by viewModel.favoriteSongs.collectAsStateWithLifecycle()
    val recentSongs by viewModel.recentSongs.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()

    val isLocalPlayback by viewModel.isLocalPlayback.collectAsStateWithLifecycle()
    val localFileUri by viewModel.localFileUri.collectAsStateWithLifecycle()
    val localFileName by viewModel.localFileName.collectAsStateWithLifecycle()
    val localSeekRequest by viewModel.localSeekRequest.collectAsStateWithLifecycle()

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Favorites, 1 = History
    var playerController by remember { mutableStateOf<YouTubePlayerController?>(null) }

    fun getFileName(context: android.content.Context, uri: android.net.Uri): String? {
        var name: String? = null
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    name = cursor.getString(nameIndex)
                }
            }
        } catch (_: Exception) {}
        return name
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = getFileName(context, uri) ?: "Unknown File"
            viewModel.loadLocalFile(uri.toString(), fileName)
        }
    }

    // Pulsing live badge animation
    val infiniteTransition = rememberInfiniteTransition(label = "Pulse")
    val livePulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseAlpha"
    )

    // Clean Minimalism visual background definition
    val minimalGradient = Brush.verticalGradient(
        colors = listOf(
            MinimalBg,
            MinimalCardBg
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(minimalGradient)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // ---------------- HEADER ----------------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Loop,
                            contentDescription = "LoopTube Logo",
                            tint = MinimalPrimary,
                            modifier = Modifier
                                .size(28.dp)
                                .scale(1.1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "LoopTube",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Black,
                            color = MinimalText,
                            letterSpacing = (-0.5).sp
                        )
                    }
                    Text(
                        text = "Infinite Song Looper",
                        fontSize = 11.sp,
                        color = MinimalSecondaryText,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Dynamic Live Status Indicator chip
                val indicatorColor by animateColorAsState(
                    targetValue = if (isPlayerReady && isPlaying) Color(0xFF10B981) // Green
                                  else if (isPlayerReady) Color(0xFFF59E0B) // Amber
                                  else Color(0xFFEF4444), // Red
                    label = "IndicatorColor"
                )

                Surface(
                    color = MinimalAccent,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(indicatorColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isPlayerReady && isPlaying) "LOOPING" else if (isPlayerReady) "PAUSED" else "IDLE",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = MinimalDeepAccent,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                }
            }

            // MAIN SCROLLABLE DASHBOARD
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {

                    // ---------------- SECTION 1: PASTE INPUT ----------------
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MinimalCardBg
                            ),
                            border = BorderStroke(1.dp, MinimalBorder),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = inputUrl,
                                        onValueChange = { viewModel.updateInputUrl(it) },
                                        placeholder = {
                                            Text(
                                                "Search YouTube or paste URL...",
                                                color = MinimalSecondaryText,
                                                fontSize = 13.sp
                                            )
                                        },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = MinimalPrimary,
                                            unfocusedBorderColor = MinimalBorder,
                                            focusedTextColor = MinimalText,
                                            unfocusedTextColor = MinimalText,
                                            focusedContainerColor = MinimalBg,
                                            unfocusedContainerColor = MinimalBg
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("url_input_field"),
                                        trailingIcon = {
                                            if (inputUrl.isNotEmpty()) {
                                                IconButton(onClick = { viewModel.updateInputUrl("") }) {
                                                    Icon(
                                                        Icons.Filled.Clear,
                                                        contentDescription = "Clear text",
                                                        tint = MinimalSecondaryText
                                                    )
                                                }
                                            } else {
                                                IconButton(
                                                    onClick = {
                                                        try {
                                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                            val clip = clipboard.primaryClip
                                                            if (clip != null && clip.itemCount > 0) {
                                                                val pasted = clip.getItemAt(0).text?.toString() ?: ""
                                                                if (pasted.isNotEmpty()) {
                                                                    viewModel.updateInputUrl(pasted)
                                                                }
                                                            }
                                                        } catch (e: Exception) {
                                                            // Fail-gracefully
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Outlined.ContentPaste,
                                                        contentDescription = "Paste from clipboard",
                                                        tint = MinimalPrimary
                                                    )
                                                }
                                            }
                                        }
                                    )

                                    IconButton(
                                        onClick = {
                                            filePickerLauncher.launch(arrayOf("audio/*"))
                                        },
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(1.dp, MinimalBorder, RoundedCornerShape(12.dp))
                                            .background(MinimalBg)
                                    ) {
                                        Icon(
                                        imageVector = Icons.Outlined.MusicNote,
                                        contentDescription = "Pick Local File",
                                            tint = MinimalPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    Button(
                                        onClick = { viewModel.handleSearchOrLoadPasted() },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MinimalPrimary,
                                            contentColor = MinimalWhite
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        modifier = Modifier
                                            .height(52.dp)
                                            .testTag("load_button")
                                      ) {
                                          if (isMetadataLoading || isSearching) {
                                              CircularProgressIndicator(
                                                  color = MinimalWhite,
                                                  modifier = Modifier.size(18.dp),
                                                  strokeWidth = 2.dp
                                              )
                                          } else {
                                              Icon(
                                                  imageVector = Icons.Default.Search,
                                                  contentDescription = "Search Video",
                                                  modifier = Modifier.size(20.dp)
                                              )
                                          }
                                      }
                                  }

                                  errorMessage?.let { error ->
                                      Text(
                                          text = error,
                                          color = Color(0xFFEF4444), // Crimson/Red for error
                                          fontSize = 11.sp,
                                          fontWeight = FontWeight.Medium,
                                          modifier = Modifier.padding(top = 8.dp, start = 4.dp)
                                      )
                                  }
                              }
                          }
                      }

                    // ---------------- DIRECT SEARCH RESULTS ----------------
                    if (searchResults.isNotEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MinimalCardBg
                                ),
                                border = BorderStroke(1.dp, MinimalBorder),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "🔍 SEARCH RESULTS",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MinimalPrimary,
                                            letterSpacing = 1.sp
                                        )
                                        TextButton(
                                            onClick = { viewModel.clearSearchResults() },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.height(28.dp)
                                        ) {
                                            Text("Dismiss", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    searchResults.forEach { result ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .border(1.dp, MinimalBorder, RoundedCornerShape(12.dp))
                                                .background(MinimalBg)
                                                .clickable { viewModel.playSearchResult(result) }
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AsyncImage(
                                                model = result.thumbnailUrl,
                                                contentDescription = result.title,
                                                modifier = Modifier
                                                    .size(width = 80.dp, height = 45.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color.Black),
                                                contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                            )

                                            Spacer(modifier = Modifier.width(10.dp))

                                            Column(
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = result.title,
                                                    fontSize = 12.sp,
                                                    color = MinimalText,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = result.channelTitle,
                                                    fontSize = 10.sp,
                                                    color = MinimalSecondaryText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(6.dp))

                                            Icon(
                                                imageVector = Icons.Rounded.PlayCircle,
                                                contentDescription = "Play preset",
                                                tint = MinimalPrimary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ---------------- SECTION 2: VIDEO CANVAS ----------------
                    item {
                        if (currentVideoId.isEmpty()) {
                            // Empty State Deck: Guides first use with dynamic starting shortcuts
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MinimalCardBg
                                ),
                                border = BorderStroke(1.dp, MinimalBorder),
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .background(MinimalAccent)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.MusicNote,
                                            contentDescription = "No song playing",
                                            tint = MinimalPrimary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))

                                    Text(
                                        text = "Please Load a Song",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MinimalText,
                                        textAlign = TextAlign.Center
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(
                                        text = "Paste a URL above to cycle play indefinitely. Excellent for learning instruments, meditation, study streams or workout songs!",
                                        fontSize = 12.sp,
                                        color = MinimalSecondaryText,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 18.sp
                                    )

                                    Spacer(modifier = Modifier.height(24.dp))

                                    // Direct presets grid headers
                                    Text(
                                        text = "💡 INSTANT PRESET TRACKS",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MinimalPrimary,
                                        letterSpacing = 1.sp
                                    )

                                    Spacer(modifier = Modifier.height(12.dp))

                                    // Display quick selectable presets list
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        viewModel.presetTracks.forEach { preset ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .border(1.dp, MinimalBorder, RoundedCornerShape(12.dp))
                                                    .background(MinimalBg)
                                                    .clickable { viewModel.loadPreset(preset) }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PlayCircle,
                                                    contentDescription = "Play preset",
                                                    tint = MinimalPrimary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column(
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(
                                                        text = preset.title,
                                                        fontSize = 12.sp,
                                                        color = MinimalText,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = preset.description,
                                                        fontSize = 10.sp,
                                                        color = MinimalSecondaryText,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (isLocalPlayback && localFileUri != null) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.Black),
                                shape = RoundedCornerShape(20.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(280.dp)
                                    .border(1.dp, MinimalBorder, RoundedCornerShape(20.dp))
                            ) {
                                LocalAudioPlayer(
                                    uri = localFileUri!!,
                                    fileName = localFileName,
                                    isPlaying = isPlaying,
                                    playbackSpeed = playbackSpeed,
                                    isLooping = isLooping,
                                    seekRequest = localSeekRequest
                                )
                            }
                        } else {
                            // Player State Active Card Box
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.Black),
                                shape = RoundedCornerShape(20.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.77f) // 16:9 cinematic aspect ratio style
                                    .border(1.dp, MinimalBorder, RoundedCornerShape(20.dp))
                            ) {
                                YouTubeWebView(
                                    videoId = currentVideoId,
                                    isLoopEnabled = isLooping,
                                    playbackSpeed = playbackSpeed,
                                    isPlaying = isPlaying,
                                    onPlayerReady = { viewModel.setPlayerReady(true) },
                                    onStateChanged = { viewModel.updatePlayerState(it) },
                                    onControllerReady = { controller ->
                                        playerController = controller
                                    }
                                )
                            }
                        }
                    }

                                        // ---------------- SECTION 3: LOOP CONTROLS HUD ----------------
                    if (currentVideoId.isNotEmpty() || isLocalPlayback) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MinimalCardBg
                                ),
                                border = BorderStroke(1.dp, MinimalBorder),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    // Song Info details
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "CURRENTLY ACTIVE",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MinimalPrimary,
                                                letterSpacing = 1.sp
                                            )
                                            Text(
                                                text = if (isLocalPlayback) localFileName else currentTitle,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MinimalText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        // Favorite Heart toggler
                                        IconButton(
                                            onClick = { viewModel.toggleFavoriteCurrent() },
                                            modifier = Modifier.background(
                                                MinimalAccent,
                                                CircleShape
                                            )
                                        ) {
                                            Icon(
                                                imageVector = if (isCurrentFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                                contentDescription = "Toggle Bookmark",
                                                tint = if (isCurrentFavorite) Color(0xFFEF4444) else MinimalPrimary
                                            )
                                        }
                                    }

                                    Divider(
                                        color = MinimalBorder,
                                        modifier = Modifier.padding(vertical = 12.dp)
                                    )

                                    // Main Play Controllers Block
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Seek to start button
                                        IconButton(
                                            onClick = {
                                                if (isLocalPlayback) {
                                                    viewModel.triggerLocalSeek()
                                                } else {
                                                    playerController?.seekToStart()
                                                }
                                            },
                                            colors = IconButtonDefaults.iconButtonColors(
                                                containerColor = MinimalAccent,
                                                contentColor = MinimalPrimary
                                            ),
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Replay,
                                                contentDescription = "Restart Song",
                                                tint = MinimalPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(20.dp))

                                        // Giant Play/Pause Switch button [Styled with rounded-[28px]/20.dp corner as requested]
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(MinimalPrimary)
                                                .clickable { viewModel.togglePlayPause() }
                                        ) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                contentDescription = "Play or Pause",
                                                tint = MinimalWhite,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(20.dp))

                                        // Loop Toggle mode card indicator
                                        val loopButtonBg by animateColorAsState(
                                            targetValue = if (isLooping) MinimalPrimary else MinimalAccent,
                                            label = "LoopToggleBg"
                                        )
                                        val loopButtonContentTint by animateColorAsState(
                                            targetValue = if (isLooping) MinimalWhite else MinimalDeepAccent,
                                            label = "LoopToggleTint"
                                        )

                                        IconButton(
                                            onClick = { viewModel.toggleLoop() },
                                            colors = IconButtonDefaults.iconButtonColors(
                                                containerColor = loopButtonBg,
                                                contentColor = loopButtonContentTint
                                            ),
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .testTag("loop_toggle")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Repeat,
                                                contentDescription = "Toggle Infinite Repeat Mode",
                                                tint = loopButtonContentTint,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    // Loop Status Toast layout from Clean Minimalism Theme HTML
                                    Surface(
                                        color = MinimalAccent,
                                        shape = RoundedCornerShape(20.dp),
                                        modifier = Modifier.padding(top = 10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isLooping) MinimalPrimary else MinimalSecondaryText)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (isLooping) "Loop Active: Endless Mode" else "Loop Inactive: Single Play",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MinimalDeepAccent
                                            )
                                        }
                                    }

                                    Divider(
                                        color = MinimalBorder,
                                        modifier = Modifier.padding(vertical = 12.dp)
                                    )

                                    // Display speed toggles: segment control layout
                                    Text(
                                        text = "⚡ ADJUST REPLAY SPEED",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MinimalSecondaryText,
                                        letterSpacing = 1.sp,
                                        modifier = Modifier.align(Alignment.Start)
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(1.dp, MinimalBorder, RoundedCornerShape(10.dp))
                                            .background(MinimalBg)
                                            .padding(4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        val speedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                        speedOptions.forEach { speed ->
                                            val isSelected = playbackSpeed == speed
                                            val buttonBg by animateColorAsState(
                                                targetValue = if (isSelected) MinimalPrimary else Color.Transparent,
                                                label = "SpeedBtnBg"
                                            )
                                            val textCol by animateColorAsState(
                                                targetValue = if (isSelected) MinimalWhite else MinimalSecondaryText,
                                                label = "SpeedTextCol"
                                            )

                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(32.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(buttonBg)
                                                    .clickable { viewModel.setSpeed(speed) }
                                            ) {
                                                Text(
                                                    text = "${speed}x",
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    color = textCol
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ---------------- SECTION 4: BOOKMARKS & HISTORY ----------------
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // Selector tabs
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, if (activeTab == 0) MinimalPrimary else MinimalBorder, RoundedCornerShape(12.dp))
                                        .background(if (activeTab == 0) MinimalPrimary else MinimalCardBg)
                                        .clickable { activeTab = 0 }
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Favorite,
                                        contentDescription = "Bookmarks",
                                        tint = if (activeTab == 0) MinimalWhite else MinimalSecondaryText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "My Bookmarks",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (activeTab == 0) MinimalWhite else MinimalSecondaryText
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, if (activeTab == 1) MinimalPrimary else MinimalBorder, RoundedCornerShape(12.dp))
                                        .background(if (activeTab == 1) MinimalPrimary else MinimalCardBg)
                                        .clickable { activeTab = 1 }
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.History,
                                        contentDescription = "History",
                                        tint = if (activeTab == 1) MinimalWhite else MinimalSecondaryText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "History",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (activeTab == 1) MinimalWhite else MinimalSecondaryText
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Tab display items
                            if (activeTab == 0) {
                                // Favorites Tab List
                                if (favoriteSongs.isEmpty()) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, MinimalBorder, RoundedCornerShape(16.dp))
                                            .background(MinimalCardBg)
                                            .padding(24.dp)
                                    ) {
                                        Text(
                                            "No bookmarks added yet. Tap the ❤️ heart button during playback to save a song here!",
                                            fontSize = 12.sp,
                                            color = MinimalSecondaryText,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 18.sp
                                        )
                                    }
                                } else {
                                    CardListContainer(
                                        songs = favoriteSongs,
                                        onSelect = { viewModel.playSongDirect(it) },
                                        onDelete = { viewModel.deleteSong(it.videoId) },
                                        onToggleFavorite = { s -> viewModel.toggleFavorite(s.videoId, false) },
                                        isHistoryLayout = false,
                                        onClear = null
                                    )
                                }
                            } else {
                                // History Tab List
                                if (recentSongs.isEmpty()) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, MinimalBorder, RoundedCornerShape(16.dp))
                                            .background(MinimalCardBg)
                                            .padding(24.dp)
                                    ) {
                                        Text(
                                            "Your cycle playing history is clean right now.",
                                            fontSize = 12.sp,
                                            color = MinimalSecondaryText,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                } else {
                                    CardListContainer(
                                        songs = recentSongs,
                                        onSelect = { viewModel.playSongDirect(it) },
                                        onDelete = { viewModel.deleteSong(it.videoId) },
                                        onToggleFavorite = { s -> viewModel.toggleFavorite(s.videoId, !s.isFavorite) },
                                        isHistoryLayout = true,
                                        onClear = { viewModel.clearHistory() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CardListContainer(
    songs: List<SongEntity>,
    onSelect: (SongEntity) -> Unit,
    onDelete: (SongEntity) -> Unit,
    onToggleFavorite: (SongEntity) -> Unit,
    isHistoryLayout: Boolean,
    onClear: (() -> Unit)?
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MinimalCardBg
        ),
        border = BorderStroke(1.dp, MinimalBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            if (isHistoryLayout && onClear != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onClear,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Clear History Only",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "Clear History",
                            color = Color(0xFFEF4444),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                songs.forEach { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MinimalBorder, RoundedCornerShape(12.dp))
                            .background(MinimalBg)
                            .clickable { onSelect(song) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Play Icon indicator
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MinimalAccent)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = "Music item",
                                tint = MinimalPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = song.title,
                                fontSize = 12.sp,
                                color = MinimalText,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            val playedTime = remember(song.lastPlayedAt) {
                                val sdf = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault())
                                sdf.format(Date(song.lastPlayedAt))
                            }

                            val idLabel = if (song.videoId.startsWith("content://")) "Local File" else "ID: ${song.videoId}"
                            Text(
                                text = "$idLabel • $playedTime",
                                fontSize = 9.sp,
                                color = MinimalSecondaryText
                            )
                        }

                        // Actions
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onToggleFavorite(song) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (song.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = "Toggle Favorite",
                                    tint = if (song.isFavorite) Color(0xFFEF4444) else MinimalSecondaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = { onDelete(song) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "Delete from history list",
                                    tint = Color(0xFFEF4444).copy(alpha = 0.8f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
