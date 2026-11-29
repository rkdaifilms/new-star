package com.newstar.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeOpenverseLicensePolicyTest {
    @Test
    fun cc0IsIdentifiedWithoutClaimingAutomaticVideoPermission() {
        val guidance = NativeOpenverseLicensePolicy.guidance("cc0")
        assertTrue(guidance.recognized)
        assertTrue(guidance.shortName.contains("CC0"))
        assertFalse(NativeOpenverseLicensePolicy.canAddToVideo(true, true))
    }

    @Test
    fun publicDomainMarkIsIdentifiedWithIndependentVerificationNotice() {
        val guidance = NativeOpenverseLicensePolicy.guidance("PDM")
        assertTrue(guidance.recognized)
        assertTrue(guidance.obligations.contains("verify"))
    }

    @Test
    fun attributionLicenseExplainsCreditRequirement() {
        val guidance = NativeOpenverseLicensePolicy.guidance("by")
        assertTrue(guidance.recognized)
        assertTrue(guidance.obligations.contains("Credit"))
    }

    @Test
    fun shareAlikeLicenseExplainsAdditionalObligation() {
        val guidance = NativeOpenverseLicensePolicy.guidance("by-sa")
        assertTrue(guidance.recognized)
        assertTrue(guidance.obligations.contains("ShareAlike"))
    }

    @Test
    fun unknownLicenseIsNeverTreatedAsRecognized() {
        val guidance = NativeOpenverseLicensePolicy.guidance("custom-license")
        assertFalse(guidance.recognized)
        assertEquals("Unrecognized license", guidance.shortName)
    }

    @Test
    fun addingToVideoRequiresBothReviewAndProviderPermission() {
        assertFalse(NativeOpenverseLicensePolicy.canAddToVideo(true, true))
        assertFalse(NativeOpenverseLicensePolicy.canAddToVideo(false, false))
        assertTrue(NativeOpenverseLicensePolicy.canAddToVideo(false, true))
    }
}
