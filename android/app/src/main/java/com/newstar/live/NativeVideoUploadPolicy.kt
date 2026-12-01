package com.newstar.live

import java.io.IOException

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
    const val MAX_VIDEO_DURATION_SECONDS = 600
    const val SHORTS_MAX_DURATION_SECONDS = 60

    fun videoTypeForDuration(durationSeconds: Double): String {
        require(durationSeconds.isFinite() && durationSeconds > 0.0) {
            "Video duration must be greater than zero."
        }
        require(durationSeconds <= MAX_VIDEO_DURATION_SECONDS) {
            "Video duration cannot exceed 10 minutes."
        }
        return if (durationSeconds <= SHORTS_MAX_DURATION_SECONDS) "short" else "long"
    }

    /**
     * Mirrors the web feed's legacy-video classification:
     * explicit type wins, then duration, then orientation. Rows with no usable
     * metadata are treated as long-form, matching the web feed's fallback.
     */
    fun resolveVideoType(
        explicitType: String?,
        durationSeconds: Double?,
        width: Int,
        height: Int
    ): String {
        when (explicitType?.trim()?.lowercase()) {
            "short" -> return "short"
            "long" -> return "long"
        }
        val duration = durationSeconds?.takeIf { it.isFinite() && it > 0.0 }
        if (duration != null) return if (duration <= SHORTS_MAX_DURATION_SECONDS) "short" else "long"
        if (width > 0 && height > 0) return if (height > width) "short" else "long"
        return "long"
    }

    fun uniqueWorkName(userId: String): String {
        val normalized = userId.trim()
        require(normalized.isNotEmpty()) { "A user ID is required for a unique upload." }
        return "new-star-video-upload-$normalized"
    }

    fun bounded(value: String, maxLength: Int): String {
        require(maxLength > 0) { "Maximum length must be positive." }
        return value.take(maxLength)
    }

    fun shouldRetry(error: Throwable, runAttemptCount: Int): Boolean {
        if (runAttemptCount < 0 || runAttemptCount >= MAX_RETRY_ATTEMPTS) return false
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
