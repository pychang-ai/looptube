package com.example.ui.components

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

@Composable
fun LocalAudioPlayer(
    uri: String,
    fileName: String,
    isPlaying: Boolean,
    playbackSpeed: Float,
    isLooping: Boolean,
    seekRequest: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(uri) {
        mediaPlayer?.let {
            try {
                if (it.isPlaying) it.stop()
                it.release()
            } catch (_: Exception) {}
        }
        isPrepared = false
        currentPosition = 0L
        duration = 0L
        try {
            val mp = MediaPlayer().apply {
                setDataSource(context, Uri.parse(uri))
                setOnPreparedListener {
                    isPrepared = true
                    duration = it.duration.toLong()
                    if (isPlaying) it.start()
                }
                setOnCompletionListener {
                    if (isLooping) {
                        it.seekTo(0)
                        it.start()
                    }
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (e: Exception) {
            mediaPlayer = null
        }
    }

    LaunchedEffect(isPlaying, mediaPlayer, isPrepared) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        if (mp.isPlaying != isPlaying) {
            if (isPlaying) mp.start() else mp.pause()
        }
    }

    LaunchedEffect(isLooping) {
        mediaPlayer?.isLooping = isLooping
    }

    LaunchedEffect(playbackSpeed, mediaPlayer, isPrepared) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val params = mp.playbackParams
                params.speed = playbackSpeed
                mp.playbackParams = params
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(seekRequest) {
        if (seekRequest > 0) {
            val mp = mediaPlayer
            if (mp != null && isPrepared) {
                mp.seekTo(0)
                currentPosition = 0L
            }
        }
    }

    LaunchedEffect(isPlaying, mediaPlayer, isPrepared) {
        while (isPlaying && mediaPlayer != null && isPrepared) {
            if (!isDragging) {
                val pos = mediaPlayer?.currentPosition?.toLong() ?: 0L
                if (pos >= currentPosition - 50) {
                    currentPosition = pos
                }
            }
            delay(200)
        }
    }

    DisposableEffect(uri) {
        onDispose {
            try {
                mediaPlayer?.apply {
                    if (isPlaying) stop()
                    release()
                }
            } catch (_: Exception) {}
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFFEADDFF))
        ) {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = "Local Music",
                tint = Color(0xFF6750A4),
                modifier = Modifier.size(32.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = fileName,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        Slider(
            value = if (duration > 0) (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f,
            onValueChange = {
                isDragging = true
                currentPosition = (it * duration).toLong()
            },
            onValueChangeFinished = {
                if (isPrepared) {
                    mediaPlayer?.seekTo(currentPosition.toInt())
                }
                isDragging = false
            },
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF6750A4),
                activeTrackColor = Color(0xFF6750A4),
                inactiveTrackColor = Color(0xFFCAC4D0)
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(currentPosition),
                fontSize = 10.sp,
                color = Color(0xFFCAC4D0)
            )
            Text(
                text = formatDuration(duration),
                fontSize = 10.sp,
                color = Color(0xFFCAC4D0)
            )
        }
    }
}

private fun formatDuration(millis: Long): String {
    val totalSecs = TimeUnit.MILLISECONDS.toSeconds(millis)
    val minutes = totalSecs / 60
    val seconds = totalSecs % 60
    return "%02d:%02d".format(minutes, seconds)
}
