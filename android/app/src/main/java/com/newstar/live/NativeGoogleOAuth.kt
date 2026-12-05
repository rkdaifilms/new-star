package com.newstar.live

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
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
    private fun isAccountReauthFailure(error: GetCredentialException): Boolean {
        // Some Credential Manager providers expose the provider status only in
        // toString(), while getMessage() may be empty or generic.
        val detail = "${error.message.orEmpty()} ${error}"
        return detail.contains("reauth", ignoreCase = true) ||
            detail.contains("account reauth failed", ignoreCase = true) ||
            detail.contains("[16]")
    }

    private fun credentialFailure(error: GetCredentialException): IllegalStateException {
        val reauthFailed = isAccountReauthFailure(error)
        val message = when {
            reauthFailed ->
                "Google account की दोबारा पुष्टि पूरी नहीं हुई ([16] Account reauth failed)। फोन की Settings में Google account खोलकर verification पूरी करें, फिर New Star में Continue with Google दोबारा दबाएँ।"
            error is GetCredentialCancellationException ->
                "Google Login रद्द हो गया। दोबारा कोशिश करने के लिए Continue with Google दबाएँ।"
            else ->
                "Google Login पूरा नहीं हो सका। Google Play Services, इंटरनेट और फोन में जोड़ा गया Google account जाँचकर फिर कोशिश करें।"
        }
        return IllegalStateException(message, error)
    }

    /** Clear Google Credential Manager state when the user signs out of New Star. */
    suspend fun clearCredentialState(context: Context) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (_: Exception) {
            // Supabase sign-out must still complete if the Google provider is unavailable.
        }
    }

    suspend fun signIn(activity: Activity): NativeSession {
        // Credential Manager's serverClientId must be the OAuth *Web* client ID.
        // The Android OAuth client is registered separately in Google Cloud Console
        // against this app's package name and signing certificate fingerprints.
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        require(
            Regex("^[0-9]+-[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com$").matches(webClientId)
        ) {
            "Google Web Client ID गलत है। GOOGLE_WEB_CLIENT_ID में पूरा Web Client ID बिना अतिरिक्त अक्षर के रखें। Android Client ID यहाँ न डालें।"
        }

        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = MessageDigest.getInstance("SHA-256")
            .digest(rawNonce.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }

        // Use the dedicated Google button flow first. Do not clear Credential Manager
        // state here: clearing is a sign-out operation and can discard usable account state.
        val googleButtonOption = GetSignInWithGoogleOption.Builder(
            serverClientId = webClientId
        ).setNonce(hashedNonce).build()
        val credentialManager = CredentialManager.create(activity)
        suspend fun showAccountChooser() = try {
            credentialManager.getCredential(
                context = activity,
                request = GetCredentialRequest.Builder()
                    .addCredentialOption(
                        GetGoogleIdOption.Builder()
                            .setFilterByAuthorizedAccounts(false)
                            .setServerClientId(webClientId)
                            .setNonce(hashedNonce)
                            .build()
                    )
                    .build()
            )
        } catch (error: GetCredentialException) {
            throw credentialFailure(error)
        }

        val response = try {
            credentialManager.getCredential(
                context = activity,
                request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleButtonOption)
                    .build()
            )
        } catch (_: NoCredentialException) {
            // No ready button credential: let the user explicitly choose a Google account.
            showAccountChooser()
        } catch (error: GetCredentialCancellationException) {
            // [16] is a provider re-authentication failure, not a user's cancel action.
            // Retry once with the explicit native account chooser. Real user cancellation
            // remains a normal cancellation and does not unexpectedly reopen the picker.
            if (isAccountReauthFailure(error)) {
                showAccountChooser()
            } else {
                throw credentialFailure(error)
            }
        } catch (error: GetCredentialException) {
            // Some providers fail the one-tap re-auth handshake ([16]). Retry once through
            // the explicit native account chooser, which can re-select/re-authorize the account.
            if (!isAccountReauthFailure(error)) throw credentialFailure(error)
            showAccountChooser()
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
