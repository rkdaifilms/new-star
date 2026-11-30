package com.newstar.live

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeMusicFavoritesPolicyTest {
    @Test
    fun favoriteKeyIncludesProviderAndTrackId() {
        assertEquals("openverse:abc-123", NativeMusicFavorites.key("openverse", "abc-123"))
        assertEquals("new-star:abc-123", NativeMusicFavorites.key("new-star", "abc-123"))
    }

    @Test
    fun sameTrackIdFromDifferentProvidersDoesNotCollide() {
        val first = NativeMusicFavorites.key("openverse", "42")
        val second = NativeMusicFavorites.key("new-star", "42")
        assertEquals(false, first == second)
    }
}
