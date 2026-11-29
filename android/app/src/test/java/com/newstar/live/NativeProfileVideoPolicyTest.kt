package com.newstar.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class NativeProfileVideoPolicyTest {
    @Test
    fun prefixesHashtagsInWebOrder() {
        assertEquals(
            listOf("#nepal", "#newstar", "#newstar", "#CREATOR"),
            NativeProfileVideoPolicy.normalizeTags("nepal, #newstar newstar CREATOR")
        )
    }

    @Test
    fun limitsHashtagsToThirty() {
        val tags = (1..35).joinToString(",") { "tag$it" }
        assertEquals(30, NativeProfileVideoPolicy.normalizeTags(tags).size)
    }

    @Test
    fun acceptsAllSupportedVisibilityModes() {
        listOf("public", "unlisted", "private").forEach { visibility ->
            NativeProfileVideoPolicy.validate("Caption", "#newstar", visibility)
        }
    }

    @Test
    fun rejectsUnsupportedVisibility() {
        assertThrows(IllegalArgumentException::class.java) {
            NativeProfileVideoPolicy.validate("Caption", "#newstar", "friends")
        }
    }

    @Test
    fun resolvesOnlyOwnerScopedVideoStoragePaths() {
        assertEquals(
            "creator-1/video.mp4",
            NativeProfileVideoPolicy.storagePath(
                "storage://videos/creator-1/video.mp4",
                "creator-1"
            )
        )
        assertEquals(
            "creator-1/video.mp4",
            NativeProfileVideoPolicy.storagePath(
                "https://project.supabase.co/storage/v1/object/sign/videos/creator-1/video.mp4?token=abc",
                "creator-1"
            )
        )
        assertEquals(
            null,
            NativeProfileVideoPolicy.storagePath(
                "storage://videos/another-user/video.mp4",
                "creator-1"
            )
        )
        assertEquals(
            null,
            NativeProfileVideoPolicy.storagePath(
                "storage://videos/creator-1/../another-user/video.mp4",
                "creator-1"
            )
        )
    }

    @Test
    fun enforcesWebTitleAndHashtagLengthLimits() {
        NativeProfileVideoPolicy.validate("x".repeat(2000), "x".repeat(1000), "public")
        assertThrows(IllegalArgumentException::class.java) {
            NativeProfileVideoPolicy.validate("x".repeat(2001), "", "public")
        }
        assertThrows(IllegalArgumentException::class.java) {
            NativeProfileVideoPolicy.validate("Caption", "x".repeat(1001), "public")
        }
    }
}
