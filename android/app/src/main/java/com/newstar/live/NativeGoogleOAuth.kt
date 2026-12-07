package com.newstar.live

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.util.UUID

/**
 * Native Google Sign-In using Android Credential Manager.
 *
 * This obtains a Google ID token on-device and exchanges it directly with
 * Supabase Auth. It avoids the browser OAuth authorization-code exchange,
 * which previously failed when the hosted Google Web Client Secret was invalid.
 */
object NativeGoogleOAuth {
    suspend fun signIn(activity: Activity): NativeSession {
        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = MessageDigest.getInstance("SHA-256")
            .digest(rawNonce.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte ->
                (byte.toInt() and 0xff).toString(16).padStart(2, '0')
            }

        val googleOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setNonce(hashedNonce)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        val response = CredentialManager.create(activity).getCredential(
            request = request,
            context = activity
        )
        val credential = response.credential
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            throw IllegalStateException("Google से मान्य ID Token नहीं मिला।")
        }

        val googleToken = try {
            GoogleIdTokenCredential.createFrom(credential.data).idToken
        } catch (error: Exception) {
            throw IllegalStateException("Google ID Token पढ़ा नहीं जा सका।", error)
        }

        return NativeSupabase.signInWithGoogleIdToken(
            context = activity,
            idToken = googleToken,
            nonce = rawNonce
        )
    }

    // Retained for existing logout/session-cleanup call sites.
    suspend fun clearCredentialState(context: Context) {
        // Credential Manager does not require a local credential-state reset here.
    }
}
