package com.newstar.live

import android.app.Activity
import android.app.DownloadManager
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.widget.Toast
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material3.Icon
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

private const val API_BASE = "https://uzsusgoetrkujmofxcmb.supabase.co"
private const val PUBLIC_API_KEY = "sb_publishable_Zz2hljevMsXBcK8c33UvFw_wuc2itVr"

data class NativeVideo(
    val id: String, val url: String, val caption: String, val username: String,
    val category: String, val likes: Int, val views: Int, val type: String,
    val userId: String = "",
    val creatorAvatarUrl: String = "",
    val copyrightStatus: String = "clear",
    val copyrightPlaybackPolicy: String = "review",
    val copyrightStrike: Boolean = false
) {
    val hasCopyrightNotice: Boolean
        get() = copyrightStrike || copyrightStatus !in setOf("", "clear", "cleared")
}

class MainActivity : ComponentActivity() {
    private var pendingGamingSession: NativeSession? = null
    private var pendingGamingRoomId: String? = null
    private var pendingGamingWhip: String? = null
    private var pendingGamingIceServersJson: String? = null
    private var activeGamingRoomId: String? = null
    private val activeGamingRoomState = mutableStateOf<String?>(null)
    private var activeGamingSession: NativeSession? = null
    private var gamingStatusReceiver: BroadcastReceiver? = null
    private var queuedGamingSession: NativeSession? = null
    private var queuedGamingTitle: String? = null
    private var queuedGamingShareSystemAudio = false
    private var queuedGamingMetadata = JSONObject()
    private var pendingGamingShareSystemAudio = false
    private var pendingGamingCaptureWidth = 1920
    private var pendingGamingCaptureHeight = 1080
    private val oauthSession = mutableStateOf<NativeSession?>(null)
    private val notificationCreatorId = mutableStateOf<String?>(null)
    private val notificationRowId = mutableStateOf<String?>(null)
    private val notificationType = mutableStateOf<String?>(null)
    private val openGamingSignal = mutableIntStateOf(0)
    private val sharedVideoId = mutableStateOf<String?>(null)
    private val sharedLiveRoomId = mutableStateOf<String?>(null)
    private val referralId = mutableStateOf<String?>(null)
    private var referralSyncInProgress = false

