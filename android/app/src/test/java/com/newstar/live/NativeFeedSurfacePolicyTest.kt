package com.newstar.live

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeFeedSurfacePolicyTest {
    @Test
    fun recommendationShortsUseTheGatedShortFeedSurface() {
        assertEquals("short_feed", NativeFeedSurfacePolicy.resolve("For You", "short"))
        assertEquals("short_feed", NativeFeedSurfacePolicy.resolve("Discover", "short"))
        assertEquals("short_feed", NativeFeedSurfacePolicy.resolve("Shorts", "short"))
        assertEquals("short_feed", NativeFeedSurfacePolicy.resolve("Reels", "short"))
    }

    @Test
    fun followingShortsDoNotPretendToBeCohortRecommendations() {
        assertEquals(null, NativeFeedSurfacePolicy.resolve("Following", "short"))
        assertEquals(null, NativeFeedSurfacePolicy.resolve("Friends", "short"))
    }

    @Test
    fun longVideosKeepTheirLongFeedImpressionSurface() {
        assertEquals("long_feed", NativeFeedSurfacePolicy.resolve("For You", "long"))
        assertEquals("long_feed", NativeFeedSurfacePolicy.resolve("Following", "long"))
        assertEquals("long_feed", NativeFeedSurfacePolicy.resolve("Friends", "long"))
    }

    @Test
    fun unknownVideoTypesDoNotEmitAnImpression() {
        assertEquals(null, NativeFeedSurfacePolicy.resolve("For You", ""))
        assertEquals(null, NativeFeedSurfacePolicy.resolve("For You", "vertical"))
    }
}
