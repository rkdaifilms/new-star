package com.newstar.live

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.util.UUID

/** Native Android Google sign-in; no browser, WebView, or deployed website is opened. */
object NativeGoogleOAuth {
    suspend fun clearCredentialState(context: Context) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (_: Exception) {
            // Supabase sign-out must still complete if Google Play Services is unavailable.
        }
    }

    suspend fun signIn(activity: Activity): NativeSession {
        var stage = "configuration"
        Log.i("NewStarGoogleAuth", "Google sign-in started")
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        require(Regex("^[0-9]+-[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com$").matches(webClientId)) {
            "Google Web Client ID सेट नहीं है या गलत है। GitHub Actions में GOOGLE_WEB_CLIENT_ID secret जाँचें।"
        }

        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = MessageDigest.getInstance("SHA-256")
            .digest(rawNonce.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }

        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setNonce(hashedNonce)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        stage = "Google account picker"
        Log.i("NewStarGoogleAuth", "Opening native Google credential picker")
        val response = try {
            CredentialManager.create(activity).getCredential(context = activity, request = request)
        } catch (error: GetCredentialException) {
            throw IllegalStateException(
                "Google sign-in: " + error::class.java.simpleName + ": " +
                    (error.message?.takeIf { it.isNotBlank() }
                        ?: "Google Play Services, डिवाइस का Google account और इंटरनेट जाँचें।"),
                error
            )
        }

        Log.i("NewStarGoogleAuth", "Google credential returned")
        stage = "Google ID token parsing"
        val credential = response.credential
        require(credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Google ने मान्य ID Token नहीं लौटाया।"
        }
        val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
        require(googleCredential.idToken.isNotBlank()) { "Google ID Token खाली मिला।" }

        stage = "Supabase token verification"
        Log.i("NewStarGoogleAuth", "Google ID token received; sending token to Supabase (token omitted)")
        return try {
            NativeSupabase.signInWithGoogleIdToken(
                context = activity,
                idToken = googleCredential.idToken,
                nonce = rawNonce
            ).also {
                Log.i("NewStarGoogleAuth", "Supabase authentication succeeded")
            }
        } catch (error: Exception) {
            Log.e("NewStarGoogleAuth", "Google sign-in failed during $stage", error)
            throw IllegalStateException(
                "Google Login: Supabase verification failed (${error.javaClass.simpleName}): " +
                    (error.message?.takeIf { it.isNotBlank() } ?: "Supabase ने Google Token स्वीकार नहीं किया।"),
                error
            )
        }
    }
}
