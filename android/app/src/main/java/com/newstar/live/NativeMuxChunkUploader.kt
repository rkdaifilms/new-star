package com.newstar.live

import kotlinx.coroutines.delay
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit

/**
 * Chunked PUT uploader for Mux Direct Upload URLs.
 *
 * Mux's resumable Direct Upload endpoint uses Content-Range + PUT (308 while
 * more chunks remain), not the TUS PATCH protocol. A 20 MiB chunk is a
 * 256 KiB multiple and reduces sequential request overhead for large files.
 */
internal object NativeMuxChunkUploader {
    private const val CHUNK_BYTES = 8L * 1024L * 1024L
    private const val PROGRESS_STEP_BYTES = 256L * 1024L
    private const val MUX_RANGE_ALIGNMENT_BYTES = 256L * 1024L
    private const val MAX_ATTEMPTS_PER_CHUNK = 3
    private val retryableStatuses = setOf(408, 429, 500, 502, 503, 504)

    private val client = OkHttpClient.Builder()
        // Large mobile uploads can run over slow or unstable cellular links.
        // A short whole-call timeout was aborting valid 20 MiB chunks before
        // the network had time to finish; keep the chunk intact and retry only
        // after a genuine network/server failure.
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.MINUTES)
        .writeTimeout(8, TimeUnit.MINUTES)
        .callTimeout(10, TimeUnit.MINUTES)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    fun chunkSizeBytes(totalBytes: Long): Long = CHUNK_BYTES

    fun progressPercent(uploadedBytes: Long, totalBytes: Long): Int {
        if (totalBytes <= 0L) return 5
        return (5L + uploadedBytes.coerceIn(0L, totalBytes) * 90L / totalBytes)
            .toInt().coerceIn(5, 95)
    }

    fun contentRange(start: Long, endInclusive: Long, total: Long): String {
        require(start >= 0L && endInclusive >= start && total > endInclusive)
        return "bytes $start-$endInclusive/$total"
    }

    /** Mux documents HTTP 308 as acknowledgement that a non-final chunk was accepted. */
    fun isSuccessfulChunkResponse(status: Int): Boolean =
        status in setOf(200, 201, 202, 204, 308)

    suspend fun upload(
        uploadUrl: String,
        file: File,
        totalBytes: Long,
        contentType: String,
        initialOffset: Long,
        onBytesUploaded: (Long) -> Unit,
        onChunkCompleted: (Long) -> Unit,
        onStatus: (String) -> Unit = {}
    ) {
        require(uploadUrl.startsWith("https://")) { "Mux upload URL सुरक्षित HTTPS नहीं है।" }
        require(file.isFile && file.length() == totalBytes && totalBytes > 0L) {
            "Mux upload के लिए तैयार वीडियो फ़ाइल का आकार सत्यापित नहीं हुआ।"
        }
        require(initialOffset in 0L..totalBytes) { "Mux upload का saved offset अमान्य है।" }
        require(initialOffset == totalBytes || initialOffset % MUX_RANGE_ALIGNMENT_BYTES == 0L) {
            "Mux upload का saved offset 256 KiB सीमा से मेल नहीं खाता।"
        }
        val chunkBytes = chunkSizeBytes(totalBytes)

        var offset = initialOffset
        onBytesUploaded(offset)

        while (offset < totalBytes) {
            val chunkLength = minOf(chunkBytes, totalBytes - offset)
            val chunkEnd = offset + chunkLength - 1L
            var attempt = 0
            var completedChunk = false
            var lastFailure: Exception? = null

            while (attempt < MAX_ATTEMPTS_PER_CHUNK && !completedChunk) {
                onStatus(if (attempt == 0) "Mux से कनेक्शन बन रहा है…" else "नेटवर्क रुकावट मिली; chunk retry हो रहा है…")
                try {
                    // Progress is acknowledged only after Mux accepts the whole chunk.
                    // Bytes written into the socket are not proof of server receipt.
                    val body = FileChunkBody(file, offset, chunkLength, contentType) { }
                    val request = Request.Builder()
                        .url(uploadUrl)
                        .header("Content-Range", contentRange(offset, chunkEnd, totalBytes))
                        .put(body)
                        .build()

                    client.newCall(request).execute().use { response ->
                        if (isSuccessfulChunkResponse(response.code)) {
                            offset += chunkLength
                            completedChunk = true
                            onBytesUploaded(offset)
                            onChunkCompleted(offset)
                        } else if (response.code in retryableStatuses) {
                            lastFailure = IOException(
                                "Mux ने chunk पूरा स्वीकार नहीं किया (HTTP ${response.code})।"
                            )
                        } else {
                            val detail = response.body?.string().orEmpty().take(220)
                            throw PermanentUploadException(
                                "Mux upload असफल (HTTP ${response.code}): $detail"
                            )
                        }
                    }
                } catch (error: PermanentUploadException) {
                    throw error
                } catch (error: IOException) {
                    lastFailure = error
                }

                if (!completedChunk) {
                    attempt += 1
                    if (attempt < MAX_ATTEMPTS_PER_CHUNK) {
                        delay((1_000L shl (attempt - 1)).coerceAtMost(15_000L))
                    }
                }
            }

            if (!completedChunk) {
                throw IOException(
                    lastFailure?.message ?: "Mux upload कई कोशिशों के बाद भी आगे नहीं बढ़ा।",
                    lastFailure
                )
            }
        }

        require(offset == totalBytes) { "Mux ने पूरी वीडियो फ़ाइल स्वीकार नहीं की।" }
        onBytesUploaded(totalBytes)
    }

    private class PermanentUploadException(message: String) : IOException(message)

    private class FileChunkBody(
        private val file: File,
        private val startOffset: Long,
        private val byteCount: Long,
        private val mimeType: String,
        private val onBytesWritten: (Long) -> Unit
    ) : RequestBody() {
        override fun contentType() = mimeType.toMediaType()
        override fun contentLength(): Long = byteCount
        override fun isOneShot(): Boolean = true

        override fun writeTo(sink: BufferedSink) {
            RandomAccessFile(file, "r").use { input ->
                input.seek(startOffset)
                val buffer = ByteArray(256 * 1024)
                var remaining = byteCount
                var written = 0L
                var lastReported = 0L
                while (remaining > 0L) {
                    val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                    if (read < 0) throw IOException("वीडियो फ़ाइल पढ़ते समय बीच में समाप्त हो गई।")
                    sink.write(buffer, 0, read)
                    remaining -= read
                    written += read
                    if (written - lastReported >= PROGRESS_STEP_BYTES || remaining == 0L) {
                        lastReported = written
                        onBytesWritten(written)
                    }
                }
            }
        }
    }
}