    private val microphonePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val session = queuedGamingSession
        val title = queuedGamingTitle
        val shareSystemAudio = queuedGamingShareSystemAudio
        val metadata = queuedGamingMetadata
        val captureWidth = pendingGamingCaptureWidth
        val captureHeight = pendingGamingCaptureHeight
        queuedGamingSession = null
        queuedGamingTitle = null
        queuedGamingShareSystemAudio = false
        queuedGamingMetadata = JSONObject()
        if (session != null && title != null) {
            createGamingRoom(session, title, granted, shareSystemAudio, captureWidth, captureHeight, metadata)
        }
    }

    private val screenPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val session = pendingGamingSession
        val roomId = pendingGamingRoomId
        val whip = pendingGamingWhip
        val iceServersJson = pendingGamingIceServersJson
        val shareSystemAudio = pendingGamingShareSystemAudio
        val captureWidth = pendingGamingCaptureWidth
        val captureHeight = pendingGamingCaptureHeight
        pendingGamingSession = null
        pendingGamingRoomId = null
        pendingGamingWhip = null
        pendingGamingIceServersJson = null
        pendingGamingShareSystemAudio = false
        if (result.resultCode == Activity.RESULT_OK && result.data != null && session != null && roomId != null && whip != null) {
            val micGranted = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
            val intent = Intent(this, GamingStreamService::class.java).apply {
                action = GamingStreamService.START
                putExtra(GamingStreamService.RESULT_CODE, result.resultCode)
                putExtra(GamingStreamService.RESULT_DATA, result.data)
                putExtra(GamingStreamService.WHIP_URL, whip)
                putExtra(GamingStreamService.ICE_SERVERS_JSON, iceServersJson)
                putExtra(GamingStreamService.INCLUDE_MIC, micGranted)
                putExtra(GamingStreamService.INCLUDE_SYSTEM_AUDIO, shareSystemAudio && micGranted)
                putExtra(GamingStreamService.CAPTURE_WIDTH, captureWidth)
                putExtra(GamingStreamService.CAPTURE_HEIGHT, captureHeight)
            }
            ContextCompat.startForegroundService(this, intent)
        } else if (session != null && roomId != null) {
            activeGamingRoomId = roomId
            lifecycleScope.launch {
                try {
                    NativeSupabase.invokeFunction("cloudflare-live",
                        JSONObject().put("action", "stop").put("room_id", roomId), session)
                } catch (_: Exception) { }
                finally { if (activeGamingRoomId == roomId) { activeGamingRoomId = null; activeGamingSession = null } }
            }
            sendBroadcast(Intent(GamingStreamService.STATUS).setPackage(packageName)
                .putExtra("status", "error")
                .putExtra("message", "Screen sharing permission रद्द हुई; LIVE room बंद कर दिया गया।"))
            android.widget.Toast.makeText(this, "Screen sharing रद्द हुई; LIVE room बंद कर दिया गया।", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        gamingStatusReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val state = intent?.getStringExtra("status").orEmpty()
                val roomId = activeGamingRoomId ?: return
                val session = activeGamingSession ?: return
                if (state == "connected") {
                    lifecycleScope.launch {
                        try {
                            NativeSupabase.invokeFunction("cloudflare-live",
                                JSONObject().put("action", "confirm").put("room_id", roomId), session)
                        } catch (e: Exception) {
                            android.widget.Toast.makeText(this@MainActivity,
                                e.message ?: "LIVE confirm नहीं हुआ।", android.widget.Toast.LENGTH_LONG).show()
                            stopGaming(session)
                        }
                    }
                } else if (state == "error") {
                    lifecycleScope.launch {
                        try {
                            NativeSupabase.invokeFunction("cloudflare-live",
                                JSONObject().put("action", "stop").put("room_id", roomId), session)
                        } catch (_: Exception) { }
                        finally {
                            if (activeGamingRoomId == roomId) {
                                activeGamingRoomId = null
                                activeGamingRoomState.value = null
                                activeGamingSession = null
                            }
                        }
                    }
                }
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                requireNotNull(gamingStatusReceiver),
                IntentFilter(GamingStreamService.STATUS),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }.onFailure { error ->
            android.util.Log.e("NewStarStartup", "Gaming status receiver registration failed", error)
        }

        // Deep-link parsing and encrypted referral storage must never prevent the
        // primary Compose activity from being created.
        runCatching { handleNotificationIntent(intent) }
            .onFailure { android.util.Log.e("NewStarStartup", "Notification intent ignored", it) }
        runCatching { handleOAuthCallback(intent) }
            .onFailure { android.util.Log.e("NewStarStartup", "OAuth callback ignored", it) }
        runCatching { handleSharedVideoIntent(intent) }
            .onFailure { android.util.Log.e("NewStarStartup", "Shared-video intent ignored", it) }
        runCatching { handleSharedLiveRoomIntent(intent) }
            .onFailure { android.util.Log.e("NewStarStartup", "Shared LIVE intent ignored", it) }
        runCatching { handleReferralIntent(intent) }
            .onFailure { android.util.Log.e("NewStarStartup", "Referral intent ignored", it) }

        setContent {
            NewStarNativeTheme {
                NativeApp(
                    googleSession = oauthSession.value,
                    notificationCreatorId = notificationCreatorId.value,
                    notificationRowId = notificationRowId.value,
                    notificationType = notificationType.value,
                    openGamingSignal = openGamingSignal.intValue,
                    onNotificationIntentHandled = {
                        notificationCreatorId.value = null
                        notificationRowId.value = null
                        notificationType.value = null
                    },
                    sharedVideoId = sharedVideoId.value,
                    onSharedVideoIntentHandled = { sharedVideoId.value = null },
                    sharedLiveRoomId = sharedLiveRoomId.value,
                    onSharedLiveRoomIntentHandled = { sharedLiveRoomId.value = null },
                    referralId = referralId.value,
                    onGoogleSignIn = { NativeGoogleOAuth.launch(this) },
                    gamingRoomId = activeGamingRoomState.value,
                    onStartGaming = ::prepareGaming,
                    onStopGaming = ::stopGaming
                )
            }
        }
    }

    override fun onDestroy() {
        gamingStatusReceiver?.let { runCatching { unregisterReceiver(it) } }
        gamingStatusReceiver = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // A malformed external intent must not terminate the foreground app.
        runCatching { handleNotificationIntent(intent) }
            .onFailure { android.util.Log.e("NewStarIntent", "Notification intent ignored", it) }
        runCatching { handleOAuthCallback(intent) }
            .onFailure { android.util.Log.e("NewStarIntent", "OAuth callback ignored", it) }
        runCatching { handleSharedVideoIntent(intent) }
            .onFailure { android.util.Log.e("NewStarIntent", "Shared-video intent ignored", it) }
        runCatching { handleSharedLiveRoomIntent(intent) }
            .onFailure { android.util.Log.e("NewStarIntent", "Shared LIVE intent ignored", it) }
        runCatching { handleReferralIntent(intent) }
            .onFailure { android.util.Log.e("NewStarIntent", "Referral intent ignored", it) }
    }

    override fun onResume() {
        super.onResume()
        NativeSessionStore.load(this)?.let(::syncPendingReferral)
    }

    private fun syncPendingReferral(session: NativeSession) {
        if (referralSyncInProgress) return
        val referrer = NativeSessionStore.pendingReferral(this) ?: return
        referralSyncInProgress = true
        lifecycleScope.launch {
            try {
                val nowSeconds = System.currentTimeMillis() / 1000L
                val activeSession = if (session.expiresAt <= nowSeconds + 30L) {
                    NativeSupabase.refresh(this@MainActivity, session)
                } else {
                    session
                }
                NativeSupabase.post(
                    "/rest/v1/rpc/record_referral_attribution",
                    JSONObject().put("p_referrer_id", referrer),
                    activeSession
                )
                NativeSessionStore.clearPendingReferral(this@MainActivity)
                referralId.value = null
            } catch (_: Exception) {
                // Keep the encrypted referral intent. onResume retries after connectivity returns.
            } finally {
                referralSyncInProgress = false
            }
        }
    }

    private fun handleReferralIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (!uri.scheme.equals("com.newstar.live", ignoreCase = true) ||
            !uri.host.equals("referral", ignoreCase = true)) return
        val candidate = uri.getQueryParameter("ref") ?: return
        if (candidate.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))) {
            referralId.value = candidate
            NativeSessionStore.savePendingReferral(this, candidate)
        }
    }

    private fun handleSharedVideoIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        val isAppLink = uri.scheme.equals("com.newstar.live", ignoreCase = true) &&
            uri.host.equals("video", ignoreCase = true)
        if (!isAppLink) return
        val candidate = uri.getQueryParameter("video") ?: uri.lastPathSegment
        val safeId = candidate?.takeIf { it.length in 1..128 && it.matches(Regex("[A-Za-z0-9_-]+")) }
        if (safeId != null) sharedVideoId.value = safeId
    }

    private fun handleSharedLiveRoomIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        val isAppLink = uri.scheme.equals("com.newstar.live", ignoreCase = true) &&
            uri.host.equals("live", ignoreCase = true)
        if (!isAppLink) return
        val candidate = uri.getQueryParameter("room_id")
        val safeId = candidate?.takeIf {
            it.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89aAbB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}"))
        }
        if (safeId != null) sharedLiveRoomId.value = safeId
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent?.action == NativeSystemNotifications.ACTION_OPEN_GAMING) {
            openGamingSignal.intValue++
            return
        }
        if (intent?.action != NativeSystemNotifications.ACTION_OPEN_CREATOR) return
        notificationCreatorId.value = intent.getStringExtra(NativeSystemNotifications.EXTRA_CREATOR_ID)
        notificationRowId.value = intent.getStringExtra(NativeSystemNotifications.EXTRA_NOTIFICATION_ID)
        notificationType.value = intent.getStringExtra(NativeSystemNotifications.EXTRA_NOTIFICATION_TYPE)
    }

    private fun handleOAuthCallback(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "com.newstar.live" || uri.host != "auth" || uri.path != "/callback") return
        val code = uri.getQueryParameter("code") ?: return
        val state = uri.getQueryParameter("oauth_state") ?: uri.getQueryParameter("state") ?: return
        lifecycleScope.launch {
            val pending = NativeSessionStore.consumePendingOAuth(this@MainActivity)
            if (pending == null || pending.first != state) {
                android.widget.Toast.makeText(this@MainActivity, "Google Login state verification failed.", android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            try {
                val signedIn = NativeSupabase.exchangeCode(this@MainActivity, code, pending.second)
                syncPendingReferral(signedIn)
                oauthSession.value = signedIn
            } catch (e: Exception) {
                android.widget.Toast.makeText(this@MainActivity, e.message ?: "Google Login failed.", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun prepareGaming(session: NativeSession, title: String, shareSystemAudio: Boolean, captureWidth: Int, metadata: JSONObject) {
        val safeWidth = if (captureWidth >= 1920) 1920 else 1280
        val safeHeight = if (safeWidth == 1920) 1080 else 720
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            createGamingRoom(session, title, true, shareSystemAudio, safeWidth, safeHeight, metadata)
        } else {
            queuedGamingSession = session
            queuedGamingTitle = title
            queuedGamingShareSystemAudio = shareSystemAudio
            queuedGamingMetadata = JSONObject(metadata.toString())
            pendingGamingCaptureWidth = safeWidth
            pendingGamingCaptureHeight = safeHeight
            microphonePermission.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun createGamingRoom(
        session: NativeSession,
        title: String,
        micGranted: Boolean,
        shareSystemAudio: Boolean,
        captureWidth: Int = 1920,
        captureHeight: Int = 1080,
        metadata: JSONObject = JSONObject()
    ) {
        lifecycleScope.launch {
            try {
                val response = NativeSupabase.invokeFunction("cloudflare-live", JSONObject()
                    .put("action", "prepare")
                    .put("room_title", title)
                    .put("room_type", "gaming")
                    .put("seat_capacity", 4)
                    .put("room_description", metadata.optString("room_description"))
                    .put("hashtags", metadata.optString("hashtags"))
                    .put("affiliate_url", metadata.optString("affiliate_url"))
                    .put("location_name", metadata.optString("location_name"))
                    .put("visibility", metadata.optString("visibility", "public"))
                    .put("capture_width", captureWidth)
                    .put("capture_height", captureHeight), session)
                if (!response.optBoolean("ok")) throw IllegalStateException(response.optString("error", "Gaming room तैयार नहीं हुआ।"))
                val roomId = response.getString("room_id")
                pendingGamingSession = session
                pendingGamingRoomId = roomId
                pendingGamingWhip = response.getString("whip_url")
                val iceServers = NativeLiveRepository.getIceServers(session)
                pendingGamingIceServersJson = JSONArray().apply {
                    iceServers.forEach { server ->
                        put(JSONObject().put("urls", JSONArray(server.urls))
                            .put("username", server.username)
                            .put("credential", server.password))
                    }
                }.toString()
                pendingGamingShareSystemAudio = shareSystemAudio && micGranted &&
                    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q
                pendingGamingCaptureWidth = captureWidth
                pendingGamingCaptureHeight = captureHeight
                activeGamingRoomId = roomId
                activeGamingRoomState.value = roomId
                activeGamingSession = session
                if (!micGranted) {
                    android.widget.Toast.makeText(this@MainActivity, "Microphone अनुमति नहीं मिली; LIVE केवल screen video के साथ शुरू होगा।", android.widget.Toast.LENGTH_LONG).show()
                }
                val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                screenPermission.launch(manager.createScreenCaptureIntent())
            } catch (e: Exception) {
                val detail = e.message ?: "Gaming LIVE शुरू नहीं हुआ।"
                sendBroadcast(Intent(GamingStreamService.STATUS).setPackage(packageName)
                    .putExtra("status", "error").putExtra("message", detail))
                android.widget.Toast.makeText(this@MainActivity, detail, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun stopGaming(session: NativeSession) {
        val stop = Intent(this, GamingStreamService::class.java).apply { action = GamingStreamService.STOP }
        startService(stop)
        lifecycleScope.launch {
            try {
                val current = NativeSessionStore.load(this@MainActivity) ?: session
                val roomId = activeGamingRoomId ?: return@launch
            NativeSupabase.invokeFunction("cloudflare-live", JSONObject().put("action", "stop").put("room_id", roomId), current)
            activeGamingRoomId = null
            activeGamingRoomState.value = null
            activeGamingSession = null
            } catch (_: Exception) { }
        }
    }
}

@Composable
private fun NativeApp(
    googleSession: NativeSession?,
    notificationCreatorId: String?,
    notificationRowId: String?,
    notificationType: String?,
    openGamingSignal: Int,
    onNotificationIntentHandled: () -> Unit,
    sharedVideoId: String?,
    onSharedVideoIntentHandled: () -> Unit,
    sharedLiveRoomId: String?,
    onSharedLiveRoomIntentHandled: () -> Unit,
    referralId: String?,
    onGoogleSignIn: () -> Unit,
    gamingRoomId: String?,
    onStartGaming: (NativeSession, String, Boolean, Int, JSONObject) -> Unit,
    onStopGaming: (NativeSession) -> Unit
) {
    val context = LocalContext.current
    var session by remember { mutableStateOf<NativeSession?>(null) }
    var checkingSession by remember { mutableStateOf(true) }
    // Prevent a slow saved-session restore from overwriting a newer OAuth login.
    var oauthSessionApplied by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf("Home") }
    var selectedCreatorId by remember { mutableStateOf<String?>(null) }
    var selectedSharedVideoId by remember { mutableStateOf<String?>(null) }
    var selectedLiveRoomId by remember { mutableStateOf<String?>(null) }
    var selectedOfflineVideo by remember { mutableStateOf<NativeVideo?>(null) }
    var inboxTargetId by remember { mutableStateOf<String?>(null) }
    var inboxTargetRequestId by remember { mutableIntStateOf(0) }
    var aiInitialPrompt by remember { mutableStateOf("") }
    var lastForegroundNotificationId by remember(session?.userId) { mutableStateOf<String?>(null) }
    var notificationBaselineReady by remember(session?.userId) { mutableStateOf(false) }
    var notificationCheckInProgress by remember(session?.userId) { mutableStateOf(false) }
    var notificationRefreshQueued by remember(session?.userId) { mutableStateOf(false) }
    var notificationRefreshCounter by remember(session?.userId) { mutableIntStateOf(0) }
    var notificationRealtimeStatus by remember(session?.userId) { mutableStateOf("Realtime connecting…") }
    var liveInviteAlertRefreshBusy by remember(session?.userId) { mutableStateOf(false) }
    var liveInviteAlertRefreshQueued by remember(session?.userId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Keep an in-app navigation history so Android Back always returns one
    // screen at a time. At Home, consume Back instead of closing the activity.
    val pageHistory = remember { mutableStateListOf<String>() }
    fun navigateTo(destination: String) {
        if (destination != page) {
            if (page == "Live" && destination != "Live") selectedLiveRoomId = null
            pageHistory.add(page)
            page = destination
        }
    }
    fun navigateBack() {
        if (page == "Live") selectedLiveRoomId = null
        if (pageHistory.isNotEmpty()) {
            page = pageHistory.removeAt(pageHistory.lastIndex)
        } else if (page != "Home") {
            page = "Home"
        }
    }
    fun resetToHome() {
        pageHistory.clear()
        page = "Home"
    }
    BackHandler(enabled = true) {
        navigateBack()
    }
    var runtimeConfig by remember { mutableStateOf(NativeRuntimeConfig.cached(context)) }
    var blockedFeaturePage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(page, runtimeConfig.toString()) {
        val requiredFeature = NativeRuntimeFeaturePolicy.featureForPage(page)
        if (requiredFeature != null && page !in setOf("Upload", "Live", "Gaming", "Profile") && !NativeRuntimeFeaturePolicy.isEnabled(runtimeConfig, requiredFeature)) {
            blockedFeaturePage = page
            navigateTo("Feature Disabled")
        } else if (page != "Feature Disabled") {
            blockedFeaturePage = null
        }
    }

    LaunchedEffect(Unit) {
        try {
            runtimeConfig = NativeRuntimeConfig.refresh(context)
        } catch (error: Exception) {
            android.util.Log.w("NewStarRemoteConfig", "Using cached runtime config", error)
        }
        while (true) {
            delay(60 * 1000L)
            try {
                runtimeConfig = NativeRuntimeConfig.refresh(context)
            } catch (error: Exception) {
                android.util.Log.w("NewStarRemoteConfig", "Remote config refresh deferred", error)
            }
        }
    }

    DisposableEffect(context) {
        runCatching { NativeSystemNotifications.createChannel(context) }
            .onFailure { android.util.Log.e("NewStarStartup", "Notification channel setup failed", it) }
        onDispose { }
    }

    LaunchedEffect(session?.userId) {
        val current = session
        try {
            if (current == null) {
                NativeBackgroundNotificationWork.cancel(context)
            } else {
                NativeBackgroundNotificationWork.schedule(context, current.userId)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.e("NewStarStartup", "Background notification scheduling failed", error)
        }
    }

    LaunchedEffect(session?.userId) {
        val current = session ?: return@LaunchedEffect
        notificationBaselineReady = false
        lastForegroundNotificationId = null
        try {
            // Restore the latest account notification switches before subscribing.
            // If offline, the last saved local preferences continue to apply.
            runCatching { NativeNotificationPreferences.synchronize(context, current) }
            val latest = NativeSupabase.get(
                "/rest/v1/notifications?select=id&user_id=eq.${Uri.encode(current.userId)}&order=created_at.desc&limit=1",
                current
            )
            lastForegroundNotificationId = latest.optJSONObject(0)?.optString("id")
            notificationBaselineReady = true
        } catch (_: Exception) {
            notificationBaselineReady = false
        }
    }

    DisposableEffect(session?.userId, session?.accessToken) {
        val current = session
        if (current == null) {
            onDispose { }
        } else {
            val observer = NativeRealtimeMessages(
                accessToken = current.accessToken,
                userId = current.userId,
                onChange = {
                    scope.launch {
                        if (!notificationBaselineReady) return@launch
                        if (notificationCheckInProgress) {
                            notificationRefreshQueued = true
                            return@launch
                        }
                        notificationCheckInProgress = true
                        try {
                            do {
                                notificationRefreshQueued = false
                                val rows = NativeSupabase.get(
                                    "/rest/v1/notifications?select=id,user_id,actor_id,type,message,is_read,created_at&user_id=eq.${Uri.encode(current.userId)}&order=created_at.desc&limit=100",
                                    current
                                )
                                val newestFirst = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
                                val newNotifications = NativeNotificationDelta.newlyInserted(
                                    newestFirst,
                                    lastForegroundNotificationId.orEmpty()
                                ) { it.optString("id") }
                                newestFirst.firstOrNull()?.optString("id")
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { lastForegroundNotificationId = it }

                                if (newNotifications.isNotEmpty()) {
                                    notificationRefreshCounter += newNotifications.size
                                    val unread = newNotifications
                                        .filterNot { it.optBoolean("is_read", false) }
                                        .filter { NativeNotificationPreferences.isEnabled(context, it) }
                                    if (unread.isNotEmpty() && NativeSystemNotifications.hasPermission(context)) {
                                        val actorIds = unread.map { it.optString("actor_id") }
                                            .filter { it.isNotBlank() && it != current.userId }
                                            .distinct()
                                        val profilesById = if (actorIds.isEmpty()) {
                                            emptyMap()
                                        } else {
                                            runCatching {
                                                val ids = Uri.encode("(${actorIds.joinToString(",")})")
                                                val profiles = NativeSupabase.get(
                                                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name&user_id=in.$ids",
                                                    current
                                                )
                                                (0 until profiles.length()).mapNotNull { profiles.optJSONObject(it) }
                                                    .associateBy { it.optString("user_id") }
                                            }.getOrDefault(emptyMap())
                                        }
                                        unread.forEach { notification ->
                                            val actorId = notification.optString("actor_id")
                                            val profile = profilesById[actorId]
                                            val actorName = profile?.optString("full_name").orEmpty()
                                                .ifBlank { profile?.optString("username").orEmpty() }
                                            NativeSystemNotifications.show(context, notification, actorName)
                                        }
                                    }
                                }
                            } while (notificationRefreshQueued)
                        } catch (_: Exception) {
                            notificationRealtimeStatus = "Realtime notification refresh failed"
                        } finally {
                            notificationCheckInProgress = false
                        }
                    }
                },
                onStatus = { status -> scope.launch { notificationRealtimeStatus = status } },
                includeLiveInvites = true,
                onLiveInvite = {
                    scope.launch {
                        if (liveInviteAlertRefreshBusy) {
                            liveInviteAlertRefreshQueued = true
                            return@launch
                        }
                        liveInviteAlertRefreshBusy = true
                        try {
                            do {
                                liveInviteAlertRefreshQueued = false
                                val invitations = NativeLiveRepository.listInvitations(current)
                                val preferences = context.getSharedPreferences(
                                    "newstar_live_invite_alerts",
                                    Context.MODE_PRIVATE
                                )
                                val key = "seen_${current.userId}"
                                val seen = NativeLiveInviteAlertPolicy.decode(preferences.getString(key, null))
                                val freshIds = NativeLiveInviteAlertPolicy.unseenIds(
                                    invitations.map { it.optString("id") },
                                    seen
                                )
                                invitations.filter { it.optString("id") in freshIds }
                                    .forEach { NativeSystemNotifications.showLiveInvite(context, it) }
                                val updated = NativeLiveInviteAlertPolicy.mergeSeenIds(
                                    seen,
                                    invitations.map { it.optString("id") }
                                )
                                preferences.edit()
                                    .putString(key, NativeLiveInviteAlertPolicy.encode(updated))
                                    .apply()
                            } while (liveInviteAlertRefreshQueued)
                        } catch (error: Exception) {
                            notificationRealtimeStatus = error.message
                                ?: "LIVE invitation alert refresh failed"
                        } finally {
                            liveInviteAlertRefreshBusy = false
                        }
                    }
                }
            )
            observer.connect()
            onDispose { observer.close() }
        }
    }

    LaunchedEffect(Unit) {
        try {
            val restored = NativeSupabase.validSession(context)
            if (!oauthSessionApplied) session = restored
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.e("NewStarStartup", "Saved session restore failed; continuing signed out", error)
            if (!oauthSessionApplied) session = null
        } finally {
            checkingSession = false
        }
    }
    LaunchedEffect(googleSession) {
        if (googleSession != null) {
            oauthSessionApplied = true
            session = googleSession
            if (page != "Shared Video") resetToHome()
        }
    }
    // Create the creator profile after login/session restore without blocking Home.
    // Profile creation failures are logged and retried when the creator opens Profile.
    LaunchedEffect(session?.userId) {
        val current = session ?: return@LaunchedEffect
        try {
            NativeSupabase.ensureCreatorProfile(current)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.e("NewStarProfile", "Creator profile bootstrap deferred", error)
        }
    }

    LaunchedEffect(openGamingSignal, session?.userId) {
        if (openGamingSignal > 0 && session != null) navigateTo("Gaming")
    }
    LaunchedEffect(sharedVideoId) {
        val incomingId = sharedVideoId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        selectedSharedVideoId = incomingId
        navigateTo("Shared Video")
        onSharedVideoIntentHandled()
    }
    LaunchedEffect(sharedLiveRoomId, session?.userId) {
        val incomingId = sharedLiveRoomId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        selectedLiveRoomId = incomingId
        if (session != null) {
            navigateTo("Live")
            onSharedLiveRoomIntentHandled()
        }
    }
    LaunchedEffect(notificationCreatorId, notificationRowId, notificationType, session?.userId) {
        val current = session
        val creatorId = notificationCreatorId
        val rowId = notificationRowId
        val type = notificationType
        if (current != null && (!creatorId.isNullOrBlank() || !rowId.isNullOrBlank())) {
            if (!rowId.isNullOrBlank()) {
                try {
                    NativeSupabase.patch(
                        "/rest/v1/notifications?id=eq.${Uri.encode(rowId)}&user_id=eq.${Uri.encode(current.userId)}",
                        JSONObject().put("is_read", true),
                        current
                    )
                    notificationRefreshCounter++
                } catch (_: Exception) {
                }
            }
            val isSupportNotice = type?.startsWith("support_") == true ||
                type?.startsWith("content_report_") == true || type == "moderation_warning"
            val category = NativeNotificationPreferences.category(type, null)
            if (isSupportNotice) {
                navigateTo("Help Center")
            } else if (category == NativeNotificationCategory.MESSAGE && !creatorId.isNullOrBlank()) {
                inboxTargetId = creatorId
                inboxTargetRequestId++
                navigateTo("Inbox")
            } else if (!creatorId.isNullOrBlank()) {
                selectedCreatorId = creatorId
                navigateTo("Creator")
            } else {
                navigateTo("Notifications")
            }
            onNotificationIntentHandled()
        }
    }
    LaunchedEffect(session?.refreshToken) {
        while (session != null) {
            delay(60_000)
            val refreshed = NativeSupabase.validSession(context)
            if (refreshed == null) {
                NativeSessionStore.clear(context)
                session = null
                resetToHome()
                break
            }
            session = refreshed
        }
    }

    if (checkingSession) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (page == "Offline Playback" && selectedOfflineVideo != null) {
        Column(Modifier.fillMaxSize()) {
            TextButton(onClick = { selectedOfflineVideo = null; navigateBack() }) {
                Text("← Offline Library")
            }
            NativeVideoCard(
                video = selectedOfflineVideo!!,
                session = session,
                isActive = true,
                immersive = true
            )
        }
    } else if (page == "Shared Video" && !selectedSharedVideoId.isNullOrBlank()) {
        NativeSharedVideoScreen(
            videoId = selectedSharedVideoId!!,
            session = session,
            onBack = { selectedSharedVideoId = null; navigateBack() },
            onOpenCreator = { creatorId -> selectedCreatorId = creatorId; navigateTo("Creator") }
        )
    } else if (page == "Home") {
        NativeHome(
            session = session,
            onOpenCreator = { selectedCreatorId = it; navigateTo("Creator") },
            onAskAi = { prompt -> aiInitialPrompt = prompt; navigateTo("Creator AI") },
            onNavigate = { navigateTo(it) },
            runtimeConfig = runtimeConfig
        )
    } else if (session == null) {
        NativeAuthScreen(onSignedIn = { session = it; resetToHome() }, onGoogleSignIn = onGoogleSignIn, referrerId = referralId)
    } else if (page == "Feature Disabled") {
        NativeFeatureDisabledScreen(
            featureName = NativeRuntimeFeaturePolicy.displayName(blockedFeaturePage.orEmpty()),
            onBack = { blockedFeaturePage = null; navigateBack() }
        )
    } else {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.Start) {
                TextButton(onClick = { navigateBack() }) { Text("← Back") }
                Spacer(Modifier.weight(1f))
                Text(page, modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold)
            }
            when (page) {
                "Settings" -> NativeSettingsScreen(
                    session = session!!,
                    onOpenProviderDiagnostics = { navigateTo("Provider Diagnostics") },
                    onOpenDeveloperReports = { navigateTo("Developer Reports") },
                    onOpenHelpCenter = { navigateTo("Help Center") },
                    onOpenMonetization = { navigateTo("Monetization") },
                    onOpenCampaigns = { navigateTo("Campaigns") },
                    onOpenPrivacyPolicy = { navigateTo("Privacy") },
                    onOpenCreatorAi = { aiInitialPrompt = ""; navigateTo("Creator AI") },
                    onLogout = {
                        val current = session
                        if (current != null) scope.launch {
                            try { NativeSupabase.deleteSession(context, current) }
                            finally { session = null; resetToHome() }
                        }
                    },
                    onLogoutAll = {
                        val current = session
                        if (current != null) scope.launch {
                            try { NativeSupabase.deleteAllSessions(context, current) }
                            finally { session = null; resetToHome() }
                        }
                    }
                )
                "Provider Diagnostics" -> NativeProviderDiagnosticsScreen(session!!)
                "Developer Reports" -> NativeDeveloperReportsScreen(
                    session = session!!,
                    onBack = { navigateBack() }
                )
                "Upload" -> NativeUploadScreen(session!!)
                "Inbox" -> NativeInboxScreen(session!!, inboxTargetId, inboxTargetRequestId) { creatorId -> selectedCreatorId = creatorId; navigateTo("Creator") }
                "Notifications" -> NativeNotificationsScreen(
                    session!!,
                    notificationRefreshCounter,
                    notificationRealtimeStatus
                ) { notification ->
                    val creatorId = notification.optString("actor_id")
                    val type = notification.optString("type")
                    val isSupportNotice = type.startsWith("support_") ||
                        type.startsWith("content_report_") || type == "moderation_warning"
                    val category = NativeNotificationPreferences.category(
                        type,
                        notification.optString("message")
                    )
                    if (isSupportNotice) {
                        navigateTo("Help Center")
                    } else if (category == NativeNotificationCategory.MESSAGE && creatorId.isNotBlank()) {
                        inboxTargetId = creatorId
                        inboxTargetRequestId++
                        navigateTo("Inbox")
                    } else if (creatorId.isNotBlank() && creatorId != session!!.userId) {
                        selectedCreatorId = creatorId
                        navigateTo("Creator")
                    }
                }
                "Wallet" -> NativeWalletScreen(session!!)
                "Offline Library" -> NativeOfflineLibraryScreen { videoId, mediaUri ->
                    selectedOfflineVideo = NativeVideo(
                        id = videoId,
                        url = mediaUri,
                        caption = "Offline video",
                        username = "Saved video",
                        category = "",
                        likes = 0,
                        views = 0,
                        type = "long"
                    )
                    navigateTo("Offline Playback")
                }
                "Monetization" -> NativeMonetizationScreen(
                    session = session!!,
                    onOpenWallet = { navigateTo("Wallet") },
                    onOpenFanSupport = { navigateTo("Fan Support") },
                    onOpenPromoteVideo = { navigateTo("Promote Video") }
                )
                "Fan Support" -> NativeFanSupportScreen(session!!) { creatorId -> selectedCreatorId = creatorId; navigateTo("Creator") }
                "Campaigns" -> NativeCampaignScreen(session!!)
                "Promote Video" -> NativeVideoPromotionScreen(session!!)
                "About" -> NativeInfoScreen("About")
                "Contact" -> NativeInfoScreen("Contact")
                "Terms" -> NativeInfoScreen("Terms")
                "Privacy" -> NativeInfoScreen("Privacy")
                "Creator AI" -> NativeCreatorAiScreen(session!!, initialPrompt = aiInitialPrompt)
                "Help Center" -> NativeHelpCenterScreen(session!!)
                "Live" -> NativeLiveDiscoveryScreen(session!!, selectedLiveRoomId) { navigateTo("Wallet") }
                "Gaming" -> NativeGamingScreen(
                    session = session!!,
                    roomId = gamingRoomId,
                    onStart = { title, shareAudio, captureWidth, metadata -> onStartGaming(session!!, title, shareAudio, captureWidth, metadata) },
                    onStop = { onStopGaming(session!!) },
                    onBack = { navigateBack() }
                )
                "Creator" -> selectedCreatorId?.let { creatorId ->
                    NativePublicCreatorScreen(creatorId, session!!) {
                        inboxTargetId = creatorId
                        navigateTo("Inbox")
                    }
                }
                "Profile" -> NativeProfileScreen(
                    session = session!!,
                    onOpenSettings = { navigateTo("Settings") },
                    onNavigate = { destination -> navigateTo(destination) },
                    onLogout = {
                        val current = session
                        if (current != null) scope.launch {
                            try { NativeSupabase.deleteSession(context, current) }
                            finally { session = null; resetToHome() }
                        }
                    }
                )
                else -> NativeHome(
                    session = session,
                    onOpenCreator = { selectedCreatorId = it; navigateTo("Creator") },
                    onAskAi = { prompt -> aiInitialPrompt = prompt; navigateTo("Creator AI") },
                    onNavigate = { navigateTo(it) },
                    runtimeConfig = runtimeConfig
                )
            }
        }
    }
    NativeRuntimeConfigBanner(runtimeConfig)
}

@Composable
private fun NativeFeatureDisabledScreen(featureName: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
    ) {
        Text("यह सुविधा अभी उपलब्ध नहीं है", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("$featureName को Developer ने फिलहाल बंद रखा है।", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onBack) { Text("Home पर वापस जाएँ") }
    }
}

@Composable
private fun NativeRuntimeConfigBanner(config: JSONObject) {
    val enabled = config.optBoolean("announcement_enabled", false)
    val message = config.optString("announcement").trim()
        .ifBlank { config.optString("announcement_text").trim() }
    if (!enabled || message.isBlank()) return
    Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Text(
                text = message.take(240),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun NativeLiveDiscoveryScreen(session: NativeSession, focusedRoomId: String? = null, onOpenWallet: () -> Unit = {}) {
    var rooms by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    var creatorProfiles by remember { mutableStateOf<Map<String, JSONObject>>(emptyMap()) }
    var followingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var followRequestPendingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var followBusyIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(session.userId) {
        try {
            val followed = NativeSupabase.get(
                "/rest/v1/followers?select=following_id&follower_id=eq.${Uri.encode(session.userId)}&limit=1000",
                session
            )
            followingIds = (0 until followed.length()).mapNotNull { index ->
                followed.optJSONObject(index)?.optString("following_id")?.takeIf { it.isNotBlank() }
            }.toSet()
        } catch (_: Exception) { }
    }

    LaunchedEffect(session.userId) {
        while (true) {
            delay(20_000)
            refresh++
        }
    }

    LaunchedEffect(session.userId, refresh) {
        loading = true
        error = ""
        try {
            val loaded = if (focusedRoomId.isNullOrBlank()) {
                val rows = NativeLiveRepository.getDiscoveryRooms(session, 50)
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            } else {
                val roomFocusFilter = "&id=eq.${Uri.encode(focusedRoomId.orEmpty())}"
                val rows = NativeSupabase.get(
                    "/rest/v1/live_rooms?select=id,creator_id,room_title,room_description,hashtags,affiliate_url,location_name,visibility,capture_width,capture_height,stream_playback_url,viewer_count,room_type,started_at&is_live=eq.true&visibility=eq.public$roomFocusFilter&limit=1",
                    session
                )
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            }
            rooms = loaded
            val creatorIds = loaded.map { it.optString("creator_id") }.filter { it.isNotBlank() }.distinct()
            creatorProfiles = if (creatorIds.isEmpty()) emptyMap() else {
                val ids = Uri.encode("(${creatorIds.joinToString(",")})")
                val profiles = NativeSupabase.get(
                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url,is_private&user_id=in.$ids",
                    session
                )
                (0 until profiles.length()).mapNotNull { profiles.optJSONObject(it) }
                    .associateBy { it.optString("user_id") }
            }
            val privateCreatorIds = creatorProfiles.values
                .filter { it.optBoolean("is_private") }
                .map { it.optString("user_id") }
                .filter { it.isNotBlank() && it !in followingIds }
            followRequestPendingIds = if (privateCreatorIds.isEmpty()) emptySet() else {
                val targetIds = Uri.encode("(${privateCreatorIds.joinToString(",")})")
                val pending = NativeSupabase.get(
                    "/rest/v1/follow_requests?select=target_user_id&requester_id=eq.${Uri.encode(session.userId)}&status=eq.pending&target_user_id=in.$targetIds",
                    session
                )
                (0 until pending.length()).mapNotNull { pending.optJSONObject(it)?.optString("target_user_id") }
                    .filter { it.isNotBlank() }.toSet()
            }
        } catch (e: Exception) {
            error = e.message ?: "Live rooms लोड नहीं हुए।"
        } finally { loading = false }
    }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        NativeLiveHostControls(session)
        NativeLiveInvitations(session)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("LIVE Now", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = { refresh++ }, enabled = !loading) { Text("Refresh") }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        if (!loading && rooms.isEmpty() && error.isBlank()) {
            Text(
                if (focusedRoomId.isNullOrBlank()) "अभी कोई Creator Live नहीं है।"
                else "यह LIVE Room अब active नहीं है या link expire हो गया है।",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items = rooms, key = { it.optString("id") }) { room ->
                val roomId = room.optString("id")
                LaunchedEffect(roomId, session.userId) {
                    if (roomId.isNotBlank()) {
                        runCatching {
                            NativeLiveRepository.recordDiscoveryEvent(roomId, "impression", session)
                        }
                    }
                }
                val playback = room.optString("stream_playback_url")
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(room.optString("room_title").ifBlank { "New Star Live" },
                            style = MaterialTheme.typography.titleLarge)
                        val creator = creatorProfiles[room.optString("creator_id")]
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            AsyncImage(
                                model = creator?.optString("avatar_url")?.takeIf { it.startsWith("https://") },
                                contentDescription = "LIVE creator avatar",
                                modifier = Modifier.size(34.dp).clip(CircleShape)
                            )
                            Column(Modifier.padding(start = 8.dp)) {
                                Text(creator?.optString("full_name").orEmpty().ifBlank {
                                    creator?.optString("username").orEmpty().ifBlank { "New Star Creator" }
                                })
                                Text("@${creator?.optString("username").orEmpty()} · ${room.optInt("viewer_count")} viewers",
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        val creatorId = room.optString("creator_id")
                        if (creatorId.isNotBlank() && creatorId != session.userId) {
                            val isFollowing = creatorId in followingIds
                            OutlinedButton(
                                enabled = creatorId !in followBusyIds,
                                onClick = {
                                    followBusyIds = followBusyIds + creatorId
                                    val wasFollowing = isFollowing
                                    scope.launch {
                                        try {
                                            if (wasFollowing) {
                                                NativeSupabase.delete(
                                                    "/rest/v1/followers?follower_id=eq.${Uri.encode(session.userId)}&following_id=eq.${Uri.encode(creatorId)}",
                                                    session
                                                )
                                                followingIds = followingIds - creatorId
                                            } else {
                                                val creator = creatorProfiles[creatorId]
                                                if (creator?.optBoolean("is_private") == true) {
                                                    if (creatorId !in followRequestPendingIds) {
                                                        NativeSupabase.post(
                                                            "/rest/v1/follow_requests",
                                                            JSONObject().put("requester_id", session.userId)
                                                                .put("target_user_id", creatorId)
                                                                .put("status", "pending"),
                                                            session
                                                        )
                                                        followRequestPendingIds = followRequestPendingIds + creatorId
                                                    }
                                                } else {
                                                    NativeSupabase.post(
                                                        "/rest/v1/followers",
                                                        JSONObject().put("follower_id", session.userId)
                                                            .put("following_id", creatorId),
                                                        session
                                                    )
                                                    followingIds = followingIds + creatorId
                                                    runCatching {
                                                        NativeLiveRepository.recordDiscoveryEvent(
                                                            roomId, "follow", session
                                                        )
                                                    }
                                                }
                                            }
                                        } catch (e: Exception) {
                                            error = e.message ?: "Follow update नहीं हुआ।"
                                        } finally {
                                            followBusyIds = followBusyIds - creatorId
                                        }
                                    }
                                }
                            ) {
                                Text(
                                    when {
                                        creatorId in followBusyIds -> "Please wait…"
                                        isFollowing -> "Following"
                                        creatorProfiles[creatorId]?.optBoolean("is_private") == true &&
                                            creatorId in followRequestPendingIds -> "Requested"
                                        creatorProfiles[creatorId]?.optBoolean("is_private") == true -> "Request Follow"
                                        else -> "Follow"
                                    }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        runCatching {
                                            NativeLiveRepository.recordDiscoveryEvent(roomId, "hide", session)
                                        }
                                        rooms = rooms.filterNot { it.optString("id") == roomId }
                                    }
                                }
                            ) { Text("Not interested") }
                        }
                        NativeWhepLiveViewer(playback, session)
                        NativeLiveSfuViewer(session, room.optString("id"))
                        NativeLiveGuestControls(session, room.optString("id"), room.optString("creator_id") == session.userId)
                        NativeLiveRoomChat(session, room.optString("id"), room.optString("room_title", "New Star LIVE"), room.optString("room_type", "live"), room.optString("creator_id") == session.userId, onOpenWallet)
                    }
                }
            }
        }
    }
}

@Composable
private fun NativeLiveInvitations(session: NativeSession) {
    var invitations by remember(session.userId) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var notice by remember(session.userId) { mutableStateOf("") }
    var busyId by remember(session.userId) { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    var realtimeStatus by remember(session.userId) { mutableStateOf("LIVE invitation Realtime connecting…") }
    var refreshBusy by remember(session.userId) { mutableStateOf(false) }

    suspend fun refreshInvites() {
        invitations = NativeLiveRepository.listInvitations(session)
    }

    LaunchedEffect(session.userId) {
        refreshBusy = true
        try {
            refreshInvites()
            notice = ""
        } catch (e: Exception) {
            notice = e.message ?: "Invitations load नहीं हुए।"
        } finally {
            refreshBusy = false
        }
    }

    DisposableEffect(session.userId, session.accessToken) {
        val observer = NativeRealtimeMessages(
            accessToken = session.accessToken,
            userId = session.userId,
            includeLiveInvites = true,
            onChange = {
                scope.launch {
                    try {
                        refreshInvites()
                        notice = ""
                    } catch (e: Exception) {
                        notice = e.message ?: "LIVE invitations refresh नहीं हुईं।"
                    }
                }
            },
            onStatus = { status -> realtimeStatus = status }
        )
        observer.connect()
        onDispose { observer.close() }
    }

    LaunchedEffect(session.userId) {
        while (true) {
            delay(30_000)
            try {
                refreshInvites()
                if (notice.isNotBlank()) notice = ""
            } catch (e: Exception) {
                notice = e.message ?: "Invitations load नहीं हुए।"
            }
        }
    }

    Card(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("LIVE Invitations", style = MaterialTheme.typography.titleMedium)
                    TextButton(
                        enabled = !refreshBusy,
                        onClick = {
                            refreshBusy = true
                            scope.launch {
                                try {
                                    refreshInvites()
                                    notice = ""
                                } catch (e: Exception) {
                                    notice = e.message ?: "Invitations refresh नहीं हुईं।"
                                } finally {
                                    refreshBusy = false
                                }
                            }
                        }
                    ) { Text(if (refreshBusy) "Loading…" else "Refresh") }
                }
                Text(realtimeStatus, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                invitations.forEach { invite ->
                    val id = invite.optString("id")
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AsyncImage(
                            model = invite.optString("inviter_avatar_url").takeIf { it.startsWith("https://") },
                            contentDescription = "Inviting creator avatar",
                            modifier = Modifier.size(42.dp).clip(CircleShape)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                invite.optString("inviter_name").ifBlank { "New Star Creator" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            val inviterUsername = invite.optString("inviter_username")
                            if (inviterUsername.isNotBlank()) {
                                Text("@$inviterUsername", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                "Invited you to ${invite.optString("room_title").ifBlank { "New Star Live" }}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = busyId.isBlank(), onClick = {
                            busyId = id
                            scope.launch {
                                try {
                                    NativeLiveRepository.respondToInvitation(id, accept = true, session = session)
                                    notice = "Invitation accepted. Host से seat admit करवाएँ।"
                                    refreshInvites()
                                } catch (e: Exception) { notice = e.message ?: "Accept failed" }
                                finally { busyId = "" }
                            }
                        }) { Text(if (busyId == id) "Please wait…" else "Accept") }
                        OutlinedButton(enabled = busyId.isBlank(), onClick = {
                            busyId = id
                            scope.launch {
                                try {
                                    NativeLiveRepository.respondToInvitation(id, accept = false, session = session)
                                    notice = "Invitation declined."
                                    refreshInvites()
                                } catch (e: Exception) { notice = e.message ?: "Decline failed" }
                                finally { busyId = "" }
                            }
                        }) { Text("Decline") }
                    }
                }
                if (invitations.isEmpty() && notice.isBlank()) {
                    Text("अभी कोई pending LIVE invitation नहीं है।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (notice.isNotBlank()) Text(notice, style = MaterialTheme.typography.bodySmall)
            }
        }
}

@Composable
private fun NativeLiveGuestControls(session: NativeSession, roomId: String, isHost: Boolean) {
    var participants by remember(roomId) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var creatorQuery by remember(roomId) { mutableStateOf("") }
    var creatorResults by remember(roomId) { mutableStateOf<List<NativeLiveCreator>>(emptyList()) }
    var searchingCreators by remember(roomId) { mutableStateOf(false) }
    var busy by remember(roomId) { mutableStateOf(false) }
    var notice by remember(roomId) { mutableStateOf("") }
    var guestPublisher by remember(roomId) { mutableStateOf<NativeLivePublisher?>(null) }
    var guestMicEnabled by remember(roomId) { mutableStateOf(false) }
    var guestCameraEnabled by remember(roomId) { mutableStateOf(true) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentGuestPublisher by rememberUpdatedState(guestPublisher)
    val currentGuestParticipant = participants.firstOrNull { it.optString("user_id") == session.userId }
    val currentGuestMicAllowed = currentGuestParticipant?.optBoolean("microphone_allowed", true) == true
    val guestPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val cameraGranted = permissions[android.Manifest.permission.CAMERA] == true ||
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val micGranted = currentGuestMicAllowed && (
            permissions[android.Manifest.permission.RECORD_AUDIO] == true ||
                androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        )
        if (!cameraGranted) {
            notice = "Guest camera शुरू करने के लिए Android Camera permission आवश्यक है।"
        } else {
            scope.launch {
                busy = true
                var created: NativeLivePublisher? = null
                try {
                    val iceServers = NativeLiveRepository.getIceServers(session)
                    val active = NativeSfuPublisher.start(context, roomId, session, micGranted, iceServers = iceServers)
                    created = active
                    guestPublisher = active
                    guestMicEnabled = micGranted
                    guestCameraEnabled = true
                    notice = if (micGranted) "आपका camera और microphone LIVE room में publish हो रहा है।"
                        else "आपका camera LIVE room में publish हो रहा है। Microphone permission उपलब्ध नहीं है।"
                } catch (e: Exception) {
                    runCatching { created?.stop() }
                    notice = e.message ?: "Guest media publishing शुरू नहीं हुआ।"
                } finally {
                    busy = false
                }
            }
        }
    }

    androidx.compose.runtime.LaunchedEffect(roomId, guestPublisher) {
        if (guestPublisher != null) {
            while (guestPublisher != null) {
                delay(3_000)
                try {
                    val fresh = NativeLiveRepository.listParticipants(roomId, session)
                    val mineNow = fresh.firstOrNull { it.optString("user_id") == session.userId }
                    if (mineNow == null || mineNow.optString("status") != "admitted" ||
                        !mineNow.optBoolean("camera_allowed", true)) {
                        guestPublisher?.stop()
                        guestPublisher = null
                        notice = "Host ने guest camera permission हटाई या seat बंद हुई; publishing रोक दी गई।"
                        break
                    }
                    if (!mineNow.optBoolean("microphone_allowed", true)) {
                        guestPublisher?.setMicrophoneEnabled(false)
                        guestMicEnabled = false
                    }
                } catch (_: Exception) {
                    // Keep an established media session during a transient status request failure.
                }
            }
        }
    }

    androidx.compose.runtime.DisposableEffect(roomId) {
        onDispose {
            val active = currentGuestPublisher
            if (active != null) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
                    runCatching { active.stop() }
                }
            }
        }
    }

    suspend fun reloadParticipants() {
        val current = NativeLiveRepository.listParticipants(roomId, session)
        val moderator = current.any {
            it.optString("user_id") == session.userId &&
                it.optString("role") == "moderator" && it.optString("status") == "admitted"
        }
        participants = if (isHost || moderator) {
            val managed = NativeLiveRepository.listMembers(roomId, session)
            val rows = managed.optJSONArray("members") ?: JSONArray()
            (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
        } else current
    }

    LaunchedEffect(roomId) {
        while (true) {
            try { reloadParticipants() } catch (e: Exception) { notice = e.message ?: "Guest list लोड नहीं हुई।" }
            delay(5_000)
        }
    }

    val isModerator = participants.any {
        it.optString("user_id") == session.userId &&
            it.optString("role") == "moderator" && it.optString("status") == "admitted"
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Guest seats", style = MaterialTheme.typography.titleMedium)
        if (!isHost && !isModerator) {
            OutlinedButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        val response = NativeLiveRepository.requestSeat(roomId, session)
                        val requested = response.optJSONObject("participant")
                        if (requested != null) participants = listOf(requested)
                        notice = "Seat request भेज दी गई। Host की मंज़ूरी का इंतज़ार करें।"
                        reloadParticipants()
                    } catch (e: Exception) { notice = e.message ?: "Request failed" }
                    finally { busy = false }
                }
            }) { Text("Request guest seat") }
            val mine = participants.firstOrNull { it.optString("user_id") == session.userId }
            val admitted = mine?.optString("status") == "admitted"
            val cameraAllowed = mine?.optBoolean("camera_allowed", true) == true
            val microphoneAllowed = mine?.optBoolean("microphone_allowed", true) == true
            when {
                mine?.optString("status") == "requested" -> Text(
                    "Seat request भेज दी गई है। Host के admit करने के बाद camera विकल्प खुलेगा।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                admitted && !cameraAllowed -> Text(
                    "आप admitted हैं, लेकिन Host ने camera permission अभी नहीं दी है। Host से camera अनुमति माँगें।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                admitted && guestPublisher == null -> OutlinedButton(
                    enabled = !busy && cameraAllowed,
                    onClick = {
                        val permissions = mutableListOf(android.Manifest.permission.CAMERA)
                        if (microphoneAllowed) permissions.add(android.Manifest.permission.RECORD_AUDIO)
                        guestPermissionLauncher.launch(permissions.toTypedArray())
                    }
                ) { Text("Start guest camera") }
            }
            guestPublisher?.let { active ->
                NativeLiveCameraPreview(active, Modifier.fillMaxWidth().height(190.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        guestMicEnabled = !guestMicEnabled
                        active.setMicrophoneEnabled(guestMicEnabled && microphoneAllowed)
                    }, enabled = microphoneAllowed) {
                        Text(if (guestMicEnabled) "Mic ON" else "Mic OFF")
                    }
                    OutlinedButton(onClick = {
                        guestCameraEnabled = !guestCameraEnabled
                        active.setCameraEnabled(guestCameraEnabled)
                    }) { Text(if (guestCameraEnabled) "Camera ON" else "Camera OFF") }
                }
                Text("आपका native WebRTC guest media इस LIVE room में भेजा जा रहा है।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
            }
            if (admitted) {
                OutlinedButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        try {
                            guestPublisher?.stop()
                            guestPublisher = null
                            NativeLiveRepository.leaveSeat(roomId, session)
                            notice = "आप LIVE seat से निकल गए और camera/microphone publishing बंद कर दी गई।"
                            reloadParticipants()
                        } catch (e: Exception) { notice = e.message ?: "Leave failed" }
                        finally { busy = false }
                    }
                }) { Text("Leave seat") }
            }
        } else {
            if (isHost) {
                OutlinedTextField(
                    value = creatorQuery,
                onValueChange = { creatorQuery = it.take(80) },
                label = { Text("Creator name या username खोजें") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                enabled = !busy && !searchingCreators && creatorQuery.trim().length >= 2,
                onClick = {
                    searchingCreators = true
                    notice = ""
                    scope.launch {
                        try {
                            creatorResults = NativeLiveRepository.searchCreators(creatorQuery, session.userId, session)
                            if (creatorResults.isEmpty()) notice = "इस नाम से कोई creator नहीं मिला।"
                        } catch (e: Exception) {
                            notice = e.message ?: "Creator search नहीं हो पाया।"
                            creatorResults = emptyList()
                        } finally { searchingCreators = false }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                if (searchingCreators) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Text("Search creators")
            }
            creatorResults.forEach { creator ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = creator.avatarUrl.takeIf { it.isNotBlank() },
                        contentDescription = "Creator avatar",
                        modifier = Modifier.size(40.dp).clip(CircleShape)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(creator.displayName, style = MaterialTheme.typography.bodyMedium)
                        if (creator.username.isNotBlank()) {
                            Text("@${creator.username}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    TextButton(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            try {
                                NativeLiveRepository.createInvite(roomId, creator.userId, session)
                                notice = "${creator.displayName} को LIVE invitation भेज दिया गया।"
                                creatorResults = creatorResults.filterNot { it.userId == creator.userId }
                            } catch (e: Exception) {
                                notice = e.message ?: "Invitation नहीं भेजा गया।"
                            } finally { busy = false }
                        }
                    }) { Text("Invite") }
                }
            }
            }
            participants.forEach { person ->
                val status = person.optString("status")
                val personId = person.optString("user_id")
                val personRole = person.optString("role")
                val cameraAllowed = person.optBoolean("camera_allowed", true)
                val microphoneAllowed = person.optBoolean("microphone_allowed", true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(
                        "${person.optString("display_name")} · $personRole · $status · seat ${person.optString("seat_number", "-")}",
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall
                    )
                    if (status == "requested" && isHost) {
                        TextButton(enabled = !busy, onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    NativeLiveRepository.admitGuest(roomId, person.optString("id"), session)
                                    notice = "Guest seat admit हो गई।"
                                    reloadParticipants()
                                } catch (e: Exception) { notice = e.message ?: "Admit failed" }
                                finally { busy = false }
                            }
                        }) { Text("Admit") }
                    }
                    if (status == "admitted" && personRole != "host" &&
                        (isHost || (isModerator && personRole == "guest"))) {
                        TextButton(enabled = !busy, onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    NativeLiveRepository.setMemberPermissions(
                                        roomId, personId, cameraAllowed = !cameraAllowed, session = session
                                    )
                                    notice = if (cameraAllowed) "Camera permission बंद की गई।" else "Camera permission दी गई।"
                                    reloadParticipants()
                                } catch (e: Exception) { notice = e.message ?: "Camera permission update failed" }
                                finally { busy = false }
                            }
                        }) { Text(if (cameraAllowed) "Block camera" else "Allow camera") }
                        TextButton(enabled = !busy, onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    NativeLiveRepository.setMemberPermissions(
                                        roomId, personId, microphoneAllowed = !microphoneAllowed, session = session
                                    )
                                    notice = if (microphoneAllowed) "Mic permission बंद की गई।" else "Mic permission दी गई।"
                                    reloadParticipants()
                                } catch (e: Exception) { notice = e.message ?: "Mic permission update failed" }
                                finally { busy = false }
                            }
                        }) { Text(if (microphoneAllowed) "Block mic" else "Allow mic") }
                        if (isHost) {
                            TextButton(enabled = !busy, onClick = {
                                busy = true
                                scope.launch {
                                    try {
                                        NativeLiveRepository.setModerator(roomId, personId, personRole != "moderator", session)
                                        notice = if (personRole == "moderator") "Moderator role हटाई गई।" else "Moderator बनाया गया।"
                                        reloadParticipants()
                                    } catch (e: Exception) { notice = e.message ?: "Moderator role update failed" }
                                    finally { busy = false }
                                }
                            }) { Text(if (personRole == "moderator") "Remove moderator" else "Make moderator") }
                        }
                        TextButton(enabled = !busy, onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    NativeLiveRepository.removeMember(roomId, personId, session)
                                    notice = "LIVE member हटाया गया।"
                                    reloadParticipants()
                                } catch (e: Exception) { notice = e.message ?: "Remove failed" }
                                finally { busy = false }
                            }
                        }) { Text("Remove") }
                    }
                    if (status == "requested" && (isHost || isModerator)) {
                        TextButton(enabled = !busy, onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    NativeLiveRepository.removeMember(roomId, personId, session)
                                    notice = "Guest request हटाई गई।"
                                    reloadParticipants()
                                } catch (e: Exception) { notice = e.message ?: "Remove failed" }
                                finally { busy = false }
                            }
                        }) { Text("Decline") }
                    }
                }
            }
        }
        if (notice.isNotBlank()) Text(notice, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun NativeLiveRoomChat(session: NativeSession, roomId: String, roomTitle: String, roomType: String, isHost: Boolean, onBuyCoins: () -> Unit) {
    val chatViewModel: NativeLiveChatViewModel = viewModel(key = "native-live-chat-$roomId")
    val chatState by chatViewModel.state.collectAsState()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    LaunchedEffect(roomId, session.userId) {
        runCatching {
            NativeLiveRepository.recordDiscoveryEvent(roomId, "enter", session)
        }
        while (true) {
            delay(15_000)
            runCatching {
                NativeLiveRepository.recordDiscoveryEvent(
                    roomId = roomId,
                    eventType = "watch",
                    session = session,
                    watchSeconds = 15
                )
            }
        }
    }

    LaunchedEffect(roomId, session.userId, session.accessToken) {
        chatViewModel.start(roomId, session)
    }
    DisposableEffect(chatViewModel, roomId) {
        onDispose { chatViewModel.stop() }
    }
    LaunchedEffect(chatState.messages.lastOrNull()?.optString("id")) {
        if (chatState.messages.isNotEmpty()) {
            listState.animateScrollToItem(chatState.messages.lastIndex)
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("LIVE Chat", style = MaterialTheme.typography.titleMedium)
            if (chatState.loading && chatState.messages.isEmpty()) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text(
                    "${chatState.messages.size} recent messages",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            listOf("like" to "👍", "heart" to "❤️", "clap" to "👏", "fire" to "🔥").forEach { (reaction, emoji) ->
                OutlinedButton(
                    enabled = chatState.reactionBusy == null,
                    onClick = { chatViewModel.sendReaction(reaction) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 3.dp, vertical = 5.dp)
                ) {
                    Text(
                        "$emoji ${chatState.reactionCounts[reaction] ?: 0}",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
        }
        if (chatState.messages.isEmpty() && !chatState.loading && chatState.error.isBlank()) {
            Text(
                "अभी कोई LIVE message नहीं है। बातचीत शुरू करें।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().heightIn(max = 210.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(
                items = chatState.messages,
                key = { it.optString("id") }
            ) { message ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Text(
                            message.optString("display_name").ifBlank { "LIVE Viewer" },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(message.optString("message"), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        if (chatState.error.isNotBlank()) {
            Text(chatState.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
        }
        if (chatState.reactionNotice.isNotBlank()) {
            Text(chatState.reactionNotice, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = chatState.draft,
                onValueChange = chatViewModel::setDraft,
                modifier = Modifier.weight(1f),
                singleLine = false,
                maxLines = 3,
                label = { Text("LIVE में message लिखें") },
                enabled = !chatState.sending,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default.copy(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Send
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onSend = {
                        chatViewModel.sendMessage()
                        keyboard?.hide()
                    }
                )
            )
            Button(
                enabled = chatState.draft.isNotBlank() && !chatState.sending,
                onClick = {
                    chatViewModel.sendMessage()
                    keyboard?.hide()
                }
            ) {
                if (chatState.sending) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else Text("Send")
            }
        }
        NativeLiveShareButton(session, roomId, roomTitle, Modifier.fillMaxWidth())
        NativeLiveGiftPanel(session, roomId, roomType, onBuyCoins)
        NativeLiveBattlePanel(session, roomId, if (roomType == "gaming") "gaming" else "live", canCreate = isHost)
    }
}

@Composable
private fun NativePublicCreatorScreen(creatorId: String, session: NativeSession, onMessage: () -> Unit) {
    var profile by remember { mutableStateOf<JSONObject?>(null) }
    var videos by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var following by remember { mutableStateOf(false) }
    var followRequestPending by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var videoTab by remember(creatorId) { mutableStateOf("All") }
    var locationName by remember { mutableStateOf("") }
    var publicExtras by remember { mutableStateOf<JSONObject?>(null) }
    var followerCount by remember(creatorId) { mutableIntStateOf(0) }
    var followingCount by remember(creatorId) { mutableIntStateOf(0) }
    var creatorVideoCount by remember(creatorId) { mutableIntStateOf(0) }
    var profileRefresh by remember(creatorId) { mutableIntStateOf(0) }
    var countsLoading by remember(creatorId) { mutableStateOf(false) }
    var realtimeStatus by remember(creatorId) { mutableStateOf("Connecting") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profileVideoManagement: NativeProfileVideoManagementViewModel =
        viewModel(key = "profile-video-management-$creatorId")
    val profileVideoManagementState = profileVideoManagement.uiState
    var editingProfileVideo by remember(creatorId) { mutableStateOf<JSONObject?>(null) }
    var editProfileVideoCaption by remember(creatorId) { mutableStateOf("") }
    var editProfileVideoTags by remember(creatorId) { mutableStateOf("") }
    var editProfileVideoVisibility by remember(creatorId) { mutableStateOf("public") }
    var deletingProfileVideo by remember(creatorId) { mutableStateOf<JSONObject?>(null) }
    var audioMixProfileVideo by remember(creatorId) { mutableStateOf<JSONObject?>(null) }
    var activePublicVideoId by remember(creatorId) { mutableStateOf<String?>(null) }
    val visibleVideos = remember(videos, videoTab) {
        when (videoTab) {
            "Shorts" -> videos.filter { it.optString("video_type").equals("short", true) }
            "Long videos" -> videos.filter { it.optString("video_type").equals("long", true) }
            else -> videos
        }
    }

    LaunchedEffect(profileVideoManagementState.updatedVideo) {
        val updated = profileVideoManagementState.updatedVideo ?: return@LaunchedEffect
        val updatedId = updated.optString("id")
        videos = videos.map { current ->
            if (current.optString("id") != updatedId) current else JSONObject(current.toString()).apply {
                put("caption", updated.optString("caption"))
                put("tags", updated.optJSONArray("tags") ?: JSONArray())
                put("visibility", updated.optString("visibility", "public"))
            }
        }
        editingProfileVideo = null
        Toast.makeText(context, profileVideoManagementState.message ?: "Video details सेव हो गए।", Toast.LENGTH_SHORT).show()
        profileVideoManagement.clearFeedback()
    }

    LaunchedEffect(profileVideoManagementState.deletedVideoId) {
        val deletedId = profileVideoManagementState.deletedVideoId ?: return@LaunchedEffect
        videos = videos.filterNot { it.optString("id") == deletedId }
        creatorVideoCount = (creatorVideoCount - 1).coerceAtLeast(0)
        deletingProfileVideo = null
        Toast.makeText(context, profileVideoManagementState.message ?: "Video delete हो गया।", Toast.LENGTH_LONG).show()
        profileVideoManagement.clearFeedback()
    }

    LaunchedEffect(creatorId, session.userId, session.accessToken) {
        val observer = NativeFollowRealtime.observe(
            session = session,
            creatorId = creatorId,
            onChange = { scope.launch { profileRefresh++ } },
            onStatus = { status -> realtimeStatus = status }
        )
        observer.start()
        try {
            kotlinx.coroutines.awaitCancellation()
        } finally {
            observer.close()
        }
    }

    LaunchedEffect(creatorId, session.userId, profileRefresh) {
        try {
            val safeId = Uri.encode(creatorId)
            countsLoading = true
            val profiles = NativeSupabase.get(

                "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url,bio,is_private,location_name&user_id=eq.$safeId",
                session
            )
            val creator = profiles.optJSONObject(0)
                ?: throw IllegalStateException("Creator profile उपलब्ध नहीं है।")
            profile = creator
            locationName = creator.optString("location_name")
            suspend fun countAllRows(path: String): Int {
                var offset = 0
                var total = 0
                while (true) {
                    val page = NativeSupabase.getRange(path, session, offset, offset + 999)
                    total += page.length()
                    if (page.length() < 1000) break
                    offset += 1000
                    if (offset >= 100_000) break
                }
                return total
            }
            val encodedUserId = Uri.encode(creatorId)
            val counts = kotlinx.coroutines.coroutineScope {
                val followersDeferred = async {
                    countAllRows("/rest/v1/followers?select=follower_id&following_id=eq.$encodedUserId&order=follower_id")
                }
                val followingDeferred = async {
                    countAllRows("/rest/v1/followers?select=following_id&follower_id=eq.$encodedUserId&order=following_id")
                }
                val videosDeferred = async {
                    val visibilityFilter = if (creatorId == session.userId) "" else
                        if (creator.optBoolean("is_private")) "&visibility=in.(public,private)" else "&visibility=eq.public"
                    countAllRows("/rest/v1/videos?select=id&user_id=eq.$encodedUserId$visibilityFilter&order=id")
                }
                Triple(followersDeferred.await(), followingDeferred.await(), videosDeferred.await())
            }
            followerCount = counts.first
            followingCount = counts.second
            creatorVideoCount = counts.third
            publicExtras = if (creator.optBoolean("is_private")) null else try {
                NativeSupabase.get(
                    "/rest/v1/creator_profile_extras?select=cover_url,cover_transform,website,facebook,instagram,youtube,tiktok&user_id=eq.$safeId",
                    session
                ).optJSONObject(0)
            } catch (_: Exception) { null }
            val relation = NativeSupabase.get(
                "/rest/v1/followers?select=id&follower_id=eq.${Uri.encode(session.userId)}&following_id=eq.$safeId",
                session
            )
            following = relation.length() > 0
            if (creator.optBoolean("is_private") && !following && creatorId != session.userId) {
                val requests = NativeSupabase.get(
                    "/rest/v1/follow_requests?select=id&requester_id=eq.${Uri.encode(session.userId)}&target_user_id=eq.$safeId&status=eq.pending&limit=1",
                    session
                )
                followRequestPending = requests.length() > 0
            } else {
                followRequestPending = false
            }

            // Never request private creator video rows until the viewer follows them.
            val canViewVideos = !creator.optBoolean("is_private") ||
                following || creatorId == session.userId
            if (!canViewVideos) {
                videos = emptyList()
            } else {
                val visibilityFilter = if (creatorId == session.userId) "" else
                    if (creator.optBoolean("is_private")) "&visibility=in.(public,private)" else "&visibility=eq.public"
                val rows = NativeSupabase.get(
                    "/rest/v1/videos?select=id,caption,tags,visibility,video_url,thumbnail_url,category,video_type,likes_count,views_count,created_at,processing_status,music_copyright_status,music_copyright_playback_policy,music_copyright_strike&user_id=eq.$safeId$visibilityFilter&order=created_at.desc&limit=60",
                    session
                )
                val sourceRows = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
                if (sourceRows.isNotEmpty()) {
                    val urls = NativeSupabase.resolveVideoUrls(
                        sourceRows.map { it.optString("id") },
                        session
                    )
                    videos = sourceRows.mapNotNull { row ->
                        val id = row.optString("id")
                        val url = urls[id].orEmpty()
                        if (!url.startsWith("https://")) null else JSONObject()
                            .put("id", id).put("url", url)
                            .put("caption", row.optString("caption"))
                            .put("category", row.optString("category"))
                            .put("video_type", row.optString("video_type"))
                            .put("likes_count", row.optInt("likes_count"))
                            .put("views_count", row.optInt("views_count"))
                            .put("username", creator.optString("username"))
                            .put("video_url", row.optString("video_url"))
                            .put("thumbnail_url", row.optString("thumbnail_url"))
                            .put("tags", row.optJSONArray("tags") ?: JSONArray())
                            .put("visibility", row.optString("visibility", "public"))
                            .put("music_copyright_status", row.optString("music_copyright_status", "clear"))
                            .put("music_copyright_playback_policy", row.optString("music_copyright_playback_policy", "review"))
                            .put("music_copyright_strike", row.optBoolean("music_copyright_strike", false))
                    }
                } else videos = emptyList()
            }
        } catch (e: Exception) {
            error = e.message ?: "Creator profile लोड नहीं हुई।"
        } finally {
            countsLoading = false
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (profile == null && error.isBlank()) CircularProgressIndicator()
        profile?.let { creator ->
            val extras = publicExtras
            val cover = extras?.optString("cover_url").orEmpty()
            if (cover.startsWith("https://")) {
                val transform = extras?.optJSONObject("cover_transform") ?: JSONObject()
                val scale = transform.optDouble("scale", 1.0).toFloat().coerceIn(1f, 3.5f)
                val offsetX = transform.optDouble("x", 0.0).toFloat().coerceIn(-50f, 50f)
                val offsetY = transform.optDouble("y", 0.0).toFloat().coerceIn(-50f, 50f)
                AsyncImage(
                    model = cover,
                    contentDescription = "Creator profile cover",
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX / 100f * size.width
                            translationY = offsetY / 100f * size.height
                        },
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
            }
            val avatar = creator.optString("avatar_url")
            if (avatar.isNotBlank()) {
                AsyncImage(model = avatar, contentDescription = "Creator photo",
                    modifier = Modifier.size(88.dp).clip(RoundedCornerShape(44.dp)),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            }
            val creatorName = creator.optString("full_name")
                .takeUnless { it.isBlank() || it == "null" || it == "undefined" }
                ?: creator.optString("username").takeUnless { it.isBlank() || it == "null" || it == "undefined" }
                ?: "New Star Creator"
            val creatorUsername = creator.optString("username")
                .takeUnless { it.isBlank() || it == "null" || it == "undefined" }.orEmpty()
            Text(creatorName, color = androidx.compose.ui.graphics.Color.White,
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (creatorUsername.isNotBlank()) Text("@$creatorUsername", color = androidx.compose.ui.graphics.Color(0xFFD0D0DA))
            val creatorBio = creator.optString("bio").takeUnless { it == "null" || it == "undefined" }.orEmpty()
            if (creatorBio.isNotBlank()) Text(creatorBio, color = androidx.compose.ui.graphics.Color(0xFFF0F0F4))
            // Keep public creator header focused; social URLs remain in profile settings only.
            if (locationName.isNotBlank()) {
                Text("📍 $locationName", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    Text(creatorVideoCount.toString(), fontWeight = FontWeight.Bold)
                    Text("Videos", style = MaterialTheme.typography.labelSmall)
                }
                Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    Text(followerCount.toString(), fontWeight = FontWeight.Bold)
                    Text("Followers", style = MaterialTheme.typography.labelSmall)
                }
                Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    Text(followingCount.toString(), fontWeight = FontWeight.Bold)
                    Text("Following", style = MaterialTheme.typography.labelSmall)
                }
            }
            if (creatorId != session.userId) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onMessage,
                        enabled = !creator.optBoolean("is_private") || following,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (creator.optBoolean("is_private") && !following) "🔒 Private Account" else "💬 Chat")
                    }
                    Button(
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = {
                    busy = true
                    scope.launch {
                        try {
                            if (following) {
                                NativeSupabase.delete(
                                    "/rest/v1/followers?follower_id=eq.${Uri.encode(session.userId)}&following_id=eq.${Uri.encode(creatorId)}",
                                    session
                                )
                                following = false
                                followerCount = (followerCount - 1).coerceAtLeast(0)
                                profileRefresh++
                            } else if (creator.optBoolean("is_private") && followRequestPending) {
                                NativeSupabase.delete(
                                    "/rest/v1/follow_requests?requester_id=eq.${Uri.encode(session.userId)}&target_user_id=eq.${Uri.encode(creatorId)}&status=eq.pending",
                                    session
                                )
                                followRequestPending = false
                            } else if (creator.optBoolean("is_private")) {
                                val safeCreatorId = Uri.encode(creatorId)
                                val existing = NativeSupabase.get(
                                    "/rest/v1/follow_requests?select=id&requester_id=eq.${Uri.encode(session.userId)}&target_user_id=eq." + safeCreatorId + "&status=eq.pending&limit=1",
                                    session
                                )
                                if (existing.length() == 0) {
                                    NativeSupabase.post("/rest/v1/follow_requests", JSONObject()
                                        .put("requester_id", session.userId)
                                        .put("target_user_id", creatorId)
                                        .put("status", "pending"), session)
                                }
                                followRequestPending = true
                            } else {
                                NativeSupabase.post("/rest/v1/followers", JSONObject()
                                    .put("follower_id", session.userId)
                                    .put("following_id", creatorId), session)
                                following = true
                                followerCount += 1
                                profileRefresh++
                            }
                        } catch (e: Exception) {
                            error = e.message ?: "Follow update नहीं हुआ।"
                        } finally { busy = false }
                    }
                    }
                    ) {
                        Text(
                            when {
                                busy -> "Please wait…"
                                following -> "Following"
                                followRequestPending -> "Cancel Request"
                                creator.optBoolean("is_private") -> "Request Follow"
                                else -> "Follow"
                            }
                        )
                    }
                }
            }
            if (creator.optBoolean("is_private") && !following && creatorId != session.userId) {
                Text(
                    if (followRequestPending) "आपकी Follow Request Pending है। चाहें तो Cancel Request दबाकर इसे वापस ले सकते हैं। Creator की मंज़ूरी के बाद ही वीडियो दिखेंगे।"
                    else "यह Private Creator account है। वीडियो देखने के लिए Follow request स्वीकार होना जरूरी है।"
                )
            } else {
                Text("Videos", style = MaterialTheme.typography.titleLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("All", "Shorts", "Long videos")) { tab ->
                        FilterChip(
                            selected = videoTab == tab,
                            onClick = { videoTab = tab },
                            label = { Text("$tab (${when (tab) {
                                "Shorts" -> videos.count { it.optString("video_type").equals("short", true) }
                                "Long videos" -> videos.count { it.optString("video_type").equals("long", true) }
                                else -> videos.size
                            }})") }
                        )
                    }
                }
                if (visibleVideos.isEmpty()) {
                    Text(if (videos.isEmpty()) "अभी कोई उपलब्ध वीडियो नहीं है।" else "इस Video category में अभी कोई वीडियो नहीं है।")
                } else {
                    visibleVideos.chunked(2).forEach { gridRow ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            gridRow.forEach { row ->
                                val shortVideo = row.optString("video_type").equals("short", true)
                                Box(
                                    Modifier.weight(1f).aspectRatio(if (shortVideo) 9f / 16f else 16f / 9f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { activePublicVideoId = row.optString("id") }
                                ) {
                                    val thumb = row.optString("thumbnail_url")
                                    if (thumb.startsWith("https://")) {
                                        AsyncImage(model = thumb, contentDescription = "Video thumbnail",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                                    } else {
                                        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                            Text("▶", style = MaterialTheme.typography.headlineMedium)
                                        }
                                    }
                                    Text("▶ ${row.optInt("views_count")}",
                                        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomStart).fillMaxWidth()
                                            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.58f))
                                            .padding(horizontal = 4.dp, vertical = 3.dp),
                                        color = androidx.compose.ui.graphics.Color.White,
                                        style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                            repeat(2 - gridRow.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
    }

    val activePublicVideo = visibleVideos.firstOrNull { it.optString("id") == activePublicVideoId }
    if (activePublicVideo != null) {
        val row = activePublicVideo
        Dialog(
            onDismissRequest = { activePublicVideoId = null },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Surface(
                Modifier.fillMaxSize(),
                shape = RoundedCornerShape(0.dp),
                color = androidx.compose.ui.graphics.Color.Black
            ) {
                Box(Modifier.fillMaxSize()) {
                    NativeVideoCard(
                        video = NativeVideo(
                            id = row.optString("id"),
                            url = row.optString("url"),
                            caption = row.optString("caption"),
                            username = row.optString("username"),
                            category = row.optString("category"),
                            likes = row.optInt("likes_count"),
                            views = row.optInt("views_count"),
                            type = row.optString("video_type").ifBlank { "short" },
                            userId = creatorId,
                            copyrightStatus = row.optString("music_copyright_status", "clear"),
                            copyrightPlaybackPolicy = row.optString("music_copyright_playback_policy", "review"),
                            copyrightStrike = row.optBoolean("music_copyright_strike", false)
                        ),
                        session = session,
                        isActive = true,
                        immersive = true,
                        onOpenCreator = { activePublicVideoId = null }
                    )
                    Surface(
                        modifier = Modifier.align(androidx.compose.ui.Alignment.TopStart)
                            .padding(start = 8.dp, top = 8.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)
                    ) {
                        TextButton(onClick = { activePublicVideoId = null }) {
                            Text("‹ Close", color = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                    if (creatorId == session.userId) {
                        Surface(
                            modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd)
                                .padding(start = 72.dp, end = 4.dp, top = 8.dp),
                            shape = RoundedCornerShape(24.dp),
                            color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)
                        ) {
                            Row(
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                TextButton(onClick = {
                                    profileVideoManagement.clearFeedback()
                                    editingProfileVideo = row
                                    editProfileVideoCaption = row.optString("caption")
                                    editProfileVideoTags = row.optJSONArray("tags")?.let { tags ->
                                        (0 until tags.length()).joinToString(" ") { tags.optString(it) }
                                    }.orEmpty()
                                    editProfileVideoVisibility = row.optString("visibility").takeIf {
                                        it in setOf("public", "unlisted", "private")
                                    } ?: "public"
                                    activePublicVideoId = null
                                }) { Text("Edit", color = androidx.compose.ui.graphics.Color.White) }
                                TextButton(onClick = {
                                    audioMixProfileVideo = row
                                    activePublicVideoId = null
                                }) { Text("Audio", color = androidx.compose.ui.graphics.Color.White) }
                                TextButton(
                                    enabled = !profileVideoManagementState.busy,
                                    onClick = {
                                        profileVideoManagement.clearFeedback()
                                        deletingProfileVideo = row
                                        activePublicVideoId = null
                                    }
                                ) { Text("Delete", color = androidx.compose.ui.graphics.Color.White) }
                            }
                        }
                    }
                }
            }
        }
    }

    val editTarget = editingProfileVideo
    if (editTarget != null) {
        AlertDialog(
            onDismissRequest = {
                if (!profileVideoManagementState.busy) {
                    editingProfileVideo = null
                    profileVideoManagement.clearFeedback()
                }
            },
            title = { Text("Edit video details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editProfileVideoCaption,
                        onValueChange = { editProfileVideoCaption = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Title / Caption") },
                        supportingText = { Text("${editProfileVideoCaption.length}/2000") },
                        minLines = 2,
                        maxLines = 4
                    )
                    OutlinedTextField(
                        value = editProfileVideoTags,
                        onValueChange = { editProfileVideoTags = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Hashtags (space or comma separated)") },
                        supportingText = { Text("Maximum 30 hashtags") }
                    )
                    Text("Video visibility", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("public" to "Public", "unlisted" to "Unlisted", "private" to "Private").forEach { (value, label) ->
                            FilterChip(
                                selected = editProfileVideoVisibility == value,
                                onClick = { editProfileVideoVisibility = value },
                                label = { Text(label) }
                            )
                        }
                    }
                    if (profileVideoManagementState.error != null) {
                        Text(profileVideoManagementState.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    }
                    if (profileVideoManagementState.busy) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Saving…")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !profileVideoManagementState.busy &&
                        editProfileVideoCaption.length <= 2000 &&
                        editProfileVideoTags.length <= 1000,
                    onClick = {
                        profileVideoManagement.update(
                            session,
                            editTarget.optString("id"),
                            editProfileVideoCaption,
                            editProfileVideoTags,
                            editProfileVideoVisibility
                        )
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(
                    enabled = !profileVideoManagementState.busy,
                    onClick = {
                        editingProfileVideo = null
                        profileVideoManagement.clearFeedback()
                    }
                ) { Text("Cancel") }
            }
        )
    }

    val deleteTarget = deletingProfileVideo
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = {
                if (!profileVideoManagementState.busy) {
                    deletingProfileVideo = null
                    profileVideoManagement.clearFeedback()
                }
            },
            title = { Text("Delete this video?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("यह वीडियो आपके Creator Profile से हट जाएगा। Storage media cleanup भी की जाएगी।")
                    if (profileVideoManagementState.error != null) {
                        Text(profileVideoManagementState.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    }
                    if (profileVideoManagementState.busy) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !profileVideoManagementState.busy,
                    onClick = { profileVideoManagement.delete(session, deleteTarget) }
                ) { Text("Delete permanently", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(
                    enabled = !profileVideoManagementState.busy,
                    onClick = {
                        deletingProfileVideo = null
                        profileVideoManagement.clearFeedback()
                    }
                ) { Text("Cancel") }
            }
        )
    }

    val audioTarget = audioMixProfileVideo
    if (audioTarget != null) {
        NativeProfileVideoAudioMixerDialog(
            session = session,
            video = audioTarget,
            onDismiss = { audioMixProfileVideo = null },
            onSaved = { updated ->
                audioMixProfileVideo = null
                scope.launch {
                    try {
                        val videoId = updated.optString("id")
                        val ids = JSONArray().put(videoId)
                        val resolved = NativeSupabase.invokeFunction(
                            "video-url",
                            JSONObject().put("video_ids", ids),
                            session
                        )
                        require(resolved.optBoolean("ok")) { "नए वीडियो का playback URL resolve नहीं हुआ।" }
                        val url = resolved.optJSONObject("urls")?.optString(videoId).orEmpty()
                        require(url.startsWith("https://")) { "नए वीडियो का सुरक्षित URL उपलब्ध नहीं है।" }
                        videos = videos.map { current ->
                            if (current.optString("id") != videoId) current else JSONObject(current.toString()).apply {
                                put("video_url", updated.optString("video_url"))
                                put("url", url)
                            }
                        }
                        Toast.makeText(context, "Voice / Music Mix सेव हो गया।", Toast.LENGTH_LONG).show()
                    } catch (e: Exception) {
                        error = e.message ?: "Updated video playback URL resolve नहीं हुआ।"
                        profileRefresh++
                    }
                }
            }
        )
    }
}

@Composable
private fun NativeSharedVideoScreen(
    videoId: String,
    session: NativeSession?,
    onBack: () -> Unit,
    onOpenCreator: (String) -> Unit
) {
    var video by remember(videoId) { mutableStateOf<NativeVideo?>(null) }
    var loading by remember(videoId) { mutableStateOf(true) }
    var error by remember(videoId) { mutableStateOf<String?>(null) }
    var retry by remember(videoId) { mutableIntStateOf(0) }

    LaunchedEffect(videoId, session?.userId, retry) {
        loading = true
        error = null
        video = null
        try {
            video = NativeFeed.loadSharedVideo(videoId, session)
        } catch (e: Exception) {
            error = e.message ?: "Shared video लोड नहीं हुआ।"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("← Home") }
            Text("Shared Video", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                CircularProgressIndicator()
            }
            error != null -> Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
            ) {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                Button(onClick = { retry++ }) { Text("Retry") }
            }
            video != null -> NativeVideoCard(
                video = video!!,
                session = session,
                isActive = true,
                onOpenCreator = if (session != null) onOpenCreator else null
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun NativeHome(
    session: NativeSession?,
    onOpenCreator: (String) -> Unit,
    onAskAi: (String) -> Unit,
    onNavigate: (String) -> Unit,
    runtimeConfig: JSONObject = JSONObject()
) {
    val feedContext = LocalContext.current.applicationContext
    var category by remember { mutableStateOf("All") }
    var feedMode by remember { mutableStateOf("For You") }
    val tabHistory = remember { mutableStateListOf<Pair<String, String>>() }
    fun selectFeedTab(value: String) {
        if (value != feedMode || category != "All") {
            tabHistory.add(feedMode to category)
            feedMode = value
            category = "All"
        }
    }
    fun selectCategory(value: String) {
        if (value != category) {
            tabHistory.add(feedMode to category)
            category = value
        }
    }
    var search by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    var creatorResults by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var creatorSearchLoading by remember { mutableStateOf(false) }
    var creatorSearchError by remember { mutableStateOf<String?>(null) }
    var videoResults by remember { mutableStateOf<List<NativeVideo>>(emptyList()) }
    var videoSearchLoading by remember { mutableStateOf(false) }
    var videoSearchError by remember { mutableStateOf<String?>(null) }
    var feed by remember { mutableStateOf<List<NativeVideo>>(emptyList()) }
    val visibleFeed = remember(feed, search) {
        val term = search.trim().lowercase()
        if (term.isEmpty()) feed else feed.filter { video ->
            video.caption.lowercase().contains(term) ||
                video.username.lowercase().contains(term) ||
                video.category.lowercase().contains(term)
        }
    }
    val feedPagerState = rememberPagerState(pageCount = { visibleFeed.size })
    LaunchedEffect(feedMode, category, visibleFeed.size, search) {
        if (visibleFeed.isNotEmpty()) feedPagerState.scrollToPage(0)
    }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var canLoadMore by remember { mutableStateOf(false) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var pageRetry by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(runtimeConfig.toString()) {
        if (!NativeRuntimeFeaturePolicy.isEnabled(runtimeConfig, "show_search")) {
            search = ""
            searchExpanded = false
        }
    }

    LaunchedEffect(category, feedMode, refresh, session?.userId) {
        loading = true
        loadingMore = false
        canLoadMore = false
        pageError = null
        error = null
        try {
            feed = when (feedMode) {
                "Following", "Friends" -> {
                    val current = session ?: throw IllegalStateException("इस Feed को देखने के लिए Login करें।")
                    NativeFeed.loadFollowing(current)
                }
                "Shorts", "Reels" -> NativeFeed.load(category, "short", session, 0)
                "Long videos" -> NativeFeed.load(category, "long", session, 0)
                "Discover", "For You" -> NativeFeed.load(category, session = session, offset = 0)
                else -> NativeFeed.load(category, session = session, offset = 0)
            }
            canLoadMore = feed.size >= NativeFeed.PAGE_SIZE
            if (feed.isEmpty()) error = if (feedMode == "Following" || feedMode == "Friends") "आप जिन Creators को Follow करते हैं, उनकी अभी कोई सार्वजनिक वीडियो नहीं है।" else "अभी कोई सार्वजनिक वीडियो उपलब्ध नहीं है।"
        } catch (e: Exception) {
            feed = emptyList()
            error = e.message ?: "Feed लोड नहीं हो सकी।"
        } finally { loading = false }
    }

    LaunchedEffect(feedPagerState.currentPage, visibleFeed) {
        val nextVideo = visibleFeed.getOrNull(feedPagerState.currentPage + 1)
        if (nextVideo != null) {
            withContext(Dispatchers.IO) {
                NativeVideoCache.preload(context = feedContext, url = nextVideo.url)
            }
        }
    }

    LaunchedEffect(feedPagerState.currentPage, feed.size, canLoadMore, loading, pageRetry, feedMode, category, session?.userId) {
        val current = session
        val nearEnd = feed.isNotEmpty() && feedPagerState.currentPage >= feed.size - 3
        if (!nearEnd || !canLoadMore || loading || loadingMore) return@LaunchedEffect
        loadingMore = true
        pageError = null
        try {
            val nextPage = when (feedMode) {
                "Shorts", "Reels" -> NativeFeed.load(category, "short", current, feed.size)
                "Long videos" -> NativeFeed.load(category, "long", current, feed.size)
                "Following", "Friends" -> current?.let { NativeFeed.loadFollowing(it, feed.size) } ?: emptyList()
                else -> NativeFeed.load(category, session = current, offset = feed.size)
            }
            val existingIds = feed.asSequence().map { it.id }.toHashSet()
            val uniqueNext = nextPage.filterNot { it.id in existingIds }
            feed = feed + uniqueNext
            canLoadMore = nextPage.size >= NativeFeed.PAGE_SIZE && uniqueNext.isNotEmpty()
        } catch (e: Exception) {
            pageError = e.message ?: "अगले वीडियो लोड नहीं हो सके।"
        } finally {
            loadingMore = false
        }
    }

    LaunchedEffect(search, session?.userId) {
        val term = search.trim().replace("%", "").replace("*", "").replace(",", " ").replace("(", " ").replace(")", " ")
        if (term.length < 2) {
            videoResults = emptyList()
            videoSearchError = null
            videoSearchLoading = false
            creatorResults = emptyList()
            creatorSearchError = null
            creatorSearchLoading = false
        } else {
            delay(350)
            creatorSearchLoading = true
            videoSearchLoading = true
            creatorSearchError = null
            videoSearchError = null
            try {
                val filter = Uri.encode("(username.ilike.*$term*,full_name.ilike.*$term*)")
                val rows = NativeSupabase.get(
                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url,bio,is_private&or=$filter&order=username.asc&limit=20",
                    session
                )
                creatorResults = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            } catch (e: Exception) {
                creatorResults = emptyList()
                creatorSearchError = e.message ?: "Creator search नहीं हो सकी।"
            } finally { creatorSearchLoading = false }
            try {
                videoResults = NativeFeed.search(term, session)
            } catch (e: Exception) {
                videoResults = emptyList()
                videoSearchError = e.message ?: "Video search नहीं हो सकी।"
            } finally {
                videoSearchLoading = false
            }
        }
    }

    val shortsFullScreen = feedMode == "Shorts" || feedMode == "Reels"
    val shortsContext = LocalContext.current
    val shortsView = androidx.compose.ui.platform.LocalView.current
    val shortsWindow = generateSequence(shortsContext) {
        (it as? android.content.ContextWrapper)?.baseContext
    }.filterIsInstance<Activity>().firstOrNull()?.window

    BackHandler(enabled = searchExpanded || menuExpanded || tabHistory.isNotEmpty() || shortsFullScreen) {
        if (searchExpanded) {
            searchExpanded = false
        } else if (menuExpanded) {
            menuExpanded = false
        } else if (tabHistory.isNotEmpty()) {
            val previous = tabHistory.removeAt(tabHistory.lastIndex)
            feedMode = previous.first
            category = previous.second
        } else if (shortsFullScreen) {
            feedMode = "For You"
        }
    }

    DisposableEffect(shortsFullScreen, shortsWindow, shortsView) {
        val controller = shortsWindow?.let { WindowCompat.getInsetsController(it, shortsView) }
        if (shortsFullScreen && controller != null) {
            controller.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (shortsFullScreen) controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        topBar = {
            if (!shortsFullScreen) {
            TopAppBar(
                title = { Text(NativeRuntimeConfig.uiText(runtimeConfig, "home_title", "🌟 New Star"), fontWeight = FontWeight.Bold) },
                actions = {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        if (NativeRuntimeFeaturePolicy.isEnabled(runtimeConfig, "show_search")) {
                            IconButton(onClick = { searchExpanded = !searchExpanded }) {
                                Text(if (searchExpanded) "×" else "⌕", style = MaterialTheme.typography.headlineSmall)
                            }
                        }
                        if (NativeRuntimeFeaturePolicy.isEnabled(runtimeConfig, "creator_ai")) {
                            TextButton(onClick = { onNavigate("Creator AI") }) { Text("AI Engine") }
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) { Text("⋮", style = MaterialTheme.typography.headlineSmall) }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                listOf(
                                    "My Profile" to "Profile",
                                    "Creator Studio AI" to "Creator AI",
                                    "Help Center AI" to "Help Center",
                                    "Upload Video" to "Upload",
                                    "Inbox / Messages" to "Inbox",
                                    "Notifications" to "Notifications",
                                    "Wallet / Coins" to "Wallet",
                                    "Offline Library" to "Offline Library",
                                    "Creator Monetization Hub" to "Monetization",
                                    "Fan Support" to "Fan Support",
                                    "Campaigns & Brand Deals" to "Campaigns",
                                    "About New Star" to "About",
                                    "Contact & Support" to "Contact",
                                    "Terms & Content Rules" to "Terms",
                                    "Privacy Policy" to "Privacy",
                                    "LIVE" to "Live",
                                    "New Star Gaming Stream" to "Gaming"
                                ).filter { item ->
                                    item.second in setOf("Upload", "Live", "Gaming", "Profile") ||
                                        (NativeRuntimeFeaturePolicy.featureForPage(item.second)?.let {
                                            NativeRuntimeFeaturePolicy.isEnabled(runtimeConfig, it)
                                        } ?: true)
                                }.forEach { item ->
                                    DropdownMenuItem(text = { Text(item.first) },
                                        onClick = { menuExpanded = false; onNavigate(item.second) })
                                }
                            }
                        }
                    }
                }
            )
            }
        },
        bottomBar = {
            if (!shortsFullScreen) {
            NavigationBar {
                NavigationBarItem(true, { category = "All" }, icon = { Text("⌂") },
                    label = { Text(NativeRuntimeConfig.uiText(runtimeConfig, "home_tab", "Home"), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) })
                NavigationBarItem(false, { onNavigate("Upload") }, icon = { Text("+") },
                    label = { Text(NativeRuntimeConfig.uiText(runtimeConfig, "post_tab", "Post"), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) })
                NavigationBarItem(false, { onNavigate("Inbox") }, icon = { Text("✉") },
                    label = { Text(NativeRuntimeConfig.uiText(runtimeConfig, "inbox_tab", "Inbox"), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) })
                NavigationBarItem(false, { onNavigate("Live") }, icon = { Text("●") },
                    label = { Text(NativeRuntimeConfig.uiText(runtimeConfig, "live_tab", "LIVE"), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) })
                NavigationBarItem(false, { onNavigate("Gaming") }, icon = { Text("▣") },
                    label = { Text(NativeRuntimeConfig.uiText(runtimeConfig, "game_tab", "Game"), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) })
                NavigationBarItem(false, { onNavigate("Wallet") }, icon = { Text("₹") },
                    label = { Text(NativeRuntimeConfig.uiText(runtimeConfig, "coins_tab", "Coins"), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) })
                if (NativeRuntimeFeaturePolicy.isEnabled(runtimeConfig, "show_profile")) {
                    NavigationBarItem(false, { onNavigate("Profile") }, icon = { Text("●") },
                        label = { Text(NativeRuntimeConfig.uiText(runtimeConfig, "profile_tab", "Me"), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) })
                }
            }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (NativeRuntimeFeaturePolicy.isEnabled(runtimeConfig, "show_search") && (searchExpanded || search.isNotBlank())) {
                OutlinedTextField(
                    value = search, onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    singleLine = true, label = { Text("दुनिया भर में Creator और Videos खोजें") },
                    trailingIcon = {
                        if (search.isNotEmpty()) TextButton(onClick = {
                            search = ""
                            searchExpanded = false
                        }) { Text("Clear") }
                    }
                )
            }
            if (NativeRuntimeFeaturePolicy.isEnabled(runtimeConfig, "creator_ai") && search.trim().isNotEmpty()) {
                TextButton(onClick = { onAskAi(search.trim()) },
                    modifier = Modifier.padding(horizontal = 12.dp)) {
                    Text("New Star AI Engine से पूछें: ${search.trim().take(45)}")
                }
            }
            if (NativeRuntimeFeaturePolicy.isEnabled(runtimeConfig, "show_search") && search.trim().length >= 2) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Text("Creator खोज", style = MaterialTheme.typography.titleMedium)
                    when {
                        creatorSearchLoading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        creatorSearchError != null -> Text(creatorSearchError.orEmpty(), color = MaterialTheme.colorScheme.error)
                        creatorResults.isEmpty() -> Text("इस नाम से कोई Creator नहीं मिला।", style = MaterialTheme.typography.bodySmall)
                        else -> creatorResults.forEach { creator ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onOpenCreator(creator.optString("user_id")) },
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                val avatar = creator.optString("avatar_url")
                                if (avatar.isNotBlank()) {
                                    AsyncImage(
                                        model = avatar,
                                        contentDescription = "Creator profile photo",
                                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                    )
                                } else {
                                    Surface(Modifier.size(44.dp), shape = RoundedCornerShape(22.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer) {
                                        Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                            Text(creator.optString("username").take(1).uppercase())
                                        }
                                    }
                                }
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(creator.optString("full_name").ifBlank { creator.optString("username") },
                                        style = MaterialTheme.typography.titleSmall)
                                    Text("@${creator.optString("username")}" +
                                        if (creator.optBoolean("is_private")) " · Private" else "",
                                        style = MaterialTheme.typography.bodySmall)
                                    if (creator.optString("bio").isNotBlank()) {
                                        Text(creator.optString("bio"), maxLines = 1,
                                            style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
            if (search.trim().length >= 2) {
                Text("Video खोज", modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.titleMedium)
                when {
                    videoSearchLoading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    videoSearchError != null -> Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.Center) {
                        Text(videoSearchError.orEmpty(), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { search = "" }) { Text("Clear search") }
                    }
                    videoResults.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        Text("इस शब्द से कोई सार्वजनिक Video नहीं मिला।")
                    }
                    else -> LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(videoResults, key = { it.id }) { video -> NativeVideoCard(video, session, onOpenCreator = onOpenCreator) }
                    }
                }
            } else {
            // One compact, transparent horizontal selector keeps more vertical
            // room for the video. Feed tabs and categories share the same swipe row.
            if (!shortsFullScreen) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                items(listOf("For You", "Following", "Shorts", "Reels", "Long videos", "Discover", "Friends", "LIVE", "All", "Comedy", "Music", "Gaming", "Tech", "Vlogs").filter { name ->
                    name != "LIVE" || NativeRuntimeFeaturePolicy.isEnabled(runtimeConfig, "live_streaming")
                }) { name ->
                    val isFeedTab = name in listOf("For You", "Following", "Shorts", "Reels", "Long videos", "Discover", "Friends", "LIVE")
                    val selected = if (isFeedTab) feedMode == name else category == name
                    Column(
                        modifier = Modifier
                            .clickable {
                                if (name == "LIVE") onNavigate("Live")
                                else if (isFeedTab) selectFeedTab(name)
                                else selectCategory(name)
                            }
                            .padding(horizontal = 2.dp, vertical = 3.dp),
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                    ) {
                        Text(
                            name,
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                        )
                        Spacer(Modifier.height(2.dp))
                        Box(
                            Modifier
                                .width(if (selected) 18.dp else 0.dp)
                                .height(2.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
            }
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) { CircularProgressIndicator() }
                error != null -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                    Text(error.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { refresh++ }) { Text("Retry") }
                }
                visibleFeed.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Text("इस खोज में कोई वीडियो नहीं मिला।")
                }
                else -> Box(Modifier.fillMaxSize()) {
                    VerticalPager(
                        state = feedPagerState,
                        modifier = Modifier.fillMaxSize(),
                        key = { page -> visibleFeed[page].id },
                        beyondViewportPageCount = 0
                    ) { page ->
                        val video = visibleFeed[page]
                        val active = feedPagerState.currentPage == page &&
                            feedPagerState.isScrollInProgress.not()
                        if (video.type.equals("long", true)) {
                            // YouTube-style landscape layout: keep the complete 16:9 frame
                            // and its actions together instead of shrinking it inside a
                            // full-height portrait player.
                            Box(
                                modifier = Modifier.fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = 24.dp),
                                contentAlignment = androidx.compose.ui.Alignment.TopCenter
                            ) {
                                NativeVideoCard(
                                    video = video,
                                    session = session,
                                    isActive = active,
                                    immersive = false,
                                    feedSurface = NativeFeedSurfacePolicy.resolve(feedMode, video.type),
                                    onOpenCreator = onOpenCreator
                                )
                            }
                        } else {
                            NativeVideoCard(
                                video = video,
                                session = session,
                                isActive = active,
                                immersive = true,
                                fullScreenShorts = shortsFullScreen,
                                feedSurface = NativeFeedSurfacePolicy.resolve(feedMode, video.type),
                                onExitFullScreenShorts = { feedMode = "For You" },
                                onOpenCreator = onOpenCreator
                            )
                        }
                    }
                    if (loadingMore) {
                        Surface(
                            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(12.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                        ) {
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("अगले वीडियो लोड हो रहे हैं…")
                            }
                        }
                    } else if (pageError != null && canLoadMore) {
                        Surface(
                            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(12.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Text(pageError.orEmpty(), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                                TextButton(onClick = { pageRetry++ }) { Text("फिर कोशिश करें") }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun NativeCreatorAvatar(
    avatarUrl: String,
    username: String,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 44.dp
) {
    Box(
        modifier = Modifier.size(size).clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        if (avatarUrl.startsWith("https://")) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = "Open @${username.ifBlank { "creator" }} profile",
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Text(username.firstOrNull()?.uppercase() ?: "C",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun NativeVideoActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp), modifier = Modifier.widthIn(min = 48.dp)) {
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(46.dp)) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(27.dp))
        }
        Text(label, color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
internal fun NativeVideoCard(
    video: NativeVideo,
    session: NativeSession?,
    isActive: Boolean = false,
    immersive: Boolean = false,
    fullScreenShorts: Boolean = false,
    onExitFullScreenShorts: (() -> Unit)? = null,
    onOpenCreator: ((String) -> Unit)? = null,
    showPlayerControls: Boolean = !immersive,
    feedSurface: String? = null
) {
    val context = LocalContext.current
    val shareUrl = remember(video.id) {
        Uri.Builder().scheme("com.newstar.live").authority("video")
            .appendQueryParameter("video", video.id).build().toString()
    }
    var liked by remember(video.id, session?.userId) { mutableStateOf(false) }
    var likeCount by remember(video.id) { mutableIntStateOf(video.likes) }
    var likeBusy by remember(video.id) { mutableStateOf(false) }
    var likeError by remember(video.id) { mutableStateOf<String?>(null) }
    var commentsOpen by remember(video.id) { mutableStateOf(false) }
    var commentRows by remember(video.id) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var commentCount by remember(video.id) { mutableIntStateOf(0) }
    var floatingActionEmoji by remember(video.id) { mutableStateOf("") }
    var floatingActionToken by remember(video.id) { mutableIntStateOf(0) }
    val floatingActionOffset = remember(video.id) { Animatable(0f) }
    val floatingActionAlpha = remember(video.id) { Animatable(0f) }
    var commentLoading by remember(video.id) { mutableStateOf(false) }
    var commentDraft by remember(video.id) { mutableStateOf("") }
    var commentBusy by remember(video.id) { mutableStateOf(false) }
    var commentError by remember(video.id) { mutableStateOf<String?>(null) }
    var commentActionTarget by remember(video.id) { mutableStateOf<JSONObject?>(null) }
    var commentActionBusy by remember(video.id) { mutableStateOf(false) }
    var giftDialogOpen by remember(video.id) { mutableStateOf(false) }
    var giftBusy by remember(video.id) { mutableStateOf(false) }
    var giftBalance by remember(video.id) { mutableIntStateOf(-1) }
    var giftMessage by remember(video.id) { mutableStateOf<String?>(null) }
    var currentUsername by remember(session?.userId) { mutableStateOf("creator") }
    var followLabel by remember(video.id, session?.userId) { mutableStateOf("") }
    var followBusy by remember(video.id, session?.userId) { mutableStateOf(false) }
    var followError by remember(video.id, session?.userId) { mutableStateOf<String?>(null) }
    var downloadBusy by remember(video.id) { mutableStateOf(false) }
    var offlineSaved by remember(video.id) { mutableStateOf(false) }
    var downloadRequested by remember(video.id) { mutableStateOf(false) }
    var reportDialogOpen by remember(video.id) { mutableStateOf(false) }
    var blockCreatorDialogOpen by remember(video.id) { mutableStateOf(false) }
    var blockCreatorBusy by remember(video.id) { mutableStateOf(false) }
    var blockCreatorError by remember(video.id) { mutableStateOf<String?>(null) }
    var creatorBlocked by remember(video.id, session?.userId) { mutableStateOf(false) }
    var reportTargetType by remember(video.id) { mutableStateOf("video") }
    var reportTargetId by remember(video.id) { mutableStateOf(video.id) }
    var reportReason by remember(video.id) { mutableStateOf("spam") }
    var reportDetails by remember(video.id) { mutableStateOf("") }
    val reportViewModel: NativeContentReportViewModel = viewModel(key = "content-report-${video.id}")
    val reportState = reportViewModel.uiState
    val scope = rememberCoroutineScope()
    // Match the web feed's creator monetization gate before exposing native gifts.
    // The secure Edge Function independently validates every gift transaction.
    val openVideoGift: () -> Unit = {
        val current = session
        if (current == null) {
            Toast.makeText(context, "Gift भेजने के लिए पहले Login करें।", Toast.LENGTH_SHORT).show()
        } else if (!giftBusy) {
            giftBusy = true
            giftMessage = null
            scope.launch {
                try {
                    val access = JSONObject(
                        NativeSupabase.post(
                            "/rest/v1/rpc/get_creator_feature_access",
                            JSONObject(),
                            current
                        )
                    )
                    if (!access.optBoolean("video_gifts_access")) {
                        Toast.makeText(
                            context,
                            "Video Gifts, approved creator monetization के बाद ही उपलब्ध होंगे।",
                            Toast.LENGTH_LONG
                        ).show()
                        return@launch
                    }
                    giftDialogOpen = true
                    giftBalance = -1
                    val result = NativeSupabase.invokeFunction(
                        "video-gift",
                        JSONObject().put("action", "balance"),
                        current
                    )
                    if (!result.optBoolean("success")) {
                        throw IllegalStateException(result.optString("error", "Wallet balance नहीं मिला।"))
                    }
                    giftBalance = result.optInt("balance", 0)
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        e.message ?: "Gift eligibility या wallet balance verify नहीं हुआ।",
                        Toast.LENGTH_LONG
                    ).show()
                } finally {
                    giftBusy = false
                }
            }
        }
    }
    LaunchedEffect(session?.userId) {
        val current = session ?: return@LaunchedEffect
        try {
            val profile = NativeSupabase.get(
                "/rest/v1/creator_public_profiles?select=username&user_id=eq.${Uri.encode(current.userId)}&limit=1",
                current
            ).optJSONObject(0)
            currentUsername = profile?.optString("username")?.takeIf { it.isNotBlank() } ?: "creator"
        } catch (_: Exception) { }
    }
    LaunchedEffect(video.userId, session?.userId) {
        val current = session ?: run { followLabel = ""; return@LaunchedEffect }
        val creatorId = video.userId
        if (creatorId.isBlank() || creatorId == current.userId) { followLabel = ""; return@LaunchedEffect }
        try {
            val profile = NativeSupabase.get(
                "/rest/v1/creator_public_profiles?select=is_private&user_id=eq.${Uri.encode(creatorId)}&limit=1",
                current
            ).optJSONObject(0) ?: run { followLabel = ""; return@LaunchedEffect }
            val followed = NativeSupabase.get(
                "/rest/v1/followers?select=id&follower_id=eq.${Uri.encode(current.userId)}&following_id=eq.${Uri.encode(creatorId)}&limit=1",
                current
            )
            followLabel = if (followed.length() > 0) "Following" else if (profile.optBoolean("is_private")) {
                val requests = NativeSupabase.get(
                    "/rest/v1/follow_requests?select=id&requester_id=eq.${Uri.encode(current.userId)}&target_user_id=eq.${Uri.encode(creatorId)}&status=eq.pending&limit=1",
                    current
                )
                if (requests.length() > 0) "Requested" else "Request Follow"
            } else "Follow"
        } catch (e: Exception) {
            followError = e.message ?: "Follow status लोड नहीं हुआ।"
        }
    }
    LaunchedEffect(video.userId, session?.userId) {
        val current = session ?: run { creatorBlocked = false; return@LaunchedEffect }
        if (video.userId.isBlank() || video.userId == current.userId) {
            creatorBlocked = false
            return@LaunchedEffect
        }
        try {
            val rows = NativeSupabase.get(
                "/rest/v1/user_blocks?select=id&blocker_id=eq.${Uri.encode(current.userId)}&blocked_id=eq.${Uri.encode(video.userId)}&limit=1",
                current
            )
            creatorBlocked = rows.length() > 0
        } catch (_: Exception) { }
    }
    LaunchedEffect(video.id, session?.userId) {
        if (session != null) {
            try {
                val rows = NativeSupabase.get(
                    "/rest/v1/likes?select=id&user_id=eq.${Uri.encode(session.userId)}&video_id=eq.${Uri.encode(video.id)}&limit=1",
                    session
                )
                liked = rows.length() > 0
            } catch (e: Exception) {
                likeError = e.message ?: "Like status नहीं मिल सका।"
            }
        }
    }
    LaunchedEffect(video.id) {
        try {
            val rows = NativeSupabase.get("/rest/v1/video_comments?select=id&video_id=eq." + Uri.encode(video.id) + "&limit=1000", session)
            commentCount = rows.length()
        } catch (_: Exception) { }
    }
    LaunchedEffect(floatingActionToken) {
        if (floatingActionToken > 0) {
            floatingActionOffset.snapTo(0f)
            floatingActionAlpha.snapTo(1f)
            floatingActionOffset.animateTo(-150f, animationSpec = androidx.compose.animation.core.tween(850))
            floatingActionAlpha.animateTo(0f, animationSpec = androidx.compose.animation.core.tween(250))
            floatingActionEmoji = ""
        }
    }
    LaunchedEffect(video.id) {
        offlineSaved = withContext(Dispatchers.IO) {
            NativeOfflineDownloads.isDownloaded(context, video.id)
        }
    }
    LaunchedEffect(video.id, downloadRequested) {
        if (downloadRequested) {
            while (true) {
                val state = withContext(Dispatchers.IO) {
                    NativeOfflineDownloads.downloadState(context, video.id)
                }
                when (state) {
                    androidx.media3.exoplayer.offline.Download.STATE_COMPLETED -> {
                        offlineSaved = true
                        downloadRequested = false
                        break
                    }
                    androidx.media3.exoplayer.offline.Download.STATE_FAILED -> {
                        downloadRequested = false
                        Toast.makeText(context, "Offline download असफल हुआ। दोबारा कोशिश करें।", Toast.LENGTH_LONG).show()
                        break
                    }
                    else -> kotlinx.coroutines.delay(5_000)
                }
            }
        }
    }
    var playerRetry by remember(video.id) { mutableIntStateOf(0) }
    // Use the encoded media's real display ratio instead of fixed player heights.
    var videoAspectRatio by remember(video.id, video.type) {
        mutableFloatStateOf(if (video.type.equals("long", true)) 16f / 9f else 9f / 16f)
    }
    // Player/cache construction is device- and storage-dependent. Never let a
    // damaged cache or malformed media URL crash the whole authenticated feed.
    val playerCreation = remember(video.url, offlineSaved, playerRetry) {
        val cached = runCatching {
            val sourceFactory = NativeVideoCache.playbackDataSourceFactory(context, offlineSaved)
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(sourceFactory))
                .build().apply {
                    setMediaItem(MediaItem.fromUri(video.url))
                    prepare()
                    playWhenReady = false
                }
        }
        if (cached.isSuccess) {
            cached.getOrNull() to null
        } else {
            val fallback = runCatching {
                ExoPlayer.Builder(context).build().apply {
                    setMediaItem(MediaItem.fromUri(video.url))
                    prepare()
                    playWhenReady = false
                }
            }
            fallback.getOrNull() to (
                fallback.exceptionOrNull()?.localizedMessage
                    ?: cached.exceptionOrNull()?.localizedMessage
                    ?: "वीडियो प्लेयर शुरू नहीं हो सका।"
                )
        }
    }
    val exoPlayer = playerCreation.first
    var playerError by remember(video.id, playerCreation.second) {
        mutableStateOf(playerCreation.second)
    }
    DisposableEffect(exoPlayer) {
        val player = exoPlayer
        if (player == null) {
            onDispose { }
        } else {
            val listener = object : androidx.media3.common.Player.Listener {
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    playerError = error.localizedMessage
                        ?: "वीडियो चल नहीं सका। नेटवर्क जाँचकर दोबारा कोशिश करें।"
                }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == androidx.media3.common.Player.STATE_READY) playerError = null
                }
                override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                    if (!video.type.equals("long", true) && videoSize.width > 0 && videoSize.height > 0) {
                        val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                            videoSize.height.toFloat()
                        if (ratio.isFinite() && ratio in 0.35f..3.0f) {
                            videoAspectRatio = ratio
                        }
                    }
                }
            }
            player.addListener(listener)
            onDispose {
                player.removeListener(listener)
                player.release()
            }
        }
    }
    LaunchedEffect(isActive, playerRetry, exoPlayer, video.copyrightPlaybackPolicy) {
        val player = exoPlayer ?: return@LaunchedEffect
        try {
            // Honor a signed rights-holder mute policy without disabling the video itself.
            player.volume = if (video.copyrightPlaybackPolicy == "mute") 0f else 1f
            if (isActive) {
                if (player.playbackState == androidx.media3.common.Player.STATE_IDLE ||
                    player.playbackState == androidx.media3.common.Player.STATE_ENDED) player.prepare()
                player.playWhenReady = true
                player.play()
            } else {
                player.pause()
                player.playWhenReady = false
            }
        } catch (error: Exception) {
            playerError = error.localizedMessage ?: "वीडियो प्लेयर शुरू नहीं हो सका।"
        }
    }
    val watchTracker = remember(exoPlayer, video.id, session?.userId, session?.accessToken) {
        exoPlayer?.let { NativeVideoWatchTracker(session, video.id, it, feedSurface) }
    }
    DisposableEffect(watchTracker) {
        onDispose { watchTracker?.close() }
    }
    if (!creatorBlocked) {
    Card(
        modifier = if (immersive) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(0.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (immersive) androidx.compose.ui.graphics.Color.Black
                else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = if (immersive) Modifier.fillMaxSize() else Modifier) {
            // In Shorts mode the player owns the entire measured feed viewport.
            Box(
                modifier = if (immersive) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxWidth().aspectRatio(if (video.type.equals("long", true)) 16f / 9f else videoAspectRatio)
                }
            ) {
                if (exoPlayer != null) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx -> PlayerView(ctx).apply {
                            player = exoPlayer
                            // Feed swipes should not be intercepted by playback controls.
                            useController = !immersive || showPlayerControls
                            // Shorts fill the portrait viewport; landscape videos retain their
                            // full 16:9 frame without being squeezed into a tiny portrait window.
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        } },
                        update = { view ->
                            if (view.player !== exoPlayer) view.player = exoPlayer
                            view.useController = !immersive || showPlayerControls
                            // Always fit the complete encoded frame. ZOOM crops
                            // portrait shorts and was hiding the top/bottom content.
                            view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        Text("यह वीडियो अभी नहीं चल सका। Retry दबाकर फिर कोशिश करें।",
                            color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                if (video.hasCopyrightNotice) {
                    Surface(
                        modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(10.dp),
                        shape = CircleShape,
                        color = androidx.compose.ui.graphics.Color(0xFFD32F2F),
                        shadowElevation = 4.dp
                    ) {
                        Text(
                            text = if (video.copyrightStrike) "© STRIKE" else "©",
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            color = androidx.compose.ui.graphics.Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
                if (floatingActionEmoji.isNotBlank()) {
                    Text(
                        text = floatingActionEmoji,
                        modifier = Modifier.align(androidx.compose.ui.Alignment.Center)
                            .graphicsLayer {
                                translationY = floatingActionOffset.value
                                alpha = floatingActionAlpha.value
                                scaleX = 1.15f
                                scaleY = 1.15f
                            },
                        fontSize = 68.sp
                    )
                }
                if (playerError != null) {
                    Surface(
                        modifier = Modifier.align(androidx.compose.ui.Alignment.Center).padding(20.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                        ) {
                            Text(playerError.orEmpty(), color = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = {
                                playerError = null
                                playerRetry++
                            }) { Text("वीडियो फिर चलाएँ") }
                        }
                    }
                }
            if (immersive) {
                if (fullScreenShorts && onExitFullScreenShorts != null) {
                    Surface(
                        modifier = Modifier.align(androidx.compose.ui.Alignment.TopStart).padding(12.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f)
                    ) {
                        TextButton(onClick = onExitFullScreenShorts) {
                            Text("‹ Back", color = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
                // Shorts-style overlay: keep the video edge-to-edge and place
                // real actions on top of the video instead of below a clipped player.
                Column(
                    modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = if (fullScreenShorts) 24.dp else 92.dp),
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (onOpenCreator != null && video.userId.isNotBlank()) {
                        NativeCreatorAvatar(
                            avatarUrl = video.creatorAvatarUrl,
                            username = video.username,
                            onClick = { onOpenCreator(video.userId) },
                            size = 46.dp
                        )
                    }
                    TextButton(
                        enabled = session != null && !likeBusy,
                        onClick = {
                            val current = session ?: return@TextButton
                            likeBusy = true
                            likeError = null
                            scope.launch {
                                try {
                                    val user = Uri.encode(current.userId)
                                    val videoId = Uri.encode(video.id)
                                    if (liked) {
                                        NativeSupabase.delete("/rest/v1/likes?user_id=eq.$user&video_id=eq.$videoId", current)
                                        liked = false
                                        likeCount = (likeCount - 1).coerceAtLeast(0)
                                    } else {
                                        NativeSupabase.post("/rest/v1/likes",
                                            JSONObject().put("user_id", current.userId).put("video_id", video.id), current)
                                        liked = true
                                        likeCount += 1
                                        floatingActionEmoji = "♥"
                                        floatingActionToken += 1
                                    }
                                } catch (e: Exception) {
                                    likeError = e.message ?: "Like update नहीं हुआ।"
                                } finally { likeBusy = false }
                            }
                        }
                    ) { Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) { Icon(if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, contentDescription = "Like video", tint = if (liked) androidx.compose.ui.graphics.Color(0xFFFF3B70) else androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(27.dp)); Text(if (likeBusy) "…" else likeCount.toString(), color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall) } }
                    TextButton(
                        onClick = {
                            commentsOpen = true
                            commentError = null
                            commentLoading = true
                            scope.launch {
                                try {
                                    val rows = NativeSupabase.get(
                                        "/rest/v1/video_comments?select=id,user_id,username,comment,created_at&video_id=eq.${Uri.encode(video.id)}&order=created_at.asc&limit=100",
                                        session
                                    )
                                    commentRows = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
                                commentCount = maxOf(commentCount, commentRows.size)
                                } catch (e: Exception) { commentError = e.message ?: "Comments लोड नहीं हुए।" }
                                finally { commentLoading = false }
                            }
                        }
                    ) { Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) { Icon(Icons.Filled.ChatBubbleOutline, contentDescription = "Comments", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(27.dp)); Text(if (commentCount > 0) commentCount.toString() else "Comment", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1) } }
                    TextButton(
                        enabled = session != null && !giftBusy,
                        onClick = {
                            openVideoGift()
                        }
                    ) { Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) { Icon(Icons.Filled.CardGiftcard, contentDescription = "Send gift", tint = androidx.compose.ui.graphics.Color(0xFFFFC857), modifier = Modifier.size(27.dp)); Text("Gift", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall) } }
                    TextButton(
                        onClick = {
                            try {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "New Star Video")
                                    putExtra(Intent.EXTRA_TEXT, "${video.caption.ifBlank { "Watch this video on New Star" }}\n$shareUrl")
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share video"))
                            } catch (e: Exception) {
                                Toast.makeText(context, e.message ?: "Share नहीं हो सका।", Toast.LENGTH_LONG).show()
                            }
                        }
                    ) { Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) { Icon(Icons.Filled.Share, contentDescription = "Share video", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(27.dp)); Text("Share", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall) } }
                    TextButton(enabled = !downloadBusy && !downloadRequested, onClick = {
                        if (offlineSaved) {
                            runCatching { NativeOfflineDownloads.remove(context, video.id); offlineSaved = false }
                                .onFailure { Toast.makeText(context, it.message ?: "Download हट नहीं सका।", Toast.LENGTH_LONG).show() }
                        } else {
                            downloadBusy = true
                            try { NativeOfflineDownloads.enqueue(context, video.id, video.url); downloadRequested = true; Toast.makeText(context, "Video download शुरू हुआ।", Toast.LENGTH_SHORT).show() }
                            catch (e: Exception) { Toast.makeText(context, e.message ?: "Download शुरू नहीं हुआ।", Toast.LENGTH_LONG).show() }
                            finally { downloadBusy = false }
                        }
                    }) { Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) { Icon(Icons.Filled.Download, contentDescription = "Download video", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(27.dp)); Text(if (offlineSaved) "Saved" else if (downloadRequested) "Saving…" else "Download", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall) } }
                }
                Column(
                    modifier = Modifier.align(androidx.compose.ui.Alignment.BottomStart)
                        .fillMaxWidth(0.78f).padding(start = 14.dp, end = 8.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        "@${video.username.ifBlank { "creator" }}",
                        modifier = Modifier.then(if (onOpenCreator != null && video.userId.isNotBlank()) Modifier.clickable { onOpenCreator(video.userId) } else Modifier),
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    if (video.caption.isNotBlank()) {
                        Text(video.caption, color = androidx.compose.ui.graphics.Color.White, maxLines = 3)
                    }
                    if (likeError != null) Text(likeError.orEmpty(), color = androidx.compose.ui.graphics.Color.White,
                        style = MaterialTheme.typography.labelSmall)
                    if (followLabel.isNotBlank()) {
                        TextButton(
                            enabled = session != null && !followBusy && followLabel != "Requested",
                            onClick = {
                                val current = session ?: return@TextButton
                                followBusy = true
                                scope.launch {
                                    try {
                                        when (followLabel) {
                                            "Following" -> {
                                                val rows = NativeSupabase.get(
                                                    "/rest/v1/followers?select=id&follower_id=eq.${Uri.encode(current.userId)}&following_id=eq.${Uri.encode(video.userId)}&limit=1", current)
                                                val id = rows.optJSONObject(0)?.optString("id").orEmpty()
                                                if (id.isBlank()) throw IllegalStateException("Follow record नहीं मिला।")
                                                NativeSupabase.delete("/rest/v1/followers?id=eq.${Uri.encode(id)}&follower_id=eq.${Uri.encode(current.userId)}", current)
                                                followLabel = "Follow"
                                            }
                                            "Request Follow" -> {
                                                NativeSupabase.post("/rest/v1/follow_requests",
                                                    JSONObject().put("requester_id", current.userId)
                                                        .put("target_user_id", video.userId).put("status", "pending"), current)
                                                followLabel = "Requested"
                                            }
                                            "Follow" -> {
                                                NativeSupabase.post("/rest/v1/followers",
                                                    JSONObject().put("follower_id", current.userId).put("following_id", video.userId), current)
                                                followLabel = "Following"
                                            }
                                        }
                                    } catch (e: Exception) { followError = e.message ?: "Follow update नहीं हुआ।" }
                                    finally { followBusy = false }
                                }
                            }
                        ) { Text(if (followBusy) "…" else if (followLabel == "Following") "Following" else "+ Follow",
                            color = androidx.compose.ui.graphics.Color.White) }
                    }
                }
            }
            }
            if (!immersive) Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (video.caption.isNotBlank()) {
                    Text(
                        video.caption,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 3
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    if (onOpenCreator != null && video.userId.isNotBlank()) {
                        NativeCreatorAvatar(
                            avatarUrl = video.creatorAvatarUrl,
                            username = video.username,
                            onClick = { onOpenCreator(video.userId) },
                            size = 42.dp
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        "@${video.username.ifBlank { "creator" }}",
                        modifier = Modifier.weight(1f).then(if (onOpenCreator != null && video.userId.isNotBlank()) Modifier.clickable { onOpenCreator(video.userId) } else Modifier),
                        fontWeight = FontWeight.Bold
                    )
                    if (followLabel.isNotBlank()) {
                        TextButton(
                            modifier = Modifier.height(30.dp),
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                            enabled = session != null && !followBusy && followLabel != "Requested",
                            onClick = {
                                val current = session ?: return@TextButton
                                val creatorId = video.userId
                                followBusy = true
                                followError = null
                                scope.launch {
                                    try {
                                        when (followLabel) {
                                            "Following" -> {
                                                val rows = NativeSupabase.get(
                                                    "/rest/v1/followers?select=id&follower_id=eq.${Uri.encode(current.userId)}&following_id=eq.${Uri.encode(creatorId)}&limit=1",
                                                    current
                                                )
                                                val rowId = rows.optJSONObject(0)?.optString("id").orEmpty()
                                                if (rowId.isBlank()) throw IllegalStateException("Follow record नहीं मिला।")
                                                NativeSupabase.delete(
                                                    "/rest/v1/followers?id=eq.${Uri.encode(rowId)}&follower_id=eq.${Uri.encode(current.userId)}",
                                                    current
                                                )
                                                followLabel = "Follow"
                                            }
                                            "Request Follow" -> {
                                                NativeSupabase.post(
                                                    "/rest/v1/follow_requests",
                                                    JSONObject().put("requester_id", current.userId).put("target_user_id", creatorId).put("status", "pending"),
                                                    current
                                                )
                                                followLabel = "Requested"
                                            }
                                            "Follow" -> {
                                                NativeSupabase.post(
                                                    "/rest/v1/followers",
                                                    JSONObject().put("follower_id", current.userId).put("following_id", creatorId),
                                                    current
                                                )
                                                followLabel = "Following"
                                            }
                                        }
                                    } catch (e: Exception) {
                                        followError = e.message ?: "Follow update नहीं हुआ।"
                                    } finally { followBusy = false }
                                }
                            }
                        ) { Text(if (followBusy) "…" else followLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), maxLines = 1) }
                    }
                }
                if (followError != null) Text(followError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    "${video.category.ifBlank { "Video" }} · ${video.views} views · $likeCount likes",
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (likeError != null) Text(likeError.orEmpty(), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    TextButton(
                        enabled = session != null && !likeBusy,
                        onClick = {
                            val current = session ?: return@TextButton
                            likeBusy = true
                            likeError = null
                            scope.launch {
                                try {
                                    val user = Uri.encode(current.userId)
                                    val videoId = Uri.encode(video.id)
                                    if (liked) {
                                        NativeSupabase.delete(
                                            "/rest/v1/likes?user_id=eq.$user&video_id=eq.$videoId",
                                            current
                                        )
                                        liked = false
                                        likeCount = (likeCount - 1).coerceAtLeast(0)
                                    } else {
                                        NativeSupabase.post(
                                            "/rest/v1/likes",
                                            JSONObject().put("user_id", current.userId).put("video_id", video.id),
                                            current
                                        )
                                        liked = true
                                        likeCount += 1
                                    }
                                } catch (e: Exception) {
                                    likeError = e.message ?: "Like update नहीं हुआ।"
                                } finally { likeBusy = false }
                            }
                        }
                    ) { Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Icon(if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, contentDescription = "Like video", tint = if (liked) androidx.compose.ui.graphics.Color(0xFFFF3B70) else MaterialTheme.colorScheme.onSurface); Text(if (likeBusy) "…" else "Like $likeCount") } }
                    TextButton(onClick = {
                        commentsOpen = true
                        commentError = null
                        commentLoading = true
                        scope.launch {
                            try {
                                val rows = NativeSupabase.get(
                                    "/rest/v1/video_comments?select=id,user_id,username,comment,created_at&video_id=eq.${Uri.encode(video.id)}&order=created_at.asc&limit=100",
                                    session
                                )
                                commentRows = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
                            } catch (e: Exception) {
                                commentError = e.message ?: "Comments लोड नहीं हुए।"
                            } finally { commentLoading = false }
                        }
                    }) { Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Icon(Icons.Filled.ChatBubbleOutline, contentDescription = "Comments"); Text("Comment") } }
                    TextButton(
                        onClick = {
                            val shareText = buildString {
                                append(video.caption.ifBlank { "Watch this video on New Star" })
                                append("\n")
                                append(shareUrl)
                            }
                            try {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "New Star Video")
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share video"))
                            } catch (e: Exception) {
                                Toast.makeText(context, e.message ?: "Share नहीं हो सका।", Toast.LENGTH_LONG).show()
                            }
                        }
                    ) { Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Icon(Icons.Filled.Share, contentDescription = "Share video"); Text("Share") } }
                    TextButton(
                        enabled = !downloadBusy && !downloadRequested,
                        onClick = {
                            if (offlineSaved) {
                                try {
                                    NativeOfflineDownloads.remove(context, video.id)
                                    offlineSaved = false
                                    Toast.makeText(context, "Offline copy हटाई जा रही है।", Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, e.message ?: "Offline copy नहीं हट सकी।", Toast.LENGTH_LONG).show()
                                }
                                return@TextButton
                            }
                            downloadBusy = true
                            try {
                                NativeOfflineDownloads.enqueue(context, video.id, video.url)
                                downloadRequested = true
                                Toast.makeText(
                                    context,
                                    "Offline download शुरू हुआ। HLS और MP4 app storage में सेव होंगे; notification में progress देखें।",
                                    Toast.LENGTH_LONG
                                ).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, e.message ?: "यह video format offline download के लिए समर्थित नहीं है।", Toast.LENGTH_LONG).show()
                            } finally {
                                downloadBusy = false
                            }
                        }
                    ) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Filled.Download, contentDescription = "Download video")
                            Text(when { downloadBusy -> "Starting…"; offlineSaved -> "Remove offline"; downloadRequested -> "Downloading…"; else -> "Download" })
                        }
                    }
                    TextButton(
                        onClick = {
                            try {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("New Star video", shareUrl))
                                Toast.makeText(context, "Video link कॉपी हो गया।", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, e.message ?: "Link कॉपी नहीं हुआ।", Toast.LENGTH_LONG).show()
                            }
                        }
                    ) { Text("Copy link") }
                    TextButton(
                        enabled = session != null && !reportState.isSubmitting,
                        onClick = {
                            reportTargetType = "video"
                            reportTargetId = video.id
                            reportReason = "spam"
                            reportDetails = ""
                            reportViewModel.reset()
                            reportDialogOpen = true
                        }
                    ) { Text("Report") }
                    if (session != null && video.userId.isNotBlank() && video.userId != session.userId) {
                        TextButton(
                            enabled = !blockCreatorBusy,
                            onClick = {
                                blockCreatorError = null
                                blockCreatorDialogOpen = true
                            }
                        ) { Text("Block creator") }
                    }
                    TextButton(
                        enabled = session != null && !giftBusy,
                        onClick = {
                            openVideoGift()
                        }
                    ) { Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Icon(Icons.Filled.CardGiftcard, contentDescription = "Send gift", tint = androidx.compose.ui.graphics.Color(0xFFFFC857)); Text("Gift") } }
                }
            }
        }
    }
    }
    if (blockCreatorDialogOpen) {
        val current = session
        AlertDialog(
            onDismissRequest = { if (!blockCreatorBusy) blockCreatorDialogOpen = false },
            title = { Text("Block creator?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("इस creator को block करने पर उनके videos आपके Home, Following और Search feed से छिपेंगे। आप Settings → Blocked Accounts से बाद में unblock कर सकते हैं।")
                    if (blockCreatorError != null) {
                        Text(blockCreatorError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = current != null && !blockCreatorBusy,
                    onClick = {
                        val actor = current ?: return@TextButton
                        blockCreatorBusy = true
                        blockCreatorError = null
                        scope.launch {
                            try {
                                NativeSupabase.post(
                                    "/rest/v1/user_blocks",
                                    JSONObject().put("blocker_id", actor.userId).put("blocked_id", video.userId),
                                    actor
                                )
                                creatorBlocked = true
                                blockCreatorDialogOpen = false
                                Toast.makeText(context, "Creator block हो गया। Settings से unblock कर सकते हैं।", Toast.LENGTH_LONG).show()
                            } catch (error: Exception) {
                                val detail = error.message ?: "Creator block नहीं हुआ।"
                                if (detail.contains("409") || detail.contains("duplicate", true)) {
                                    creatorBlocked = true
                                    blockCreatorDialogOpen = false
                                    Toast.makeText(context, "यह creator पहले से blocked है।", Toast.LENGTH_SHORT).show()
                                } else blockCreatorError = detail
                            } finally { blockCreatorBusy = false }
                        }
                    }
                ) { Text(if (blockCreatorBusy) "Blocking…" else "Block creator") }
            },
            dismissButton = {
                TextButton(enabled = !blockCreatorBusy, onClick = { blockCreatorDialogOpen = false }) { Text("Cancel") }
            }
        )
    }
    if (reportDialogOpen) {
        val current = session
        val reasons = listOf(
            "copyright" to "Copyright",
            "harassment" to "Harassment or bullying",
            "spam" to "Spam",
            "scam" to "Scam or misleading content",
            "nudity_or_sexual_content" to "Sexual content",
            "violence" to "Violence",
            "dangerous_content" to "Dangerous content",
            "child_safety" to "Child safety",
            "privacy" to "Privacy violation",
            "other" to "Other"
        )
        AlertDialog(
            onDismissRequest = { if (!reportState.isSubmitting) reportDialogOpen = false },
            title = { Text(if (reportState.isSubmitted) "Report submitted" else "Report content") },
            text = {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (reportState.isSubmitted) {
                        Text("आपकी report सुरक्षित रूप से भेज दी गई है। हमारी moderation team इसकी समीक्षा करेगी।")
                    } else {
                        Text("आप किसकी report करना चाहते हैं?")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = reportTargetType == "video",
                                onClick = { reportTargetType = "video" },
                                enabled = !reportState.isSubmitting,
                                label = { Text("Video") }
                            )
                            FilterChip(
                                selected = reportTargetType == "user",
                                onClick = { reportTargetType = "user" },
                                enabled = !reportState.isSubmitting && video.userId.isNotBlank(),
                                label = { Text("Creator") }
                            )
                            if (reportTargetType == "comment") {
                                FilterChip(
                                    selected = true,
                                    onClick = { },
                                    enabled = false,
                                    label = { Text("Comment") }
                                )
                            }
                        }
                        Text("कारण चुनें")
                        LazyColumn(
                            Modifier.heightIn(max = 210.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(reasons) { item ->
                                val (value, label) = item
                                Row(
                                    Modifier.fillMaxWidth().clickable(enabled = !reportState.isSubmitting) {
                                        reportReason = value
                                    }.padding(vertical = 5.dp),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = reportReason == value,
                                        onClick = { reportReason = value },
                                        enabled = !reportState.isSubmitting
                                    )
                                    Text(label, modifier = Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                        OutlinedTextField(
                            value = reportDetails,
                            onValueChange = { reportDetails = it.take(1200) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("अतिरिक्त जानकारी (वैकल्पिक)") },
                            minLines = 2,
                            maxLines = 4,
                            enabled = !reportState.isSubmitting
                        )
                        if (reportState.error != null) {
                            Text(reportState.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                if (reportState.isSubmitted) {
                    TextButton(onClick = { reportDialogOpen = false }) { Text("Done") }
                } else {
                    TextButton(
                        enabled = current != null && !reportState.isSubmitting &&
                            (reportTargetType != "user" || video.userId.isNotBlank()) &&
                            (reportTargetType != "comment" || reportTargetId.isNotBlank()),
                        onClick = {
                            val reporter = current ?: return@TextButton
                            val targetId = when (reportTargetType) {
                                "user" -> video.userId
                                "comment" -> reportTargetId
                                else -> video.id
                            }
                            reportViewModel.submit(
                                reporter,
                                reportTargetType,
                                targetId,
                                reportReason,
                                reportDetails.trim().takeIf { it.isNotBlank() }
                            )
                        }
                    ) { Text(if (reportState.isSubmitting) "Sending…" else "Submit report") }
                }
            },
            dismissButton = {
                if (!reportState.isSubmitted) {
                    TextButton(onClick = { reportDialogOpen = false }, enabled = !reportState.isSubmitting) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
    if (giftDialogOpen) {
        val giftOptions = listOf(
            "Rose" to 1, "Coffee" to 5, "Heart" to 10, "Glasses" to 20,
            "TikTok" to 50, "Car" to 100, "Ring" to 200, "Yacht" to 500,
            "Lion" to 1000, "Diamond" to 1500, "Crown" to 2000, "Jet" to 3000,
            "Castle" to 5000, "Dragon" to 10000, "Galaxy" to 20000, "Universe" to 50000
        )
        AlertDialog(
            onDismissRequest = { if (!giftBusy) giftDialogOpen = false },
            title = { Text("Send a Gift") },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(if (giftBalance >= 0) "Available coins: $giftBalance" else "Wallet balance checking…")
                    if (giftMessage != null) {
                        Text(giftMessage.orEmpty(), color = if (giftMessage.orEmpty().startsWith("Gift sent")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    }
                    LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(giftOptions) { option ->
                            val (giftName, coins) = option
                            TextButton(
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !giftBusy && giftBalance >= coins,
                                onClick = {
                                    val current = session ?: return@TextButton
                                    giftBusy = true
                                    giftMessage = null
                                    scope.launch {
                                        try {
                                            val result = NativeSupabase.invokeFunction(
                                                "video-gift",
                                                JSONObject()
                                                    .put("action", "send")
                                                    .put("videoId", video.id)
                                                    .put("giftName", giftName)
                                                    .put("coins", coins)
                                                    .put("requestId", UUID.randomUUID().toString()),
                                                current
                                            )
                                            if (!result.optBoolean("success")) {
                                                throw IllegalStateException(result.optString("error", "Gift नहीं भेजा जा सका।"))
                                            }
                                            giftMessage = "Gift sent: $giftName · $coins coins"
                                            floatingActionEmoji = "🎁"
                                            floatingActionToken += 1
                                            val balance = NativeSupabase.invokeFunction(
                                                "video-gift", JSONObject().put("action", "balance"), current
                                            )
                                            if (balance.optBoolean("success")) giftBalance = balance.optInt("balance", giftBalance)
                                        } catch (e: Exception) {
                                            giftMessage = e.message ?: "Gift भेजना असफल हुआ।"
                                        } finally { giftBusy = false }
                                    }
                                }
                            ) {
                                Text("$giftName · $coins coins")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !giftBusy, onClick = { giftDialogOpen = false }) { Text("Close") }
            }
        )
    }
    if (commentsOpen) {
        AlertDialog(
            onDismissRequest = { if (!commentBusy) commentsOpen = false },
            title = { Text("Comments (${commentRows.size})") },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(commentRows) { row ->
                            Column(Modifier.fillMaxWidth()) {
                                Text("@${row.optString("username").ifBlank { "creator" }}",
                                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    row.optString("comment"),
                                    modifier = Modifier.pointerInput(row.optString("id")) {
                                        detectTapGestures(
                                            onLongPress = { commentActionTarget = row }
                                        )
                                    }
                                )
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    Text(row.optString("created_at"), style = MaterialTheme.typography.labelSmall)
                                    TextButton(
                                        enabled = session != null && !reportState.isSubmitting,
                                        onClick = {
                                            reportTargetType = "comment"
                                            reportTargetId = row.optString("id")
                                            reportReason = "harassment"
                                            reportDetails = ""
                                            reportViewModel.reset()
                                            reportDialogOpen = true
                                        }
                                    ) { Text("Report comment") }
                                }
                            }
                            Divider()
                        }
                    }
                    if (commentLoading) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    } else if (commentRows.isEmpty() && commentError == null) {
                        Text("अभी कोई Comment नहीं है। पहला Comment करें।")
                    }
                    if (commentError != null) Text(commentError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    OutlinedTextField(
                        value = commentDraft,
                        onValueChange = { if (it.length <= 2000) commentDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("अपना Comment लिखें") },
                        minLines = 2,
                        enabled = session != null && !commentBusy
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = session != null && commentDraft.isNotBlank() && !commentBusy,
                    onClick = {
                        val current = session ?: return@TextButton
                        val message = commentDraft.trim()
                        commentBusy = true
                        commentError = null
                        scope.launch {
                            try {
                                NativeSupabase.post(
                                    "/rest/v1/video_comments",
                                    JSONObject().put("video_id", video.id)
                                        .put("user_id", current.userId)
                                        .put("username", currentUsername)
                                        .put("comment", message),
                                    current
                                )
                                commentDraft = ""
                                commentLoading = true
                                val rows = NativeSupabase.get(
                                    "/rest/v1/video_comments?select=id,user_id,username,comment,created_at&video_id=eq.${Uri.encode(video.id)}&order=created_at.asc&limit=100",
                                    current
                                )
                                commentRows = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
                            } catch (e: Exception) {
                                commentError = e.message ?: "Comment भेजा नहीं गया।"
                            } finally { commentLoading = false; commentBusy = false }
                        }
                    }
                ) { Text(if (commentBusy) "Sending…" else "Send") }
            },
            dismissButton = {
                TextButton(onClick = { commentsOpen = false }, enabled = !commentBusy) { Text("Close") }
            }
        )
    }
    val commentAction = commentActionTarget
    if (commentAction != null) {
        val authorId = commentAction.optString("user_id")
        // A commenter may remove their own comment; the video owner may
        // also moderate any comment on their video (enforced by the RLS policy).
        val canDelete = session?.userId == authorId || session?.userId == video.userId
        val canBlock = !authorId.isBlank() && authorId != session?.userId
        AlertDialog(
            onDismissRequest = { if (!commentActionBusy) commentActionTarget = null },
            title = { Text("Comment options") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("@${commentAction.optString("username").ifBlank { "creator" }}")
                    Text(commentAction.optString("comment"), maxLines = 4)
                    Text(
                        if (canDelete) "आप अपने वीडियो से इस Comment को हटा सकते हैं।"
                        else "इस Comment को Report करें या इसके Creator को Block करें।",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (commentActionBusy) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Please wait…")
                        }
                    }
                }
            },
            confirmButton = {
                if (canDelete) {
                    TextButton(
                        enabled = !commentActionBusy,
                        onClick = {
                            val current = session ?: return@TextButton
                            commentActionBusy = true
                            scope.launch {
                                try {
                                    val id = Uri.encode(commentAction.optString("id"))
                                    NativeSupabase.delete(
                                        "/rest/v1/video_comments?id=eq.$id&video_id=eq.${Uri.encode(video.id)}",
                                        current
                                    )
                                    commentRows = commentRows.filterNot { it.optString("id") == commentAction.optString("id") }
                                    commentCount = (commentCount - 1).coerceAtLeast(0)
                                    commentActionTarget = null
                                    Toast.makeText(context, "Comment delete हो गया।", Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    commentError = e.message ?: "Comment delete नहीं हुआ।"
                                } finally { commentActionBusy = false }
                            }
                        }
                    ) { Text("Delete comment", color = MaterialTheme.colorScheme.error) }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (session != null && authorId.isNotBlank() && authorId != session.userId) {
                        TextButton(
                            enabled = !commentActionBusy && !reportState.isSubmitting,
                            onClick = {
                                reportTargetType = "comment"
                                reportTargetId = commentAction.optString("id")
                                reportReason = "harassment"
                                reportDetails = ""
                                reportViewModel.reset()
                                commentActionTarget = null
                                reportDialogOpen = true
                            }
                        ) { Text("Report comment") }
                    }
                    if (canBlock) {
                        TextButton(
                            enabled = !commentActionBusy,
                            onClick = {
                                val current = session ?: return@TextButton
                                commentActionBusy = true
                                scope.launch {
                                    try {
                                        val blocked = Uri.encode(authorId)
                                        val existing = NativeSupabase.get(
                                            "/rest/v1/user_blocks?select=id&blocker_id=eq.${Uri.encode(current.userId)}&blocked_id=eq.$blocked&limit=1",
                                            current
                                        )
                                        if (existing.length() == 0) {
                                            NativeSupabase.post(
                                                "/rest/v1/user_blocks",
                                                JSONObject().put("blocker_id", current.userId).put("blocked_id", authorId),
                                                current
                                            )
                                        }
                                        commentActionTarget = null
                                        Toast.makeText(context, "Creator block हो गया।", Toast.LENGTH_SHORT).show()
                                    } catch (e: Exception) {
                                        commentError = e.message ?: "Creator block नहीं हुआ।"
                                    } finally { commentActionBusy = false }
                                }
                            }
                        ) { Text("Block creator") }
                    }
                    TextButton(
                        enabled = !commentActionBusy,
                        onClick = { commentActionTarget = null }
                    ) { Text("Close") }
                }
            }
        )
    }
}

private object NativeFeed {
    private suspend fun creatorAvatarUrls(rows: List<JSONObject>, session: NativeSession?): Map<String, String> {
        val ids = rows.mapNotNull { it.optString("user_id").takeIf { id -> id.isNotBlank() } }.distinct()
        if (ids.isEmpty()) return emptyMap()
        val filter = Uri.encode("(" + ids.joinToString(",") + ")")
        return try {
            val profiles = NativeSupabase.get(
                "/rest/v1/creator_public_profiles?select=user_id,avatar_url&user_id=in.$filter",
                session
            )
            (0 until profiles.length()).mapNotNull { index ->
                val profile = profiles.optJSONObject(index) ?: return@mapNotNull null
                val id = profile.optString("user_id")
                val avatar = profile.optString("avatar_url")
                if (id.isNotBlank() && avatar.startsWith("https://")) id to avatar else null
            }.toMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private suspend fun blockedCreatorIds(session: NativeSession?): Set<String> {
        if (session == null) return emptySet()
        val rows = NativeSupabase.get(
            "/rest/v1/user_blocks?select=blocked_id&blocker_id=eq.${Uri.encode(session.userId)}&limit=1000",
            session
        )
        return (0 until rows.length()).mapNotNull { index ->
            rows.optJSONObject(index)?.optString("blocked_id")?.takeIf { it.isNotBlank() }
        }.toSet()
    }

    suspend fun search(term: String, session: NativeSession?): List<NativeVideo> = withContext(Dispatchers.IO) {
        val safeTerm = term.trim().take(100)
        require(safeTerm.length >= 2) { "कम से कम 2 अक्षर लिखें।" }
        val pattern = Uri.encode("(caption.ilike.*$safeTerm*,username.ilike.*$safeTerm*,category.ilike.*$safeTerm*)")
        val rows = NativeSupabase.get(
            "/rest/v1/videos?select=id,caption,username,category,likes_count,views_count,video_type,user_id,music_copyright_status,music_copyright_playback_policy,music_copyright_strike&visibility=eq.public&or=$pattern&order=created_at.desc&limit=30",
            session
        )
        if (rows.length() == 0) return@withContext emptyList()
        val blockedIds = blockedCreatorIds(session)
        val videoIds = JSONArray()
        val byId = LinkedHashMap<String, JSONObject>()
        for (index in 0 until rows.length()) {
            val row = rows.optJSONObject(index) ?: continue
            val id = row.optString("id")
            if (id.isNotBlank() && row.optString("user_id") !in blockedIds) {
                byId[id] = row
                videoIds.put(id)
            }
        }
        if (videoIds.length() == 0) return@withContext emptyList()
        val resolved = post("$API_BASE/functions/v1/video-url", JSONObject().put("video_ids", videoIds), session) as? JSONObject
            ?: throw IllegalStateException("Video search playback response invalid.")
        if (!resolved.optBoolean("ok")) throw IllegalStateException("Video search playback URL resolve नहीं हुआ।")
        val urls = resolved.optJSONObject("urls") ?: JSONObject()
        val avatarUrls = creatorAvatarUrls(byId.values.toList(), session)
        byId.mapNotNull { (id, row) ->
            val playback = urls.optString(id).takeIf { it.startsWith("https://") } ?: return@mapNotNull null
            NativeVideo(id, playback, row.optString("caption"), row.optString("username"),
                row.optString("category"), row.optInt("likes_count"), row.optInt("views_count"),
                row.optString("video_type").ifBlank { "short" }, row.optString("user_id"),
                avatarUrls[row.optString("user_id")].orEmpty(),
                row.optString("music_copyright_status", "clear"),
                row.optString("music_copyright_playback_policy", "review"),
                row.optBoolean("music_copyright_strike"))
        }
    }

    const val PAGE_SIZE = 50

    suspend fun load(
        category: String,
        videoType: String? = null,
        session: NativeSession? = null,
        offset: Int = 0
    ): List<NativeVideo> = withContext(Dispatchers.IO) {
        val safeOffset = offset.coerceAtLeast(0)
        val args = JSONObject().put("p_limit", PAGE_SIZE).put("p_offset", safeOffset)
            .put("p_video_type", videoType ?: JSONObject.NULL)
            .put("p_category", if (category == "All") JSONObject.NULL else category)
            .put("p_search", JSONObject.NULL)
        val cohortArgs = JSONObject()
            .put("p_limit", PAGE_SIZE)
            .put("p_video_type", videoType ?: JSONObject.NULL)
            .put("p_category", if (category == "All") JSONObject.NULL else category)
        val cohortRows = runCatching {
            post("$API_BASE/rest/v1/rpc/get_video_distribution_cohort_feed", cohortArgs, session) as? JSONArray
        }.getOrNull()
        val response = post("$API_BASE/rest/v1/rpc/get_recommended_video_feed_v2", args, session) as? JSONArray
            ?: throw IllegalStateException("Recommended feed response invalid.")
        val orderedRows = LinkedHashMap<String, JSONObject>()
        if (cohortRows != null) {
            for (index in 0 until cohortRows.length()) {
                val row = cohortRows.optJSONObject(index) ?: continue
                val id = row.optString("id")
                if (id.isNotBlank()) orderedRows.putIfAbsent(id, row)
            }
        }
        for (index in 0 until response.length()) {
            val row = response.optJSONObject(index) ?: continue
            // Short videos must come from the recipient cohort RPC; v2 remains the long-form ranking source.
            val rowType = row.optString("video_type").lowercase()
            val legacyPortrait = rowType.isBlank() &&
                row.optInt("height", 0) > row.optInt("width", 0)
            if (rowType == "short" || legacyPortrait) continue
            val id = row.optString("id")
            if (id.isNotBlank()) orderedRows.putIfAbsent(id, row)
        }
        var sourceRows = orderedRows.values.take(PAGE_SIZE)
        if (sourceRows.isEmpty()) return@withContext emptyList()
        val blockedIds = blockedCreatorIds(session)
        sourceRows = sourceRows.filter { it.optString("user_id") !in blockedIds }
        if (sourceRows.isEmpty()) return@withContext emptyList()
        val byId = LinkedHashMap<String, JSONObject>()
        val ids = JSONArray()
        for (row in sourceRows) {
            val id = row.optString("id")
            if (id.isNotBlank() && !byId.containsKey(id)) {
                byId[id] = row
                ids.put(id)
            }
        }
        if (ids.length() == 0) return@withContext emptyList()
        val resolved = post("$API_BASE/functions/v1/video-url", JSONObject().put("video_ids", ids), session) as? JSONObject
            ?: throw IllegalStateException("Video URL response invalid.")
        if (!resolved.optBoolean("ok")) throw IllegalStateException("वीडियो एक्सेस सत्यापित नहीं हुआ।")
        val urls = resolved.optJSONObject("urls") ?: JSONObject()
        val avatarUrls = creatorAvatarUrls(byId.values.toList(), session)
        // The ranking RPC intentionally returns a compact feed projection and omits
        // copyright fields. Load the video-level rights label separately so a match
        // or formal strike is visible without filtering the playable video.
        val copyrightFilter = Uri.encode("(" + byId.keys.joinToString(",") + ")")
        val copyrightRows = runCatching {
            NativeSupabase.get(
                "/rest/v1/videos?select=id,music_copyright_status,music_copyright_playback_policy,music_copyright_strike&id=in.$copyrightFilter",
                session
            )
        }.getOrNull()
        val copyrightById = copyrightRows?.let { rows ->
            (0 until rows.length()).mapNotNull { index ->
                rows.optJSONObject(index)?.let { row -> row.optString("id").takeIf { it.isNotBlank() }?.let { it to row } }
            }.toMap()
        }.orEmpty()
        byId.mapNotNull { (id, row) ->
            val playback = urls.optString(id).takeIf { it.startsWith("https://") } ?: return@mapNotNull null
            NativeVideo(id, playback, row.optString("caption").takeUnless { it == "null" }.orEmpty(),
                row.optString("username").takeUnless { it == "null" }.orEmpty(),
                row.optString("category").takeUnless { it == "null" }.orEmpty(),
                row.optInt("likes_count"), row.optInt("views_count"),
                row.optString("video_type").ifBlank { "short" }, row.optString("user_id"),
                avatarUrls[row.optString("user_id")].orEmpty(),
                copyrightById[id]?.optString("music_copyright_status", "clear") ?: "clear",
                copyrightById[id]?.optString("music_copyright_playback_policy", "review") ?: "review",
                copyrightById[id]?.optBoolean("music_copyright_strike") ?: false)
        }
    }

    suspend fun loadFollowing(session: NativeSession, offset: Int = 0): List<NativeVideo> = withContext(Dispatchers.IO) {
        val safeOffset = offset.coerceAtLeast(0)
        val followRows = NativeSupabase.get(
            "/rest/v1/followers?select=following_id&follower_id=eq." + Uri.encode(session.userId) + "&limit=500",
            session
        )
        val creatorIds = (0 until followRows.length()).mapNotNull {
            followRows.optJSONObject(it)?.optString("following_id")?.takeIf { id -> id.isNotBlank() }
        }.distinct()
        if (creatorIds.isEmpty()) return@withContext emptyList()
        val blockedIds = blockedCreatorIds(session)
        val visibleCreatorIds = creatorIds.filterNot { it in blockedIds }
        if (visibleCreatorIds.isEmpty()) return@withContext emptyList()
        val idsFilter = Uri.encode("(" + visibleCreatorIds.joinToString(",") + ")")
        val rows = NativeSupabase.get(
            "/rest/v1/videos?select=id,caption,username,category,likes_count,views_count,video_type,user_id,music_copyright_status,music_copyright_playback_policy,music_copyright_strike&user_id=in." + idsFilter + "&visibility=eq.public&order=created_at.desc,id.desc&limit=$PAGE_SIZE&offset=$safeOffset",
            session
        )
        val sourceRows = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
        if (sourceRows.isEmpty()) return@withContext emptyList()
        val videoIds = JSONArray()
        sourceRows.forEach { videoIds.put(it.optString("id")) }
        val resolved = NativeSupabase.invokeFunction("video-url", JSONObject().put("video_ids", videoIds), session)
        if (!resolved.optBoolean("ok")) throw IllegalStateException("Following video playback URL resolve नहीं हुआ।")
        val urls = resolved.optJSONObject("urls") ?: JSONObject()
        val avatarUrls = creatorAvatarUrls(sourceRows, session)
        sourceRows.mapNotNull { row ->
            val id = row.optString("id")
            val playback = urls.optString(id).takeIf { it.startsWith("https://") } ?: return@mapNotNull null
            NativeVideo(id, playback, row.optString("caption"), row.optString("username"),
                row.optString("category"), row.optInt("likes_count"), row.optInt("views_count"),
                row.optString("video_type").ifBlank { "short" }, row.optString("user_id"),
                avatarUrls[row.optString("user_id")].orEmpty(),
                row.optString("music_copyright_status", "clear"),
                row.optString("music_copyright_playback_policy", "review"),
                row.optBoolean("music_copyright_strike"))
        }
    }
    suspend fun loadSharedVideo(videoId: String, session: NativeSession?): NativeVideo = withContext(Dispatchers.IO) {
        require(videoId.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89aAbB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}"))) {
            "Shared video ID अमान्य है।"
        }
        val filters = "&or=" + Uri.encode("(processing_status.eq.published,processing_status.is.null)") +
            "&or=" + Uri.encode("(audience_type.eq.all,audience_type.is.null)")
        val rows = NativeSupabase.get(
            "/rest/v1/videos?select=id,caption,username,category,likes_count,views_count,video_type,user_id,music_copyright_status,music_copyright_playback_policy,music_copyright_strike&id=eq." +
                Uri.encode(videoId) + "&visibility=eq.public" + filters + "&limit=1",
            session
        )
        val row = rows.optJSONObject(0)
            ?: throw IllegalStateException("यह वीडियो उपलब्ध नहीं है या सार्वजनिक नहीं है।")
        val ids = JSONArray().put(videoId)
        val resolved = post("$API_BASE/functions/v1/video-url", JSONObject().put("video_ids", ids), session) as? JSONObject
            ?: throw IllegalStateException("Secure video response invalid.")
        if (!resolved.optBoolean("ok")) {
            throw IllegalStateException(resolved.optString("error", "वीडियो access verify नहीं हुआ।"))
        }
        val playback = resolved.optJSONObject("urls")?.optString(videoId)
            ?.takeIf { it.startsWith("https://") }
            ?: throw IllegalStateException("वीडियो अभी उपलब्ध नहीं है, private है, या processing में है।")
        val avatar = creatorAvatarUrls(listOf(row), session)[row.optString("user_id")].orEmpty()
        NativeVideo(
            videoId,
            playback,
            row.optString("caption").takeUnless { it == "null" }.orEmpty(),
            row.optString("username").takeUnless { it == "null" }.orEmpty(),
            row.optString("category").takeUnless { it == "null" }.orEmpty(),
            row.optInt("likes_count"),
            row.optInt("views_count"),
            row.optString("video_type").ifBlank { "short" },
            row.optString("user_id"),
            avatar,
            row.optString("music_copyright_status", "clear"),
                row.optString("music_copyright_playback_policy", "review"),
            row.optBoolean("music_copyright_strike")
        )
    }

    private fun post(endpoint: String, body: JSONObject, session: NativeSession? = null): Any {
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"; connection.connectTimeout = 15000; connection.readTimeout = 25000
            connection.doOutput = true
            connection.setRequestProperty("apikey", PUBLIC_API_KEY)
            if (session != null) connection.setRequestProperty("Authorization", "Bearer " + session.accessToken)
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw IllegalStateException("Server error $status: ${response.take(160)}")
            return if (response.trimStart().startsWith("[")) JSONArray(response) else JSONObject(response)
        } finally { connection.disconnect() }
    }
}
