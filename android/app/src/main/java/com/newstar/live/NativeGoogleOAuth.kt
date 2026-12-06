package com.newstar.live

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.browser.customtabs.CustomTabsIntent
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/**
 * Native Android Google OAuth using Supabase Authorization Code + PKCE.
 * Google is shown in the system browser Custom Tab and returns to this app
 * through com.newstar.live://auth/callback. No WebView or deployed website.
 */
object NativeGoogleOAuth {
    private const val TAG = "NewStarGoogleAuth"
    private const val REDIRECT_URI = "com.newstar.live://auth/callback"

    private fun randomVerifier(): String {
        val bytes = ByteArray(32).also(SecureRandom()::nextBytes)
        return Base64.encodeToString(
            bytes,
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
    }

    fun launch(activity: Activity) {
        val verifier = randomVerifier()
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256")
                .digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
        val state = UUID.randomUUID().toString()

        // Supabase returns the state embedded in redirect_to to the app callback.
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

        try {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(activity, authorize)
            Log.i(TAG, "Supabase Google OAuth PKCE flow launched")
        } catch (customTabError: Exception) {
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, authorize))
                Log.i(TAG, "Supabase Google OAuth launched in the system browser")
            } catch (browserError: Exception) {
                NativeSessionStore.clearPendingOAuth(activity)
                Log.e(TAG, "No browser is available for Google OAuth", browserError)
                throw IllegalStateException(
                    "Google Login खोलने के लिए फोन में browser उपलब्ध नहीं है।",
                    browserError
                )
            }
        }
    }

    // Retained for existing logout/session-cleanup call sites; PKCE has no
    // Credential Manager state to clear.
    suspend fun clearCredentialState(context: Context) {
        // No-op by design.
    }
}
