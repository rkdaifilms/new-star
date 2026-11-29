package com.newstar.live

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeVideoUploadPolicyTest {
    @Test
    fun durationRoundingNeverAllowsFractionsPastShortOrThreeHourLimits() {
        assertEquals(60L, NativeVideoUploadPolicy.durationSecondsCeiling(60_000L))
        assertEquals(61L, NativeVideoUploadPolicy.durationSecondsCeiling(60_001L))
        assertEquals(10_800L, NativeVideoUploadPolicy.durationSecondsCeiling(10_800_000L))
        assertEquals(10_801L, NativeVideoUploadPolicy.durationSecondsCeiling(10_800_001L))
    }

    @Test
    fun galleryDurationValidationAllowsThreeHoursAndRejectsAnythingLonger() {
        NativeVideoUploadPolicy.requireSupportedDuration(10_800L, "gallery")
        try {
            NativeVideoUploadPolicy.requireSupportedDuration(10_801L, "gallery")
            throw AssertionError("Expected gallery duration over three hours to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: the server and uploader both cap videos at three hours.
        }
    }

    @Test
    fun cameraDurationValidationKeepsItsTenMinuteCaptureLimit() {
        NativeVideoUploadPolicy.requireSupportedDuration(600L, "camera")
        try {
            NativeVideoUploadPolicy.requireSupportedDuration(601L, "camera")
            throw AssertionError("Expected camera recording over ten minutes to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: long uploads remain available from Gallery.
        }
    }

    @Test
    fun shortsEndAtSixtySecondsAndVideosEndAtThreeHours() {
        assertEquals("short", NativeVideoUploadPolicy.videoType(1))
        assertEquals("short", NativeVideoUploadPolicy.videoType(60))
        assertEquals("long", NativeVideoUploadPolicy.videoType(61))
        assertEquals("long", NativeVideoUploadPolicy.videoType(600))
        assertEquals("long", NativeVideoUploadPolicy.videoType(10_800))
    }

    @Test(expected = IllegalArgumentException::class)
    fun videosOverThreeHoursAreRejected() {
        NativeVideoUploadPolicy.videoType(10_801)
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroDurationIsRejected() {
        NativeVideoUploadPolicy.videoType(0)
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
    fun permanentValidationErrorsAreNotRetried() {
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalArgumentException("Unsupported video format"), 0))
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IllegalStateException("Login account missing"), 0))
    }

    @Test
    fun invalidAttemptCountsAreNotRetried() {
        assertFalse(NativeVideoUploadPolicy.shouldRetry(IOException("network down"), -1))
    }
}
