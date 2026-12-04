package com.newstar.live

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Inline video playback with a separate full-screen player; no external app chooser. */
@Composable
internal fun InboxVideoPlayer(signedUrl: String) {
    val context = LocalContext.current
    var prepared by remember(signedUrl) { mutableStateOf(false) }
    var playing by remember(signedUrl) { mutableStateOf(false) }
    var failed by remember(signedUrl) { mutableStateOf(false) }
    var showFullscreen by remember(signedUrl) { mutableStateOf(false) }
    val videoView = remember(signedUrl) {
        VideoView(context).apply {
            setVideoURI(Uri.parse(signedUrl))
            setOnPreparedListener { prepared = true }
            setOnCompletionListener { playing = false }
            setOnErrorListener { _, _, _ ->
                failed = true
                playing = false
                true
            }
        }
    }

    DisposableEffect(videoView) {
        onDispose { runCatching { videoView.stopPlayback() } }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.Black,
        shape = RoundedCornerShape(10.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(200.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    if (prepared) {
                        if (playing) videoView.pause() else videoView.start()
                        playing = !playing
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { videoView },
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier.fillMaxSize().clickable {
                    if (prepared) {
                        if (playing) videoView.pause() else videoView.start()
                        playing = !playing
                    }
                }
            )
            if (!playing) {
                Text(
                    when {
                        failed -> "Video unavailable"
                        prepared -> "▶ Play video"
                        else -> "▶ Tap to play"
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            IconButton(
                onClick = {
                    if (playing) videoView.pause()
                    playing = false
                    showFullscreen = true
                },
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Text("⛶", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            }
        }
    }

    if (showFullscreen) {
        Dialog(
            onDismissRequest = { showFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            FullscreenInboxVideo(
                signedUrl = signedUrl,
                onClose = { showFullscreen = false }
            )
        }
    }
}

@Composable
private fun FullscreenInboxVideo(signedUrl: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var failed by remember(signedUrl) { mutableStateOf(false) }
    val videoView = remember(signedUrl) {
        VideoView(context).apply {
            setVideoURI(Uri.parse(signedUrl))
            setOnPreparedListener { player ->
                player.isLooping = false
                start()
            }
            setOnErrorListener { _, _, _ ->
                failed = true
                true
            }
        }
    }

    DisposableEffect(videoView) {
        onDispose { runCatching { videoView.stopPlayback() } }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = {
                videoView.apply {
                    val controller = MediaController(context)
                    controller.setAnchorView(this)
                    setMediaController(controller)
                }
            },
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        )
        if (failed) Text("Video unavailable", color = Color.White)
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
        ) {
            Text("✕", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        }
    }
}
