package com.newstar.live

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shared, non-secret platform configuration. Cached values remain available offline.
 * The publishable Supabase key is intentionally the same public client key used by the app.
 */
object NativeRuntimeConfig {
    private const val TAG = "NewStarRemoteConfig"
    private const val PREFS = "newstar_runtime_config"
    private const val KEY_CONFIG = "config"
    private const val KEY_VERSION = "version"
    private const val SUPABASE_URL = "https://uzsusgoetrkujmofxcmb.supabase.co"
    private const val PUBLIC_KEY = "sb_publishable_Zz2hljevMsXBcK8c33UvFw_wuc2itVr"

    fun cached(context: Context): JSONObject {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CONFIG, null) ?: return JSONObject()
        return runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
    }


    /**
     * Reads a short, plain-text label from the remotely published UI config.
     * Only known UI slots are consumed by the native app; this never loads code.
     */
    fun uiText(config: JSONObject, key: String, fallback: String, maxLength: Int = 32): String {
        val ui = config.optJSONObject("ui") ?: return fallback
        val value = ui.optString(key, "").trim()
        if (value.isBlank() || value.equals("null", ignoreCase = true)) return fallback
        return value.replace(Regex("[\\u0000-\\u001F]"), "").take(maxLength).ifBlank { fallback }
    }

    suspend fun refresh(context: Context): JSONObject = withContext(Dispatchers.IO) {
        val connection = (URL("$SUPABASE_URL/rest/v1/app_runtime_config?id=eq.true&select=config,version&limit=1")
            .openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 8000
            connection.readTimeout = 10000
            connection.setRequestProperty("apikey", PUBLIC_KEY)
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Cache-Control", "no-cache")
            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IllegalStateException("Remote config HTTP $code: ${detail.take(160)}")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val rows = org.json.JSONArray(body)
            require(rows.length() > 0) { "Remote config row is missing." }
            val row = rows.getJSONObject(0)
            val version = row.optLong("version", 0L)
            val config = row.optJSONObject("config") ?: JSONObject()
            require(version > 0L) { "Remote config version is invalid." }
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val oldVersion = prefs.getLong(KEY_VERSION, 0L)
            if (version >= oldVersion) {
                prefs.edit().putString(KEY_CONFIG, config.toString())
                    .putLong(KEY_VERSION, version).apply()
                Log.i(TAG, "Applied remote config version $version")
                config
            } else {
                cached(context)
            }
        } finally {
            connection.disconnect()
        }
    }
}
