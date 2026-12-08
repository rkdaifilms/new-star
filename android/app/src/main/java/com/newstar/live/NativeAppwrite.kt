package com.newstar.live

import android.content.Context
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Native Appwrite REST + Realtime transport.
 *
 * The Android app never contains an Appwrite API key. A short-lived custom
 * session is issued only after Supabase Auth verifies the current user.
 */
internal object NativeAppwrite {
    const val ENDPOINT = "https://sgp.cloud.appwrite.io/v1"
    const val PROJECT_ID = "6b161cb9001f0ea319ad"
    const val MEDIA_BUCKET_ID = "avatars"
    const val ASSET_DATABASE_ID = "new-star-assets"
    const val ASSET_TABLE_ID = "media_assets"
    const val CHAT_TABLE_ID = "chat_messages"
    const val CHAT_RECEIPTS_TABLE_ID = "chat_read_receipts"

    private val cookieLock = Any()
    private val cookiesByHost = mutableMapOf<String, List<Cookie>>()
    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            synchronized(cookieLock) {
                val valid = cookies.filterNot { it.expiresAt < System.currentTimeMillis() }
                cookiesByHost[url.host] = valid
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(cookieLock) {
            cookiesByHost[url.host].orEmpty().filter { it.matches(url) }
        }
    }

    private val http = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    internal fun realtimeClient(): OkHttpClient = http

    private fun request(
        method: String,
        path: String,
        body: JSONObject? = null
    ): JSONObject {
        val builder = Request.Builder()
            .url("$ENDPOINT$path")
            .header("X-Appwrite-Project", PROJECT_ID)
            .header("X-Appwrite-Response-Format", "2.7.2")
            .header("Accept", "application/json")
        val requestBody = body?.toString()?.toRequestBody(jsonMediaType)
        builder.method(method, when (method) {
            "GET", "HEAD" -> null
            else -> requestBody ?: "{}".toRequestBody(jsonMediaType)
        })
        http.newCall(builder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching { JSONObject(raw).optString("message") }.getOrNull().orEmpty()
                throw IllegalStateException(
                    detail.ifBlank { "Appwrite request failed (${response.code})." }
                )
            }
            return if (raw.isBlank()) JSONObject() else JSONObject(raw)
        }
    }

    suspend fun signInWithSupabase(
        context: Context,
        supabaseSession: NativeSession
    ) = withContext(Dispatchers.IO) {
        val bridge = NativeSupabase.invokeFunction(
            "appwrite-auth-bridge",
            JSONObject(),
            supabaseSession
        )
        val userId = bridge.optString("userId")
        val secret = bridge.optString("secret")
        require(userId == supabaseSession.userId) {
            "Appwrite identity does not match the signed-in New Star account."
        }
        require(secret.length >= 16) {
            "Appwrite sign-in token response is incomplete."
        }

        // OkHttp's in-memory CookieJar stores the private a_session cookie.
        // The custom-token secret is never persisted or logged.
        request(
            "POST",
            "/account/sessions/token",
            JSONObject().put("userId", userId).put("secret", secret)
        )
        val account = request("GET", "/account")
        val accountId = account.optString("id").ifBlank { account.optString("\$id") }
        require(accountId == supabaseSession.userId) {
            "Appwrite account और New Star account अलग हैं।"
        }
    }

    suspend fun accountId(): String = withContext(Dispatchers.IO) {
        val account = request("GET", "/account")
        account.optString("id").ifBlank { account.optString("\$id") }
    }

    suspend fun listRows(
        tableId: String,
        queries: List<JSONObject>
    ): List<JSONObject> = withContext(Dispatchers.IO) {
        require(tableId.matches(Regex("[a-zA-Z0-9._-]{1,36}"))) { "Appwrite table ID अमान्य है।" }
        val base = "$ENDPOINT/tablesdb/$ASSET_DATABASE_ID/tables/$tableId/rows"
        val url = base.toHttpUrl().newBuilder().apply {
            queries.forEach { addQueryParameter("queries[]", it.toString()) }
        }.build()
        val request = Request.Builder()
            .url(url)
            .header("X-Appwrite-Project", PROJECT_ID)
            .header("X-Appwrite-Response-Format", "2.7.2")
            .header("Accept", "application/json")
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching { JSONObject(raw).optString("message") }.getOrNull().orEmpty()
                throw IllegalStateException(detail.ifBlank { "Appwrite rows request failed (${response.code})." })
            }
            val rows = JSONObject(raw).optJSONArray("rows") ?: JSONArray()
            (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
        }
    }

    fun subscribeChat(onChange: () -> Unit): AutoCloseable =
        NativeAppwriteRealtimeSubscription(onChange)
}

private class NativeAppwriteRealtimeSubscription(
    private val onChange: () -> Unit
) : AutoCloseable {
    private val closed = AtomicBoolean(false)
    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private val subscriptionId = UUID.randomUUID().toString()
    @Volatile private var socket: WebSocket? = null

    private val channels = JSONArray()
        .put("tablesdb.${NativeAppwrite.ASSET_DATABASE_ID}.tables.${NativeAppwrite.CHAT_TABLE_ID}.rows")
        .put("tablesdb.${NativeAppwrite.ASSET_DATABASE_ID}.tables.${NativeAppwrite.CHAT_RECEIPTS_TABLE_ID}.rows")

    init {
        connect()
        scheduler.scheduleAtFixedRate({
            if (!closed.get()) socket?.send("{\"type\":\"ping\"}")
        }, 20, 20, TimeUnit.SECONDS)
    }

    private fun connect() {
        if (closed.get()) return
        val project = java.net.URLEncoder.encode(NativeAppwrite.PROJECT_ID, "UTF-8")
        val url = NativeAppwrite.ENDPOINT.replaceFirst("https://", "wss://") +
            "/realtime?project=$project"
        val request = Request.Builder().url(url).build()
        socket = realtimeClient().newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (closed.get()) return
                val message = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (message.optString("type")) {
                    "connected" -> {
                        val subscription = JSONObject()
                            .put("subscriptionId", subscriptionId)
                            .put("channels", channels)
                            .put("queries", JSONArray())
                        webSocket.send(
                            JSONObject()
                                .put("type", "subscribe")
                                .put("data", JSONArray().put(subscription))
                                .toString()
                        )
                    }
                    "event" -> runCatching { onChange() }
                    "error" -> runCatching { onChange() }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!closed.get()) scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!closed.get()) scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (closed.get()) return
        runCatching {
            scheduler.schedule({ connect() }, 5, TimeUnit.SECONDS)
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        val unsubscribe = JSONObject()
            .put("type", "unsubscribe")
            .put("data", JSONArray().put(JSONObject().put("subscriptionId", subscriptionId)))
        runCatching { socket?.send(unsubscribe.toString()) }
        runCatching { socket?.close(1000, "Inbox closed") }
        scheduler.shutdownNow()
    }

    private fun realtimeClient(): OkHttpClient = NativeAppwrite.realtimeClient()
}
