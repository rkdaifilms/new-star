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

    val DEFAULT_CATEGORIES = listOf(
        "General",
        "Entertainment & Comedy",
        "Music & Dance",
        "Gaming",
        "Sports",
        "Education",
        "Technology",
        "News & Current Affairs",
        "Vlogs & Daily Life",
        "Travel & Places",
        "Food & Cooking",
        "Fashion & Style",
        "Beauty",
        "Health & Fitness",
        "Science & Discovery",
        "Art & Design",
        "DIY & How-to",
        "Animals & Pets",
        "Auto & Vehicles",
        "Business & Finance",
        "Motivation",
        "Family & Parenting",
        "Movies & Animation",
        "Nature & Wildlife",
        "Photography",
        "Spirituality & Culture",
        "Events",
        "Other"
    )

    fun mergeCategories(configured: Iterable<String>): List<String> {
        val result = LinkedHashMap<String, String>()
        (DEFAULT_CATEGORIES.asSequence() + configured.asSequence())
            .map { it.trim() }
            .filter { it.isNotBlank() && it.length <= MAX_CATEGORY_LENGTH }
            .forEach { value -> result.putIfAbsent(value.lowercase(), value) }
        return result.values.toList()
    }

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
     * Short videos must be portrait and no longer than 60 seconds.
     * Landscape/square videos are Long by default; creators may also force
     * a portrait source into the Long 16:9 feed format.
     */
    fun videoTypeForMetadata(
        durationSeconds: Double,
        width: Int,
        height: Int,
        aspectRatioSetting: String = "auto"
    ): String {
        require(durationSeconds.isFinite() && durationSeconds > 0.0) {
            "Video duration must be greater than zero."
        }
        require(durationSeconds <= MAX_VIDEO_DURATION_SECONDS) {
            "Video duration cannot exceed 10 minutes."
        }
        require(width > 0 && height > 0) { "Video dimensions must be greater than zero." }
        require(aspectRatioSetting == "auto" || aspectRatioSetting == "long") {
            "Video format setting is invalid."
        }
        return if (
            durationSeconds > SHORTS_MAX_DURATION_SECONDS ||
            aspectRatioSetting == "long" ||
            width >= height
        ) "long" else "short"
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
