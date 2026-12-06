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

/**
 * Native Android Google OAuth using Supabase Authorization Code + PKCE.
 *
 * Google authentication is presented in the system browser Custom Tab, then
 * Supabase redirects directly to the New Star app deep link. No WebView,
 * Credential Manager ID-token request, or deployed New Star website is used.
 */
object NativeGoogleOAuth {
    private const val TAG = "NewStarGoogleAuth"
    private const val REDIRECT_URI = "com.newstar.live://auth/callback"

    private fun randomUrlSafe(bytes: Int): String {
        val value = ByteArray(bytes)
        SecureRandom().nextBytes(value)
        return Base64.encodeToString(
            value,
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
    }

    fun launch(activity: Activity) {
        val verifier = randomUrlSafe(32)
        val state = randomUrlSafe(32)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )

        // Persist the one-time verifier and CSRF state before leaving the app.
        NativeSessionStore.savePendingOAuth(activity, state, verifier)

        val authorizeUri = Uri.parse("$SUPABASE_URL/auth/v1/authorize").buildUpon()
            .appendQueryParameter("provider", "google")
            .appendQueryParameter("redirect_to", REDIRECT_URI)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "s256")
            .appendQueryParameter("state", state)
            .build()

        try {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(activity, authorizeUri)
            Log.i(TAG, "Supabase Google OAuth PKCE flow launched")
        } catch (customTabError: Exception) {
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, authorizeUri))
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

    /**
     * Kept as a no-op for existing logout/session-cleanup call sites.
     * Browser-based OAuth has no Credential Manager state to clear.
     */
    suspend fun clearCredentialState(context: Context) {
        // Intentionally empty: Google OAuth state is one-time PKCE data
        // stored in NativeSessionStore and consumed by the deep-link callback.
    }
}
