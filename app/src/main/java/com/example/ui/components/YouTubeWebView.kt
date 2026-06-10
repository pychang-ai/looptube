package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

enum class PlayerState(val code: Int) {
    UNSTARTED(-1),
    ENDED(0),
    PLAYING(1),
    PAUSED(2),
    BUFFERING(3),
    CUED(5),
    UNKNOWN(999);

    companion object {
        fun fromCode(code: Int): PlayerState {
            return entries.find { it.code == code } ?: UNKNOWN
        }
    }
}

class YouTubePlayerController(val getWebView: () -> WebView?) {
    fun play() {
        getWebView()?.post {
            getWebView()?.evaluateJavascript("playVideo();", null)
        }
    }

    fun pause() {
        getWebView()?.post {
            getWebView()?.evaluateJavascript("pauseVideo();", null)
        }
    }

    fun loadVideo(videoId: String) {
        getWebView()?.post {
            getWebView()?.evaluateJavascript("loadVideo('$videoId');", null)
        }
    }

    fun setLoop(enabled: Boolean) {
        getWebView()?.post {
            getWebView()?.evaluateJavascript("setLoopEnabled($enabled);", null)
        }
    }

    fun setSpeed(rate: Float) {
        getWebView()?.post {
            getWebView()?.evaluateJavascript("setPlaybackRate($rate);", null)
        }
    }

    fun seekToStart() {
        getWebView()?.post {
            getWebView()?.evaluateJavascript("seekTo(0);", null)
        }
    }
}

class WebAppInterface(
    private val onReady: () -> Unit,
    private val onStateChange: (PlayerState) -> Unit
) {
    private val mainScope = CoroutineScope(Dispatchers.Main)

    @android.webkit.JavascriptInterface
    fun onPlayerReady() {
        mainScope.launch {
            onReady()
        }
    }

    @android.webkit.JavascriptInterface
    fun onPlayerStateChange(stateCode: Int) {
        mainScope.launch {
            val state = PlayerState.fromCode(stateCode)
            onStateChange(state)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeWebView(
    videoId: String,
    isLoopEnabled: Boolean,
    playbackSpeed: Float,
    isPlaying: Boolean,
    onPlayerReady: () -> Unit,
    onStateChanged: (PlayerState) -> Unit,
    modifier: Modifier = Modifier,
    onControllerReady: (YouTubePlayerController) -> Unit
) {
    val context = LocalContext.current
    var webViewRef: WebView? = remember { null }

    val controller = remember {
        YouTubePlayerController { webViewRef }
    }

    // Effect to pass action controller up to the screen
    LaunchedEffect(Unit) {
        onControllerReady(controller)
    }

    // Update settings when state switches in Compose
    LaunchedEffect(isLoopEnabled) {
        controller.setLoop(isLoopEnabled)
    }

    LaunchedEffect(playbackSpeed) {
        controller.setSpeed(playbackSpeed)
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            controller.play()
        } else {
            controller.pause()
        }
    }

    // Handles Reload/Updating videoId safely
    LaunchedEffect(videoId) {
        if (videoId.isNotEmpty()) {
            controller.loadVideo(videoId)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            // Stop video playing in background when composer is disposed
            webViewRef?.let { wv ->
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.destroy()
            }
            webViewRef = null
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .fillMaxSize()
    ) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    webViewRef = this
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        setSupportMultipleWindows(false)
                        allowFileAccess = true
                        databaseEnabled = true
                        cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                    }

                    // Define the JS interface bridge
                    addJavascriptInterface(
                        WebAppInterface(
                            onReady = {
                                onPlayerReady()
                                controller.play()
                            },
                            onStateChange = onStateChanged
                        ),
                        "AndroidInterface"
                    )

                    // Inject optimized HTML with YouTube IFrame API support
                    val htmlContent = getIFrameHtml(videoId, isLoopEnabled)
                    loadDataWithBaseURL("https://www.youtube.com", htmlContent, "text/html", "UTF-8", null)
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = {
                // Ensure the webview reference is kept updated
                webViewRef = it
            }
        )
    }
}

private fun getIFrameHtml(videoId: String, autoLoop: Boolean): String {
    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <style>
                body, html {
                    margin: 0;
                    padding: 0;
                    width: 100%;
                    height: 100%;
                    background-color: #000000;
                    overflow: hidden;
                }
                #player {
                    width: 100%;
                    height: 100%;
                }
            </style>
        </head>
        <body>
            <div id="player"></div>
            <script>
                var tag = document.createElement('script');
                tag.src = "https://www.youtube.com/iframe_api";
                var firstScriptTag = document.getElementsByTagName('script')[0];
                firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);

                var player;
                var currentVideoId = '$videoId';
                var loopEnabled = $autoLoop;

                window.onerror = function(msg, url, line) {
                    if (window.AndroidInterface) {
                        try {
                            window.AndroidInterface.onPlayerStateChange(999);
                        } catch(e) {}
                    }
                };

                function onYouTubeIframeAPIReady() {
                    player = new YT.Player('player', {
                        height: '100%',
                        width: '100%',
                        videoId: currentVideoId,
                        playerVars: {
                            'autoplay': 1,
                            'controls': 1,
                            'rel': 0,
                            'showinfo': 0,
                            'iv_load_policy': 3,
                            'modestbranding': 1,
                            'playsinline': 1,
                            'mute': 1
                        },
                        events: {
                            'onReady': onPlayerReady,
                            'onStateChange': onPlayerStateChange
                        }
                    });
                }

                function onPlayerReady(event) {
                    event.target.playVideo();
                    setTimeout(function() {
                        if (event.target && event.target.unMute) {
                            event.target.unMute();
                        }
                    }, 300);
                    if (window.AndroidInterface) {
                        try {
                            window.AndroidInterface.onPlayerReady();
                        } catch(e) {}
                    }
                }

                function onPlayerStateChange(event) {
                    // event.data matches PlayerState codes
                    // 0 is YT.PlayerState.ENDED
                    if (event.data === 0) {
                        if (loopEnabled) {
                            player.seekTo(0);
                            player.playVideo();
                        }
                    }
                    if (window.AndroidInterface) {
                        try {
                            window.AndroidInterface.onPlayerStateChange(event.data);
                        } catch(e) {}
                    }
                }

                function loadVideo(newId) {
                    currentVideoId = newId;
                    if (player && player.loadVideoById) {
                        player.loadVideoById({videoId: newId});
                    }
                }

                function setLoopEnabled(enabled) {
                    loopEnabled = enabled;
                    // If video has already ended and loop is switched ON, replay immediately
                    if (loopEnabled && player && player.getPlayerState() === 0) {
                        player.seekTo(0);
                        player.playVideo();
                    }
                }

                function playVideo() {
                    if (player && player.playVideo) {
                        player.playVideo();
                    }
                }

                function pauseVideo() {
                    if (player && player.pauseVideo) {
                        player.pauseVideo();
                    }
                }

                function seekTo(seconds) {
                    if (player && player.seekTo) {
                        player.seekTo(seconds, true);
                    }
                }

                function setPlaybackRate(rate) {
                    if (player && player.setPlaybackRate) {
                        player.setPlaybackRate(rate);
                    }
                }
            </script>
        </body>
        </html>
    """.trimIndent()
}
