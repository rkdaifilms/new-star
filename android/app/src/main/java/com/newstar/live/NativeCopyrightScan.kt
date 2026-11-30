package com.newstar.live

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.util.Base64
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object NativeCopyrightScan {
    data class Outcome(
        val scanStatus: String,
        val publishAllowed: Boolean,
        val holdUpload: Boolean,
        val note: String,
        val matches: List<String> = emptyList(),
        val scanSessionId: String? = null
    )

    suspend fun scan(
        context: Context,
        uri: Uri,
        session: NativeSession,
        rightsAttested: Boolean,
        licensedMusicTrackId: String? = null,
        onStatus: suspend (String) -> Unit = {}
    ): Outcome {
        require(rightsAttested) { "पहले पुष्टि करें कि वीडियो और audio आपके हैं या आपके पास उपयोग की अनुमति है।" }
        onStatus("Copyright Scan: audio sample तैयार हो रहा है…")
        val sample = withContext(Dispatchers.IO) { extractAudioSample(context, uri) }
        onStatus("Copyright Scan: fingerprint जाँचा जा रहा है…")
        val requestBody = org.json.JSONObject().put("rights_attested", true).apply {
            licensedMusicTrackId?.takeIf { it.isNotBlank() }?.let {
                put("licensed_music_track_id", it)
            }
        }
        if (sample == null) {
            requestBody.put("no_audio_track", true)
        } else {
            requestBody.put("sample_base64", Base64.encodeToString(sample, Base64.NO_WRAP))
                .put("sample_mime", "audio/mp4")
        }
        val response = NativeSupabase.invokeFunction("copyright-scan", requestBody, session)
        val status = response.optString("scan_status", "inconclusive")
        onStatus(
            when (status) {
                "no_match" -> "Copyright Scan: शुरुआती जाँच पूरी"
                "match_found" -> "Copyright match: वीडियो चलेगा · लाल badge · Monetization बंद"
                else -> "Copyright Scan: review जरूरी"
            }
        )
        val allowed = response.optBoolean("publish_allowed", false)
        val hold = response.optBoolean("hold_upload", true)
        val note = response.optString("note").ifBlank {
            response.optString("error").ifBlank { "Copyright scan का परिणाम स्पष्ट नहीं है। Upload रोक दिया गया है।" }
        }
        val matches = buildList {
            val array = response.optJSONArray("matches") ?: return@buildList
            for (i in 0 until minOf(array.length(), 5)) {
                val item = array.optJSONObject(i) ?: continue
                val title = item.optString("title")
                val artist = item.optString("artist")
                add(listOf(title, artist).filter { it.isNotBlank() }.joinToString(" — "))
            }
        }
        return Outcome(status, allowed, hold, note, matches, response.optString("scan_session_id").takeIf { it.isNotBlank() && it != "null" })
    }

    private fun extractAudioSample(context: Context, uri: Uri): ByteArray? {
        val output = File.createTempFile("newstar-copyright-", ".m4a", context.cacheDir)
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            extractor.setDataSource(context, uri, null)
            var sourceTrack = -1
            var sourceFormat: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                if (format.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    sourceTrack = index
                    sourceFormat = format
                    break
                }
            }
            if (sourceTrack < 0 || sourceFormat == null) return null
            extractor.selectTrack(sourceTrack)
            extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val startUs = extractor.sampleTime.takeIf { it >= 0L } ?: return null
            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val targetTrack = muxer.addTrack(sourceFormat)
            muxer.start()
            muxerStarted = true
            val buffer = java.nio.ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            var samples = 0
            var copiedBytes = 0L
            while (samples < 600 && copiedBytes < 4L * 1024 * 1024) {
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                val timeUs = extractor.sampleTime
                if (timeUs < 0L || timeUs - startUs > 12_000_000L) break
                info.set(0, size, (timeUs - startUs).coerceAtLeast(0L), extractor.sampleFlags)
                muxer.writeSampleData(targetTrack, buffer, info)
                copiedBytes += size
                samples++
                if (!extractor.advance()) break
            }
            muxer.stop()
            muxerStarted = false
            val bytes = output.readBytes()
            return bytes.takeIf { it.size in 1024..(5 * 1024 * 1024) }
        } finally {
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
            runCatching { output.delete() }
        }
    }
}
