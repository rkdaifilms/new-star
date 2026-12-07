package com.newstar.live

import android.content.Context
import io.appwrite.Client
import io.appwrite.services.Storage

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
     * Apply a short-lived JWT obtained from the authenticated server bridge.
     * This method intentionally does not persist the token.
     */
    fun applySessionJwt(context: Context, jwt: String) {
        require(jwt.length in 20..4096) { "Appwrite session token is invalid." }
        client(context).setJWT(jwt)
    }
}
