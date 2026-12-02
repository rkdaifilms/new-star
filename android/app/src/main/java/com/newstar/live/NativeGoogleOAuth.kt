package com.newstar.live

import android.app.Activity
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

object NativeGoogleOAuth {
    private const val SUPABASE_URL = "https://uzsusgoetrkujmofxcmb.supabase.co"
    private const val REDIRECT_URI = "com.newstar.live://auth/callback"

    private fun createPkcePair(): Pair<String, String> {
        val random = SecureRandom()
        val verifierBytes = ByteArray(32).also(random::nextBytes)
        val verifier = Base64.encodeToString(
            verifierBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
        return verifier to challenge
    }

    suspend fun signUpCreator(
        context: android.content.Context,
        email: String,
        password: String,
        referrerId: String?
    ): org.json.JSONObject {
        val (verifier, challenge) = createPkcePair()
        NativeSessionStore.savePendingOAuth(context, "email_signup", verifier)
        return try {
            NativeSupabase.signUp(email, password, referrerId, challenge)
        } catch (error: Exception) {
            NativeSessionStore.consumePendingOAuth(context)
            throw error
        }
    }

    suspend fun requestPasswordRecovery(context: android.content.Context, email: String) {
        require(email.trim().contains("@")) { "सही Email डालें।" }
        val (verifier, challenge) = createPkcePair()
        NativeSessionStore.savePendingOAuth(context, "password_recovery", verifier)
        try {
            NativeSupabase.sendPasswordRecovery(email, challenge)
        } catch (error: Exception) {
            NativeSessionStore.consumePendingOAuth(context)
            throw error
        }
    }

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

        val redirect = Uri.parse(REDIRECT_URI)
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
