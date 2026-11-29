package com.newstar.live

/**
 * Human-readable license guidance for Openverse discovery results.
 *
 * This policy is intentionally informational only: a provider license label
 * is not proof of ownership or permission to synchronize audio into a video.
 */
internal data class OpenverseLicenseGuidance(
    val shortName: String,
    val obligations: String,
    val recognized: Boolean
)

internal object NativeOpenverseLicensePolicy {
    fun guidance(licenseId: String): OpenverseLicenseGuidance =
        when (licenseId.trim().lowercase()) {
            "cc0" -> OpenverseLicenseGuidance(
                shortName = "CC0 · public-domain dedication",
                obligations = "Attribution is generally not required by CC0, but verify the source and any third-party rights.",
                recognized = true
            )
            "pdm" -> OpenverseLicenseGuidance(
                shortName = "PDM · public-domain mark",
                obligations = "Marked as public domain; independently verify the source and any third-party rights.",
                recognized = true
            )
            "by" -> OpenverseLicenseGuidance(
                shortName = "CC BY · attribution required",
                obligations = "Credit the creator, link the license, and indicate changes.",
                recognized = true
            )
            "by-sa" -> OpenverseLicenseGuidance(
                shortName = "CC BY-SA · attribution + ShareAlike",
                obligations = "Credit the creator, link the license, indicate changes, and comply with ShareAlike terms.",
                recognized = true
            )
            else -> OpenverseLicenseGuidance(
                shortName = "Unrecognized license",
                obligations = "Do not use this audio in a video until the exact license and permissions are reviewed.",
                recognized = false
            )
        }

    /** Search metadata never grants New Star permission to add a candidate to a video. */
    fun canAddToVideo(rightsReviewRequired: Boolean, providerAllowsSync: Boolean): Boolean =
        !rightsReviewRequired && providerAllowsSync
}
