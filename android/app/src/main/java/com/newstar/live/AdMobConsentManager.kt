package com.newstar.live

import android.app.Activity
import android.util.Log
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

/**
 * Handles Google's UMP consent flow. It deliberately does not load ads:
 * production ad requests remain disabled until the publisher supplies real
 * AdMob IDs and completes the account/privacy-message setup.
 */
class AdMobConsentManager(private val activity: Activity) {
    private val consentInformation: ConsentInformation =
        UserMessagingPlatform.getConsentInformation(activity)

    fun refresh(onStateChanged: (canRequestAds: Boolean, privacyOptionsRequired: Boolean) -> Unit) {
        val parameters = ConsentRequestParameters.Builder().build()

        consentInformation.requestConsentInfoUpdate(
            activity,
            parameters,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                    if (formError != null) {
                        Log.w(TAG, "UMP consent form: ${formError.message}")
                    }
                    publishState(onStateChanged)
                }
            },
            { requestError ->
                Log.w(TAG, "UMP consent information update: ${requestError.message}")
                // UMP may retain a valid prior-session choice after a network error.
                publishState(onStateChanged)
            }
        )
    }

    fun showPrivacyOptions(onStateChanged: (canRequestAds: Boolean, privacyOptionsRequired: Boolean) -> Unit) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            if (formError != null) {
                Log.w(TAG, "UMP privacy options form: ${formError.message}")
            }
            publishState(onStateChanged)
        }
    }

    private fun publishState(onStateChanged: (Boolean, Boolean) -> Unit) {
        val canRequestAds = runCatching { consentInformation.canRequestAds() }.getOrDefault(false)
        val privacyOptionsRequired =
            consentInformation.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        activity.runOnUiThread {
            if (!activity.isFinishing && !activity.isDestroyed) {
                onStateChanged(canRequestAds, privacyOptionsRequired)
            }
        }
    }

    companion object {
        private const val TAG = "NewStarAdConsent"
    }
}
