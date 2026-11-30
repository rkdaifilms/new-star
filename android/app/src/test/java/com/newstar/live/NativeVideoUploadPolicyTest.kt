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
    fun durationRoundingNeverAllowsFractionsPastShortOrThreeHourLimits() {
        assertEquals(60L, NativeVideoUploadPolicy.durationSecondsCeiling(60_000L))
        assertEquals(61L, NativeVideoUploadPolicy.durationSecondsCeiling(60_001L))
        assertEquals(600L, NativeVideoUploadPolicy.durationSecondsCeiling(600_000L))
        assertEquals(601L, NativeVideoUploadPolicy.durationSecondsCeiling(600_001L))
        assertEquals(10800L, NativeVideoUploadPolicy.durationSecondsCeiling(10_800_000L))
        assertEquals(10801L, NativeVideoUploadPolicy.durationSecondsCeiling(10_800_001L))
    }

    @Test
    fun galleryDurationValidationAllowsThreeHoursButRejectsAnythingLonger() {
        NativeVideoUploadPolicy.requireSupportedDuration(10_800L, "gallery")
        NativeVideoUploadPolicy.requireUploadFormatDuration(10_800L, "long")
        try {
            NativeVideoUploadPolicy.requireSupportedDuration(10_801L, "gallery")
            throw AssertionError("Expected gallery duration over three hours to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: the server and uploader both cap gallery videos at three hours.
        }
    }

    @Test
    fun fileSizePolicyAllowsExactlyFiveGiBAndRejectsLargerOrUnknownFiles() {
        NativeVideoUploadPolicy.requireSupportedFileSize(5L * 1024L * 1024L * 1024L)
        NativeVideoUploadPolicy.requireSupportedFileSize(10L * 1024L * 1024L)
        try {
            NativeVideoUploadPolicy.requireSupportedFileSize(5L * 1024L * 1024L * 1024L + 1L)
            throw AssertionError("Expected a file larger than 5 GiB to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: backend and native uploader share the 5 GiB limit.
        }
        try {
            NativeVideoUploadPolicy.requireSupportedFileSize(-1L)
            throw AssertionError("Expected unknown file size to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: exact ContentResolver length is required for resumable upload.
        }
    }

    @Test
    fun cameraVideosRemainLimitedToTenMinutesWhileGallerySupportsThreeHours() {
        NativeVideoUploadPolicy.requireSupportedDuration(600L, "camera")
        NativeVideoUploadPolicy.requireSupportedDuration(10_800L, "gallery")
        try {
            NativeVideoUploadPolicy.requireSupportedDuration(601L, "camera")
            throw AssertionError("Expected camera recording over ten minutes to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: native camera capture remains capped at ten minutes.
        }
    }

    @Test
    fun shortsRequireBothSixtySecondsOrLessAndPortraitAspectRatio() {
        assertEquals("short", NativeVideoUploadPolicy.videoType(1, 1080, 1920))
        assertEquals("short", NativeVideoUploadPolicy.videoType(60, 1080, 1920))
        assertEquals("short", NativeVideoUploadPolicy.videoType(60, 1920, 1080, 90))
        assertEquals("long", NativeVideoUploadPolicy.videoType(1, 1920, 1080))
        assertEquals("long", NativeVideoUploadPolicy.videoType(60, 1920, 1080))
        assertEquals("long", NativeVideoUploadPolicy.videoType(61, 1080, 1920))
        assertEquals("long", NativeVideoUploadPolicy.videoType(600, 1080, 1920))
    }

    @Test
    fun selectedFormatControlsVideoTypeAndAspectRatio() {
        assertEquals("short", NativeVideoUploadPolicy.normalizeUploadFormat("SHORT"))
        assertEquals("long", NativeVideoUploadPolicy.normalizeUploadFormat(" long "))
        assertEquals("9:16", NativeVideoUploadPolicy.aspectRatioSetting("short"))
        assertEquals("16:9", NativeVideoUploadPolicy.aspectRatioSetting("long"))
        NativeVideoUploadPolicy.requireUploadFormatDuration(60, "short")
        NativeVideoUploadPolicy.requireUploadFormatDuration(10_800, "long")
    }

    @Test(expected = IllegalArgumentException::class)
    fun shortFormatRejectsDurationOverSixtySeconds() {
        NativeVideoUploadPolicy.requireUploadFormatDuration(61, "short")
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownUploadFormatIsRejected() {
        NativeVideoUploadPolicy.normalizeUploadFormat("square")
    }

    @Test(expected = IllegalArgumentException::class)
    fun videosOverThreeHoursAreRejected() {
        NativeVideoUploadPolicy.videoType(10_801, 1080, 1920)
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
    fun expiredTusSessionsAreDetectedForNotFoundAndGone() {
        assertTrue(NativeVideoUploadPolicy.isExpiredTusSession(IllegalStateException("Cloudflare resume check failed (404).")))
        assertTrue(NativeVideoUploadPolicy.isExpiredTusSession(IllegalStateException("Cloudflare resume check failed (410).")))
    }

    @Test
    fun nonExpiredTusFailuresDoNotResetTheUpload() {
        assertFalse(NativeVideoUploadPolicy.isExpiredTusSession(IllegalStateException("Cloudflare resume check failed (403).")))
        assertFalse(NativeVideoUploadPolicy.isExpiredTusSession(IOException("network timeout")))
    }

    @Test
    fun transientCloudflareAndAuthErrorsAreRetried() {
        assertTrue(NativeVideoUploadPolicy.shouldRetry(IllegalStateException("Cloudflare offset mismatch"), 1))
        assertTrue(NativeVideoUploadPolicy.shouldRetry(IllegalStateException("JWT token expired 401"), 2))
        assertTrue(NativeVideoUploadPolicy.shouldRetry(IllegalStateException("resume check failed"), 2))
    }

    @Test
    fun permanentValidationAndCloudflareCredentialErrorsAreNotRetried() {
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalArgumentException("Unsupported video format"), 0))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalStateException("Login account missing"), 0))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalStateException(
            "Upload session failed: Cloudflare rejected the Stream API token; providerStatus: 401"
        ), 0))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalStateException(
            "Cloudflare upstream returned 403"
        ), 0))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalStateException(
            "Cloudflare ने upload रोक दिया (400): invalid Upload-Metadata"
        ), 0))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalStateException(
            "Cloudflare ने upload रोक दिया (413): request body too large"
        ), 0))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalStateException(
            "Cloudflare ने upload रोक दिया (415): unsupported media type"
        ), 0))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalStateException(
            "Cloudflare ने upload रोक दिया (422): invalid upload"
        ), 0))
        // Expired TUS sessions must still retry so the next attempt can create
        // a fresh upload session rather than losing the local recovery draft.
        assertTrue(NativeVideoUploadPolicy.shouldRetry(IllegalStateException(
            "Cloudflare resume check failed (404)."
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
