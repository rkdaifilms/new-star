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

/** Resumable TUS transfer for Mux Direct Upload URLs. */
internal object NativeMuxTusUploader {
    private const val CHUNK_BYTES = 8L * 1024L * 1024L
    private const val MAX_ATTEMPTS_PER_CHUNK = 6

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .callTimeout(4, TimeUnit.MINUTES)
        .retryOnConnectionFailure(false)
        .build()

    fun progressPercent(uploadedBytes: Long, totalBytes: Long): Int {
        if (totalBytes <= 0L) return 5
        return (5L + uploadedBytes.coerceIn(0L, totalBytes) * 90L / totalBytes)
            .toInt().coerceIn(5, 95)
    }

    suspend fun upload(
        uploadUrl: String,
        file: File,
        totalBytes: Long,
        onBytesUploaded: (Long) -> Unit,
        checkScan: suspend () -> Unit
    ) {
        require(uploadUrl.startsWith("https://")) { "Mux upload URL सुरक्षित HTTPS नहीं है।" }
        require(file.isFile && file.length() == totalBytes && totalBytes > 0L) {
            "Mux upload के लिए तैयार वीडियो फ़ाइल का आकार सत्यापित नहीं हुआ।"
        }

        var offset = queryOffset(uploadUrl, totalBytes)
        onBytesUploaded(offset)

        while (offset < totalBytes) {
            checkScan()
            val chunkLength = minOf(CHUNK_BYTES, totalBytes - offset)
            var attempt = 0
            var completedChunk = false
            var lastFailure: Exception? = null

            while (attempt < MAX_ATTEMPTS_PER_CHUNK && !completedChunk) {
                try {
                    val patch = Request.Builder()
                        .url(uploadUrl)
                        .header("Tus-Resumable", "1.0.0")
                        .header("Upload-Offset", offset.toString())
                        .patch(FileChunkBody(file, offset, chunkLength) { sentInChunk ->
                            onBytesUploaded((offset + sentInChunk).coerceAtMost(totalBytes))
                        })
                        .build()

                    client.newCall(patch).execute().use { response ->
                        if (response.isSuccessful) {
                            val nextOffset = response.header("Upload-Offset")?.toLongOrNull()
                                ?: (offset + chunkLength)
                            if (nextOffset != offset + chunkLength) {
                                throw IOException("Mux ने upload offset की पुष्टि नहीं की। फिर से जाँचें।")
                            }
                            offset = nextOffset
                            completedChunk = true
                            onBytesUploaded(offset)
                        } else if (response.code == 409 || response.code == 423 ||
                            response.code == 429 || response.code >= 500
                        ) {
                            lastFailure = IOException("Mux upload अस्थायी रूप से रुका (" + response.code + ")।")
                        } else {
                            val detail = response.body?.string().orEmpty().take(220)
                            throw PermanentUploadException("Mux upload असफल (" + response.code + "): " + detail)
                        }
                    }
                } catch (error: PermanentUploadException) {
                    throw error
                } catch (error: IOException) {
                    lastFailure = error
                }

                if (!completedChunk) {
                    attempt += 1
                    val serverOffset = try {
                        queryOffset(uploadUrl, totalBytes)
                    } catch (error: IOException) {
                        lastFailure = error
                        if (attempt < MAX_ATTEMPTS_PER_CHUNK) {
                            delay((1_000L shl (attempt - 1)).coerceAtMost(15_000L))
                        }
                        continue
                    }
                    if (serverOffset > offset) {
                        offset = serverOffset
                        onBytesUploaded(offset)
                        completedChunk = true
                    } else if (serverOffset < offset) {
                        throw IOException("Mux upload server offset पीछे चला गया; सुरक्षित resume संभव नहीं है।")
                    } else if (attempt < MAX_ATTEMPTS_PER_CHUNK) {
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

        require(queryOffset(uploadUrl, totalBytes) == totalBytes) {
            "Mux ने पूरी वीडियो फ़ाइल मिलने की पुष्टि नहीं की।"
        }
        onBytesUploaded(totalBytes)
    }

    private class PermanentUploadException(message: String) : IOException(message)

    private fun queryOffset(uploadUrl: String, expectedLength: Long): Long {
        val request = Request.Builder()
            .url(uploadUrl)
            .header("Tus-Resumable", "1.0.0")
            .head()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Mux upload स्थिति जाँची नहीं जा सकी (" + response.code + ")।")
            }
            val offset = response.header("Upload-Offset")?.toLongOrNull()
                ?: throw IOException("Mux ने resumable upload offset नहीं लौटाया।")
            val serverLength = response.header("Upload-Length")?.toLongOrNull()
            if (serverLength != null && serverLength != expectedLength) {
                throw IOException("Mux upload का फ़ाइल आकार चुनी हुई वीडियो से मेल नहीं खाता।")
            }
            if (offset !in 0L..expectedLength) {
                throw IOException("Mux upload offset अमान्य है।")
            }
            return offset
        }
    }

    private class FileChunkBody(
        private val file: File,
        private val startOffset: Long,
        private val byteCount: Long,
        private val onBytesWritten: (Long) -> Unit
    ) : RequestBody() {
        override fun contentType() = "application/offset+octet-stream".toMediaType()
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
                    if (written - lastReported >= 1024L * 1024L || remaining == 0L) {
                        lastReported = written
                        onBytesWritten(written)
                    }
                }
            }
        }
    }
}
