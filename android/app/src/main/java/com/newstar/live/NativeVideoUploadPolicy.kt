package com.newstar.live

import java.io.IOException
import java.net.URI

/**
 * Pure upload policy shared by WorkManager scheduling and the worker.
 * Keeping limits and retry rules here makes the behavior deterministic and unit-testable.
 */
object NativeVideoUploadPolicy {
    const val MAX_TITLE_LENGTH = 300
    const val MAX_DESCRIPTION_LENGTH = 3500
    const val MAX_CATEGORY_LENGTH = 100
    const val MAX_AFFILIATE_LENGTH = 1000
    const val MAX_LOCATION_LENGTH = 2500
    const val MAX_RETRY_ATTEMPTS = 4
    const val MAX_VIDEO_BYTES = 5L * 1024L * 1024L * 1024L
    const val MAX_VIDEO_DURATION_SECONDS = 10 * 60
    const val MAX_CAMERA_RECORDING_DURATION_SECONDS = 10 * 60
    const val MAX_SHORT_DURATION_SECONDS = 60

    /**
     * Metadata editability follows actual WorkManager and copyright-scan state.
     * The screen's optimistic uploading flag can be stale after restoring the UI.
     */
    fun canEditMetadata(hasActiveUploadWork: Boolean, copyrightScanning: Boolean): Boolean =
        !hasActiveUploadWork && !copyrightScanning

    fun requireSupportedFileSize(sizeBytes: Long) {
        require(sizeBytes in 1L..MAX_VIDEO_BYTES) {
            "वीडियो का आकार 1 byte से 5 GiB के बीच होना चाहिए।"
        }
    }

    fun requireSupportedDuration(durationSeconds: Long, source: String) {
        require(durationSeconds in 1L..MAX_VIDEO_DURATION_SECONDS.toLong()) {
            "वीडियो की अवधि 1 सेकंड से 10 मिनट के बीच होनी चाहिए।"
        }
        if (source == "camera") {
            require(durationSeconds <= MAX_CAMERA_RECORDING_DURATION_SECONDS.toLong()) {
                "Camera recording की अधिकतम अवधि 10 मिनट है।"
            }
        }
    }

    fun durationSecondsCeiling(durationMillis: Long): Long {
        require(durationMillis >= 0L) { "Video duration cannot be negative." }
        return durationMillis / 1000L + if (durationMillis % 1000L == 0L) 0L else 1L
    }

    fun videoType(durationSeconds: Long, width: Int, height: Int, rotationDegrees: Int = 0): String {
        require(durationSeconds in 1..MAX_VIDEO_DURATION_SECONDS.toLong()) {
            "वीडियो की अवधि 1 सेकंड से 10 मिनट के बीच होनी चाहिए।"
        }
        require(width > 0 && height > 0) { "वीडियो का aspect ratio पढ़ा नहीं जा सका।" }
        // MediaMetadataRetriever may report encoded dimensions before rotation.
        // Swap them for 90°/270° videos so portrait phone recordings classify correctly.
        val quarterTurn = Math.floorMod(rotationDegrees, 180) != 0
        val isPortrait = if (quarterTurn) width > height else height > width
        return if (durationSeconds <= MAX_SHORT_DURATION_SECONDS && isPortrait) "short" else "long"
    }

    fun normalizeUploadFormat(format: String): String {
        val normalized = format.trim().lowercase()
        require(normalized == "short" || normalized == "long") { "Video format चुनें: Short या Long." }
        return normalized
    }

    fun requireUploadFormatDuration(durationSeconds: Long, format: String) {
        require(durationSeconds in 1L..MAX_VIDEO_DURATION_SECONDS.toLong()) {
            "वीडियो की अवधि 1 सेकंड से 10 मिनट के बीच होनी चाहिए।"
        }
        when (normalizeUploadFormat(format)) {
            "short" -> require(durationSeconds <= MAX_SHORT_DURATION_SECONDS.toLong()) {
                "Short वीडियो की अवधि अधिकतम 60 सेकंड हो सकती है। Long · 16:9 चुनें।"
            }
            "long" -> Unit
        }
    }

    fun aspectRatioSetting(format: String): String =
        if (normalizeUploadFormat(format) == "short") "9:16" else "16:9"

    fun uniqueWorkName(userId: String): String {
        val normalized = userId.trim()
        require(normalized.isNotEmpty()) { "A user ID is required for a unique upload." }
        return "new-star-video-upload-$normalized"
    }

    fun normalizedPostLink(value: String): String? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        require(trimmed.length <= MAX_AFFILIATE_LENGTH) { "Post link 1000 characters से छोटा होना चाहिए।" }
        val parsed = try {
            URI(trimmed)
        } catch (_: Exception) {
            throw IllegalArgumentException("Post link का URL सही नहीं है।")
        }
        require(parsed.scheme.equals("https", ignoreCase = true) &&
            !parsed.host.isNullOrBlank() && parsed.rawUserInfo == null) {
            "Post link के लिए valid HTTPS URL डालें।"
        }
        return parsed.normalize().toASCIIString()
    }

    fun bounded(value: String, maxLength: Int): String {
        require(maxLength > 0) { "Maximum length must be positive." }
        return value.take(maxLength)
    }

    fun isExpiredTusSession(error: Throwable): Boolean =
        generateSequence(error) { it.cause }.any { cause ->
            Regex("resume check failed \\(?(404|410)\\)?", RegexOption.IGNORE_CASE)
                .containsMatchIn(cause.message.orEmpty())
        }

    fun shouldRetry(error: Throwable, runAttemptCount: Int): Boolean {
        if (runAttemptCount < 0 || runAttemptCount >= MAX_RETRY_ATTEMPTS) return false
        val messages = generateSequence(error) { it.cause }.map { it.message.orEmpty() }.toList()
        // Cloudflare API credentials/permissions are server configuration errors.
        // Retrying the same immutable 401/403 four times only wastes mobile data.
        if (messages.any { message ->
                message.contains("Cloudflare rejected the Stream API token", ignoreCase = true) ||
                    Regex("""providerStatus["':\s]*[:=]?\s*(401|403)""", RegexOption.IGNORE_CASE).containsMatchIn(message) ||
                    Regex("""Cloudflare.*(?:401|403)|(?:401|403).*Cloudflare""", RegexOption.IGNORE_CASE).containsMatchIn(message) ||
                    // These TUS PATCH responses indicate a permanent request/file
                    // validation failure. Repeating a multi-gigabyte upload cannot
                    // repair malformed metadata or an unsupported payload.
                    Regex("""Cloudflare ने upload रोक दिया \((400|413|415|422)\)""", RegexOption.IGNORE_CASE)
                        .containsMatchIn(message)
            }) return false
        return generateSequence(error) { it.cause }.any { cause ->
            val message = cause.message.orEmpty()
            cause is IOException ||
                message.contains("network", ignoreCase = true) ||
                message.contains("connection", ignoreCase = true) ||
                message.contains("timeout", ignoreCase = true) ||
                message.contains("Cloudflare", ignoreCase = true) ||
                message.contains("offset", ignoreCase = true) ||
                message.contains("चार कोशिशों", ignoreCase = true) ||
                message.contains("resume check failed", ignoreCase = true) ||
                message.contains("JWT", ignoreCase = true) ||
                message.contains("token", ignoreCase = true) ||
                message.contains("401", ignoreCase = true)
        }
    }
}
