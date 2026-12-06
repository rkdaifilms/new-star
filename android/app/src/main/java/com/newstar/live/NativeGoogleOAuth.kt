package com.newstar.live

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/**
 * Native Android Google sign-in.
 * Google returns an ID token through Credential Manager; Supabase validates it
 * and issues the app session. No browser, WebView, or deployed website is opened.
 */
private class GoogleAccountSelectionCancelledException(
    message: String,
    cause: Throwable
) : Exception(message, cause)

object NativeGoogleOAuth {
    suspend fun clearCredentialState(context: Context) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (error: Exception) {
            // Sign-out must still complete when Play Services cannot clear provider state.
            Log.w("NewStarGoogleAuth", "Credential state cleanup was skipped", error)
        }
    }

    private suspend fun requestCredential(
        manager: CredentialManager,
        activity: Activity,
        request: GetCredentialRequest
    ): Credential {
        return try {
            withTimeout(60_000L) {
                manager.getCredential(context = activity, request = request).credential
            }
        } catch (providerCancelled: GetCredentialCancellationException) {
            // Do not turn a provider-side cancellation into coroutine cancellation:
            // the login UI intentionally suppresses coroutine cancellation messages.
            // Keep this as a visible authentication error so account-selection failures
            // are diagnosable instead of silently returning to the login screen.
            throw GoogleAccountSelectionCancelledException(
                "Google account selection पूरा नहीं हुआ। Google Play Services में account चुनकर फिर कोशिश करें।",
                providerCancelled
            )
        }
    }

    suspend fun signIn(activity: Activity): NativeSession {
        var stage = "configuration"
        Log.i("NewStarGoogleAuth", "Native Google sign-in started")
        return try {
            val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
            require(Regex("^[0-9]+-[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com$").matches(webClientId)) {
                "Google Web Client ID सेट नहीं है या गलत है। App signing और Google OAuth configuration जाँचें।"
            }

            val rawNonce = UUID.randomUUID().toString()
            val hashedNonce = MessageDigest.getInstance("SHA-256")
                .digest(rawNonce.toByteArray(Charsets.UTF_8))
                .joinToString("") { byte -> "%02x".format(byte) }

            val manager = CredentialManager.create(activity)

            // This is the request intended for a visible, user-initiated
            // "Sign in with Google" button.
            val explicitOption = GetSignInWithGoogleOption.Builder(webClientId)
                .setNonce(hashedNonce)
                .build()
            val explicitRequest = GetCredentialRequest.Builder()
                .addCredentialOption(explicitOption)
                .build()

            // If the explicit provider cannot return a credential, use the
            // standard Google ID option with all device accounts enabled.
            val accountSelectionOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setNonce(hashedNonce)
                .build()
            val accountSelectionRequest = GetCredentialRequest.Builder()
                .addCredentialOption(accountSelectionOption)
                .build()

            stage = "Google sign-in button"
            val credential = try {
                withTimeout(120_000L) {
                    try {
                        Log.i("NewStarGoogleAuth", "Opening explicit native Google sign-in")
                        requestCredential(manager, activity, explicitRequest)
                    } catch (cancelled: GoogleAccountSelectionCancelledException) {
                        // A deliberate user cancellation must not silently reopen another picker.
                        throw cancelled
                    } catch (noCredential: NoCredentialException) {
                        Log.w(
                            "NewStarGoogleAuth",
                            "Explicit Google sign-in returned no credential; trying all-account selection",
                            noCredential
                        )
                        stage = "Google account selection fallback"
                        requestCredential(manager, activity, accountSelectionRequest)
                    } catch (providerError: GetCredentialException) {
                        // Credential Manager can fail the explicit button flow for provider/config
                        // reasons other than NoCredentialException. Try the standard account picker.
                        Log.w(
                            "NewStarGoogleAuth",
                            "Explicit Google sign-in provider failed; trying all-account selection",
                            providerError
                        )
                        stage = "Google account selection fallback"
                        requestCredential(manager, activity, accountSelectionRequest)
                    }
                }
            } catch (timeout: TimeoutCancellationException) {
                throw IllegalStateException(
                    "Google account picker ने 2 मिनट में जवाब नहीं दिया। इंटरनेट और Google Play Services जाँचकर फिर कोशिश करें।",
                    timeout
                )
            }

            stage = "Google ID token parsing"
            Log.i("NewStarGoogleAuth", "Google credential returned; parsing ID token")
            require(credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                "Google ने मान्य ID Token नहीं लौटाया।"
            }
            val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
            require(googleCredential.idToken.isNotBlank()) { "Google ID Token खाली मिला।" }

            stage = "Supabase token verification"
            Log.i("NewStarGoogleAuth", "Sending Google ID token to Supabase Auth; token is not logged")
            val session = NativeSupabase.signInWithGoogleIdToken(
                context = activity,
                idToken = googleCredential.idToken,
                nonce = rawNonce
            )
            Log.i("NewStarGoogleAuth", "Supabase Google authentication succeeded")
            session
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            Log.i("NewStarGoogleAuth", "Google sign-in cancelled during $stage")
            throw cancelled
        } catch (error: Exception) {
            Log.e(
                "NewStarGoogleAuth",
                "Google sign-in failed during $stage (${error.javaClass.simpleName})",
                error
            )
            val detail = error.message?.takeIf { it.isNotBlank() }
                ?: "कोई अतिरिक्त error message उपलब्ध नहीं है।"
            throw IllegalStateException(
                "Google Login $stage पर रुक गया (${error.javaClass.simpleName}): $detail",
                error
            )
        }
    }
}
