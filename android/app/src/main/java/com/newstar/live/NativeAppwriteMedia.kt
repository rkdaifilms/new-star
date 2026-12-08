package com.newstar.live

import android.content.Context
import io.appwrite.Client
import io.appwrite.ID
import io.appwrite.Permission
import io.appwrite.Role
import io.appwrite.models.InputFile
import io.appwrite.services.Account
import io.appwrite.services.Storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Appwrite media client for auxiliary profile assets.
 *
 * Supabase remains the source of truth for the creator profile and its URL.
 * Supabase Auth is exchanged for a short-lived Appwrite custom token; no Appwrite
 * API key is shipped in the Android application.
 */
internal object NativeAppwriteMedia {
    private const val ENDPOINT = "https://sgp.cloud.appwrite.io/v1"
    private const val PROJECT_ID = "6b161cb9001f0ea319ad"
    private const val BUCKET_ID = "avatars"
    private const val MAX_PROFILE_IMAGE_BYTES = 8 * 1024 * 1024

    @Volatile
    private var sharedClient: Client? = null

    private fun client(context: Context): Client {
        sharedClient?.let { return it }
        return synchronized(this) {
            sharedClient ?: Client(context.applicationContext)
                .setEndpoint(ENDPOINT)
                .setProject(PROJECT_ID)
                .also { sharedClient = it }
        }
    }

    suspend fun uploadPublicImage(
        context: Context,
        session: NativeSession,
        assetType: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): String = withContext(Dispatchers.IO) {
        require(assetType == "avatar" || assetType == "profile_cover") {
            "Profile asset type अमान्य है।"
        }
        require(bytes.size in 1..MAX_PROFILE_IMAGE_BYTES) {
            "Profile image 8 MB से छोटी होनी चाहिए।"
        }
        val normalizedMime = mimeType.substringBefore(';').trim().lowercase()
        require(normalizedMime in setOf("image/jpeg", "image/png", "image/webp", "image/avif", "image/gif", "image/heic", "image/heif")) {
            "यह image format Appwrite पर समर्थित नहीं है।"
        }
        require(fileName.matches(Regex("[A-Za-z0-9._-]{1,180}"))) {
            "Image filename अमान्य है।"
        }

        val appwrite = client(context)

        // The bridge validates the Supabase bearer token and creates a short-lived
        // Appwrite custom token for the same UUID user. The API key stays server-side.
        val token = NativeSupabase.invokeFunction(
            "appwrite-auth-bridge",
            org.json.JSONObject(),
            session
        )
        Account(appwrite).createSession(
            tokenId = token.getString("tokenId"),
            secret = token.getString("secret")
        )

        val fileId = ID.unique()
        Storage(appwrite).createFile(
            bucketId = BUCKET_ID,
            fileId = fileId,
            file = InputFile.fromBytes(bytes, fileName, normalizedMime),
            permissions = listOf(Permission.read(Role.any()))
        )

        // Public read is intentional for creator avatar/cover display in public feeds.
        // The bucket remains file-secured; this ACL is applied only to these profile images.
        "$ENDPOINT/storage/buckets/$BUCKET_ID/files/$fileId/view?project=$PROJECT_ID"
    }
}
