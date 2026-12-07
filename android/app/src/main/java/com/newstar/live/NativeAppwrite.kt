package com.newstar.live

import android.content.Context
import io.appwrite.Client
import io.appwrite.services.Storage
import io.appwrite.services.Account
import io.appwrite.models.Session
import io.appwrite.models.InputFile
import io.appwrite.ID

/**
 * Native Appwrite client for New Star auxiliary media assets.
 *
 * IMPORTANT:
 * - Never put an Appwrite API key in the Android application.
 * - Appwrite Storage remains private; this client must receive a short-lived
 *   Appwrite JWT issued by a trusted server after the Supabase identity is verified.
 * - Do not route creator video uploads or live-stream media through this bucket.
 */
internal object NativeAppwrite {
    const val ENDPOINT = "https://sgp.cloud.appwrite.io/v1"
    const val PROJECT_ID = "6b161cb9001f0ea319ad"
    const val MEDIA_BUCKET_ID = "avatars"
    const val ASSET_DATABASE_ID = "new-star-assets"
    const val ASSET_TABLE_ID = "media_assets"

    @Volatile
    private var cachedClient: Client? = null

    fun client(context: Context): Client {
        cachedClient?.let { return it }
        return synchronized(this) {
            cachedClient ?: Client(context.applicationContext)
                .setEndpoint(ENDPOINT)
                .setProject(PROJECT_ID)
                .also { cachedClient = it }
        }
    }

    fun storage(context: Context): Storage = Storage(client(context))

    /**
     * Exchange a valid Supabase session for an Appwrite session.
     *
     * The Supabase Edge Function validates the bearer token server-side,
     * maps the Supabase UUID to the Appwrite user ID, and returns a one-time
     * Appwrite custom token. The one-time secret is exchanged immediately
     * and is never persisted by this class.
     */

    /**
     * Uploads a small, non-streaming asset to the private Appwrite bucket.
     * The SDK's current-user permissions apply because the Appwrite session
     * was created from the verified Supabase identity.
     */
    suspend fun uploadPrivateAsset(
        context: Context,
        supabaseSession: NativeSession,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        category: String,
        onProgress: ((Double) -> Unit)? = null
    ): io.appwrite.models.File {
        require(bytes.isNotEmpty() && bytes.size <= 50_000_000) {
            "यह फ़ाइल Appwrite की 50 MB सीमा के भीतर होनी चाहिए।"
        }
        require(fileName.length in 1..180 && !fileName.contains("/") && !fileName.contains("\\\\")) {
            "फ़ाइल का नाम अमान्य है।"
        }
        val allowedMimeTypes = setOf(
            "image/jpeg", "image/png", "image/webp", "image/avif",
            "image/gif", "image/heic", "image/heif",
            "video/mp4", "video/quicktime", "video/webm",
            "audio/mpeg", "audio/mp4", "audio/aac", "audio/wav",
            "audio/ogg", "application/pdf"
        )
        require(mimeType.lowercase() in allowedMimeTypes) { "यह फ़ाइल प्रकार स्वीकार नहीं है।" }
        val folderName = when (category) {
            "avatar", "profile-cover", "message-media", "ai-video-output" -> category
            else -> throw IllegalArgumentException("इस मीडिया श्रेणी को ऐप से अपलोड नहीं किया जा सकता।")
        }
        // Ensure the Appwrite session belongs to the currently authenticated New Star user.
        val account = Account(client(context))
        val appwriteUser = account.get()
        require(appwriteUser.id == supabaseSession.userId) {
            "Appwrite account और New Star account अलग हैं।"
        }
        val storage = Storage(client(context))
        return storage.createFile(
            bucketId = MEDIA_BUCKET_ID,
            fileId = ID.unique(),
            file = InputFile.fromBytes(bytes, fileName, mimeType),
            folder = "$folderName/${supabaseSession.userId}",
            onProgress = { progress ->
                onProgress?.invoke(progress.progress.coerceIn(0.0, 100.0))
            }
        )
    }

    suspend fun signInWithSupabase(
        context: Context,
        supabaseSession: NativeSession
    ): Session {
        val bridge = NativeSupabase.invokeFunction(
            "appwrite-auth-bridge",
            org.json.JSONObject(),
            supabaseSession
        )
        val userId = bridge.optString("userId")
        val tokenId = bridge.optString("tokenId")
        val secret = bridge.optString("secret")
        require(userId == supabaseSession.userId) {
            "Appwrite identity does not match the signed-in New Star account."
        }
        require(tokenId.isNotBlank() && secret.length >= 16) {
            "Appwrite sign-in token response is incomplete."
        }
        return Account(client(context)).createSession(userId, secret)
    }

    /**
     * Apply a short-lived JWT obtained from the authenticated server bridge.
     * This method intentionally does not persist the token.
     */
    fun applySessionJwt(context: Context, jwt: String) {
        require(jwt.length in 20..4096) { "Appwrite session token is invalid." }
        client(context).setJWT(jwt)
    }
}
