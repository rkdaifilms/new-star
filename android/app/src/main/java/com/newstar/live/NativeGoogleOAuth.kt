package com.newstar.live

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope

object NativeGoogleOAuth {
    fun launch(activity: Activity, onSuccess: (NativeSession) -> Unit, onError: (String) -> Unit) {
        val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
        if (clientId.isBlank()) {
            onError("GOOGLE_WEB_CLIENT_ID सेट नहीं है। Google Cloud का Web OAuth Client ID जोड़ें।")
            return
        }
        val host = activity as? androidx.activity.ComponentActivity
        if (host == null) { onError("Google Sign-In के लिए ComponentActivity आवश्यक है।"); return }
        host.lifecycleScope.launch {
            try {
                val option = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                val result = CredentialManager.create(activity).getCredential(activity, request)
                val credential = result.credential
                if (credential !is CustomCredential ||
                    credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    throw IllegalStateException("Google अकाउंट credential नहीं मिला।")
                }
                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                onSuccess(NativeSupabase.signInWithGoogleIdToken(activity, token))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                onError(error.message ?: "Google Sign-In पूरा नहीं हुआ।")
            }
        }
    }
}
