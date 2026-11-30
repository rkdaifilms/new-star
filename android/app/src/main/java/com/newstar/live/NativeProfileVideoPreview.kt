package com.newstar.live

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/**
 * A single, user-started native player for a creator's own profile video.
 * The parent only composes this while one video is selected, so a profile
 * containing many uploads never creates a player for every row.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun NativeProfileVideoPreview(
    playbackUrl: String,
    videoType: String,
    fullScreen: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val player = remember(playbackUrl, fullScreen) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(playbackUrl))
            playWhenReady = fullScreen
            prepare()
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    val videoModifier = if (fullScreen) {
        Modifier.fillMaxSize()
    } else if (videoType.equals("short", ignoreCase = true)) {
        Modifier.fillMaxWidth().aspectRatio(9f / 16f).heightIn(max = 560.dp)
    } else {
        Modifier.fillMaxWidth().aspectRatio(16f / 9f)
    }

    AndroidView(
        modifier = modifier.then(videoModifier),
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                useController = true
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                this.player = player
                keepScreenOn = true
            }
        },
        update = { view ->
            if (view.player !== player) view.player = player
        }
    )
}
