package com.newstar.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeMusicSearchPolicyTest {
    @Test
    fun allLanguagesDisablesAppAndDeviceLanguageRankingHints() {
        assertEquals(
            null to null,
            NativeMusicSearchPolicy.languageHints("all", "ne-NP", "en-US")
        )
    }

    @Test
    fun autoUsesAppLanguageThenDeviceFallback() {
        assertEquals(
            "ne-NP" to "en-US",
            NativeMusicSearchPolicy.languageHints("auto", "ne-NP", "en-US")
        )
    }

    @Test
    fun explicitLanguageUsesSelectionAndDeviceFallback() {
        assertEquals(
            "bho-IN" to "en-US",
            NativeMusicSearchPolicy.languageHints("bho-IN", "ne-NP", "en-US")
        )
    }

    @Test
    fun preservesTheCreatorsExactSearchTextAndScript() {
        val request = NativeMusicSearchPolicy.buildRequest(
            "नेपाली लोक गीत", "ne-NP", "en-US", "np"
        )
        assertEquals("नेपाली लोक गीत", request.query)
    }

    @Test
    fun prefersSelectedLanguageThenDeviceLanguageWithoutDuplicates() {
        val request = NativeMusicSearchPolicy.buildRequest(
            "folk song", "hi-IN", "hi", "IN"
        )
        assertEquals(listOf("hi-IN"), request.preferredLanguageTags)
    }

    @Test
    fun countryIsOnlyARegionHintAndDoesNotRestrictLanguageSearch() {
        val request = NativeMusicSearchPolicy.buildRequest(
            "Bhojpuri song", "bho", "en-IN", "in"
        )
        assertEquals("IN", request.countryCode)
        assertTrue(request.preferredLanguageTags.contains("bho"))
        assertTrue(request.preferredLanguageTags.contains("en-IN"))
    }

    @Test
    fun invalidCountryHintIsIgnored() {
        val request = NativeMusicSearchPolicy.buildRequest("song", "en", "en-US", "India")
        assertEquals(null, request.countryCode)
    }


    @Test
    fun musicCountryPrefersSavedCountryThenCurrentNetworkThenSimThenLocale() {
        assertEquals("IN", NativeMusicSearchPolicy.resolveCountryCode("np", "in", "BD", "US"))
        assertEquals("NP", NativeMusicSearchPolicy.resolveCountryCode("np", null, null, "US"))
        assertEquals("BD", NativeMusicSearchPolicy.resolveCountryCode(null, null, "bd", "US"))
        assertEquals("US", NativeMusicSearchPolicy.resolveCountryCode(null, null, null, "us"))
        assertEquals(null, NativeMusicSearchPolicy.resolveCountryCode("India", null, null, ""))
    }

    @Test(expected = IllegalArgumentException::class)
    fun blankSearchIsRejected() {
        NativeMusicSearchPolicy.buildRequest("   ", "en", "en-US", "US")
    }

    @Test(expected = IllegalArgumentException::class)
    fun excessivelyLongSearchIsRejected() {
        NativeMusicSearchPolicy.buildRequest("x".repeat(121), "en", "en-US", "US")
    }
}
