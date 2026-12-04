package com.newstar.live

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NativeRuntimeFeaturePolicyTest {
    @Test
    fun missingConfigAndMissingFlagsRemainEnabledForBackwardCompatibility() {
        assertTrue(NativeRuntimeFeaturePolicy.isEnabled(JSONObject(), "live_streaming"))
        assertTrue(NativeRuntimeFeaturePolicy.isEnabled(JSONObject().put("feature_flags", JSONObject()), "live_streaming"))
    }

    @Test
    fun explicitFalseDisablesOnlyTheMatchingFeature() {
        val config = JSONObject().put(
            "feature_flags",
            JSONObject()
                .put("live_streaming", false)
                .put("live_gaming", true)
                .put("allow_video_upload", true)
        )
        assertFalse(NativeRuntimeFeaturePolicy.isEnabled(config, "live_streaming"))
        assertTrue(NativeRuntimeFeaturePolicy.isEnabled(config, "live_gaming"))
        assertTrue(NativeRuntimeFeaturePolicy.isEnabled(config, "allow_video_upload"))
    }

    @Test
    fun pagesMapToTheCorrectRemoteFeatureFlags() {
        assertEquals("allow_video_upload", NativeRuntimeFeaturePolicy.featureForPage("Upload"))
        assertEquals("live_streaming", NativeRuntimeFeaturePolicy.featureForPage("Live"))
        assertEquals("live_gaming", NativeRuntimeFeaturePolicy.featureForPage("Gaming"))
        assertEquals("creator_ai", NativeRuntimeFeaturePolicy.featureForPage("Creator AI"))
        assertEquals("creator_ai", NativeRuntimeFeaturePolicy.featureForPage("AI Engine"))
        assertEquals("show_profile", NativeRuntimeFeaturePolicy.featureForPage("Profile"))
        assertEquals("show_search", NativeRuntimeFeaturePolicy.featureForPage("Search"))
        assertEquals(null, NativeRuntimeFeaturePolicy.featureForPage("Inbox"))
    }

    @Test
    fun disabledPageIsBlockedAndUnknownPagesStayAvailable() {
        val config = JSONObject().put(
            "feature_flags",
            JSONObject().put("live_gaming", false)
        )
        assertFalse(NativeRuntimeFeaturePolicy.isPageEnabled("Gaming", config))
        assertTrue(NativeRuntimeFeaturePolicy.isPageEnabled("Live", config))
        assertTrue(NativeRuntimeFeaturePolicy.isPageEnabled("Inbox", config))
    }

    @Test
    fun featureLabelsAreReadable() {
        assertEquals("LIVE Gaming", NativeRuntimeFeaturePolicy.displayName("Gaming"))
        assertEquals("Video Upload", NativeRuntimeFeaturePolicy.displayName("Upload"))
        assertEquals("AI Engine", NativeRuntimeFeaturePolicy.displayName("AI Engine"))
    }
}
