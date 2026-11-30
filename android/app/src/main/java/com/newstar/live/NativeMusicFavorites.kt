package com.newstar.live

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

internal data class NativeMusicFavorite(
    val provider: String,
    val trackId: String,
    val title: String,
    val creator: String,
    val previewUrl: String?,
    val sourceUrl: String?,
    val licenseUrl: String?,
    val licenseId: String
) {
    val key: String get() = NativeMusicFavorites.key(provider, trackId)
}

internal object NativeMusicFavorites {
    fun key(provider: String, trackId: String): String = "$provider:$trackId"

    suspend fun load(session: NativeSession): List<NativeMusicFavorite> {
        val response = NativeSupabase.get(
            "/rest/v1/music_favorites?select=provider,provider_track_id,title,creator,preview_url,source_url,license_url,license_id" +
                "&user_id=eq.${Uri.encode(session.userId)}&order=created_at.desc&limit=200",
            session
        )
        return buildList {
            for (index in 0 until response.length()) {
                val row = response.optJSONObject(index) ?: continue
                val provider = row.optString("provider")
                val trackId = row.optString("provider_track_id")
                val title = row.optString("title")
                if (provider.isBlank() || trackId.isBlank() || title.isBlank()) continue
                add(
                    NativeMusicFavorite(
                        provider = provider,
                        trackId = trackId,
                        title = title,
                        creator = row.optString("creator"),
                        previewUrl = row.optString("preview_url").takeIf { it.startsWith("https://") },
                        sourceUrl = row.optString("source_url").takeIf { it.startsWith("https://") },
                        licenseUrl = row.optString("license_url").takeIf { it.startsWith("https://") },
                        licenseId = row.optString("license_id")
                    )
                )
            }
        }
    }

    suspend fun save(
        session: NativeSession,
        provider: String,
        trackId: String,
        title: String,
        creator: String,
        previewUrl: String?,
        sourceUrl: String?,
        licenseUrl: String?,
        licenseId: String
    ) {
        require(provider.isNotBlank() && provider.length <= 80)
        require(trackId.isNotBlank() && trackId.length <= 200)
        require(title.isNotBlank() && title.length <= 240)
        val body = JSONObject()
            .put("user_id", session.userId)
            .put("provider", provider)
            .put("provider_track_id", trackId)
            .put("title", title)
            .put("creator", creator.take(180))
            .put("preview_url", previewUrl?.takeIf { it.startsWith("https://") } ?: JSONObject.NULL)
            .put("source_url", sourceUrl?.takeIf { it.startsWith("https://") } ?: JSONObject.NULL)
            .put("license_url", licenseUrl?.takeIf { it.startsWith("https://") } ?: JSONObject.NULL)
            .put("license_id", licenseId.take(40))
        NativeSupabase.upsert(
            "/rest/v1/music_favorites?on_conflict=user_id,provider,provider_track_id",
            body,
            session,
            ignoreDuplicates = true
        )
    }

    suspend fun remove(session: NativeSession, provider: String, trackId: String) {
        NativeSupabase.delete(
            "/rest/v1/music_favorites?user_id=eq.${Uri.encode(session.userId)}" +
                "&provider=eq.${Uri.encode(provider)}&provider_track_id=eq.${Uri.encode(trackId)}",
            session
        )
    }
}
