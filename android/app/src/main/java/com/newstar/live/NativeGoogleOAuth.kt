package com.newstar.live

import android.app.Activity
import android.content.Context
import android.util.Log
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
        return try {
            val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
            require(Regex("^[0-9]+-[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com$").matches(webClientId)) {
                "Google Web Client ID सेट नहीं है या गलत है। GitHub Actions में GOOGLE_WEB_CLIENT_ID secret जाँचें।"
            }

            val rawNonce = UUID.randomUUID().toString()
            val hashedNonce = MessageDigest.getInstance("SHA-256")
                .digest(rawNonce.toByteArray(Charsets.UTF_8))
                .joinToString("") { byte -> "%02x".format(byte) }

            stage = "Google account picker setup"
            val option = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setNonce(hashedNonce)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()

            val credentialManager = CredentialManager.create(activity)
            stage = "Google account picker"
            Log.i("NewStarGoogleAuth", "Opening native Google credential picker")
            val response = try {
                credentialManager.getCredential(context = activity, request = request)
            } catch (noCredential: NoCredentialException) {
                // Some devices return NoCredentialException even when a Google
                // account exists. The explicit button flow can offer account
                // selection / device account re-authentication as a fallback.
                Log.w("NewStarGoogleAuth", "Credential bottom sheet had no available credential; opening explicit Google sign-in flow")
                stage = "Google account selection fallback"
                val signInOption = GetSignInWithGoogleOption.Builder(webClientId)
                    .setNonce(hashedNonce)
                    .build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                credentialManager.getCredential(context = activity, request = fallbackRequest)
            }

            stage = "Google ID token parsing"
            Log.i("NewStarGoogleAuth", "Google credential returned")
            val credential = response.credential
            require(credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                "Google ने मान्य ID Token नहीं लौटाया।"
            }
            val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
            require(googleCredential.idToken.isNotBlank()) { "Google ID Token खाली मिला।" }

            stage = "Supabase token verification"
            Log.i("NewStarGoogleAuth", "Google ID token received; token and nonce are not logged")
            val session = NativeSupabase.signInWithGoogleIdToken(
                context = activity,
                idToken = googleCredential.idToken,
                nonce = rawNonce
            )
            Log.i("NewStarGoogleAuth", "Supabase authentication succeeded")
            session
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            Log.i("NewStarGoogleAuth", "Google sign-in coroutine cancelled during $stage")
            throw cancelled
        } catch (error: Exception) {
            Log.e("NewStarGoogleAuth", "Google sign-in failed during $stage (${error.javaClass.simpleName})", error)
            val detail = error.message?.takeIf { it.isNotBlank() } ?: "कोई अतिरिक्त error message उपलब्ध नहीं है।"
            throw IllegalStateException(
                "Google Login $stage पर रुक गया (${error.javaClass.simpleName}): $detail",
                error
            )
        }
    }
}
