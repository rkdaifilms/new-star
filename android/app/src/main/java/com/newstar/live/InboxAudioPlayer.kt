package com.newstar.live

import android.media.MediaPlayer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Streams voice notes inside the chat instead of handing them to an external player app. */
@Composable
internal fun InboxAudioPlayer(signedUrl: String) {
    val player = remember(signedUrl) { MediaPlayer() }
    var prepared by remember(signedUrl) { mutableStateOf(false) }
    var playing by remember(signedUrl) { mutableStateOf(false) }
    var loading by remember(signedUrl) { mutableStateOf(false) }
    var failed by remember(signedUrl) { mutableStateOf(false) }

    DisposableEffect(player) {
        onDispose {
            runCatching { player.stop() }
            runCatching { player.reset() }
            runCatching { player.release() }
        }
    }

    TextButton(
        enabled = !loading && !failed,
        onClick = {
            if (playing) {
                runCatching { player.pause() }
                playing = false
            } else if (prepared) {
                runCatching {
                    player.start()
                    playing = true
                }.onFailure { failed = true }
            } else {
                loading = true
                runCatching {
                    player.setOnPreparedListener {
                        loading = false
                        prepared = true
                        playing = true
                        it.start()
                    }
                    player.setOnCompletionListener {
                        playing = false
                    }
                    player.setOnErrorListener { _, _, _ ->
                        loading = false
                        playing = false
                        failed = true
                        true
                    }
                    player.setDataSource(signedUrl)
                    player.prepareAsync()
                }.onFailure {
                    loading = false
                    failed = true
                }
            }
        }
    ) {
        Text(
            when {
                failed -> "Voice unavailable"
                loading -> "Loading voice…"
                playing -> "Ⅱ Pause voice"
                prepared -> "▶ Resume voice"
                else -> "▶ Play voice"
            }
        )
    }
}
