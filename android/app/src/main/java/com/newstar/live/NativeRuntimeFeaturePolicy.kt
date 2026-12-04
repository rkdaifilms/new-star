package com.newstar.live

import org.json.JSONObject

/**
 * Central allowlist for remotely switchable native features.
 * Missing flags default to enabled so older configs never accidentally hide features.
 */
internal object NativeRuntimeFeaturePolicy {
    fun isEnabled(config: JSONObject, featureKey: String): Boolean {
        val flags = config.optJSONObject("feature_flags") ?: return true
        if (!flags.has(featureKey)) return true
        return flags.optBoolean(featureKey, true)
    }

    fun featureForPage(page: String): String? = when (page) {
        "Upload" -> "allow_video_upload"
        "Live" -> "live_streaming"
        "Gaming" -> "live_gaming"
        "Creator AI", "AI Engine" -> "creator_ai"
        "Profile", "Creator" -> "show_profile"
        "Search" -> "show_search"
        else -> null
    }

    fun isPageEnabled(page: String, config: JSONObject): Boolean {
        val feature = featureForPage(page) ?: return true
        return isEnabled(config, feature)
    }

    fun displayName(page: String): String = when (page) {
        "Upload" -> "Video Upload"
        "Live" -> "LIVE Streaming"
        "Gaming" -> "LIVE Gaming"
        "Creator AI" -> "Creator Studio AI"
        "AI Engine" -> "AI Engine"
        "Profile" -> "Creator Profile"
        "Search" -> "Search"
        else -> "यह सुविधा"
    }
}
