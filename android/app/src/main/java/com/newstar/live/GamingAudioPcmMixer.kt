package com.newstar.live

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure PCM16 mixer shared by Gaming LIVE capture and JVM unit tests.
 * Input and playback buffers contain interleaved mono/stereo samples.
 */
internal object GamingAudioPcmMixer {
    fun muteMicrophone(buffer: ByteBuffer, bytesRead: Int) {
        val safeBytes = bytesRead.coerceIn(0, buffer.limit())
        for (index in 0 until safeBytes) buffer.put(index, 0)
    }

    fun mix(
        microphoneAndOutput: ByteBuffer,
        playback: ByteBuffer,
        bytesRead: Int,
        playbackBytesRead: Int,
        microphoneEnabled: Boolean
    ) {
        val safeBytes = bytesRead.coerceIn(0, microphoneAndOutput.limit())
        if (!microphoneEnabled) muteMicrophone(microphoneAndOutput, safeBytes)

        val safePlaybackBytes = playbackBytesRead.coerceIn(0, minOf(safeBytes, playback.limit()))
        val totalSamples = safeBytes / 2
        val playbackSamples = safePlaybackBytes / 2
        val output = microphoneAndOutput.duplicate().order(ByteOrder.nativeOrder())
        val game = playback.duplicate().order(ByteOrder.nativeOrder())

        for (sampleIndex in 0 until totalSamples) {
            val offset = sampleIndex * 2
            val microphoneSample = if (microphoneEnabled) output.getShort(offset).toInt() else 0
            val gameSample = if (sampleIndex < playbackSamples) game.getShort(offset).toInt() else 0
            val mixed = (microphoneSample + gameSample)
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            output.putShort(offset, mixed.toShort())
        }
    }
}
