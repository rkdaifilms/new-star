package com.newstar.live

import android.app.Activity
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/**
 * Native app OAuth handoff through an Android Custom Tab.
 * Supabase handles Google OAuth and returns to the app's deep link.
 * No WebView or deployed New Star website is used.
 */
object NativeGoogleOAuth {
    private const val SUPABASE_URL = "https://uzsusgoetrkujmofxcmb.supabase.co"
    private const val REDIRECT_URI = "com.newstar.live://auth/callback"

    fun launch(activity: Activity) {
        val random = SecureRandom()
        val verifierBytes = ByteArray(32).also(random::nextBytes)
        val verifier = Base64.encodeToString(
            verifierBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
        val state = UUID.randomUUID().toString()
        NativeSessionStore.savePendingOAuth(activity, state, verifier)

        val redirect = Uri.parse(REDIRECT_URI).buildUpon()
            .appendQueryParameter("state", state)
            .build()
        val authorize = Uri.parse("$SUPABASE_URL/auth/v1/authorize").buildUpon()
            .appendQueryParameter("provider", "google")
            .appendQueryParameter("redirect_to", redirect.toString())
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "s256")
            .appendQueryParameter("prompt", "select_account")
            .build()
        CustomTabsIntent.Builder().build().launchUrl(activity, authorize)
    }
}
