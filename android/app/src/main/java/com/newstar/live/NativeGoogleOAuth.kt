package com.newstar.live

import android.app.Activity
import android.content.Context
import android.content.MutableContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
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
internal class GoogleReauthRequiredException(
    message: String,
    cause: Throwable
) : Exception(message, cause)

internal class GoogleUserCancelledException(message: String) : Exception(message)

internal class GoogleSignInProviderException(
    message: String,
    cause: Throwable
) : Exception(message, cause)

object NativeGoogleOAuth {
    private const val TAG = "NewStarGoogleAuth"
    private val CLIENT_ID_PATTERN =
        Regex("^[0-9]+-[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com$")

    suspend fun clearCredentialState(context: Context) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (error: Exception) {
            // Sign-out must still complete when Play Services cannot clear provider state.
            Log.w(TAG, "Credential state cleanup was skipped", error)
        }
    }

    private suspend fun requestCredential(
        manager: CredentialManager,
        activityContext: Context,
        request: GetCredentialRequest
    ): Credential {
        return try {
            // Google recommends a MutableContextWrapper around the foreground Activity.
            // Credential Manager can update the wrapped Activity when configuration
            // changes occur while its account-selection UI is active.
            withTimeout(60_000L) {
                manager.getCredential(context = activityContext, request = request).credential
            }
        } catch (providerCancelled: GetCredentialCancellationException) {
            // Only a clearly user-initiated dismissal is treated as cancellation.
            // Provider error [16] is a re-auth failure and gets one explicit-button
            // recovery attempt; other provider cancellations are surfaced as errors.
            when {
                hasAccountReauthFailure(providerCancelled) -> throw GoogleReauthRequiredException(
                    "Google account re-authentication आवश्यक है (" +
                        describeFailure(providerCancelled) + ")।",
                    providerCancelled
                )
                isUserCancellation(providerCancelled) -> throw GoogleUserCancelledException(
                    "Google sign-in रद्द किया गया। आप Login स्क्रीन से फिर कोशिश कर सकते हैं।"
                )
                else -> throw GoogleSignInProviderException(
                    "Google provider ने authorization पूरी नहीं की (" +
                        describeFailure(providerCancelled) + ")।",
                    providerCancelled
                )
            }
        }
    }

    private fun describeFailure(error: Throwable): String {
        // Keep the provider's underlying cause visible in the UI diagnostic. The
        // previous message only showed our wrapper exception and hid the real reason.
        val parts = mutableListOf<String>()
        var current: Throwable? = error
        repeat(3) {
            val cause = current ?: return@repeat
            val detail = cause.message?.takeIf { it.isNotBlank() }
            parts += cause.javaClass.simpleName +
                (detail?.let { ": " + it.take(240) } ?: "")
            current = cause.cause
        }
        return parts.joinToString(" <- ").take(700)
            .ifBlank { "provider ने अतिरिक्त विवरण नहीं दिया" }
    }

    /**
     * Read the certificate that actually signed the installed APK. A configured
     * SHA-1 string alone cannot prove that this installed build uses that key.
     */
    private fun actualSigningSha1(context: Context): String {
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNATURES
            )
        }
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            packageInfo.signatures
        }
        require(!signatures.isNullOrEmpty()) {
            "Installed APK की signing certificate पढ़ी नहीं जा सकी।"
        }
        return MessageDigest.getInstance("SHA-1")
            .digest(signatures.first().toByteArray())
            .joinToString(":") { byte -> "%02X".format(byte) }
    }

    private fun isUserCancellation(error: Throwable): Boolean {
        var current: Throwable? = error
        repeat(4) {
            val cause = current ?: return false
            val message = cause.message.orEmpty().lowercase()
            if (
                message.contains("user canceled") ||
                message.contains("user cancelled") ||
                message.contains("user_canceled") ||
                message.contains("cancelled by user") ||
                message.contains("canceled by user") ||
                message.contains("user dismissed")
            ) return true
            current = cause.cause
        }
        return false
    }

    private fun hasAccountReauthFailure(error: Throwable): Boolean {
        var current: Throwable? = error
        repeat(5) {
            val cause = current ?: return false
            val message = cause.message.orEmpty()
            if (message.contains("[16] Account reauth failed", ignoreCase = true)) return true
            current = cause.cause
        }
        return false
    }

    suspend fun signIn(
        activity: Activity,
        explicitButtonFlow: Boolean = false
    ): NativeSession {
        var stage = "configuration"
        Log.i(TAG, "Native Google sign-in started")
        return try {
            val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
            val androidClientId = BuildConfig.GOOGLE_ANDROID_CLIENT_ID.trim()
            require(CLIENT_ID_PATTERN.matches(webClientId)) {
                "Google Web Client ID सेट नहीं है या गलत है।"
            }
            require(CLIENT_ID_PATTERN.matches(androidClientId)) {
                "Google Android OAuth Client ID build configuration में नहीं मिला।"
            }
            require(webClientId.substringBefore('-') == androidClientId.substringBefore('-')) {
                "Google Web और Android OAuth Client IDs अलग Google Cloud projects के हैं।"
            }
            require(BuildConfig.GOOGLE_ANDROID_PACKAGE == BuildConfig.APPLICATION_ID) {
                "Google Android OAuth package ID ऐप के package से मेल नहीं खाता।"
            }
            require(
                Regex("^[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2}){19}$")
                    .matches(BuildConfig.GOOGLE_ANDROID_SHA1)
            ) {
                "Google Android OAuth signing SHA-1 configuration अमान्य है।"
            }

            val installedSha1 = actualSigningSha1(activity)
            require(installedSha1.equals(BuildConfig.GOOGLE_ANDROID_SHA1, ignoreCase = true)) {
                "इस installed APK का वास्तविक signing SHA-1 है: " + installedSha1 +
                    "। Build configuration में है: " + BuildConfig.GOOGLE_ANDROID_SHA1 +
                    "। Google Cloud के Android OAuth Client में package com.newstar.live के साथ " +
                    "installed APK वाला वास्तविक SHA-1 दर्ज करें।"
            }
            Log.i(TAG, "Installed APK signing SHA-1 matches the configured Android OAuth certificate")

            val rawNonce = UUID.randomUUID().toString()
            val hashedNonce = MessageDigest.getInstance("SHA-256")
                .digest(rawNonce.toByteArray(Charsets.UTF_8))
                .joinToString("") { byte -> "%02x".format(byte) }

            val manager = CredentialManager.create(activity)
            // Use the Activity-backed mutable wrapper recommended by Google's
            // Credential Manager guidance for account UI and Activity recreation.
            val credentialUiContext = MutableContextWrapper(activity)

            // Follow Google's recommended sequence: first look for accounts already
            // authorized for this app, then broaden to all device accounts only when
            // the authorized-account request returns NoCredentialException.
            val authorizedAccountsOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setNonce(hashedNonce)
                .build()
            val authorizedAccountsRequest = GetCredentialRequest.Builder()
                .addCredentialOption(authorizedAccountsOption)
                .build()

            val allAccountsOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setNonce(hashedNonce)
                .build()
            val allAccountsRequest = GetCredentialRequest.Builder()
                .addCredentialOption(allAccountsOption)
                .build()

            // This request is used only after the user explicitly taps the separate
            // "Sign in with Google" button shown when re-authentication is required.
            val explicitOption = GetSignInWithGoogleOption.Builder(webClientId)
                .setNonce(hashedNonce)
                .build()
            val explicitRequest = GetCredentialRequest.Builder()
                .addCredentialOption(explicitOption)
                .build()

            stage = if (explicitButtonFlow) "Google sign-in button" else "Google authorized-account selection"
            val credential = try {
                withTimeout(120_000L) {
                    if (explicitButtonFlow) {
                        Log.i(TAG, "Opening explicit Sign in with Google button flow after user action")
                        requestCredential(manager, credentialUiContext, explicitRequest)
                    } else {
                        try {
                            Log.i(TAG, "Opening authorized-account native Google selector")
                            requestCredential(manager, credentialUiContext, authorizedAccountsRequest)
                        } catch (noCredential: NoCredentialException) {
                            Log.i(TAG, "No previously authorized account; retrying with all device accounts", noCredential)
                            stage = "Google all-account selection"
                            try {
                                requestCredential(manager, credentialUiContext, allAccountsRequest)
                            } catch (allAccountsUnavailable: NoCredentialException) {
                                // The all-account selector can also return NoCredentialException
                                // on devices where Credential Manager cannot expose an account
                                // credential. Surface the explicit Google button instead of
                                // ending the flow with a generic error.
                                Log.w(
                                    TAG,
                                    "No credential returned for any device account; requiring explicit Google sign-in",
                                    allAccountsUnavailable
                                )
                                throw GoogleReauthRequiredException(
                                    "Google के सभी device-account विकल्पों से credential नहीं मिला। " +
                                        "नीचे दिए गए अलग “Sign in with Google” बटन को दबाएँ।",
                                    allAccountsUnavailable
                                )
                            }
                        }
                    }
                }
            } catch (timeout: TimeoutCancellationException) {
                throw IllegalStateException(
                    "Google account picker ने 2 मिनट में जवाब नहीं दिया। इंटरनेट और Google Play Services जाँचें।",
                    timeout
                )
            }

            stage = "Google ID token parsing"
            Log.i(TAG, "Google credential returned; parsing ID token")
            require(credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                "Google ने मान्य ID Token नहीं लौटाया।"
            }
            val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
            require(googleCredential.idToken.isNotBlank()) { "Google ID Token खाली मिला।" }

            stage = "Supabase token verification"
            Log.i(TAG, "Sending Google ID token to Supabase Auth; token is not logged")
            val session = NativeSupabase.signInWithGoogleIdToken(
                context = activity,
                idToken = googleCredential.idToken,
                nonce = rawNonce
            )
            Log.i(TAG, "Supabase Google authentication succeeded")
            session
        } catch (cancelled: GoogleUserCancelledException) {
            Log.i(TAG, "Google sign-in dismissed by user during " + stage)
            throw cancelled
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            Log.i(TAG, "Google sign-in cancelled during " + stage)
            throw cancelled
        } catch (reauth: GoogleReauthRequiredException) {
            Log.w(TAG, "Google account requires explicit re-authentication during " + stage, reauth)
            throw reauth
        } catch (providerFailure: GoogleSignInProviderException) {
            Log.e(TAG, "Google sign-in provider failure during " + stage, providerFailure)
            throw providerFailure
        } catch (error: Exception) {
            Log.e(TAG, "Google sign-in failed during " + stage + " (" + error.javaClass.simpleName + ")", error)
            val detail = error.message?.takeIf { it.isNotBlank() }
                ?: "कोई अतिरिक्त error message उपलब्ध नहीं है।"
            throw IllegalStateException(
                "Google Login " + stage + " पर रुक गया (" + error.javaClass.simpleName + "): " + detail,
                error
            )
        }
    }
}
