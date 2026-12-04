package com.newstar.live

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.util.UUID

/**
 * Native Android Google sign-in. Google returns an ID token directly to the app;
 * no browser, WebView, Supabase OAuth redirect, or deployed website is opened.
 */
object NativeGoogleOAuth {
    suspend fun signIn(activity: Activity): NativeSession {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        require(webClientId.endsWith(".apps.googleusercontent.com")) {
            "Google Web Client ID अभी Android build में सेट नहीं है। Build configuration में GOOGLE_WEB_CLIENT_ID जोड़ना होगा।"
        }

        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = MessageDigest.getInstance("SHA-256")
            .digest(rawNonce.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }

        val googleOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setNonce(hashedNonce)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        val response = try {
            CredentialManager.create(activity).getCredential(
                context = activity,
                request = request
            )
        } catch (error: GetCredentialException) {
            throw IllegalStateException(
                error.message?.takeIf { it.isNotBlank() }
                    ?: "Google account चुनना पूरा नहीं हुआ। Google Play Services और इंटरनेट जाँचें।",
                error
            )
        }

        val credential = response.credential
        require(credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Google ने मान्य ID Token credential नहीं लौटाया।"
        }
        val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
        require(googleCredential.idToken.isNotBlank()) {
            "Google ID Token खाली मिला।"
        }

        return NativeSupabase.signInWithGoogleIdToken(
            activity = activity,
            idToken = googleCredential.idToken,
            nonce = rawNonce
        )
    }
}
