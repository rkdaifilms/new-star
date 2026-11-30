package com.newstar.live

/**
 * Selects the analytics surface that matches the feed that actually showed a video.
 *
 * Short recommendation impressions are cohort-gated by Supabase. Following/Friends
 * videos are selected by the user's social graph, not by a recommendation cohort,
 * so they must not be mislabeled as short_feed impressions.
 */
internal object NativeFeedSurfacePolicy {
    /** Returns null when this feed is not a recommendation cohort surface. */
    fun resolve(feedMode: String, videoType: String): String? {
        return when {
            videoType.equals("long", ignoreCase = true) -> "long_feed"
            !videoType.equals("short", ignoreCase = true) -> null
            feedMode.equals("Following", ignoreCase = true) ||
                feedMode.equals("Friends", ignoreCase = true) -> null
            else -> "short_feed"
        }
    }
}
