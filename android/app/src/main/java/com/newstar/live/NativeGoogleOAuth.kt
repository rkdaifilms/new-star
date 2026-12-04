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
        val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (clientId.isBlank()) {
            onError("GOOGLE_WEB_CLIENT_ID सेट नहीं है। Google Cloud का Web OAuth Client ID जोड़ें।")
            return
        }
        if (!clientId.endsWith(".apps.googleusercontent.com")) {
            onError("GOOGLE_WEB_CLIENT_ID गलत format में है। Google Cloud का Web application OAuth Client ID लगाएँ, Android client ID नहीं।")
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
                val detail = listOfNotNull(error.message, error.cause?.message)
                    .joinToString(" ")
                val exceptionType = error.javaClass.simpleName
                val friendly = when {
                    detail.contains("28444") || detail.contains("Developer console", ignoreCase = true) ||
                        exceptionType.contains("ProviderConfiguration", ignoreCase = true) ->
                        "Google Sign-In का OAuth setup match नहीं हो रहा। Google Cloud में इस APK के applicationId और signing SHA-1 वाला Android OAuth client बनाएँ, और GOOGLE_WEB_CLIENT_ID में उसी project का Web application Client ID रखें।"
                    detail.contains("No credential", ignoreCase = true) ->
                        "इस डिवाइस पर कोई उपलब्ध Google account credential नहीं मिला। Google account और Google Play services जाँचें।"
                    else -> detail.ifBlank { "Google Sign-In पूरा नहीं हुआ।" }
                }
                onError(friendly)
            }
        }
    }
}
