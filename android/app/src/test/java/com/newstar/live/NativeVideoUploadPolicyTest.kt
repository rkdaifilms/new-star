package com.newstar.live

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeVideoUploadPolicyTest {
    @Test
    fun metadataRemainsEditableWhenUiUploadFlagIsStaleButNoWorkIsActive() {
        assertTrue(NativeVideoUploadPolicy.canEditMetadata(hasActiveUploadWork = false, copyrightScanning = false))
        assertFalse(NativeVideoUploadPolicy.canEditMetadata(hasActiveUploadWork = true, copyrightScanning = false))
        assertFalse(NativeVideoUploadPolicy.canEditMetadata(hasActiveUploadWork = false, copyrightScanning = true))
        assertFalse(NativeVideoUploadPolicy.canEditMetadata(hasActiveUploadWork = true, copyrightScanning = true))
    }

    @Test
    fun durationRoundingNeverAllowsFractionsPastShortOrTenMinuteLimits() {
        assertEquals(180L, NativeVideoUploadPolicy.durationSecondsCeiling(180_000L))
        assertEquals(181L, NativeVideoUploadPolicy.durationSecondsCeiling(180_001L))
        assertEquals(600L, NativeVideoUploadPolicy.durationSecondsCeiling(600_000L))
        assertEquals(601L, NativeVideoUploadPolicy.durationSecondsCeiling(600_001L))
    }

    @Test
    fun galleryDurationValidationAllowsTenMinutesButRejectsAnythingLonger() {
        NativeVideoUploadPolicy.requireSupportedDuration(600L, "gallery")
        NativeVideoUploadPolicy.requireUploadFormatDuration(600L, "long")
        try {
            NativeVideoUploadPolicy.requireSupportedDuration(601L, "gallery")
            throw AssertionError("Expected gallery duration over ten minutes to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: the server and uploader both cap gallery videos at ten minutes.
        }
    }

    @Test
    fun fileSizePolicyHasNoArbitraryGiBCapButRejectsUnknownFiles() {
        NativeVideoUploadPolicy.requireSupportedFileSize(5L * 1024L * 1024L * 1024L)
        NativeVideoUploadPolicy.requireSupportedFileSize(10L * 1024L * 1024L * 1024L)
        NativeVideoUploadPolicy.requireSupportedFileSize(50L * 1024L * 1024L * 1024L)
        try {
            NativeVideoUploadPolicy.requireSupportedFileSize(-1L)
            throw AssertionError("Expected unknown file size to be rejected")
        } catch (_: IllegalArgumentException) {
            // Exact ContentResolver length is still required for resumable upload.
        }
        try {
            NativeVideoUploadPolicy.requireSupportedFileSize(0L)
            throw AssertionError("Expected zero-byte files to be rejected")
        } catch (_: IllegalArgumentException) {
            // Empty files cannot be uploaded.
        }
    }

    @Test
    fun cameraAndGalleryVideosAreBothLimitedToTenMinutes() {
        NativeVideoUploadPolicy.requireSupportedDuration(600L, "camera")
        NativeVideoUploadPolicy.requireSupportedDuration(600L, "gallery")
        try {
            NativeVideoUploadPolicy.requireSupportedDuration(601L, "camera")
            throw AssertionError("Expected camera recording over ten minutes to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: native camera capture remains capped at ten minutes.
        }
    }

    @Test
    fun shortsFollowYoutubeThreeMinutePortraitOrSquareRule() {
// Shorts: up to 3 minutes, portrait or square, matching YouTube Shorts format.
        assertEquals("short", NativeVideoUploadPolicy.videoType(1, 1080, 1920))
        assertEquals("short", NativeVideoUploadPolicy.videoType(30, 1080, 1920))
        assertEquals("short", NativeVideoUploadPolicy.videoType(180, 1080, 1920))
        assertEquals("short", NativeVideoUploadPolicy.videoType(180, 1080, 1080))
        assertEquals("short", NativeVideoUploadPolicy.videoType(180, 1920, 1080, 90))

        // Landscape 16:9 stays Long even when it is only 30 seconds.
        assertEquals("long", NativeVideoUploadPolicy.videoType(30, 1920, 1080))
        assertEquals("long", NativeVideoUploadPolicy.videoType(1, 1920, 1080))
        assertEquals("long", NativeVideoUploadPolicy.videoType(60, 1920, 1080))

        // Any video longer than 3 minutes is Long, even if portrait/square.
        assertEquals("long", NativeVideoUploadPolicy.videoType(181, 1080, 1920))
        assertEquals("long", NativeVideoUploadPolicy.videoType(181, 1080, 1080))
        assertEquals("long", NativeVideoUploadPolicy.videoType(600, 1080, 1920))
    }

    @Test
    fun selectedFormatControlsVideoTypeAndAspectRatio() {
        assertEquals("short", NativeVideoUploadPolicy.normalizeUploadFormat("SHORT"))
        assertEquals("long", NativeVideoUploadPolicy.normalizeUploadFormat(" long "))
        assertEquals("9:16", NativeVideoUploadPolicy.aspectRatioSetting("short"))
        assertEquals("16:9", NativeVideoUploadPolicy.aspectRatioSetting("long"))
        NativeVideoUploadPolicy.requireUploadFormatDuration(180, "short")
        NativeVideoUploadPolicy.requireUploadFormatDuration(600, "long")
    }

    @Test(expected = IllegalArgumentException::class)
    fun shortFormatRejectsDurationOverThreeMinutes() {
        NativeVideoUploadPolicy.requireUploadFormatDuration(181, "short")
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownUploadFormatIsRejected() {
        NativeVideoUploadPolicy.normalizeUploadFormat("square")
    }

    @Test(expected = IllegalArgumentException::class)
    fun videosOverTenMinutesAreRejected() {
        NativeVideoUploadPolicy.videoType(601, 1080, 1920)
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroDurationIsRejected() {
        NativeVideoUploadPolicy.videoType(0, 1080, 1920)
    }

    @Test
    fun postLinksAcceptOnlyValidHttpsUrlsAndNormalizeWhitespace() {
        assertEquals("https://example.com/video", NativeVideoUploadPolicy.normalizedPostLink("  https://example.com/video  "))
        assertEquals(null, NativeVideoUploadPolicy.normalizedPostLink("   "))
    }

    @Test(expected = IllegalArgumentException::class)
    fun postLinksRejectHttpUrls() {
        NativeVideoUploadPolicy.normalizedPostLink("http://example.com/video")
    }

    @Test(expected = IllegalArgumentException::class)
    fun postLinksRejectJavascriptUrls() {
        NativeVideoUploadPolicy.normalizedPostLink("javascript:alert(1)")
    }

    @Test(expected = IllegalArgumentException::class)
    fun postLinksRejectUrlsWithoutAHost() {
        NativeVideoUploadPolicy.normalizedPostLink("https:///missing-host")
    }

    @Test
    fun uniqueWorkNameIsScopedToNormalizedUserId() {
        assertEquals("new-star-video-upload-user-123", NativeVideoUploadPolicy.uniqueWorkName(" user-123 "))
    }

    @Test(expected = IllegalArgumentException::class)
    fun uniqueWorkNameRejectsBlankUserId() {
        NativeVideoUploadPolicy.uniqueWorkName("  ")
    }

    @Test
    fun metadataIsBoundedToWorkManagerSafeLimits() {
        assertEquals(300, NativeVideoUploadPolicy.bounded("x".repeat(500), NativeVideoUploadPolicy.MAX_TITLE_LENGTH).length)
        assertEquals(3500, NativeVideoUploadPolicy.bounded("x".repeat(4000), NativeVideoUploadPolicy.MAX_DESCRIPTION_LENGTH).length)
        assertEquals(100, NativeVideoUploadPolicy.bounded("x".repeat(150), NativeVideoUploadPolicy.MAX_CATEGORY_LENGTH).length)
        assertEquals(1000, NativeVideoUploadPolicy.bounded("x".repeat(1200), NativeVideoUploadPolicy.MAX_AFFILIATE_LENGTH).length)
        assertEquals(2500, NativeVideoUploadPolicy.bounded("x".repeat(3000), NativeVideoUploadPolicy.MAX_LOCATION_LENGTH).length)
    }

    @Test
    fun ioErrorsAreRetriedOnlyWithinAttemptBudget() {
        val error = IOException("socket disconnected")
        assertTrue(NativeVideoUploadPolicy.shouldRetry(error, 0))
        assertTrue(NativeVideoUploadPolicy.shouldRetry(error, 3))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(error, 4))
    }

    @Test
    fun transientProviderAndAuthErrorsAreRetried() {
        assertTrue(NativeVideoUploadPolicy.shouldRetry(IllegalStateException("Mux transient offset mismatch"), 1))
        assertTrue(NativeVideoUploadPolicy.shouldRetry(IllegalStateException("JWT token expired 401"), 2))
        assertTrue(NativeVideoUploadPolicy.shouldRetry(IllegalStateException("Mux temporary network timeout"), 2))
    }

    @Test
    fun permanentValidationAndProviderCredentialErrorsAreNotRetried() {
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalArgumentException("Unsupported video format"), 0))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalStateException("Login account missing"), 0))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalStateException(
            "Upload session failed: Mux rejected the upload credentials; providerStatus: 401"
        ), 0))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalStateException(
            "Mux upload returned 403"
        ), 0))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalStateException(
            "Mux ने upload रोक दिया (400): invalid Upload-Metadata"
        ), 0))
    }

    @Test
    fun permanentMuxUploadHttpErrorsAreNotRetriedAcrossWorkManagerAttempts() {
        for (status in listOf(400, 401, 403, 404, 410, 413, 415, 422)) {
            assertFalse(
                "Mux HTTP $status must not restart a large upload",
                NativeVideoUploadPolicy.shouldRetry(
                    IOException("Upload request failed: $status/Rejected"),
                    0
                )
            )
        }
        assertTrue(NativeVideoUploadPolicy.shouldRetry(
            IOException("Upload request failed: 429/Too Many Requests"), 0
        ))
        assertTrue(NativeVideoUploadPolicy.shouldRetry(
            IOException("Upload request failed: 503/Service Unavailable"), 0
        ))
    }

    @Test
    fun invalidAttemptCountsAreNotRetried() {
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IOException("network down"), -1))
    }
}
