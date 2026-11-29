package com.newstar.live

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import androidx.annotation.RequiresApi
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Captures eligible Android playback audio through the same MediaProjection used
 * by screen capture and mixes it into WebRTC's input buffer. Some apps opt out.
 */
@RequiresApi(Build.VERSION_CODES.Q)
internal class GamingScreenAudioCapture(
    private val projectionProvider: () -> MediaProjection?,
    private val microphoneEnabled: () -> Boolean,
    private val onUnavailable: (String) -> Unit
) : JavaAudioDeviceModule.AudioBufferCallback {
    private val lock = Any()
    private val failureReported = AtomicBoolean(false)

    @Volatile
    private var released = false

    private var audioRecord: AudioRecord? = null
    private var playbackBuffer: ByteBuffer? = null

    override fun onBuffer(
        buffer: ByteBuffer,
        audioFormat: Int,
        channelCount: Int,
        sampleRate: Int,
        bytesRead: Int,
        captureTimeNs: Long
    ): Long {
        if (released) return captureTimeNs
        // Mute microphone samples even if playback capture is unsupported or fails.
        // This prevents muted microphone audio leaking through an active game-audio track.
        if (!microphoneEnabled()) {
            val safeBytes = bytesRead.coerceIn(0, buffer.capacity())
            for (index in 0 until safeBytes) buffer.put(index, 0)
        }
        if (audioFormat != AudioFormat.ENCODING_PCM_16BIT || channelCount !in 1..2 ||
            sampleRate <= 0 || bytesRead < 2 || bytesRead > buffer.capacity()
        ) {
            reportUnavailable("इस device का WebRTC audio format game audio capture के लिए समर्थित नहीं है। Screen stream जारी रहेगी।")
            return captureTimeNs
        }

        synchronized(lock) {
            if (released) return captureTimeNs
            val record = audioRecord ?: createAudioRecord(
                audioFormat, channelCount, sampleRate, bytesRead
            ) ?: return captureTimeNs
            val sourceBuffer = playbackBuffer ?: return captureTimeNs
            sourceBuffer.clear()
            val capturedBytes = try {
                record.read(sourceBuffer, bytesRead, AudioRecord.READ_BLOCKING)
            } catch (error: Exception) {
                reportUnavailable("Android game audio capture उपलब्ध नहीं है: ${error.message ?: "AudioRecord error"}")
                releaseLocked()
                return captureTimeNs
            }
            if (capturedBytes < 0) {
                reportUnavailable("Android ने game audio capture रोक दिया (AudioRecord: $capturedBytes)। Screen stream जारी रहेगी।")
                releaseLocked()
                return captureTimeNs
            }

            val playbackSamples = capturedBytes / 2
            val totalSamples = bytesRead / 2
            val output = buffer.duplicate().order(ByteOrder.nativeOrder())
            val playback = sourceBuffer.duplicate().order(ByteOrder.nativeOrder())
            val micEnabled = microphoneEnabled()

            for (sampleIndex in 0 until totalSamples) {
                val offset = sampleIndex * 2
                val micSample = if (micEnabled) output.getShort(offset).toInt() else 0
                val gameSample = if (sampleIndex < playbackSamples) playback.getShort(offset).toInt() else 0
                output.putShort(
                    offset,
                    (micSample + gameSample).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                )
            }
        }
        return captureTimeNs
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(
        audioFormat: Int,
        channelCount: Int,
        sampleRate: Int,
        requestedBytes: Int
    ): AudioRecord? {
        val projection = projectionProvider()
        if (projection == null) {
            reportUnavailable("Screen capture projection तैयार नहीं है; game audio शुरू नहीं हो सका।")
            return null
        }
        val channelMask = if (channelCount == 1) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_IN_STEREO
        val minimumBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelMask, audioFormat)
        if (minimumBufferSize <= 0) {
            reportUnavailable("Android ने game audio के लिए समर्थित AudioRecord buffer नहीं दिया।")
            return null
        }

        return try {
            val captureConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .build()
            val capacity = maxOf(minimumBufferSize * 2, requestedBytes)
            val created = AudioRecord.Builder()
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(audioFormat)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelMask)
                        .build()
                )
                .setBufferSizeInBytes(capacity)
                .setAudioPlaybackCaptureConfig(captureConfig)
                .build()
            created.startRecording()
            if (created.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                created.release()
                reportUnavailable("Android game audio recorder शुरू नहीं हो सका।")
                return null
            }
            playbackBuffer = ByteBuffer.allocateDirect(maxOf(requestedBytes, minimumBufferSize))
                .order(ByteOrder.nativeOrder())
            audioRecord = created
            created
        } catch (error: Exception) {
            reportUnavailable("इस Android device पर game audio capture उपलब्ध नहीं है: ${error.message ?: "AudioRecord setup failed"}")
            null
        }
    }

    fun release() {
        synchronized(lock) {
            if (released) return
            released = true
            releaseLocked()
        }
    }

    private fun releaseLocked() {
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        playbackBuffer = null
    }

    private fun reportUnavailable(message: String) {
        if (failureReported.compareAndSet(false, true)) onUnavailable(message)
    }
}
