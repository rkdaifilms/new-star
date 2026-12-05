package com.newstar.live

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.util.UUID

/**
 * Native Android Google sign-in. Google returns an ID token directly to the app;
 * no browser, WebView, Supabase OAuth redirect, or deployed website is opened.
 */
object NativeGoogleOAuth {
    /** Clear Google Credential Manager state when the user signs out of New Star. */
    suspend fun clearCredentialState(context: Context) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (_: Exception) {
            // Supabase sign-out must still complete if the Google provider is unavailable.
        }
    }

    suspend fun signIn(activity: Activity): NativeSession {
        val configuredClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        // Defensive runtime normalization: remove exactly one accidental leading H
        // only when the remaining value is a complete, otherwise-valid Web Client ID.
        val webClientId = if (
            configuredClientId.startsWith("H") &&
            Regex("^[0-9]+-[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com$")
                .matches(configuredClientId.drop(1))
        ) configuredClientId.drop(1) else configuredClientId

        require(
            Regex("^[0-9]+-[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com$").matches(webClientId)
        ) {
            "Google Web Client ID गलत है। GitHub Actions के GOOGLE_WEB_CLIENT_ID में पूरा Web Client ID डालें; शुरुआत में H/स्पेस या कोई अतिरिक्त अक्षर न हो।"
        }

        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = MessageDigest.getInstance("SHA-256")
            .digest(rawNonce.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }

        val credentialManager = CredentialManager.create(activity)
        // First offer the account chooser, including accounts not previously authorized
        // for this app. Some devices have no eligible saved credential, so retain the
        // explicit Google button flow as a native fallback.
        val accountOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setNonce(hashedNonce)
            .build()
        val accountRequest = GetCredentialRequest.Builder()
            .addCredentialOption(accountOption)
            .build()

        val response = try {
            credentialManager.getCredential(activity, accountRequest)
        } catch (_: NoCredentialException) {
            val explicitOption = GetSignInWithGoogleOption.Builder(
                serverClientId = webClientId
            ).setNonce(hashedNonce).build()
            val explicitRequest = GetCredentialRequest.Builder()
                .addCredentialOption(explicitOption)
                .build()
            try {
                credentialManager.getCredential(activity, explicitRequest)
            } catch (error: GetCredentialException) {
                throw IllegalStateException(
                    "Google Credential Manager: ${error::class.java.simpleName}: " +
                        (error.message?.takeIf { it.isNotBlank() }
                            ?: "Google sign-in पूरा नहीं हुआ। Google Play Services, डिवाइस पर Google account और इंटरनेट जाँचें।"),
                    error
                )
            }
        } catch (error: GetCredentialException) {
            throw IllegalStateException(
                "Google Credential Manager: ${error::class.java.simpleName}: " +
                    (error.message?.takeIf { it.isNotBlank() }
                        ?: "Google account चुनना पूरा नहीं हुआ। Google Play Services और इंटरनेट जाँचें।"),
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
