package com.newstar.live

import android.content.Context
import android.content.ContextWrapper
import android.app.Activity
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.video.PendingRecording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.webkit.MimeTypeMap
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.media.MediaPlayer
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.audio.GainProcessor
import androidx.media3.common.audio.ToInt16PcmAudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.SurfaceViewRenderer
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.Crop
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.StaticOverlaySettings
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.BackgroundColorSpan
import android.text.style.AbsoluteSizeSpan
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import androidx.work.WorkManager
import androidx.work.WorkInfo
import androidx.compose.runtime.livedata.observeAsState

@Composable
fun NativeAuthScreen(
    onSignedIn: (NativeSession) -> Unit,
    onGoogleSignIn: () -> Unit,
    referrerId: String? = null
) {
    val context = LocalContext.current
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var signup by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("🌟 New Star", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(10.dp))
        Text(if (signup) "नया अकाउंट बनाएँ" else "अपने अकाउंट में Login करें")
        if (!referrerId.isNullOrBlank()) {
            Text("आपको New Star invite link से आमंत्रित किया गया है।", color = MaterialTheme.colorScheme.secondary)
        }
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true)
        Spacer(Modifier.height(12.dp))
        Button(
            enabled = !busy && email.contains("@") && password.length >= 6,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                busy = true
                message = ""
                scope.launch {
                    try {
                        if (signup) {
                            val result = NativeSupabase.signUp(email.trim(), password, referrerId)
                            if (referrerId != null) NativeSessionStore.clearPendingReferral(context)
                            val access = result.optString("access_token")
                            if (access.isBlank()) message = "Account बन गया। Email confirmation के बाद Login करें।"
                            else {
                                val user = result.optJSONObject("user") ?: JSONObject()
                                val session = NativeSession(access, result.optString("refresh_token"),
                                    System.currentTimeMillis() / 1000 + result.optLong("expires_in", 3600),
                                    user.optString("id"), user.optString("email", email.trim()))
                                NativeSessionStore.save(context, session)
                                onSignedIn(session)
                            }
                        } else onSignedIn(NativeSupabase.signIn(context, email.trim(), password))
                    } catch (e: Exception) { message = e.message ?: "Login नहीं हो सका।" }
                    finally { busy = false }
                }
            }
        ) { Text(if (busy) "कृपया प्रतीक्षा करें…" else if (signup) "Create Account" else "Login") }
        TextButton(onClick = { signup = !signup; message = "" }, enabled = !busy) {
            Text(if (signup) "पहले से अकाउंट है? Login" else "नया अकाउंट बनाएँ")
        }
        OutlinedButton(onClick = onGoogleSignIn, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Continue with Google")
        }
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NativeProfileScreen(session: NativeSession, onOpenSettings: () -> Unit, onNavigate: (String) -> Unit, onLogout: () -> Unit) {
    val context = LocalContext.current
    var profile by remember { mutableStateOf<JSONObject?>(null) }
    var videos by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var avatarUrl by remember { mutableStateOf("") }
    var coverUrl by remember { mutableStateOf("") }
    var coverScale by remember { mutableFloatStateOf(1f) }
    var coverX by remember { mutableFloatStateOf(0f) }
    var coverY by remember { mutableFloatStateOf(0f) }
    var coverPreviewSize by remember { mutableStateOf(IntSize.Zero) }
    var coverSaveBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var photoBusy by remember { mutableStateOf(false) }
    var pendingAvatarBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var avatarSourceDialog by remember { mutableStateOf(false) }
    var avatarCameraUri by remember { mutableStateOf<Uri?>(null) }
    var avatarZoom by remember { mutableFloatStateOf(1f) }
    var avatarCropX by remember { mutableFloatStateOf(0f) }
    var avatarCropY by remember { mutableFloatStateOf(0f) }
    var avatarCropBusy by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var profileMenuExpanded by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var contactEmail by remember { mutableStateOf("") }
    var education by remember { mutableStateOf("") }
    var publicEmail by remember { mutableStateOf(false) }
    var publicPhone by remember { mutableStateOf(false) }
    var isPrivate by remember { mutableStateOf(false) }
    var locationVisibility by remember { mutableStateOf("hidden") }
    var locationQuery by remember { mutableStateOf("") }
    var locationSearchMessage by remember { mutableStateOf("") }
    var locationResults by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var selectedLocation by remember { mutableStateOf<JSONObject?>(null) }
    var locationSearching by remember { mutableStateOf(false) }
    var socialLinks by remember { mutableStateOf(mapOf(
        "website" to "", "facebook" to "", "instagram" to "", "youtube" to "",
        "tiktok" to "", "whatsapp" to "", "phone" to ""
    )) }
    var refresh by remember { mutableIntStateOf(0) }
    var followerCount by remember(session.userId) { mutableIntStateOf(0) }
    var followingCount by remember(session.userId) { mutableIntStateOf(0) }
    var videoTab by remember { mutableStateOf("All Videos") }
    val profileTabHistory = remember { mutableStateListOf<String>() }
    BackHandler(enabled = editing || profileTabHistory.isNotEmpty()) {
        if (editing) {
            editing = false
        } else if (profileTabHistory.isNotEmpty()) {
            videoTab = profileTabHistory.removeAt(profileTabHistory.lastIndex)
        }
    }
    var activeProfileVideoIndex by remember(session.userId) { mutableIntStateOf(-1) }
    val filteredVideos = remember(videos, videoTab) {
        videos.filter { row ->
            when (videoTab) {
                "Short Videos" -> row.optString("video_type").equals("short", true)
                "Long Videos" -> row.optString("video_type").equals("long", true)
                else -> true
            }
        }
    }
    val scope = rememberCoroutineScope()
    val videoManager: NativeProfileVideoManagementViewModel =
        viewModel(key = "profile-video-management-${session.userId}")
    val videoManagerState = videoManager.uiState
    var selectedVideoForManagement by remember { mutableStateOf<JSONObject?>(null) }
    var editVideoTitle by remember { mutableStateOf("") }
    var editVideoTags by remember { mutableStateOf("") }
    var editVideoVisibility by remember { mutableStateOf("public") }
    var confirmVideoDelete by remember { mutableStateOf(false) }
    var videoManagerNotice by remember { mutableStateOf("") }
    var audioMixVideo by remember { mutableStateOf<JSONObject?>(null) }

    LaunchedEffect(videoManagerState.updatedVideo, videoManagerState.deletedVideoId, videoManagerState.message) {
        val updated = videoManagerState.updatedVideo
        if (updated != null) {
            val updatedId = updated.optString("id")
            videos = videos.map { current ->
                if (current.optString("id") != updatedId) current
                else JSONObject(current.toString()).apply {
                    put("caption", updated.optString("caption"))
                    put("tags", updated.optJSONArray("tags") ?: JSONArray())
                    put("visibility", updated.optString("visibility", "public"))
                }
            }
            videoManagerNotice = videoManagerState.message.orEmpty()
            selectedVideoForManagement = null
            videoManager.clearFeedback()
        }
        val deletedId = videoManagerState.deletedVideoId
        if (!deletedId.isNullOrBlank()) {
            videos = videos.filterNot { it.optString("id") == deletedId }
            videoManagerNotice = videoManagerState.message.orEmpty()
            selectedVideoForManagement = null
            confirmVideoDelete = false
            videoManager.clearFeedback()
        }
    }

    LaunchedEffect(locationQuery) {
        val query = locationQuery.trim()
        if (query.length < 2) {
            locationResults = emptyList()
            locationSearching = false
            locationSearchMessage = ""
        } else {
            kotlinx.coroutines.delay(350)
            locationSearching = true
            try {
                val result = NativeSupabase.invokeFunction(
                    "mapbox-geocode",
                    JSONObject().put("query", query).put("scope", "creator"),
                    session
                )
                val features = result.optJSONArray("features") ?: JSONArray()
                locationResults = (0 until features.length()).mapNotNull { features.optJSONObject(it) }
                if (locationQuery.trim() == query && locationResults.isEmpty()) locationSearchMessage = "इस नाम से कोई शहर या इलाका नहीं मिला।"
            } catch (e: Exception) {
                if (locationQuery.trim() == query) locationSearchMessage = "Location search अभी उपलब्ध नहीं है। बाद में फिर कोशिश करें।"
                locationResults = emptyList()
            } finally {
                if (locationQuery.trim() == query) locationSearching = false
            }
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            photoBusy = true
            error = ""
            try {
                val decoded = withContext(Dispatchers.IO) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "यह फोटो पढ़ी नहीं जा सकी।" }
                    var sample = 1
                    while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                        ?: error("Avatar फोटो पढ़ नहीं सकी।")
                }
                pendingAvatarBitmap = decoded
                avatarZoom = 1f
                avatarCropX = 0f
                avatarCropY = 0f
            } catch (e: Exception) { error = e.message ?: "Avatar फोटो नहीं खुली।" }
            finally { photoBusy = false }
        }
    }

    val avatarCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val capturedUri = avatarCameraUri
        if (captured && capturedUri != null) scope.launch {
            photoBusy = true
            error = ""
            try {
                val decoded = withContext(Dispatchers.IO) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(capturedUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "कैमरे की फोटो पढ़ी नहीं जा सकी।" }
                    var sample = 1
                    while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    context.contentResolver.openInputStream(capturedUri)?.use { BitmapFactory.decodeStream(it, null, options) }
                        ?: error("कैमरे की फोटो नहीं खुली।")
                }
                pendingAvatarBitmap = decoded
                avatarZoom = 1f
                avatarCropX = 0f
                avatarCropY = 0f
            } catch (e: Exception) {
                error = e.message ?: "कैमरे की फोटो नहीं खुली।"
            } finally {
                photoBusy = false
                avatarCameraUri = null
            }
        } else if (!captured) {
            capturedUri?.let { context.contentResolver.delete(it, null, null) }
            avatarCameraUri = null
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            photoBusy = true
            error = ""
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Cover फोटो पढ़ नहीं सकी।")
                require(bytes.size in 1..(8 * 1024 * 1024)) { "Cover फोटो 8 MB से छोटी होनी चाहिए।" }
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                require(mime.startsWith("image/")) { "कृपया image file चुनें।" }
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.lowercase() ?: "jpg"
                val path = "${session.userId}/cover_${System.currentTimeMillis()}.$ext"
                val url = NativeSupabase.uploadPublicObject("avatars", path, bytes, mime, session)
                val user = NativeSupabase.currentUser(session)
                val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
                metadata.put("cover_url", url)
                metadata.put("cover_transform", JSONObject().put("scale", coverScale).put("x", coverX).put("y", coverY))
                NativeSupabase.updateUserMetadata(metadata, session)
                NativeSupabase.upsert(
                    "/rest/v1/creator_profile_extras",
                    JSONObject().put("user_id", session.userId)
                        .put("cover_url", url)
                        .put("cover_transform", metadata.optJSONObject("cover_transform") ?: JSONObject())
                        .put("website", socialLinks["website"].orEmpty())
                        .put("facebook", socialLinks["facebook"].orEmpty())
                        .put("instagram", socialLinks["instagram"].orEmpty())
                        .put("youtube", socialLinks["youtube"].orEmpty())
                        .put("tiktok", socialLinks["tiktok"].orEmpty()),
                    session
                )
                coverUrl = url
            } catch (e: Exception) { error = e.message ?: "Cover upload असफल हुआ।" }
            finally { photoBusy = false }
        }
    }

    LaunchedEffect(session.userId, refresh) {
        loading = true; error = ""
        try {
            NativeSupabase.ensureCreatorProfile(session)
            val id = Uri.encode(session.userId)
            val rows = NativeSupabase.get("/rest/v1/profiles?select=user_id,username,full_name,avatar_url,bio,is_private,creator_location_visibility,creator_location_name,creator_location_latitude,creator_location_longitude,creator_mapbox_place_id&user_id=eq.$id", session)
            profile = rows.optJSONObject(0)
            fun profileText(key: String): String = profile?.optString(key).orEmpty()
                .takeUnless { it.isBlank() || it == "null" || it == "undefined" }.orEmpty()
            fullName = profileText("full_name")
            username = profileText("username")
            bio = profileText("bio")
            avatarUrl = profileText("avatar_url")
            isPrivate = profile?.optBoolean("is_private") ?: false
            locationVisibility = profile?.optString("creator_location_visibility").takeUnless { it.isNullOrBlank() || it == "null" } ?: "hidden"
            locationQuery = profile?.optString("creator_location_name").orEmpty()
            selectedLocation = if (locationQuery.isNotBlank()) {
                // org.json rejects NaN/Infinity in put(); older profiles may have a
                // location name without saved coordinates. Keep those fields absent.
                val location = JSONObject()
                    .put("id", profile?.optString("creator_mapbox_place_id").orEmpty())
                    .put("name", locationQuery)
                val latitude = profile?.takeIf { !it.isNull("creator_location_latitude") }
                    ?.optDouble("creator_location_latitude")
                val longitude = profile?.takeIf { !it.isNull("creator_location_longitude") }
                    ?.optDouble("creator_location_longitude")
                if (latitude != null && latitude.isFinite()) location.put("latitude", latitude)
                if (longitude != null && longitude.isFinite()) location.put("longitude", longitude)
                location
            } else null
            val user = NativeSupabase.currentUser(session)
            val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
            contactEmail = metadata.optString("contact_email").orEmpty()
            education = metadata.optString("education").orEmpty()
            publicEmail = metadata.optBoolean("contact_email_public", false)
            publicPhone = metadata.optBoolean("contact_phone_public", false)
            val extrasRows = NativeSupabase.get(
                "/rest/v1/creator_profile_extras?select=cover_url,cover_transform,website,facebook,instagram,youtube,tiktok&user_id=eq.$id",
                session
            )
            val extras = extrasRows.optJSONObject(0)
            coverUrl = extras?.optString("cover_url")?.takeIf { it.isNotBlank() && it != "null" }
                ?: metadata.optString("cover_url").orEmpty()
            val coverTransform = extras?.optJSONObject("cover_transform")
                ?: metadata.optJSONObject("cover_transform") ?: JSONObject()
            coverScale = coverTransform.optDouble("scale", 1.0).toFloat().coerceIn(1f, 3.5f)
            coverX = coverTransform.optDouble("x", 0.0).toFloat().coerceIn(-50f, 50f)
            coverY = coverTransform.optDouble("y", 0.0).toFloat().coerceIn(-50f, 50f)
            socialLinks = socialLinks.mapValues { (key, _) ->
                extras?.optString(key)?.takeIf { it.isNotBlank() && it != "null" }
                    ?: metadata.optString(key).takeUnless { it == "null" }.orEmpty()
            }
            suspend fun countAllRows(path: String): Int {
                var offset = 0
                var total = 0
                while (true) {
                    val page = NativeSupabase.getRange(path, session, offset, offset + 999)
                    total += page.length()
                    if (page.length() < 1000 || offset >= 100_000) break
                    offset += 1000
                }
                return total
            }
            val relationCounts = kotlinx.coroutines.coroutineScope {
                val followers = async {
                    countAllRows("/rest/v1/followers?select=follower_id&following_id=eq.$id&order=follower_id")
                }
                val following = async {
                    countAllRows("/rest/v1/followers?select=following_id&follower_id=eq.$id&order=following_id")
                }
                followers.await() to following.await()
            }
            followerCount = relationCounts.first
            followingCount = relationCounts.second
            val videoRows = NativeSupabase.get("/rest/v1/videos?select=id,caption,tags,visibility,video_url,thumbnail_url,category,video_type,likes_count,views_count,created_at,processing_status,music_copyright_status,music_copyright_playback_policy,music_copyright_strike&user_id=eq.$id&order=created_at.desc&limit=100", session)
            val sourceVideos = (0 until videoRows.length()).mapNotNull { videoRows.optJSONObject(it) }
            if (sourceVideos.isEmpty()) {
                videos = emptyList()
            } else {
                val playbackUrls = NativeSupabase.resolveVideoUrls(
                    sourceVideos.map { it.optString("id") },
                    session
                )
                videos = sourceVideos.map { row ->
                    JSONObject(row.toString()).put("playback_url", playbackUrls[row.optString("id")].orEmpty())
                }
            }
        } catch (e: Exception) { error = e.message ?: "Profile लोड नहीं हुई।" }
        finally { loading = false }
    }

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text("Profile", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface)
            Box {
                Box(
                    Modifier.size(48.dp)
                        .shadow(9.dp, CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(onClick = { profileMenuExpanded = true }, modifier = Modifier.fillMaxSize()) {
                        Text("⋮", style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                DropdownMenu(expanded = profileMenuExpanded, onDismissRequest = { profileMenuExpanded = false }) {
                    DropdownMenuItem(text = { Text("⚙ All Settings") }, onClick = { profileMenuExpanded = false; onOpenSettings() })
                    DropdownMenuItem(text = { Text("📷 Create / Upload") }, onClick = { profileMenuExpanded = false; onNavigate("Upload") })
                    DropdownMenuItem(text = { Text("💰 Wallet") }, onClick = { profileMenuExpanded = false; onNavigate("Wallet") })
                    DropdownMenuItem(text = { Text("✉ Inbox") }, onClick = { profileMenuExpanded = false; onNavigate("Inbox") })
                    DropdownMenuItem(text = { Text("💎 Monetization") }, onClick = { profileMenuExpanded = false; onNavigate("Monetization") })
                    DropdownMenuItem(text = { Text("🔴 LIVE") }, onClick = { profileMenuExpanded = false; onNavigate("Live") })
                    DropdownMenuItem(text = { Text("🎮 New Star Gaming Stream") }, onClick = { profileMenuExpanded = false; onNavigate("Gaming") })
                    Divider()
                    DropdownMenuItem(text = { Text("Log out") }, onClick = { profileMenuExpanded = false; onLogout() })
                }
            }
        }
        if (loading) {
            Box(Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    .shadow(16.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
                    .onSizeChanged { coverPreviewSize = it }
                    .pointerInput(coverPreviewSize, editing) {
                        if (editing) detectTransformGestures { _, pan, zoomChange, _ ->
                            if (coverPreviewSize.width > 0 && coverPreviewSize.height > 0) {
                                coverScale = (coverScale * zoomChange).coerceIn(1f, 3.5f)
                                coverX = (coverX + pan.x / coverPreviewSize.width * 100f).coerceIn(-50f, 50f)
                                coverY = (coverY + pan.y / coverPreviewSize.height * 100f).coerceIn(-50f, 50f)
                            }
                        }
                    }
            ) {
                if (coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = coverUrl, contentDescription = "Profile cover",
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = coverScale
                            scaleY = coverScale
                            translationX = coverX / 100f * coverPreviewSize.width
                            translationY = coverY / 100f * coverPreviewSize.height
                        },
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center) {
                        Text("NEW STAR", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(
                    onClick = { coverPicker.launch(arrayOf("image/*")) },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f), CircleShape)
                ) { Text("✎", color = androidx.compose.ui.graphics.Color.White) }
            }
            Box(Modifier.fillMaxWidth().height(88.dp), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.offset(y = (-50).dp)
                    .size(136.dp)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    .padding(2.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                    .clip(CircleShape)) {
                    if (avatarUrl.isNotBlank()) {
                        AsyncImage(
                            model = avatarUrl, contentDescription = "Profile photo",
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(Modifier.fillMaxSize().clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center) {
                            Text((fullName.ifBlank { username }.ifBlank { "N" }).take(1).uppercase(),
                                style = MaterialTheme.typography.headlineLarge)
                        }
                    }
                    IconButton(
                        onClick = { avatarSourceDialog = true },
                        modifier = Modifier.align(Alignment.BottomEnd).size(30.dp)
                    ) { Text("✎", color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp) }
                }
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = androidx.compose.ui.graphics.Color.Transparent,
                    tonalElevation = 0.dp,
                    border = null
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 44.dp)
                            ) {
                                Text(
                                    fullName.ifBlank { username.ifBlank { session.email.substringBefore("@") } },
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 2,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Text(
                                    "@${username.ifBlank { "creator" }}",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                            IconButton(
                                onClick = { editing = !editing },
                                modifier = Modifier.align(Alignment.CenterEnd).size(40.dp)
                                    .shadow(5.dp, CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            ) {
                                Text(if (editing) "✓" else "✎", fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                        if (bio.isNotBlank()) {
                            Text(
                                bio.trim(),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 0.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyLarge,
                                lineHeight = 24.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                maxLines = 6,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                val creatorLocation = profile?.optString("creator_location_name")
                    ?.takeUnless { it.isBlank() || it == "null" || it == "undefined" }.orEmpty()
                if (creatorLocation.isNotBlank() && locationVisibility == "public") {
                    Text("📍 $creatorLocation", color = androidx.compose.ui.graphics.Color(0xFFD0D0DA),
                        style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        videos.size.toString() to "Videos",
                        followerCount.toString() to "Followers",
                        followingCount.toString() to "Following"
                    ).forEach { (value, label) ->
                        Surface(
                            modifier = Modifier.weight(1f).shadow(5.dp, RoundedCornerShape(16.dp)),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(
                                Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(value, style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface)
                                Text(label, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    OutlinedButton(onClick = { onNavigate("Inbox") }) { Text("💬 Chat / Inbox") }
                }
            }
            if (editing) {
                Column(Modifier.fillMaxWidth()
                    .padding(top = 16.dp)
                    .shadow(10.dp, RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.97f), RoundedCornerShape(22.dp))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                    .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("कवर फोटो को दो उँगलियों से pinch करके zoom करें और खिसकाकर सही जगह सेट करें।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { coverScale = 1f; coverX = 0f; coverY = 0f }) { Text("Reset position") }
                    Button(enabled = !coverSaveBusy, onClick = {
                        scope.launch {
                            coverSaveBusy = true
                            error = ""
                            try {
                                val user = NativeSupabase.currentUser(session)
                                val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
                                val transform = JSONObject().put("scale", coverScale.coerceIn(1f, 3.5f))
                                    .put("x", coverX.coerceIn(-50f, 50f))
                                    .put("y", coverY.coerceIn(-50f, 50f))
                                metadata.put("cover_url", coverUrl).put("cover_transform", transform)
                                NativeSupabase.updateUserMetadata(metadata, session)
                                NativeSupabase.upsert(
                                    "/rest/v1/creator_profile_extras",
                                    JSONObject().put("user_id", session.userId)
                                        .put("cover_url", coverUrl)
                                        .put("cover_transform", transform)
                                        .put("website", socialLinks["website"].orEmpty())
                                        .put("facebook", socialLinks["facebook"].orEmpty())
                                        .put("instagram", socialLinks["instagram"].orEmpty())
                                        .put("youtube", socialLinks["youtube"].orEmpty())
                                        .put("tiktok", socialLinks["tiktok"].orEmpty()),
                                    session
                                )
                            } catch (e: Exception) {
                                error = e.message ?: "Cover position सेव नहीं हुई।"
                            } finally { coverSaveBusy = false }
                        }
                    }) { Text(if (coverSaveBusy) "Saving…" else "Save cover position") }
                }
                }
            if (editing) {
                OutlinedTextField(fullName, { fullName = it }, Modifier.fillMaxWidth(), label = { Text("Display name") }, singleLine = true)
                OutlinedTextField(username, { username = it.trim().replace(" ", "") }, Modifier.fillMaxWidth(), label = { Text("Username") }, singleLine = true)
                OutlinedTextField(bio, { bio = it }, Modifier.fillMaxWidth(), label = { Text("Bio") }, minLines = 3)
                OutlinedTextField(education, { education = it }, Modifier.fillMaxWidth(),
                    label = { Text("Education · पढ़ाई / स्कूल / कॉलेज") }, minLines = 2)
                OutlinedTextField(contactEmail, { contactEmail = it.trim() }, Modifier.fillMaxWidth(),
                    label = { Text("Contact Email / Gmail ID") }, singleLine = true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Show contact email publicly")
                    Switch(checked = publicEmail, onCheckedChange = { publicEmail = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Private account", style = MaterialTheme.typography.titleSmall)
                        Text("केवल approved followers आपकी private videos देख पाएँगे।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                }
                Text("Creator location", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = locationQuery,
                    onValueChange = { locationQuery = it; selectedLocation = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("City, area or country") },
                    singleLine = true,
                    trailingIcon = {
                        if (locationQuery.isNotBlank()) TextButton(onClick = {
                            locationQuery = ""; selectedLocation = null; locationResults = emptyList()
                        }) { Text("Clear") }
                    }
                )
                if (locationSearching) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("दुनिया भर में जगह खोज रहे हैं…", Modifier.padding(start = 8.dp))
                    }
                }
                if (locationSearchMessage.isNotBlank()) {
                    Text(locationSearchMessage, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                }
                if (locationResults.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().heightIn(max = 190.dp)) {
                        locationResults.forEach { feature ->
                            val center = feature.optJSONArray("center")
                            val valid = center != null && center.length() >= 2 &&
                                center.optDouble(0, Double.NaN).isFinite() &&
                                center.optDouble(1, Double.NaN).isFinite()
                            if (valid) TextButton(
                                onClick = {
                                    selectedLocation = JSONObject()
                                        .put("id", feature.optString("id"))
                                        .put("name", feature.optString("name").take(240))
                                        .put("longitude", center!!.optDouble(0))
                                        .put("latitude", center!!.optDouble(1))
                                    locationQuery = feature.optString("name").take(240)
                                    locationResults = emptyList()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(feature.optString("name"), Modifier.fillMaxWidth()) }
                        }
                    }
                }
                Text(
                    selectedLocation?.optString("name")?.let { "✓ Selected: $it" }
                        ?: "नतीजे में से शहर/इलाका चुनें। घर का पता न डालें।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Creator location visibility", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = locationVisibility == "hidden",
                        onClick = { locationVisibility = "hidden" }, label = { Text("Hidden") })
                    FilterChip(selected = locationVisibility == "public",
                        onClick = { locationVisibility = "public" }, label = { Text("Public") })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Show phone number publicly")
                    Switch(checked = publicPhone, onCheckedChange = { publicPhone = it })
                }
                Text("Social links & contact", style = MaterialTheme.typography.titleSmall)
                listOf("website" to "Website", "facebook" to "Facebook",
                    "instagram" to "Instagram", "youtube" to "YouTube",
                    "tiktok" to "TikTok", "whatsapp" to "WhatsApp", "phone" to "Phone"
                ).forEach { (key, label) ->
                    OutlinedTextField(
                        value = socialLinks[key].orEmpty(),
                        onValueChange = { value -> socialLinks = socialLinks.toMutableMap().apply { put(key, value) } },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(label) },
                        singleLine = true
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !saving && username.matches(Regex("[A-Za-z0-9_.]{3,30}")), onClick = {
                        saving = true; error = ""
                        scope.launch {
                            try {
                                val id = Uri.encode(session.userId)
                                val cleanName = fullName.trim()
                                val cleanUsername = username.trim()
                                val cleanBio = bio.trim()
                                val user = NativeSupabase.currentUser(session)
                                val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
                                metadata.put("full_name", cleanName)
                                    .put("username", cleanUsername)
                                    .put("bio", cleanBio)
                                    .put("contact_email", contactEmail.trim())
                                    .put("education", education.trim())
                                    .put("contact_email_public", publicEmail)
                                    .put("contact_phone_public", publicPhone)
                                socialLinks.forEach { (key, value) -> metadata.put(key, value.trim()) }
                                NativeSupabase.updateUserMetadata(metadata, session)
                                NativeSupabase.upsert(
                                    "/rest/v1/creator_profile_extras",
                                    JSONObject().put("user_id", session.userId)
                                        .put("cover_url", coverUrl.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                                        .put("cover_transform", JSONObject().put("scale", coverScale)
                                            .put("x", coverX).put("y", coverY))
                                        .put("website", socialLinks["website"].orEmpty().trim())
                                        .put("facebook", socialLinks["facebook"].orEmpty().trim())
                                        .put("instagram", socialLinks["instagram"].orEmpty().trim())
                                        .put("youtube", socialLinks["youtube"].orEmpty().trim())
                                        .put("tiktok", socialLinks["tiktok"].orEmpty().trim()),
                                    session
                                )
                                NativeSupabase.patch("/rest/v1/profiles?user_id=eq.$id",
                                    JSONObject().put("full_name", cleanName)
                                        .put("username", cleanUsername)
                                        .put("bio", cleanBio)
                                        .put("is_private", isPrivate)
                                        .put("creator_location_visibility", locationVisibility)
                                        .put("creator_location_name", selectedLocation?.optString("name") ?: JSONObject.NULL)
                                        .put("creator_location_latitude", selectedLocation?.optDouble("latitude")?.takeIf { it.isFinite() } ?: JSONObject.NULL)
                                        .put("creator_location_longitude", selectedLocation?.optDouble("longitude")?.takeIf { it.isFinite() } ?: JSONObject.NULL)
                                        .put("creator_mapbox_place_id", selectedLocation?.optString("id") ?: JSONObject.NULL), session)
                                profile = (profile ?: JSONObject()).put("full_name", cleanName)
                                    .put("username", cleanUsername).put("bio", cleanBio)
                                    .put("is_private", isPrivate)
                                    .put("creator_location_visibility", locationVisibility)
                                    .put("creator_location_name", selectedLocation?.optString("name") ?: JSONObject.NULL)
                                    .put("creator_location_latitude", selectedLocation?.optDouble("latitude")?.takeIf { it.isFinite() } ?: JSONObject.NULL)
                                    .put("creator_location_longitude", selectedLocation?.optDouble("longitude")?.takeIf { it.isFinite() } ?: JSONObject.NULL)
                                    .put("creator_mapbox_place_id", selectedLocation?.optString("id") ?: JSONObject.NULL)
                                editing = false
                                refresh++
                            } catch (e: Exception) { error = e.message ?: "Profile save नहीं हुई।" }
                            finally { saving = false }
                        }
                    }) { Text(if (saving) "Saving…" else "Save profile") }
                    TextButton(enabled = !saving, onClick = {
                        // Reload every editable field from the persisted profile/metadata so
                        // Cancel also discards unsaved education, contact, social and cover edits.
                        editing = false
                        refresh++
                    }) { Text("Cancel") }
                }
                Text("Username में 3–30 अक्षर: English letters, numbers, _ या .")
                }
            } else {
                // Public profile stays focused on creator identity and videos.
                // Contact/social fields remain editable but are not dumped as raw text below the bio.
            }
            Text("Videos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("All Videos" to "All", "Short Videos" to "Shorts", "Long Videos" to "Long").forEach { (tab, label) ->
                    FilterChip(selected = videoTab == tab, onClick = { if (tab != videoTab) { profileTabHistory.add(videoTab); videoTab = tab } }, label = { Text(label) })
                }
            }
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            if (videoManagerNotice.isNotBlank()) Text(videoManagerNotice, color = MaterialTheme.colorScheme.primary)
            if (filteredVideos.isEmpty()) {
                Text("इस श्रेणी में अभी कोई वीडियो नहीं है।", modifier = Modifier.padding(vertical = 28.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                filteredVideos.chunked(2).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowItems.forEach { item ->
                            val profileVideoId = item.optString("id")
                            val videoIndex = filteredVideos.indexOfFirst { it.optString("id") == profileVideoId }
                            val isShort = item.optString("video_type").equals("short", true)
                            Box(
                                Modifier.weight(1f).aspectRatio(if (isShort) 9f / 16f else 16f / 9f)
                                    .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable(enabled = item.optString("playback_url").startsWith("https://")) {
                                        activeProfileVideoIndex = videoIndex
                                    }
                            ) {
                                val thumb = item.optString("thumbnail_url")
                                if (thumb.startsWith("https://")) {
                                    AsyncImage(model = thumb, contentDescription = "Video thumbnail",
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                } else {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("▶", style = MaterialTheme.typography.headlineLarge)
                                    }
                                }
                                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f))
                                    .padding(horizontal = 5.dp, vertical = 4.dp)) {
                                    Text("▶ ${item.optInt("views_count")}",
                                        color = androidx.compose.ui.graphics.Color.White,
                                        style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                                IconButton(
                                    enabled = !videoManagerState.busy,
                                    onClick = {
                                        selectedVideoForManagement = item
                                        confirmVideoDelete = false
                                        editVideoTitle = item.optString("caption")
                                        val currentTags = item.optJSONArray("tags") ?: JSONArray()
                                        editVideoTags = (0 until currentTags.length()).joinToString(", ") { currentTags.optString(it) }
                                        editVideoVisibility = item.optString("visibility")
                                            .takeIf { it in setOf("public", "unlisted", "private") } ?: "public"
                                        videoManager.clearFeedback()
                                    },
                                    modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)
                                        .size(30.dp).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f), CircleShape)
                                ) { Text("⋮", color = androidx.compose.ui.graphics.Color.White) }
                            }
                        }
                        repeat(2 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    if (avatarSourceDialog) {
        AlertDialog(
            onDismissRequest = { avatarSourceDialog = false },
            title = { Text("Profile photo") },
            text = { Text("फोटो कहाँ से चुननी है?") },
            confirmButton = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        enabled = !photoBusy,
                        onClick = {
                            avatarSourceDialog = false
                            avatarPicker.launch(arrayOf("image/*"))
                        }
                    ) { Text("Gallery") }
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = !photoBusy,
                        onClick = {
                            avatarSourceDialog = false
                            try {
                                val values = ContentValues().apply {
                                    put(MediaStore.Images.Media.DISPLAY_NAME, "new-star-profile-${System.currentTimeMillis()}.jpg")
                                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                                }
                                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                                    ?: throw IllegalStateException("Camera photo के लिए जगह नहीं बन सकी।")
                                avatarCameraUri = uri
                                avatarCamera.launch(uri)
                            } catch (e: Exception) {
                                error = e.message ?: "Camera नहीं खुल सका।"
                            }
                        }
                    ) { Text("Camera") }
                }
            },
            dismissButton = {
                TextButton(onClick = { avatarSourceDialog = false }) { Text("Cancel") }
            }
        )
    }

    pendingAvatarBitmap?.let { sourceBitmap ->
        Dialog(
            onDismissRequest = { if (!avatarCropBusy) pendingAvatarBitmap = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            // Release the decoded source bitmap when the crop dialog leaves composition.
            DisposableEffect(sourceBitmap) {
                onDispose { if (!sourceBitmap.isRecycled) sourceBitmap.recycle() }
            }
            Surface(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Profile Photo Crop", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("दो उँगलियों से pinch करके zoom करें और एक उँगली से फोटो खिसकाएँ।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(
                        Modifier.size(224.dp).clip(CircleShape)
                            .pointerInput(sourceBitmap) {
                                detectTransformGestures { _, pan, zoomChange, _ ->
                                    avatarZoom = (avatarZoom * zoomChange).coerceIn(1f, 3.5f)
                                    val travel = 55.dp.toPx() * avatarZoom
                                    if (travel > 0f) {
                                        avatarCropX = (avatarCropX + pan.x / travel).coerceIn(-1f, 1f)
                                        avatarCropY = (avatarCropY + pan.y / travel).coerceIn(-1f, 1f)
                                    }
                                }
                            }
                    ) {
                        Image(
                            bitmap = sourceBitmap.asImageBitmap(),
                            contentDescription = "Profile photo crop preview",
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                scaleX = avatarZoom
                                scaleY = avatarZoom
                                translationX = avatarCropX * 55.dp.toPx()
                                translationY = avatarCropY * 55.dp.toPx()
                            },
                            contentScale = ContentScale.Crop
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            enabled = !avatarCropBusy,
                            onClick = { avatarZoom = 1f; avatarCropX = 0f; avatarCropY = 0f }
                        ) { Text("Reset") }
                        Button(
                            modifier = Modifier.weight(1f),
                            enabled = !avatarCropBusy,
                            onClick = {
                                scope.launch {
                                    avatarCropBusy = true
                                    photoBusy = true
                                    error = ""
                                    try {
                                        val croppedBytes = withContext(Dispatchers.IO) {
                                            val side = (minOf(sourceBitmap.width, sourceBitmap.height) / avatarZoom)
                                                .toInt().coerceAtLeast(1)
                                            val maxLeft = (sourceBitmap.width - side).coerceAtLeast(0)
                                            val maxTop = (sourceBitmap.height - side).coerceAtLeast(0)
                                            val left = ((maxLeft * (avatarCropX + 1f) / 2f).toInt())
                                                .coerceIn(0, maxLeft)
                                            val top = ((maxTop * (avatarCropY + 1f) / 2f).toInt())
                                                .coerceIn(0, maxTop)
                                            val cropped = Bitmap.createBitmap(sourceBitmap, left, top, side, side)
                                            try {
                                                java.io.ByteArrayOutputStream().use { output ->
                                                    check(cropped.compress(Bitmap.CompressFormat.JPEG, 90, output)) {
                                                        "फोटो crop नहीं हो सकी।"
                                                    }
                                                    output.toByteArray()
                                                }
                                            } finally {
                                                if (!cropped.isRecycled) cropped.recycle()
                                            }
                                        }
                                        require(croppedBytes.size in 1..(8 * 1024 * 1024)) {
                                            "Crop की गई फोटो 8 MB से बड़ी है।"
                                        }
                                        val path = "${session.userId}/avatar_${System.currentTimeMillis()}.jpg"
                                        val url = NativeSupabase.uploadPublicObject(
                                            "avatars", path, croppedBytes, "image/jpeg", session
                                        )
                                        val user = NativeSupabase.currentUser(session)
                                        val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
                                        metadata.put("avatar_url", url)
                                        NativeSupabase.updateUserMetadata(metadata, session)
                                        NativeSupabase.patch(
                                            "/rest/v1/profiles?user_id=eq.${Uri.encode(session.userId)}",
                                            JSONObject().put("avatar_url", url), session
                                        )
                                        avatarUrl = url
                                        pendingAvatarBitmap = null
                                        refresh++
                                    } catch (e: Exception) {
                                        error = e.message ?: "Avatar upload असफल हुआ।"
                                    } finally {
                                        avatarCropBusy = false
                                        photoBusy = false
                                    }
                                }
                            }
                        ) { Text(if (avatarCropBusy) "Saving…" else "Crop & Save") }
                    }
                    TextButton(
                        enabled = !avatarCropBusy,
                        onClick = { pendingAvatarBitmap = null }
                    ) { Text("Cancel") }
                }
            }
        }
    }

    if (activeProfileVideoIndex in filteredVideos.indices) {
        val viewerPager = rememberPagerState(initialPage = activeProfileVideoIndex, pageCount = { filteredVideos.size })
        LaunchedEffect(viewerPager.currentPage) { activeProfileVideoIndex = viewerPager.currentPage }
        Dialog(onDismissRequest = { activeProfileVideoIndex = -1 }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            val viewerActivity = remember(context) {
                generateSequence(context as Context?) { (it as? ContextWrapper)?.baseContext }
                    .filterIsInstance<Activity>()
                    .firstOrNull()
            }
            DisposableEffect(viewerActivity) {
                val controller = viewerActivity?.let { activity ->
                    WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                }
                controller?.systemBarsBehavior =
                    androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller?.hide(WindowInsetsCompat.Type.systemBars())
                onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
            }
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                VerticalPager(state = viewerPager, modifier = Modifier.fillMaxSize(), key = { page -> filteredVideos[page].optString("id") }) { page ->
                    val video = filteredVideos[page]
                    val url = video.optString("playback_url")
                    val isShortVideo = video.optString("video_type").equals("short", true)
                    if (page == viewerPager.currentPage && url.startsWith("https://")) {
                        NativeVideoCard(
                            video = NativeVideo(
                                id = video.optString("id"),
                                url = url,
                                caption = video.optString("caption"),
                                username = username.ifBlank { fullName.ifBlank { "creator" } },
                                category = video.optString("category").ifBlank { "General" },
                                likes = video.optInt("likes_count"),
                                views = video.optInt("views_count"),
                                type = video.optString("video_type").ifBlank { "long" },
                                userId = session.userId,
                                creatorAvatarUrl = avatarUrl,
                                copyrightStatus = video.optString("music_copyright_status", "clear"),
                                copyrightPlaybackPolicy = video.optString("music_copyright_playback_policy", "review"),
                                copyrightStrike = video.optBoolean("music_copyright_strike", false)
                            ),
                            session = session,
                            isActive = true,
                            immersive = true,
                            fullScreenShorts = isShortVideo,
                            onExitFullScreenShorts = { activeProfileVideoIndex = -1 },
                            showPlayerControls = !isShortVideo
                        )
                    } else if (!url.startsWith("https://")) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("इस वीडियो का playback URL उपलब्ध नहीं है।", color = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
                IconButton(onClick = { activeProfileVideoIndex = -1 }, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(44.dp).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f), CircleShape)) {
                    Text("✕", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleLarge)
                }
                Text("${viewerPager.currentPage + 1} / ${filteredVideos.size}", modifier = Modifier.align(Alignment.TopStart).padding(16.dp).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f), RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 7.dp), color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    selectedVideoForManagement?.let { selected ->
        AlertDialog(
            onDismissRequest = {
                if (!videoManagerState.busy) {
                    selectedVideoForManagement = null
                    confirmVideoDelete = false
                }
            },
            title = { Text("Video settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editVideoTitle,
                        onValueChange = { editVideoTitle = it.take(2000) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Title / Caption") },
                        minLines = 2,
                        maxLines = 4,
                        enabled = !videoManagerState.busy
                    )
                    OutlinedTextField(
                        value = editVideoTags,
                        onValueChange = { editVideoTags = it.take(1000) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Hashtags (comma separated)") },
                        supportingText = { Text("अधिकतम 30 hashtags; # अपने आप जोड़ा जाएगा।") },
                        enabled = !videoManagerState.busy
                    )
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !videoManagerState.busy,
                        onClick = {
                            audioMixVideo = JSONObject(selected.toString())
                            selectedVideoForManagement = null
                            confirmVideoDelete = false
                        }
                    ) { Text("🎙️ Voice / Music Mix") }
                    Text("Video privacy", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("public" to "Public", "unlisted" to "Unlisted", "private" to "Private").forEach { option ->
                            FilterChip(
                                selected = editVideoVisibility == option.first,
                                onClick = { editVideoVisibility = option.first },
                                enabled = !videoManagerState.busy,
                                label = { Text(option.second) }
                            )
                        }
                    }
                    videoManagerState.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    if (videoManagerState.busy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Saving…")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !videoManagerState.busy,
                    onClick = {
                        videoManager.update(
                            session,
                            selected.optString("id"),
                            editVideoTitle,
                            editVideoTags,
                            editVideoVisibility
                        )
                    }
                ) { Text("Save details") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        enabled = !videoManagerState.busy,
                        onClick = { confirmVideoDelete = true }
                    ) { Text("Delete video") }
                    TextButton(
                        enabled = !videoManagerState.busy,
                        onClick = {
                            selectedVideoForManagement = null
                            confirmVideoDelete = false
                        }
                    ) { Text("Cancel") }
                }
            }
        )
    }

    audioMixVideo?.let { mixVideo ->
        NativeProfileVideoAudioMixerDialog(
            session = session,
            video = mixVideo,
            onDismiss = { audioMixVideo = null },
            onSaved = { changed ->
                val changedId = changed.optString("id")
                videos = videos.map { existing ->
                    if (existing.optString("id") == changedId) changed else existing
                }
                audioMixVideo = null
                videoManagerNotice = changed.optString("media_cleanup_warning")
                    .takeIf { it.isNotBlank() }
                    ?: "Audio mix सेव हो गया।"
                refresh++
            }
        )
    }

    if (confirmVideoDelete) {
        AlertDialog(
            onDismissRequest = { if (!videoManagerState.busy) confirmVideoDelete = false },
            title = { Text("Delete this video?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("यह वीडियो आपके profile और feed से हट जाएगा। यह कार्रवाई वापस नहीं की जा सकती।")
                    videoManagerState.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    if (videoManagerState.busy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Deleting video…")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !videoManagerState.busy,
                    onClick = {
                        val selected = selectedVideoForManagement ?: return@TextButton
                        videoManager.delete(session, selected)
                    }
                ) { Text(if (videoManagerState.busy) "Deleting…" else "Delete permanently") }
            },
            dismissButton = {
                TextButton(
                    enabled = !videoManagerState.busy,
                    onClick = { confirmVideoDelete = false }
                ) { Text("Keep video") }
            }
        )
    }
}

@Composable
fun NativeInboxScreen(session: NativeSession, initialPeer: String? = null) {
    val context = LocalContext.current
    var messages by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var peer by remember(initialPeer) { mutableStateOf(initialPeer.orEmpty()) }
    var peerSearch by remember { mutableStateOf("") }
    var creatorResults by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var peerProfiles by remember { mutableStateOf<Map<String, JSONObject>>(emptyMap()) }
    var followRequests by remember(session.userId) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var followRequestProfiles by remember(session.userId) { mutableStateOf<Map<String, JSONObject>>(emptyMap()) }
    var followRequestsLoading by remember(session.userId) { mutableStateOf(true) }
    var requestActionIds by remember(session.userId) { mutableStateOf<Set<String>>(emptySet()) }
    var relationTab by remember(session.userId) { mutableStateOf("followers") }
    var relationRows by remember(session.userId) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var relationProfiles by remember(session.userId) { mutableStateOf<Map<String, JSONObject>>(emptyMap()) }
    var relationsLoading by remember(session.userId) { mutableStateOf(false) }
    var relationActionIds by remember(session.userId) { mutableStateOf<Set<String>>(emptySet()) }
    var body by remember { mutableStateOf("") }
    var attachmentUrl by remember { mutableStateOf("") }
    var selectedAttachmentUri by remember { mutableStateOf<Uri?>(null) }
    var selectedAttachmentName by remember { mutableStateOf("") }
    var voiceFile by remember { mutableStateOf<File?>(null) }
    var voiceRecording by remember { mutableStateOf(false) }
    var voicePlaying by remember { mutableStateOf(false) }
    var voiceError by remember { mutableStateOf("") }
    var voiceRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var voicePlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var remoteAudioPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var remoteAudioPlayingUrl by remember { mutableStateOf("") }
    var signedMediaUrls by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var error by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            voicePlayer?.release()
            voicePlayer = null
            voicePlaying = false
            voiceFile?.delete()
            voiceFile = null
        }
        selectedAttachmentUri = uri
        selectedAttachmentName = uri?.lastPathSegment?.substringAfterLast('/')?.take(100).orEmpty()
        if (uri != null) attachmentUrl = ""
    }
    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            try {
                val output = File(context.cacheDir, "inbox-voice-${java.util.UUID.randomUUID()}.m4a")
                val recorder = MediaRecorder()
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(96000)
                recorder.setAudioSamplingRate(44100)
                recorder.setOutputFile(output.absolutePath)
                recorder.prepare()
                recorder.start()
                voiceRecorder = recorder
                voiceFile = output
                voiceRecording = true
                voiceError = ""
            } catch (e: Exception) {
                runCatching { voiceRecorder?.release() }
                voiceRecorder = null
                voiceRecording = false
                voiceError = e.message ?: "Voice recording शुरू नहीं हुई।"
            }
        } else voiceError = "Voice note के लिए Microphone permission आवश्यक है।"
    }

    fun startVoiceNote() {
        selectedAttachmentUri = null
        selectedAttachmentName = ""
        attachmentUrl = ""
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            try {
                val output = File(context.cacheDir, "inbox-voice-${java.util.UUID.randomUUID()}.m4a")
                val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(96000)
                recorder.setAudioSamplingRate(44100)
                recorder.setOutputFile(output.absolutePath)
                recorder.prepare()
                recorder.start()
                voiceRecorder = recorder
                voiceFile = output
                voiceRecording = true
                voiceError = ""
            } catch (e: Exception) {
                runCatching { voiceRecorder?.release() }
                voiceRecorder = null
                voiceRecording = false
                voiceError = e.message ?: "Voice recording शुरू नहीं हुई।"
            }
        } else microphonePermission.launch(android.Manifest.permission.RECORD_AUDIO)
    }

    fun stopVoiceNote() {
        val recorder = voiceRecorder ?: return
        try {
            recorder.stop()
            voiceError = ""
        } catch (e: Exception) {
            voiceFile?.delete()
            voiceFile = null
            voiceError = "रिकॉर्डिंग बहुत छोटी थी। दोबारा रिकॉर्ड करें।"
        } finally {
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
            voiceRecorder = null
            voiceRecording = false
        }
    }

    fun playVoiceNote() {
        val file = voiceFile ?: return
        try {
            voicePlayer?.release()
            voicePlayer = android.media.MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener { voicePlaying = false }
                prepare()
                start()
            }
            voicePlaying = true
            voiceError = ""
        } catch (e: Exception) {
            voicePlaying = false
            voiceError = e.message ?: "Voice note preview नहीं चल सकी।"
        }
    }

    fun playRemoteAudio(url: String) {
        try {
            remoteAudioPlayer?.release()
            remoteAudioPlayer = null
            remoteAudioPlayingUrl = url
            remoteAudioPlayer = android.media.MediaPlayer().apply {
                setDataSource(url)
                setOnPreparedListener { player ->
                    player.start()
                    remoteAudioPlayingUrl = url
                }
                setOnCompletionListener {
                    remoteAudioPlayingUrl = ""
                    remoteAudioPlayer?.release()
                    remoteAudioPlayer = null
                }
                setOnErrorListener { _, _, _ ->
                    remoteAudioPlayingUrl = ""
                    remoteAudioPlayer?.release()
                    remoteAudioPlayer = null
                    true
                }
                prepareAsync()
            }
            voiceError = ""
        } catch (e: Exception) {
            remoteAudioPlayingUrl = ""
            voiceError = e.message ?: "Voice message नहीं चल सका।"
        }
    }

    DisposableEffect(session.userId) {
        onDispose {
            runCatching { voiceRecorder?.stop() }
            runCatching { voiceRecorder?.release() }
            runCatching { voicePlayer?.release() }
            runCatching { remoteAudioPlayer?.release() }
            voiceFile?.delete()
        }
    }

    val peers = remember(messages, session.userId) {
        messages.mapNotNull { row ->
            val sender = row.optString("sender_id")
            val recipient = row.optString("recipient_id")
            (if (sender == session.userId) recipient else sender).takeIf { it.isNotBlank() }
        }.distinct()
    }
    val thread = remember(messages, peer, session.userId) {
        messages.filter {
            val sender = it.optString("sender_id")
            val recipient = it.optString("recipient_id")
            (sender == session.userId && recipient == peer) ||
                (sender == peer && recipient == session.userId)
        }.sortedBy { it.optString("created_at") }
    }
    LaunchedEffect(thread, session.userId) {
        val paths = thread.map { it.optString("media_url") }
            .filter { it.isNotBlank() && !it.startsWith("https://") }
            .distinct()
        val resolved = mutableMapOf<String, String>()
        for (path in paths) {
            try {
                resolved[path] = NativeSupabase.createSignedObjectUrl("message-media", path, session)
            } catch (_: Exception) {
                // Keep unavailable private attachments hidden; refresh can retry.
            }
        }
        signedMediaUrls = resolved
    }

    val unreadByPeer = remember(messages, session.userId) {
        messages.filter {
            it.optString("recipient_id") == session.userId && it.isNull("read_at")
        }.groupingBy { it.optString("sender_id") }.eachCount()
    }
    val totalUnread = remember(unreadByPeer) { unreadByPeer.values.sum() }

    LaunchedEffect(peerSearch, session.userId) {
        val term = peerSearch.trim().replace("%", "").replace("*", "").replace(",", " ")
            .replace("(", " ").replace(")", " ")
        if (term.length < 2) {
            creatorResults = emptyList()
        } else {
            delay(300)
            try {
                val filter = Uri.encode("(username.ilike.*$term*,full_name.ilike.*$term*)")
                val rows = NativeSupabase.get(
                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url&or=$filter&order=username.asc&limit=15",
                    session
                )
                creatorResults = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
                    .filter { it.optString("user_id") != session.userId }
            } catch (_: Exception) { creatorResults = emptyList() }
        }
    }

    LaunchedEffect(peers.joinToString("|"), initialPeer, session.userId) {
        try {
            val ids = (peers + listOfNotNull(initialPeer)).distinct()
            if (ids.isEmpty()) {
                peerProfiles = emptyMap()
            } else {
                val idsFilter = Uri.encode("(${ids.joinToString(",")})")
                val rows = NativeSupabase.get(
                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url&user_id=in.$idsFilter",
                    session
                )
                peerProfiles = (0 until rows.length()).mapNotNull { index ->
                    rows.optJSONObject(index)
                }.associateBy { profileRow -> profileRow.optString("user_id") }
            }
        } catch (e: Exception) {
            error = e.message ?: "Creator details लोड नहीं हुए।"
        }
    }

    LaunchedEffect(session.userId, refresh) {
        followRequestsLoading = true
        try {
            val requestRows = NativeSupabase.get(
                "/rest/v1/follow_requests?select=id,requester_id,created_at,status&target_user_id=eq.${Uri.encode(session.userId)}&status=eq.pending&order=created_at.desc&limit=100",
                session
            )
            val loadedRequests = (0 until requestRows.length()).mapNotNull { index ->
                requestRows.optJSONObject(index)
            }
            followRequests = loadedRequests
            val requesterIds = loadedRequests.map { it.optString("requester_id") }
                .filter { it.isNotBlank() }.distinct()
            if (requesterIds.isEmpty()) {
                followRequestProfiles = emptyMap()
            } else {
                val idsFilter = Uri.encode("(${requesterIds.joinToString(",")})")
                val profileRows = NativeSupabase.get(
                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url,bio&user_id=in.${idsFilter}",
                    session
                )
                followRequestProfiles = (0 until profileRows.length()).mapNotNull { index ->
                    profileRows.optJSONObject(index)
                }.associateBy { it.optString("user_id") }
            }
        } catch (e: Exception) {
            error = e.message ?: "Follow Requests लोड नहीं हुईं।"
        } finally {
            followRequestsLoading = false
        }
    }

    LaunchedEffect(session.userId, refresh, relationTab) {
        relationsLoading = true
        error = ""
        try {
            val column = if (relationTab == "followers") "follower_id" else "following_id"
            val filterColumn = if (relationTab == "followers") "following_id" else "follower_id"
            val rows = NativeSupabase.get(
                "/rest/v1/followers?select=follower_id,following_id,created_at&$filterColumn=eq.${Uri.encode(session.userId)}&order=created_at.desc&limit=200",
                session
            )
            relationRows = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            val ids = relationRows.mapNotNull { row ->
                row.optString(column).takeIf { it.isNotBlank() }
            }.distinct()
            relationProfiles = if (ids.isEmpty()) emptyMap() else {
                val encodedIds = Uri.encode("(${ids.joinToString(",")})")
                val profiles = NativeSupabase.get(
                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url,bio&user_id=in.$encodedIds",
                    session
                )
                (0 until profiles.length()).mapNotNull { profiles.optJSONObject(it) }
                    .associateBy { it.optString("user_id") }
            }
        } catch (e: Exception) {
            error = e.message ?: "Followers/Following सूची लोड नहीं हुई।"
            relationRows = emptyList()
            relationProfiles = emptyMap()
        } finally {
            relationsLoading = false
        }
    }

    var realtimeStatus by remember(session.userId) { mutableStateOf("Realtime connecting…") }
    var followRealtimeStatus by remember(session.userId) { mutableStateOf("Follow sync connecting…") }

    DisposableEffect(session.userId, session.accessToken) {
        val followRealtime = NativeFollowRealtime.observe(
            session = session,
            creatorId = session.userId,
            onChange = {
                scope.launch { refresh++ }
            },
            onStatus = { status ->
                scope.launch { followRealtimeStatus = status }
            }
        )
        followRealtime.start()
        onDispose { followRealtime.close() }
    }

    DisposableEffect(session.userId, session.accessToken) {
        val realtime = NativeRealtimeMessages(
            accessToken = session.accessToken,
            userId = session.userId,
            onChange = {
                scope.launch { refresh++ }
            },
            onStatus = { status ->
                scope.launch { realtimeStatus = status }
            }
        )
        realtime.connect()
        onDispose { realtime.close() }
    }

    LaunchedEffect(peer, messages, session.userId) {
        if (peer.isNotBlank()) {
            val unreadIds = messages.filter {
                it.optString("sender_id") == peer &&
                    it.optString("recipient_id") == session.userId && it.isNull("read_at")
            }.map { it.optString("id") }.filter { it.isNotBlank() }
            if (unreadIds.isNotEmpty()) {
                val readAt = java.time.Instant.now().toString()
                try {
                    val ids = Uri.encode("(${unreadIds.joinToString(",")})")
                    NativeSupabase.patch(
                        "/rest/v1/messages?id=in.$ids&recipient_id=eq.${Uri.encode(session.userId)}",
                        JSONObject().put("read_at", readAt),
                        session
                    )
                    messages = messages.map { item ->
                        if (item.optString("id") in unreadIds) JSONObject(item.toString()).put("read_at", readAt)
                        else item
                    }
                } catch (e: Exception) {
                    error = e.message ?: "Read receipt अपडेट नहीं हुआ।"
                }
            }
        }
    }

    LaunchedEffect(session.userId, refresh) {
        busy = true
        error = ""
        try {
            val filter = Uri.encode("(sender_id.eq.${session.userId},recipient_id.eq.${session.userId})")
            val rows = NativeSupabase.get(
                "/rest/v1/messages?select=id,conversation_id,sender_id,recipient_id,body,media_url,created_at,read_at&or=$filter&order=created_at.desc&limit=250",
                session
            )
            val loadedMessages = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            messages = loadedMessages
            if (peer.isBlank()) {
                peer = loadedMessages.firstNotNullOfOrNull { item ->
                    val sender = item.optString("sender_id")
                    val recipient = item.optString("recipient_id")
                    (if (sender == session.userId) recipient else sender).takeIf { it.isNotBlank() }
                }.orEmpty()
            }
        } catch (e: Exception) {
            error = e.message ?: "Inbox लोड नहीं हुई।"
        } finally { busy = false }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Inbox", style = MaterialTheme.typography.headlineSmall)
                    if (totalUnread > 0) {
                        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(20.dp)) {
                            Text("$totalUnread unread", modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Text(realtimeStatus, style = MaterialTheme.typography.labelSmall,
                    color = if (realtimeStatus.contains("connected", true)) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Followers: $followRealtimeStatus", style = MaterialTheme.typography.labelSmall,
                    color = if (followRealtimeStatus == "Connected") MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { refresh++ }, enabled = !busy) { Text("Refresh") }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Follow Requests", style = MaterialTheme.typography.titleMedium)
                    Text(followRequests.size.toString(), color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge)
                }
                if (followRequestsLoading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (followRequests.isEmpty()) {
                    Text("अभी कोई Pending Follow Request नहीं है।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(followRequests, key = { it.optString("id") }) { request ->
                            val requestId = request.optString("id")
                            val requesterId = request.optString("requester_id")
                            val profile = followRequestProfiles[requesterId]
                            val actionBusy = requestId in requestActionIds
                            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                AsyncImage(
                                    model = profile?.optString("avatar_url")?.takeIf { it.startsWith("https://") },
                                    contentDescription = "Follow requester avatar",
                                    modifier = Modifier.size(40.dp).clip(CircleShape)
                                )
                                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                    Text(profile?.optString("full_name").orEmpty().ifBlank {
                                        profile?.optString("username").orEmpty().ifBlank { "New Star Creator" }
                                    }, style = MaterialTheme.typography.titleSmall)
                                    Text("आपको Follow करना चाहते हैं",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Button(enabled = !actionBusy && requestId.isNotBlank() && requesterId.isNotBlank(),
                                        onClick = {
                                            scope.launch {
                                                requestActionIds = requestActionIds + requestId
                                                error = ""
                                                try {
                                                    NativeSupabase.patch(
                                                        "/rest/v1/follow_requests?id=eq.${Uri.encode(requestId)}&target_user_id=eq.${Uri.encode(session.userId)}&status=eq.pending",
                                                        JSONObject().put("status", "accepted"),
                                                        session
                                                    )
                                                    try {
                                                        NativeSupabase.post(
                                                            "/rest/v1/followers",
                                                            JSONObject().put("follower_id", requesterId)
                                                                .put("following_id", session.userId),
                                                            session
                                                        )
                                                    } catch (insertError: Exception) {
                                                        val message = insertError.message.orEmpty()
                                                        if (!message.contains("duplicate", true) &&
                                                            !message.contains("unique", true)) throw insertError
                                                    }
                                                    followRequests = followRequests.filterNot {
                                                        it.optString("id") == requestId
                                                    }
                                                } catch (e: Exception) {
                                                    error = e.message ?: "Follow Request स्वीकार नहीं हुई।"
                                                } finally {
                                                    requestActionIds = requestActionIds - requestId
                                                }
                                            }
                                        }) { Text(if (actionBusy) "…" else "Accept") }
                                    OutlinedButton(enabled = !actionBusy && requestId.isNotBlank(),
                                        onClick = {
                                            scope.launch {
                                                requestActionIds = requestActionIds + requestId
                                                error = ""
                                                try {
                                                    NativeSupabase.patch(
                                                        "/rest/v1/follow_requests?id=eq.${Uri.encode(requestId)}&target_user_id=eq.${Uri.encode(session.userId)}&status=eq.pending",
                                                        JSONObject().put("status", "rejected"),
                                                        session
                                                    )
                                                    followRequests = followRequests.filterNot {
                                                        it.optString("id") == requestId
                                                    }
                                                } catch (e: Exception) {
                                                    error = e.message ?: "Follow Request अस्वीकार नहीं हुई।"
                                                } finally {
                                                    requestActionIds = requestActionIds - requestId
                                                }
                                            }
                                        }) { Text("Decline") }
                                }
                            }
                        }
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Community", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = relationTab == "followers",
                        onClick = { relationTab = "followers" },
                        label = { Text("Followers") }
                    )
                    FilterChip(
                        selected = relationTab == "following",
                        onClick = { relationTab = "following" },
                        label = { Text("Following") }
                    )
                    Text("${relationRows.size}", style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 10.dp))
                }
                if (relationsLoading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (relationRows.isEmpty()) {
                    Text(
                        if (relationTab == "followers") "अभी कोई follower नहीं है।" else "आप अभी किसी को follow नहीं करते।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(Modifier.heightIn(max = 190.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(relationRows, key = { row ->
                            if (relationTab == "followers") row.optString("follower_id") else row.optString("following_id")
                        }) { relation ->
                            val creatorId = if (relationTab == "followers") {
                                relation.optString("follower_id")
                            } else relation.optString("following_id")
                            val profile = relationProfiles[creatorId]
                            val actionBusy = creatorId in relationActionIds
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = profile?.optString("avatar_url")?.takeIf { it.startsWith("https://") },
                                    contentDescription = "Creator avatar",
                                    modifier = Modifier.size(38.dp).clip(CircleShape)
                                )
                                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                    Text(
                                        profile?.optString("full_name").orEmpty().ifBlank {
                                            profile?.optString("username").orEmpty().ifBlank { "New Star Creator" }
                                        },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    profile?.optString("username")?.takeIf { it.isNotBlank() }?.let {
                                        Text("@$it", style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (relationTab == "following") {
                                    OutlinedButton(enabled = !actionBusy, onClick = {
                                        scope.launch {
                                            relationActionIds = relationActionIds + creatorId
                                            try {
                                                NativeSupabase.delete(
                                                    "/rest/v1/followers?follower_id=eq.${Uri.encode(session.userId)}&following_id=eq.${Uri.encode(creatorId)}",
                                                    session
                                                )
                                                relationRows = relationRows.filterNot {
                                                    it.optString("following_id") == creatorId
                                                }
                                                refresh++
                                            } catch (e: Exception) {
                                                error = e.message ?: "Unfollow नहीं हुआ।"
                                            } finally {
                                                relationActionIds = relationActionIds - creatorId
                                            }
                                        }
                                    }) { Text(if (actionBusy) "…" else "Following") }
                                }
                            }
                        }
                    }
                }
            }
        }
        OutlinedTextField(
            value = peerSearch,
            onValueChange = { peerSearch = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Creator का नाम या @username खोजें") },
            singleLine = true
        )
        if (creatorResults.isNotEmpty()) {
            LazyColumn(Modifier.heightIn(max = 150.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(creatorResults) { creator ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            val selectedId = creator.optString("user_id")
                            peerProfiles = peerProfiles + (selectedId to JSONObject(creator.toString()))
                            peer = selectedId
                            peerSearch = ""
                            creatorResults = emptyList()
                        }.padding(8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = creator.optString("avatar_url").takeIf { it.startsWith("https://") },
                            contentDescription = "Creator avatar",
                            modifier = Modifier.size(36.dp).clip(CircleShape)
                        )
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(creator.optString("full_name").ifBlank { creator.optString("username") })
                            Text("@${creator.optString("username")}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        if (peers.isNotEmpty()) {
            Text("Conversations", style = MaterialTheme.typography.titleMedium)
            LazyColumn(Modifier.heightIn(max = 150.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(peers) { id ->
                    val latest = messages.firstOrNull {
                        it.optString("sender_id") == id || it.optString("recipient_id") == id
                    }
                    val profile = peerProfiles[id]
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { peer = id },
                        color = if (peer == id) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(Modifier.padding(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            AsyncImage(
                                model = profile?.optString("avatar_url")?.takeIf { it.startsWith("https://") },
                                contentDescription = "Creator avatar",
                                modifier = Modifier.size(38.dp).clip(CircleShape)
                            )
                            Column(Modifier.padding(start = 10.dp)) {
                                Text(profile?.optString("full_name").orEmpty().ifBlank {
                                    profile?.optString("username").orEmpty().ifBlank { "Creator" }
                                })
                                Text("@${profile?.optString("username").orEmpty()}",
                                    style = MaterialTheme.typography.labelSmall)
                                val unread = unreadByPeer[id] ?: 0
                                if (unread > 0) {
                                    Text("$unread unread", color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelSmall)
                                }
                                Text(latest?.optString("body").orEmpty().ifBlank { "Media message" },
                                    maxLines = 1, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        Text("Selected creator: " + (peerProfiles[peer]?.optString("full_name").orEmpty()
            .ifBlank { peerProfiles[peer]?.optString("username").orEmpty().ifBlank { peer } }))
        OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(),
            label = { Text("Message") }, minLines = 2)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedButton(
                enabled = !busy,
                onClick = { attachmentPicker.launch(arrayOf("image/*", "video/*", "audio/*", "application/pdf")) }
            ) { Text("Attach file") }
            if (selectedAttachmentName.isNotBlank()) {
                Text(selectedAttachmentName, modifier = Modifier.weight(1f),
                    maxLines = 1, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    selectedAttachmentUri = null
                    selectedAttachmentName = ""
                }, enabled = !busy) { Text("Remove") }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Button(
                enabled = !busy && !voiceRecording,
                onClick = { startVoiceNote() }
            ) { Text("🎙 Record voice") }
            if (voiceRecording) {
                Button(onClick = { stopVoiceNote() }, colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error
                )) { Text("Stop recording") }
                Text("Recording…", color = MaterialTheme.colorScheme.error)
            } else if (voiceFile != null) {
                OutlinedButton(onClick = { if (voicePlaying) {
                    voicePlayer?.pause()
                    voicePlaying = false
                } else playVoiceNote() }, enabled = !busy) {
                    Text(if (voicePlaying) "Pause preview" else "Play preview")
                }
                TextButton(onClick = {
                    voicePlayer?.release()
                    voicePlayer = null
                    voicePlaying = false
                    voiceFile?.delete()
                    voiceFile = null
                }, enabled = !busy) { Text("Remove voice") }
            }
        }
        if (voiceError.isNotBlank()) Text(voiceError, color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = attachmentUrl,
            onValueChange = { attachmentUrl = it.trim(); if (it.isNotBlank()) {
                selectedAttachmentUri = null
                selectedAttachmentName = ""
            } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("External HTTPS link (optional)") },
            singleLine = true
        )
        Text("Private attachments Supabase Storage में upload होते हैं और केवल chat के सदस्यों को उपलब्ध रहते हैं। अधिकतम 20 MB।",
            style = MaterialTheme.typography.labelSmall)
        Button(enabled = !busy && peer.isNotBlank() &&
            (body.isNotBlank() || attachmentUrl.isNotBlank() || selectedAttachmentUri != null || voiceFile != null) && !voiceRecording, onClick = {
            busy = true
            val messageText = body.trim()
            val mediaLink = attachmentUrl.trim()
            val mediaUri = selectedAttachmentUri
            val recordedVoice = voiceFile
            val target = peer.trim()
            scope.launch {
                try {
                    require(target != session.userId) { "आप खुद को Message नहीं भेज सकते।" }
                    require(messageText.length <= 5000) { "Message 5000 अक्षरों से छोटा रखें।" }
                    require(mediaLink.isBlank() || (mediaLink.startsWith("https://") &&
                        Uri.parse(mediaLink).host?.isNotBlank() == true)) {
                        "External attachment के लिए valid HTTPS link डालें।"
                    }
                    var storedMedia = mediaLink
                    if (recordedVoice != null) {
                        val bytes = withContext(Dispatchers.IO) { recordedVoice.readBytes() }
                        require(bytes.isNotEmpty() && bytes.size <= 20 * 1024 * 1024) {
                            "Voice note 20 MB से छोटी होनी चाहिए।"
                        }
                        val objectPath = "${session.userId}/${java.util.UUID.randomUUID()}.m4a"
                        storedMedia = NativeSupabase.uploadPrivateObject(
                            "message-media", objectPath, bytes, "audio/mp4", session
                        )
                    } else if (mediaUri != null) {
                        val mime = context.contentResolver.getType(mediaUri) ?: "application/octet-stream"
                        require(mime.startsWith("image/") || mime.startsWith("video/") ||
                            mime.startsWith("audio/") || mime == "application/pdf") {
                            "यह file type भेजने की अनुमति नहीं है।"
                        }
                        val bytes = withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(mediaUri)?.use { it.readBytes() }
                        } ?: error("चुनी गई file पढ़ी नहीं जा सकी।")
                        require(bytes.isNotEmpty() && bytes.size <= 20 * 1024 * 1024) {
                            "Attachment 20 MB से छोटी होनी चाहिए।"
                        }
                        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                            ?.lowercase()?.takeIf { it.matches(Regex("[a-z0-9]{1,8}")) } ?: "bin"
                        val objectPath = "${session.userId}/${java.util.UUID.randomUUID()}.$extension"
                        storedMedia = NativeSupabase.uploadPrivateObject(
                            "message-media", objectPath, bytes, mime, session
                        )
                    }
                    val conversation = stableConversationId(session.userId, target)
                    val payload = JSONObject()
                        .put("conversation_id", conversation)
                        .put("sender_id", session.userId)
                        .put("recipient_id", target)
                        .put("body", messageText)
                    if (storedMedia.isNotBlank()) payload.put("media_url", storedMedia)
                    NativeSupabase.post("/rest/v1/messages", payload, session)
                    body = ""
                    attachmentUrl = ""
                    selectedAttachmentUri = null
                    selectedAttachmentName = ""
                    voicePlayer?.release()
                    voicePlayer = null
                    voicePlaying = false
                    voiceFile?.delete()
                    voiceFile = null
                    refresh++
                } catch (e: Exception) { error = e.message ?: "Message नहीं भेजा गया।" }
                finally { busy = false }
            }
        }) { Text(if (busy) "Uploading / sending…" else "Send Message") }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Text("Selected conversation", style = MaterialTheme.typography.titleMedium)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(thread) { item ->
                val own = item.optString("sender_id") == session.userId
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (own) Arrangement.End else Arrangement.Start) {
                    Card(colors = CardDefaults.cardColors(
                        containerColor = if (own) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    )) {
                        Column(Modifier.padding(10.dp)) {
                            Text(if (own) "You" else peerProfiles[peer]?.optString("full_name").orEmpty().ifBlank { peerProfiles[peer]?.optString("username").orEmpty().ifBlank { "Creator" } }, style = MaterialTheme.typography.labelSmall)
                            val messageBody = item.optString("body")
                            if (messageBody.isNotBlank()) Text(messageBody)
                            val mediaUrl = item.optString("media_url")
                            val resolvedMediaUrl = if (mediaUrl.startsWith("https://")) mediaUrl
                                else signedMediaUrls[mediaUrl].orEmpty()
                            if (resolvedMediaUrl.isNotBlank()) {
                                val lowerUrl = mediaUrl.lowercase().substringBefore("?")
                                if (listOf(".jpg", ".jpeg", ".png", ".webp", ".gif").any { lowerUrl.endsWith(it) }) {
                                    AsyncImage(
                                        model = resolvedMediaUrl,
                                        contentDescription = "Private message image attachment",
                                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                } else if (listOf(".m4a", ".mp3", ".aac", ".wav", ".ogg", ".mp4").any { lowerUrl.endsWith(it) }) {
                                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                        Button(onClick = {
                                            if (remoteAudioPlayingUrl == resolvedMediaUrl) {
                                                runCatching { remoteAudioPlayer?.pause() }
                                                remoteAudioPlayer?.release()
                                                remoteAudioPlayer = null
                                                remoteAudioPlayingUrl = ""
                                            } else playRemoteAudio(resolvedMediaUrl)
                                        }) {
                                            Text(if (remoteAudioPlayingUrl == resolvedMediaUrl) "Stop voice" else "Play voice note")
                                        }
                                        Text("Audio message", style = MaterialTheme.typography.labelSmall)
                                    }
                                } else {
                                    TextButton(onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(resolvedMediaUrl)))
                                        }.onFailure { error = "Attachment खोलने के लिए compatible app नहीं मिला।" }
                                    }) { Text("Open attachment") }
                                }
                            } else if (mediaUrl.isNotBlank()) {
                                Text("Private attachment लोड हो रहा है या उपलब्ध नहीं है।",
                                    style = MaterialTheme.typography.labelSmall)
                            }
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.optString("created_at"), style = MaterialTheme.typography.labelSmall)
                                if (own) {
                                    Text(
                                        if (!item.isNull("read_at")) "Seen" else "Sent",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (!item.isNull("read_at")) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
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
private fun NativeCameraStudio(onVideoReady: (Uri) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }
    var cameraGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    var audioGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    var permissionMessage by remember { mutableStateOf("") }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var recording by remember { mutableStateOf(false) }
    var stopRequested by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var capture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<androidx.camera.video.Recording?>(null) }
    var cameraError by remember { mutableStateOf("") }
    var recordedUri by remember { mutableStateOf<Uri?>(null) }
    val recordedPlayer = remember(recordedUri) {
        recordedUri?.let { uri ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                playWhenReady = false
            }
        }
    }
    DisposableEffect(recordedPlayer) {
        onDispose { recordedPlayer?.release() }
    }
    val previewView = remember { PreviewView(context).apply {
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        scaleType = PreviewView.ScaleType.FILL_CENTER
    } }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        cameraGranted = result[android.Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        audioGranted = result[android.Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        permissionMessage = if (cameraGranted && !audioGranted) "Microphone अनुमति नहीं मिली; वीडियो बिना आवाज़ रिकॉर्ड होगा।" else ""
    }
    LaunchedEffect(cameraGranted, lensFacing, recordedUri) {
        if (!cameraGranted) return@LaunchedEffect
        try {
            val future = ProcessCameraProvider.getInstance(context)
            if (recordedUri != null) {
                runCatching { future.get().unbindAll() }
                capture = null
                return@LaunchedEffect
            }
            val provider = kotlinx.coroutines.suspendCancellableCoroutine<ProcessCameraProvider> { continuation ->
                future.addListener({
                    try { continuation.resume(future.get()) }
                    catch (error: Throwable) { continuation.resumeWithException(error) }
                }, mainExecutor)
            }
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.HD)).build()
            val videoCapture = VideoCapture.withOutput(recorder)
            val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, selector, preview, videoCapture)
            capture = videoCapture
            cameraError = ""
        } catch (error: Exception) { cameraError = error.message ?: "Camera शुरू नहीं हो सका।" }
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Native Camera Studio", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onClose, enabled = !recording) { Text("Close") }
        }
        if (!cameraGranted) {
            Text("Camera permission देकर native recording शुरू करें।")
            Button(onClick = { permissionLauncher.launch(arrayOf(android.Manifest.permission.CAMERA, android.Manifest.permission.RECORD_AUDIO)) }) { Text("Allow Camera & Microphone") }
        } else if (recordedUri != null) {
            Text("Recording preview · पसंद आए तो Use Video दबाएँ")
            AndroidView(
                factory = { viewContext -> PlayerView(viewContext).apply {
                    player = recordedPlayer
                    useController = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                } },
                update = { it.player = recordedPlayer },
                modifier = Modifier.fillMaxWidth().height(320.dp)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        recordedPlayer?.pause()
                        runCatching { context.contentResolver.delete(recordedUri!!, null, null) }
                        recordedUri = null
                        cameraError = ""
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Retake") }
                Button(
                    onClick = { recordedUri?.let(onVideoReady) },
                    modifier = Modifier.weight(1f)
                ) { Text("Use Video") }
            }
        } else {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxWidth().height(320.dp))
            Text(if (recording) "Recording चालू · ${recordingSeconds}s / 600s" else "HD recording · अधिकतम 10 मिनट")
            if (!audioGranted) {
                TextButton(onClick = { permissionLauncher.launch(arrayOf(android.Manifest.permission.RECORD_AUDIO)) }, enabled = !recording) {
                    Text("Enable Microphone")
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK },
                    enabled = !recording && capture != null,
                    modifier = Modifier.weight(1f)
                ) { Text("Switch Camera") }
                Button(
                    onClick = {
                        val currentCapture = capture ?: return@Button
                        if (recording) {
                            if (!stopRequested) { stopRequested = true; activeRecording?.stop() }
                        } else {
                            val values = ContentValues().apply {
                                put(MediaStore.Video.Media.DISPLAY_NAME, "newstar-camera-${System.currentTimeMillis()}.mp4")
                                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/New Star")
                                }
                            }
                            val options = MediaStoreOutputOptions.Builder(
                                context.contentResolver,
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            ).setContentValues(values).build()
                            var pending: PendingRecording = currentCapture.output.prepareRecording(context, options)
                            if (audioGranted) pending = pending.withAudioEnabled()
                            activeRecording = pending.start(mainExecutor) { event ->
                                when (event) {
                                    is VideoRecordEvent.Start -> { recording = true; stopRequested = false; recordingSeconds = 0 }
                                    is VideoRecordEvent.Status -> {
                                        recordingSeconds = (event.recordingStats.recordedDurationNanos / 1_000_000_000L).toInt().coerceAtMost(600)
                                        if (recordingSeconds >= 600 && !stopRequested) { stopRequested = true; activeRecording?.stop() }
                                    }
                                    is VideoRecordEvent.Finalize -> {
                                        recording = false
                                        stopRequested = false
                                        recordingSeconds = 0
                                        activeRecording = null
                                        val savedUri = event.outputResults.outputUri
                                        if (event.hasError() || savedUri == Uri.EMPTY) {
                                            if (savedUri != Uri.EMPTY) runCatching { context.contentResolver.delete(savedUri, null, null) }
                                            cameraError = event.cause?.message ?: "Recording save नहीं हुई।"
                                        } else {
                                            recordedUri = savedUri
                                            cameraError = ""
                                        }
                                    }
                                }
                            }
                        }
                    },
                    enabled = capture != null && !stopRequested,
                    modifier = Modifier.weight(1f)
                ) { Text(if (recording) "Stop Recording" else "● Record") }
            }
        }
        if (permissionMessage.isNotBlank()) Text(permissionMessage, color = MaterialTheme.colorScheme.error)
        if (cameraError.isNotBlank()) Text(cameraError, color = MaterialTheme.colorScheme.error)
    }
}

private fun deleteNativeEditorTemp(context: Context, uri: Uri?) {
    val path = uri?.path ?: return
    runCatching {
        val file = java.io.File(path).canonicalFile
        val cache = context.cacheDir.canonicalFile
        if (file.parentFile == cache && file.name.startsWith("newstar-edit-") && file.isFile) {
            file.delete()
        }
    }
}

@Composable
fun NativeUploadScreen(session: NativeSession) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf<Uri?>(null) }
    var selectedFileSizeBytes by remember { mutableLongStateOf(0L) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var hashtags by remember { mutableStateOf("") }
    var overflowMenuExpanded by remember { mutableStateOf(false) }
    var advancedOptionsOpen by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf("General") }
    var visibility by remember { mutableStateOf("public") }
    var audienceType by remember { mutableStateOf("all") }
    var mediaKind by remember { mutableStateOf("video") }
    var uploadFormat by remember { mutableStateOf("long") }
    var affiliateLink by remember { mutableStateOf("") }
    var locationQuery by remember { mutableStateOf("") }
    var locationResults by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var locationSearchMessage by remember { mutableStateOf("लोकेशन जोड़ना वैकल्पिक है।") }
    var selectedLocation by remember { mutableStateOf<JSONObject?>(null) }
    var locationVisibility by remember { mutableStateOf("public") }
    var progress by remember { mutableIntStateOf(0) }
    var copyrightWorkStatus by remember { mutableStateOf("") }
    var editingProgress by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("10 मिनट तक का वीडियो चुनें। Portrait/Square Shorts 3 मिनट तक; बाकी वीडियो Long (10 मिनट तक)।") }
    var uploading by remember { mutableStateOf(false) }
    var preparingSelection by remember { mutableStateOf(false) }
    var copyrightScanning by remember { mutableStateOf(false) }
    var hasRecoverableUpload by remember { mutableStateOf(false) }
    val uploadWorkName = remember(session.userId) { NativeVideoUploadWork.uniqueName(session.userId) }
    val uploadWorkInfos by WorkManager.getInstance(context)
        .getWorkInfosForUniqueWorkLiveData(uploadWorkName)
        .observeAsState(initial = emptyList())
    val activeUploadWork = uploadWorkInfos.firstOrNull {
        it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.BLOCKED
    }
    // Metadata fields follow the real WorkManager/copyright state, not the UI's
    // optimistic uploading flag, which can remain stale after a screen restore.
    val metadataFieldsEnabled = NativeVideoUploadPolicy.canEditMetadata(
        hasActiveUploadWork = activeUploadWork != null,
        copyrightScanning = copyrightScanning
    )
    LaunchedEffect(uploadWorkInfos) {
        // Prefer the active request when WorkManager still returns an older
        // completed request under the same unique-work name.
        val info = uploadWorkInfos.firstOrNull {
            it.state == WorkInfo.State.ENQUEUED ||
                it.state == WorkInfo.State.RUNNING ||
                it.state == WorkInfo.State.BLOCKED
        } ?: uploadWorkInfos.firstOrNull()
        if (info != null) {
            val savedDraft = NativeUploadDraftStore.load(context, session.userId)
            if (selected == null && savedDraft != null) {
                selected = Uri.parse(savedDraft.optString("uri"))
                title = savedDraft.optString("title")
                description = savedDraft.optString("description")
                category = savedDraft.optString("category", "General")
            }
            when (info.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED -> {
                    uploading = true
                    hasRecoverableUpload = true
                    progress = info.progress.getInt("progress", progress).coerceIn(0, 100)
                    status = info.progress.getString("message") ?: "Background upload queue में है।"
                    copyrightWorkStatus = info.progress.getString("copyright_status").orEmpty()
                }
                WorkInfo.State.SUCCEEDED -> {
                    uploading = false
                    progress = 100
                    hasRecoverableUpload = false
                    status = info.outputData.getString("message") ?: "वीडियो upload पूरा हुआ।"
                    copyrightWorkStatus = "Copyright Scan पूरा"
                    NativeUploadDraftStore.clear(context, session.userId)
                    deleteNativeEditorTemp(context, selected)
                    selected = null
                }
                WorkInfo.State.FAILED -> {
                    uploading = false
                    val error = info.outputData.getString("error") ?: "Background upload असफल हुआ।"
                    status = error
                    copyrightWorkStatus = if (error.contains("Copyright", ignoreCase = true)) {
                        error
                    } else {
                        info.outputData.getString("copyright_status") ?: "Copyright Scan का परिणाम उपलब्ध नहीं है"
                    }
                    val draft = NativeUploadDraftStore.load(context, session.userId)
                    hasRecoverableUpload = draft != null
                    if (draft != null) {
                        val total = draft.optLong("size")
                        val confirmedBytesProgress = if (total > 0L) {
                            ((draft.optLong("offset") * 100L) / total).toInt().coerceIn(0, 100)
                        } else 0
                        // Keep the last observed in-flight percentage visible alongside
                        // the failure message; confirmed chunk offset remains authoritative.
                        progress = maxOf(progress, confirmedBytesProgress)
                    }
                }
                WorkInfo.State.CANCELLED -> {
                    uploading = false
                    val draft = NativeUploadDraftStore.load(context, session.userId)
                    hasRecoverableUpload = draft != null
                    status = if (draft != null) "Upload रोक दिया गया। Resume Upload दबाकर वहीं से जारी करें।" else "Upload रद्द किया गया।"
                    copyrightWorkStatus = "Copyright Scan भी रुक गया।"
                }
            }
        }
    }
    var cameraStudioOpen by remember { mutableStateOf(false) }
    var musicSearchExpanded by remember { mutableStateOf(true) }
    var editing by remember { mutableStateOf(false) }
    var trimStartSeconds by remember { mutableStateOf("0") }
    var trimEndSeconds by remember { mutableStateOf("") }
    var sourceDurationSeconds by remember { mutableIntStateOf(0) }
    var sourceWidth by remember { mutableIntStateOf(0) }
    var sourceHeight by remember { mutableIntStateOf(0) }
    var sourceRotationDegrees by remember { mutableIntStateOf(0) }
    var rotationDegrees by remember { mutableIntStateOf(0) }
    var muteOriginalAudio by remember { mutableStateOf(false) }
    var originalAudioVolume by remember { mutableFloatStateOf(1f) }
    var selectedFilter by remember { mutableStateOf("none") }
    var centerCrop by remember { mutableStateOf(false) }
    var exportSpeed by remember { mutableFloatStateOf(1f) }
    var overlayText by remember { mutableStateOf("") }
    var subtitleStartSeconds by remember { mutableStateOf("0") }
    var subtitleEndSeconds by remember { mutableStateOf("0") }
    var previewPositionMs by remember { mutableLongStateOf(0L) }
    var overlayTextSize by remember { mutableIntStateOf(24) }
    var overlayTextColor by remember { mutableStateOf("#FFFFFF") }
    var overlayTextPosition by remember { mutableStateOf("center") }
    var overlayTextX by remember { mutableFloatStateOf(0f) }
    var overlayTextY by remember { mutableFloatStateOf(0f) }
    var previewTextSize by remember { mutableStateOf(IntSize.Zero) }
    var videoInfoExpanded by remember { mutableStateOf(false) }
    BackHandler(enabled = editing || cameraStudioOpen || videoInfoExpanded) {
        when {
            editing -> editing = false
            cameraStudioOpen -> cameraStudioOpen = false
            videoInfoExpanded -> videoInfoExpanded = false
        }
    }
    var videoInfoDetails by remember { mutableStateOf("") }
    var splitAtSeconds by remember { mutableStateOf("") }
    var splitParts by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var musicUri by remember { mutableStateOf<Uri?>(null) }
    var selectedLicensedMusic by remember { mutableStateOf<LicensedMusicTrack?>(null) }
    var musicCategory by remember { mutableStateOf("song") }
    var rightsConfirmed by remember { mutableStateOf(false) }
    var copyrightReviewed by remember { mutableStateOf(false) }
    var copyrightScanSessionId by remember { mutableStateOf<String?>(null) }
    var copyrightReviewStatus by remember { mutableStateOf("Publish से पहले अपने वीडियो और चुने हुए audio के अधिकार जाँचें।") }
    var musicVolume by remember { mutableFloatStateOf(0.4f) }
    var voiceVolume by remember { mutableFloatStateOf(1f) }
    var voiceoverFile by remember { mutableStateOf<File?>(null) }
    var voiceRecordingFile by remember { mutableStateOf<File?>(null) }
    var voiceRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var voiceRecording by remember { mutableStateOf(false) }
    var audioStatus by remember { mutableStateOf("Music चुनें या Voice recording शुरू करें।") }
    fun inspectSelectedVideo(uri: Uri) {
        try {
            val resolver = context.contentResolver
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
            var fileSize = 0L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) displayName = cursor.getString(nameIndex) ?: displayName
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) fileSize = cursor.getLong(sizeIndex)
                }
            }
            if (fileSize <= 0L && uri.scheme == "file") fileSize = uri.path?.let(::File)?.length() ?: 0L
            selectedFileSizeBytes = fileSize.coerceAtLeast(0L)
            val mimeType = resolver.getType(uri) ?: "Unknown"
            val width = sourceWidth
            val height = sourceHeight
            val ratioLabel = NativeVideoEditorPolicy.videoAspectRatioLabel(width, height)
            val quality = NativeVideoEditorPolicy.videoQualityLabel(width, height)
            val sizeLabel = if (fileSize > 0L) "%.2f MB".format(fileSize / 1048576.0) else "Unavailable"
            videoInfoDetails = listOf(
                "Name: $displayName",
                "Resolution: $width × $height",
                "Aspect ratio: $ratioLabel",
                "Source quality: $quality",
                "Duration: $sourceDurationSeconds sec",
                "File size: $sizeLabel",
                "Format: $mimeType",
                "Gallery upload maximum: 600 sec (10 minutes)"
            ).joinToString("\n")
            videoInfoExpanded = true
        } catch (e: Exception) {
            status = e.message ?: "Video information पढ़ नहीं सके।"
            videoInfoExpanded = false
        }
    }
    suspend fun copyGalleryVideoToPrivateStorage(sourceUri: Uri): Uri =
        withContext(kotlinx.coroutines.Dispatchers.IO) {
            val root = java.io.File(context.filesDir, "video-upload-source")
            check(root.exists() || root.mkdirs()) { "Upload के लिए सुरक्षित storage तैयार नहीं हुई।" }
            val queriedSize = runCatching {
                context.contentResolver.query(sourceUri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else -1L
                } ?: -1L
            }.getOrDefault(-1L)
            val descriptorSize = runCatching {
                context.contentResolver.openAssetFileDescriptor(sourceUri, "r")?.use { it.length } ?: -1L
            }.getOrDefault(-1L)
            val expectedSize = listOf(queriedSize, descriptorSize).firstOrNull { it > 0 } ?: -1L
            val stat = android.os.StatFs(root.absolutePath)
            require(stat.availableBytes >= (if (expectedSize > 0) expectedSize else 64L * 1024 * 1024) + 64L * 1024 * 1024) {
                "फोन में वीडियो की सुरक्षित कॉपी बनाने के लिए पर्याप्त खाली जगह नहीं है।"
            }
            val copy = java.io.File(root, "upload-${java.util.UUID.randomUUID()}.mp4")
            try {
                val input = context.contentResolver.openInputStream(sourceUri)
                    ?: throw IllegalStateException("Gallery से वीडियो पढ़ नहीं सके।")
                input.use { inputStream ->
                    copy.outputStream().buffered(1024 * 1024).use { output ->
                        val buffer = ByteArray(1024 * 1024)
                        var total = 0L
                        while (true) {
                            val count = inputStream.read(buffer)
                            if (count < 0) break
                            total += count
                            output.write(buffer, 0, count)
                        }
                        require(total > 0L && (expectedSize <= 0L || total == expectedSize)) {
                            "वीडियो की सुरक्षित कॉपी अधूरी बनी। दोबारा चुनें।"
                        }
                    }
                }
                Uri.fromFile(copy)
            } catch (error: Exception) {
                copy.delete()
                throw error
            }
        }

    val scope = rememberCoroutineScope()
    fun acceptSelectedVideo(uri: Uri?, source: String) {
        if (uri == null) {
            status = if (source == "camera") "Camera से वीडियो वापस नहीं मिला। दोबारा रिकॉर्ड करें या Gallery चुनें।" else status
            return
        }
        preparingSelection = true
        selected = null
        status = "वीडियो तैयार किया जा रहा है…"
        scope.launch {
            var durableUri = uri
            try {
                if (source == "gallery") {
                    require(uri.scheme == "content") {
                        "Gallery से चुनी गई वीडियो का सुरक्षित file access नहीं मिला। Files app से वीडियो चुनें।"
                    }
                    try {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (_: SecurityException) {
                        // Some OEM gallery providers only grant temporary access.
                        status = "वीडियो को सुरक्षित upload storage में तैयार किया जा रहा है…"
                        durableUri = copyGalleryVideoToPrivateStorage(uri)
                    } catch (_: IllegalArgumentException) {
                        status = "Gallery permission उपलब्ध नहीं; सुरक्षित कॉपी बनाई जा रही है…"
                        durableUri = copyGalleryVideoToPrivateStorage(uri)
                    }
                }
                val pendingDraft = NativeUploadDraftStore.load(context, session.userId)
                if (pendingDraft != null && pendingDraft.optString("uri") != durableUri.toString()) {
                    NativeUploadDraftStore.clear(context, session.userId)
                    hasRecoverableUpload = false
                }
                deleteNativeEditorTemp(context, selected)
                splitParts.forEach { deleteNativeEditorTemp(context, it) }
                musicUri = null
                selectedLicensedMusic = null
                voiceoverFile?.delete()
                voiceoverFile = null
                voiceRecordingFile?.delete()
                voiceRecordingFile = null
                musicCategory = "song"
                rightsConfirmed = false
                copyrightReviewed = false
                copyrightScanning = false
                copyrightScanSessionId = null
                copyrightReviewStatus = "नया वीडियो चुना गया है। इसके audio की अलग से Copyright Check जरूरी है।"
                selected = durableUri
                selectedFileSizeBytes = runCatching {
                    context.contentResolver.query(durableUri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0).coerceAtLeast(0L) else 0L
                    } ?: if (durableUri.scheme == "file") durableUri.path?.let { java.io.File(it).length() } ?: 0L else 0L
                }.getOrDefault(0L)
                splitParts = emptyList()
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, durableUri)
                    sourceDurationSeconds = NativeVideoUploadPolicy.durationSecondsCeiling(
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    ).toInt()
                    sourceWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    sourceHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    sourceRotationDegrees = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    require(sourceWidth > 0 && sourceHeight > 0) { "वीडियो की resolution पढ़ नहीं सके।" }
                    uploadFormat = NativeVideoUploadPolicy.videoType(sourceDurationSeconds.toLong(), sourceWidth, sourceHeight, sourceRotationDegrees)
                    NativeVideoUploadPolicy.requireSupportedDuration(sourceDurationSeconds.toLong(), source)
                } finally {
                    retriever.release()
                }
                trimStartSeconds = "0"
                trimEndSeconds = sourceDurationSeconds.toString()
                subtitleStartSeconds = "0"
                subtitleEndSeconds = sourceDurationSeconds.toString()
                previewPositionMs = 0L
                splitAtSeconds = ""
                rotationDegrees = 0
                muteOriginalAudio = false
                originalAudioVolume = 1f
                selectedFilter = "none"
                centerCrop = false
                exportSpeed = 1f
                overlayText = ""
                overlayTextSize = 24
                overlayTextColor = "#FFFFFF"
                overlayTextPosition = "center"
                overlayTextX = 0f
                overlayTextY = 0f
                videoInfoExpanded = false
                videoInfoDetails = ""
                rightsConfirmed = false
                copyrightReviewed = false
                copyrightReviewStatus = "Publish से पहले अपने वीडियो और चुने हुए audio के अधिकार जाँचें।"
                editing = false
                status = "वीडियो तैयार है।"
            } catch (error: Exception) {
                selected = null
                status = error.message ?: "वीडियो metadata पढ़ नहीं सके।"
            } finally {
                preparingSelection = false
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        acceptSelectedVideo(uri, "gallery")
    }
    LaunchedEffect(session.userId) {
        val draft = NativeUploadDraftStore.load(context, session.userId)
        if (draft != null && draft.optBoolean("upload_complete")) {
            NativeUploadDraftStore.clear(context, session.userId)
            status = "पिछला वीडियो सफलतापूर्वक upload हो चुका है।"
        } else if (draft != null) {
            try {
                val draftUri = Uri.parse(draft.optString("uri"))
                context.contentResolver.openFileDescriptor(draftUri, "r")?.use { }
                    ?: throw IllegalStateException("पिछले upload की video file अब उपलब्ध नहीं है।")
                selected = draftUri
                selectedFileSizeBytes = draft.optLong("size").coerceAtLeast(0L)
                title = draft.optString("title")
                description = draft.optString("description")
                category = draft.optString("category", "General")
                visibility = draft.optString("visibility", "public")
                audienceType = draft.optString("audience_type", "all")
                mediaKind = draft.optString("media_kind", "video")
                affiliateLink = draft.optString("affiliate_link")
                locationVisibility = draft.optString("location_visibility", "public")
                val savedLocation = draft.optJSONObject("location")
                selectedLocation = savedLocation
                locationQuery = savedLocation?.optString("name").orEmpty()
                sourceDurationSeconds = draft.optInt("duration")
                sourceWidth = draft.optInt("width")
                sourceHeight = draft.optInt("height")
                val total = draft.optLong("size")
                progress = if (total > 0L) ((draft.optLong("offset") * 100L) / total).toInt().coerceIn(0, 100) else 0
                hasRecoverableUpload = true
                status = if (draft.optString("video_id").isNotBlank()) {
                    "Upload पूरा हो चुका है। Publish record की पुष्टि जारी रख सकते हैं।"
                } else {
                    "पिछला अधूरा upload मिला (${progress}%)। Publish Video दबाकर वहीं से जारी करें।"
                }
            } catch (e: Exception) {
                NativeUploadDraftStore.clear(context, session.userId)
                hasRecoverableUpload = false
                status = e.message ?: "पिछला upload restore नहीं हो सका। वीडियो फिर से चुनें।"
            }
        }
    }
    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            try {
                if (musicCategory == "short_music") {
                    val audioMetadata = MediaMetadataRetriever()
                    val duration = try {
                        audioMetadata.setDataSource(context, uri)
                        audioMetadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    } finally { audioMetadata.release() }
                    require(duration in 1L..60_000L) {
                        "Shorts Music के लिए 60 सेकंड या उससे छोटा audio चुनें। Songs विकल्प में पूरा गाना चुन सकते हैं।"
                    }
                }
                musicUri = uri
                selectedLicensedMusic = null
                rightsConfirmed = false
                copyrightReviewed = false
                copyrightReviewStatus = "नया audio चुना गया है। उसके उपयोग के अधिकार की पुष्टि दोबारा करें।"
                audioStatus = if (musicCategory == "short_music") {
                    "Shorts Music चुना गया (60 सेकंड तक)। Preview सुनें।"
                } else {
                    "Song चुना गया। Preview सुनें।"
                }
            } catch (error: Exception) {
                musicUri = null
                selectedLicensedMusic = null
                audioStatus = error.message ?: "यह audio चुना नहीं जा सका।"
            }
        }
    }
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        audioStatus = if (granted) "Microphone अनुमति मिल गई। Start Voice दबाएँ।" else "Voice recording के लिए Microphone permission जरूरी है।"
    }
    val musicPlayer = remember(musicUri) {
        musicUri?.let { uri ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                playWhenReady = false
                repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
            }
        }
    }
    val voicePlayer = remember(voiceoverFile) {
        voiceoverFile?.let { file ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                prepare()
                playWhenReady = false
            }
        }
    }
    LaunchedEffect(musicPlayer, musicVolume) { musicPlayer?.volume = musicVolume }
    LaunchedEffect(voicePlayer, voiceVolume) { voicePlayer?.volume = voiceVolume }
    LaunchedEffect(editing) {
        if (!editing) {
            musicPlayer?.pause()
            voicePlayer?.pause()
        }
    }
    DisposableEffect(musicPlayer, voicePlayer) {
        onDispose { musicPlayer?.release(); voicePlayer?.release() }
    }
    val latestVoiceRecorder by rememberUpdatedState(voiceRecorder)
    val latestVoiceRecording by rememberUpdatedState(voiceRecording)
    val latestVoiceRecordingFile by rememberUpdatedState(voiceRecordingFile)
    val latestVoiceoverFile by rememberUpdatedState(voiceoverFile)
    DisposableEffect(Unit) {
        onDispose {
            latestVoiceRecorder?.let { recorder ->
                runCatching { if (latestVoiceRecording) recorder.stop() }
                runCatching { recorder.reset() }
                runCatching { recorder.release() }
            }
            latestVoiceRecordingFile?.delete()
            latestVoiceoverFile?.delete()
        }
    }
    LaunchedEffect(locationQuery, session.accessToken) {
        val query = locationQuery.trim()
        if (query.length < 2) {
            locationResults = emptyList()
            locationSearchMessage = "कम से कम 2 अक्षर लिखें।"
        } else if (selectedLocation?.optString("name") != query) {
            delay(350)
            locationSearchMessage = "दुनिया भर में जगह खोजी जा रही है…"
            try {
                val response = NativeSupabase.invokeFunction(
                    "mapbox-geocode",
                    JSONObject().put("query", query),
                    session
                )
                val features = response.optJSONArray("features")
                val found = buildList {
                    if (features != null) {
                        for (index in 0 until minOf(features.length(), 8)) {
                            val feature = features.optJSONObject(index) ?: continue
                            val center = feature.optJSONArray("center") ?: continue
                            if (center.length() != 2) continue
                            val longitude = center.optDouble(0, Double.NaN)
                            val latitude = center.optDouble(1, Double.NaN)
                            val name = feature.optString("name").trim()
                            if (name.isNotBlank() && longitude.isFinite() && latitude.isFinite() &&
                                longitude in -180.0..180.0 && latitude in -90.0..90.0) {
                                add(JSONObject().put("id", feature.optString("id"))
                                    .put("name", name.take(240))
                                    .put("longitude", longitude)
                                    .put("latitude", latitude))
                            }
                        }
                    }
                }
                locationResults = found
                locationSearchMessage = if (found.isEmpty()) "कोई जगह नहीं मिली। नाम बदलकर खोजें।" else "एक सही जगह चुनें।"
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                locationResults = emptyList()
                locationSearchMessage = error.message?.take(240) ?: "लोकेशन सर्च उपलब्ध नहीं है।"
            }
        }
    }
    val previewPlayer = remember(selected) {
        selected?.let { uri ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                playWhenReady = false
            }
        }
    }
    DisposableEffect(previewPlayer) {
        onDispose { previewPlayer?.release() }
    }
    LaunchedEffect(previewPlayer) {
        while (true) {
            previewPositionMs = previewPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
            delay(100)
        }
    }
    val uploadScrollState = rememberScrollState()
    val pendingAudioEdits = musicUri != null || voiceoverFile != null

    fun startPublish() {
        val uri = selected ?: run { status = "पहले वीडियो चुनें।"; return }
        if (preparingSelection || uploading || activeUploadWork != null || voiceRecording || copyrightScanning) return
        try { NativeVideoUploadPolicy.normalizedPostLink(affiliateLink) }
        catch (error: Exception) { status = error.message ?: "लिंक सही नहीं है।"; advancedOptionsOpen = true; return }
        try { uploadFormat = NativeVideoUploadPolicy.videoType(sourceDurationSeconds.toLong(), sourceWidth, sourceHeight, sourceRotationDegrees) }
        catch (error: Exception) { status = error.message ?: "Video format और duration मेल नहीं खाते।"; return }
        if (pendingAudioEdits) {
            status = "पहले ⋮ > Edit में Apply edits करें।"
            editing = true
            return
        }
        // Publish tap is the creator action that starts the automatic rights scan.
        // The worker keeps the upload from finalizing if the scan finds a match or fails.
        if (uri.scheme == "content") runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        uploading = true
        copyrightScanning = true
        copyrightReviewed = false
        status = "Checking…"
        scope.launch {
            try {
                val tags = hashtags.split(Regex("[,\\s]+")).map { it.trim().removePrefix("#") }
                    .filter { it.isNotBlank() }.distinct().take(20).joinToString(" ") { "#$it" }
                val credit = selectedLicensedMusic?.let { track ->
                    "Music: ${track.title} — ${track.artist}. " + track.attributionText
                }.orEmpty()
                val publishDescription = listOf(description.trim(), tags, credit)
                    .filter { it.isNotBlank() }.joinToString("\n\n")
                NativeVideoUploadWork.enqueue(
                    context, uri, session.userId, title, publishDescription, category,
                    visibility, audienceType, mediaKind, affiliateLink,
                    selectedLocation?.toString(), locationVisibility,
                    licensedMusicTrackId = selectedLicensedMusic?.id,
                    uploadFormat = uploadFormat
                )
                hasRecoverableUpload = true
                progress = 0
                copyrightReviewStatus = "Upload के साथ Copyright Scan भी चल रहा है। जाँच पूरी होने तक वीडियो Public नहीं होगा।"
                copyrightWorkStatus = "Copyright Scan शुरू हो रहा है…"
                status = "Upload और Copyright Scan शुरू हुए।"
            } catch (error: Exception) {
                uploading = false
                status = error.message ?: "Upload शुरू नहीं हो सका।"
            } finally { copyrightScanning = false }
        }
    }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(uploadScrollState).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Upload", style = MaterialTheme.typography.headlineSmall)
            Box {
                IconButton(onClick = { overflowMenuExpanded = true }) { Text("⋮", style = MaterialTheme.typography.headlineMedium) }
                DropdownMenu(expanded = overflowMenuExpanded, onDismissRequest = { overflowMenuExpanded = false }) {
                    DropdownMenuItem(text = { Text("✂ Edit") }, onClick = { overflowMenuExpanded = false; editing = !editing })
                    DropdownMenuItem(text = { Text("⌖ Location") }, onClick = { overflowMenuExpanded = false; advancedOptionsOpen = true })
                    DropdownMenuItem(text = { Text("⚙ More settings") }, onClick = { overflowMenuExpanded = false; advancedOptionsOpen = !advancedOptionsOpen })
                    DropdownMenuItem(text = { Text("ⓘ Video info") }, onClick = { overflowMenuExpanded = false; selected?.let(::inspectSelectedVideo) })
                }
            }
        }
        if (cameraStudioOpen) {
            NativeCameraStudio(
                onVideoReady = { uri -> acceptSelectedVideo(uri, "camera"); cameraStudioOpen = false },
                onClose = { cameraStudioOpen = false }
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker.launch(arrayOf("video/*")) }, enabled = !uploading && !preparingSelection && !voiceRecording, modifier = Modifier.weight(1f)) { Text("＋ Gallery") }
            OutlinedButton(onClick = { cameraStudioOpen = true }, enabled = !uploading && !preparingSelection && !voiceRecording, modifier = Modifier.weight(1f)) { Text("▣ Camera") }
        }
        OutlinedButton(
            onClick = { musicSearchExpanded = !musicSearchExpanded },
            enabled = !uploading && !preparingSelection,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (musicSearchExpanded) "✕ Close Music Search" else "♫ Add Music") }
        if (musicSearchExpanded) {
                        NativeLicensedMusicSearch(
                            session = session,
                            modifier = Modifier.padding(vertical = 8.dp),
                            onSelectTrack = { track ->
                                scope.launch {
                                    try {
                                        val source = track.previewUrl ?: error("इस approved track की audio file उपलब्ध नहीं है।")
                                        val audioFile = withContext(Dispatchers.IO) {
                                            val connection = (URL(source).openConnection() as HttpURLConnection).apply {
                                                connectTimeout = 15_000
                                                readTimeout = 30_000
                                                instanceFollowRedirects = true
                                                requestMethod = "GET"
                                            }
                                            try {
                                                connection.connect()
                                                require(connection.url.protocol == "https") { "Music source ने सुरक्षित HTTPS connection नहीं दिया।" }
                                                require(connection.responseCode in 200..299) { "Music source अभी उपलब्ध नहीं है।" }
                                                val contentLength = connection.contentLengthLong
                                                require(contentLength <= 64L * 1024L * 1024L) { "Music file 64 MB से बड़ी है।" }
                                                val destination = File(context.cacheDir, "licensed-music-${track.id}.audio")
                                                var total = 0L
                                                connection.inputStream.use { input ->
                                                    destination.outputStream().use { output ->
                                                        val buffer = ByteArray(64 * 1024)
                                                        while (true) {
                                                            val count = input.read(buffer)
                                                            if (count < 0) break
                                                            total += count
                                                            require(total <= 64L * 1024L * 1024L) { "Music file 64 MB से बड़ी है।" }
                                                            output.write(buffer, 0, count)
                                                        }
                                                    }
                                                }
                                                require(total > 0L) { "Music source ने खाली audio file दी।" }
                                                destination
                                            } catch (error: Exception) {
                                                File(context.cacheDir, "licensed-music-${track.id}.audio").delete()
                                                throw error
                                            } finally {
                                                connection.disconnect()
                                            }
                                        }
                                        musicUri = Uri.fromFile(audioFile)
                                        selectedLicensedMusic = track
                                        musicCategory = "song"
                                        rightsConfirmed = false
                                        copyrightReviewed = false
                                        copyrightReviewStatus = "Licensed track चुना गया। Video और बाकी audio rights की जाँच फिर से करें।"
                                        audioStatus = "Approved catalog track चुना गया: ${track.title}"
                                    } catch (error: Exception) {
                                        audioStatus = error.message ?: "Licensed music वीडियो में नहीं जुड़ सका।"
                                    }
                                }
                            }
                        )
        }

        if (selected != null) Text(selected?.lastPathSegment?.take(48).orEmpty(), style = MaterialTheme.typography.labelSmall)
        if (previewPlayer != null) {
            Box(Modifier.fillMaxWidth().height(240.dp).onSizeChanged { previewTextSize = it }) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        PlayerView(viewContext).apply {
                            player = previewPlayer
                            useController = true
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    update = { it.player = previewPlayer }
                )
                val subtitleStartMsForPreview = subtitleStartSeconds.toLongOrNull()?.times(1000L)
                val subtitleEndMsForPreview = subtitleEndSeconds.toLongOrNull()?.times(1000L)
                val subtitleVisible = subtitleStartMsForPreview != null && subtitleEndMsForPreview != null && previewPositionMs in subtitleStartMsForPreview..subtitleEndMsForPreview && subtitleEndMsForPreview > subtitleStartMsForPreview
                if (editing && overlayText.isNotBlank() && subtitleVisible) {
                    Surface(
                        modifier = Modifier.align(Alignment.Center)
                            .offset { IntOffset((overlayTextX * previewTextSize.width / 2f).toInt(), (overlayTextY * previewTextSize.height / 2f).toInt()) }
                            .pointerInput(previewTextSize) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    if (previewTextSize.width > 0 && previewTextSize.height > 0) {
                                        overlayTextX = (overlayTextX + dragAmount.x / (previewTextSize.width / 2f)).coerceIn(-0.85f, 0.85f)
                                        overlayTextY = (overlayTextY + dragAmount.y / (previewTextSize.height / 2f)).coerceIn(-0.85f, 0.85f)
                                        overlayTextPosition = "custom"
                                    }
                                }
                            },
                        color = androidx.compose.ui.graphics.Color(android.graphics.Color.argb(170, 0, 0, 0)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            overlayText,
                            color = androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(overlayTextColor)),
                            fontSize = overlayTextSize.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            maxLines = 2
                        )
                    }
                }
            }
        }
        if (editing && selected != null) {
            Text("Native editor · कुल अवधि $sourceDurationSeconds सेकंड", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(value = splitAtSeconds, onValueChange = { splitAtSeconds = it.filter(Char::isDigit) }, modifier = Modifier.fillMaxWidth(), label = { Text("Split point (seconds)") }, singleLine = true, enabled = !uploading)
            Button(enabled = !uploading && !voiceRecording && selected != null, onClick = {
                val input = selected ?: return@Button
                val start = trimStartSeconds.toLongOrNull()
                val end = trimEndSeconds.toLongOrNull()
                val split = splitAtSeconds.toLongOrNull()
                if (start == null || end == null || split == null || split <= start || split >= end || start < 0 || end > sourceDurationSeconds) {
                    status = "Split point, Trim start और Trim end के बीच होना चाहिए।"
                    return@Button
                }
                val splitSubtitleStart = subtitleStartSeconds.toIntOrNull()
                val splitSubtitleEnd = subtitleEndSeconds.toIntOrNull()
                if (overlayText.isNotBlank() && (splitSubtitleStart == null || splitSubtitleEnd == null || splitSubtitleStart < 0 || splitSubtitleEnd <= splitSubtitleStart || splitSubtitleEnd > sourceDurationSeconds)) {
                    status = "Split से पहले Subtitle Start और End का समय सही रखें।"
                    return@Button
                }
                uploading = true
                editingProgress = 0
                status = "दोनों वीडियो segments export हो रहे हैं…"
                scope.launch {
                    val created = mutableListOf<java.io.File>()
                    try {
                        val firstSubtitleWindow = NativeVideoEditorPolicy.subtitleWindow(
                            splitSubtitleStart ?: 0, splitSubtitleEnd ?: sourceDurationSeconds,
                            start * 1000L, split * 1000L
                        )
                        val first = NativeVideoEditor.export(
                            context, input, start * 1000L, split * 1000L, rotationDegrees,
                            muteOriginalAudio, selectedFilter, centerCrop, exportSpeed, overlayText,
                            textSizePx = overlayTextSize, textColorHex = overlayTextColor, textPosition = overlayTextPosition,
                            textPositionX = overlayTextX, textPositionY = overlayTextY,
                            subtitleStartMs = firstSubtitleWindow?.first ?: 0L,
                            subtitleEndMs = firstSubtitleWindow?.second ?: 0L,
                            sourceVolume = originalAudioVolume,
                            onProgress = { value -> editingProgress = (value / 2).coerceIn(0, 49) }
                        )
                        created.add(first)
                        val secondSubtitleWindow = NativeVideoEditorPolicy.subtitleWindow(
                            splitSubtitleStart ?: 0, splitSubtitleEnd ?: sourceDurationSeconds,
                            split * 1000L, end * 1000L
                        )
                        val second = NativeVideoEditor.export(
                            context, input, split * 1000L, end * 1000L, rotationDegrees,
                            muteOriginalAudio, selectedFilter, centerCrop, exportSpeed, overlayText,
                            textSizePx = overlayTextSize, textColorHex = overlayTextColor, textPosition = overlayTextPosition,
                            textPositionX = overlayTextX, textPositionY = overlayTextY,
                            subtitleStartMs = secondSubtitleWindow?.first ?: 0L,
                            subtitleEndMs = secondSubtitleWindow?.second ?: 0L,
                            sourceVolume = originalAudioVolume,
                            onProgress = { value -> editingProgress = (50 + value / 2).coerceIn(50, 99) }
                        )
                        created.add(second)
                        val previousSelection = input
                        splitParts = created.map { Uri.fromFile(it) }
                        selected = splitParts.first()
                        if (previousSelection != selected) deleteNativeEditorTemp(context, previousSelection)
                        rightsConfirmed = false
                        copyrightReviewed = false
                        copyrightReviewStatus = "वीडियो split हुआ है। नई clip के लिए Copyright Check दोबारा चलाएँ।"
                        editing = false
                        editingProgress = 100
                        val meta = MediaMetadataRetriever()
                        try {
                            meta.setDataSource(first.absolutePath)
                            sourceDurationSeconds = NativeVideoUploadPolicy.durationSecondsCeiling(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L).toInt()
                            sourceWidth = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: sourceWidth
                            sourceHeight = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: sourceHeight
                            sourceRotationDegrees = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                        } finally { meta.release() }
                        status = "दोनों clips तैयार हैं। नीचे Clip 1 या Clip 2 चुनकर अलग-अलग Publish करें।"
                    } catch (e: Exception) {
                        created.forEach { it.delete() }
                        splitParts = emptyList()
                        status = e.message ?: "Video split असफल हुआ।"
                    } finally { uploading = false }
                }
            }) { Text("Split into 2 clips") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = trimStartSeconds, onValueChange = { trimStartSeconds = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("Trim start (sec)") }, singleLine = true, enabled = !uploading)
                OutlinedTextField(value = trimEndSeconds, onValueChange = { trimEndSeconds = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("Trim end (sec)") }, singleLine = true, enabled = !uploading)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { rotationDegrees = (rotationDegrees + 270) % 360 }, enabled = !uploading) { Text("Rotate left") }
                OutlinedButton(onClick = { rotationDegrees = (rotationDegrees + 90) % 360 }, enabled = !uploading) { Text("Rotate right") }
                FilterChip(selected = muteOriginalAudio, onClick = { muteOriginalAudio = !muteOriginalAudio }, enabled = !uploading, label = { Text(if (muteOriginalAudio) "Original audio muted" else "Keep original audio") })
                FilterChip(selected = centerCrop, onClick = { centerCrop = !centerCrop }, enabled = !uploading, label = { Text(if (centerCrop) "Center crop on" else "Center crop off") })
                OutlinedButton(onClick = {
                    trimStartSeconds = "0"
                    trimEndSeconds = sourceDurationSeconds.toString()
                    splitAtSeconds = ""
                    rotationDegrees = 0
                    muteOriginalAudio = false
                    selectedFilter = "none"
                    centerCrop = false
                    exportSpeed = 1f
                    originalAudioVolume = 1f
                    overlayText = ""
                    subtitleStartSeconds = "0"
                    subtitleEndSeconds = sourceDurationSeconds.toString()
                    overlayTextSize = 24
                    overlayTextColor = "#FFFFFF"
                    overlayTextPosition = "center"
                    overlayTextX = 0f
                    overlayTextY = 0f
                    status = "Editor settings reset हो गईं।"
                }, enabled = !uploading) { Text("Reset") }
            }
            Text("Export speed", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.5f, 1f, 1.5f, 2f).forEach { speed ->
                    FilterChip(selected = exportSpeed == speed, onClick = { exportSpeed = speed }, enabled = !uploading, label = { Text("${speed}x") })
                }
            }
            Text("Original Video Volume · ${(originalAudioVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
            Slider(value = originalAudioVolume, onValueChange = { originalAudioVolume = it }, enabled = !uploading && !muteOriginalAudio)

            Text("Music Library", style = MaterialTheme.typography.titleMedium)
            Text("Approved global catalog के गाने ऊपर से सीधे वीडियो में जोड़ें। अपने device की audio file भी चुन सकते हैं, लेकिन उसके rights आपको खुद verify करने होंगे।", style = MaterialTheme.typography.bodySmall)
            selectedLicensedMusic?.let { track ->
                Text(
                    "Selected licensed track: ${track.title} · ${track.licenseId.uppercase()} ${track.licenseVersion}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Attribution: ${track.attributionText.ifBlank { "No attribution text supplied" }}",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(
                    enabled = !uploading,
                    onClick = {
                        musicUri = null
                        selectedLicensedMusic = null
                        rightsConfirmed = false
                        copyrightReviewed = false
                        audioStatus = "Licensed music हटाया गया।"
                    }
                ) { Text("Remove catalog music") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = musicCategory == "song",
                    onClick = { musicCategory = "song" },
                    enabled = !uploading,
                    label = { Text("Songs") }
                )
                FilterChip(
                    selected = musicCategory == "short_music",
                    onClick = { musicCategory = "short_music" },
                    enabled = !uploading,
                    label = { Text("Shorts Music · 60s") }
                )
            }
            Text(
                if (musicCategory == "short_music") "Shorts Music चुनने पर 60 सेकंड तक की audio file स्वीकार होगी।"
                else "गाना चुनने के बाद उसे वीडियो के साथ mix करने से पहले preview सुनें।",
                style = MaterialTheme.typography.bodySmall
            )
            Text("Audio & Music Preview", style = MaterialTheme.typography.titleMedium)
            Text("Apply edits पर चुना हुआ Music और Voiceover, video audio के साथ final MP4 में mix होंगे। Music पूरे वीडियो में loop होगा।", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { musicPicker.launch(arrayOf("audio/*")) }, enabled = !uploading, modifier = Modifier.weight(1f)) {
                    Text(if (musicUri == null) "Select Music" else "Change Music")
                }
                Button(
                    onClick = {
                        val player = musicPlayer
                        if (player == null) audioStatus = "पहले audio file चुनें।"
                        else if (player.isPlaying) { player.pause(); audioStatus = "Music Preview paused." }
                        else { player.play(); audioStatus = "Music Preview चल रहा है।" }
                    },
                    enabled = musicPlayer != null && !uploading,
                    modifier = Modifier.weight(1f)
                ) { Text(if (musicPlayer?.isPlaying == true) "Pause Music" else "Play Music") }
            }
            Text("Background Music Volume · ${(musicVolume * 100).toInt()}%")
            Slider(value = musicVolume, onValueChange = { musicVolume = it }, enabled = musicPlayer != null && !uploading)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                            microphonePermission.launch(android.Manifest.permission.RECORD_AUDIO)
                        } else {
                            try {
                                val file = File(context.cacheDir, "newstar-voiceover-${System.currentTimeMillis()}.m4a")
                                val recorder = MediaRecorder()
                                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                                recorder.setAudioEncodingBitRate(128000)
                                recorder.setAudioSamplingRate(44100)
                                recorder.setOutputFile(file.absolutePath)
                                recorder.prepare()
                                musicPlayer?.pause()
                                previewPlayer?.pause()
                                recorder.start()
                                voiceRecorder = recorder
                                voiceRecordingFile = file
                                voiceRecording = true
                                voiceoverFile?.delete()
                                voiceoverFile = null
                                audioStatus = "Voice recording चालू है। Stop Voice दबाएँ।"
                            } catch (e: Exception) {
                                voiceRecorder?.let { runCatching { it.release() } }
                                voiceRecorder = null
                                voiceRecordingFile?.delete()
                                voiceRecordingFile = null
                                voiceRecording = false
                                audioStatus = e.message ?: "Voice recording शुरू नहीं हो सकी।"
                            }
                        }
                    },
                    enabled = !voiceRecording && !uploading,
                    modifier = Modifier.weight(1f)
                ) { Text("Start Voice") }
                OutlinedButton(
                    onClick = {
                        val recorder = voiceRecorder
                        val file = voiceRecordingFile
                        if (recorder == null || file == null || !voiceRecording) {
                            audioStatus = "अभी Voice recording चालू नहीं है।"
                        } else {
                            try {
                                recorder.stop()
                                recorder.reset()
                                recorder.release()
                                voiceRecorder = null
                                voiceRecordingFile = null
                                voiceRecording = false
                                voiceoverFile = file
                                audioStatus = "Voice recording तैयार है। Play Voice दबाकर सुनें।"
                            } catch (e: Exception) {
                                runCatching { recorder.reset() }
                                runCatching { recorder.release() }
                                voiceRecorder = null
                                voiceRecordingFile?.delete()
                                voiceRecordingFile = null
                                voiceRecording = false
                                audioStatus = e.message ?: "Voice recording save नहीं हो सकी।"
                            }
                        }
                    },
                    enabled = voiceRecording && !uploading,
                    modifier = Modifier.weight(1f)
                ) { Text("Stop Voice") }
            }
            if (voiceoverFile != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val player = voicePlayer
                            if (player != null) {
                                if (player.isPlaying) { player.pause(); audioStatus = "Voice Preview paused." }
                                else { player.play(); audioStatus = "Voice Preview चल रहा है।" }
                            }
                        },
                        enabled = !uploading,
                        modifier = Modifier.weight(1f)
                    ) { Text(if (voicePlayer?.isPlaying == true) "Pause Voice" else "Play Voice") }
                    OutlinedButton(
                        onClick = {
                            voicePlayer?.pause()
                            voiceoverFile?.delete()
                            voiceoverFile = null
                            audioStatus = "Voice recording हटाई गई।"
                        },
                        enabled = !uploading,
                        modifier = Modifier.weight(1f)
                    ) { Text("Delete Voice") }
                }
                Text("Voice Volume · ${(voiceVolume * 100).toInt()}%")
                Slider(value = voiceVolume, onValueChange = { voiceVolume = it }, enabled = !uploading)
            }
            Text(audioStatus, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = overlayText,
                onValueChange = { overlayText = it.take(100) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Video text overlay (optional)") },
                maxLines = 2,
                enabled = !uploading
            )
            Text("Subtitle Timing · preview और exported MP4 में समय लागू होगा", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = subtitleStartSeconds,
                    onValueChange = { subtitleStartSeconds = it.filter(Char::isDigit).take(6) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Show from (sec)") },
                    singleLine = true,
                    enabled = !uploading && overlayText.isNotBlank()
                )
                OutlinedTextField(
                    value = subtitleEndSeconds,
                    onValueChange = { subtitleEndSeconds = it.filter(Char::isDigit).take(6) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Hide at (sec)") },
                    singleLine = true,
                    enabled = !uploading && overlayText.isNotBlank()
                )
            }
            Text("Subtitle preview: ${previewPositionMs / 1000f}s · समय चुने हुए source video के अनुसार है।", style = MaterialTheme.typography.bodySmall)
            Text("Text Size · $overlayTextSize px", style = MaterialTheme.typography.labelLarge)
            Slider(value = overlayTextSize.toFloat(), onValueChange = { overlayTextSize = it.toInt().coerceIn(14, 70) }, valueRange = 14f..70f, enabled = !uploading && overlayText.isNotBlank())
            Text("Text Color", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#25F4EE" to "Cyan", "#FF4D8D" to "Pink").forEach { (hex, label) ->
                    FilterChip(selected = overlayTextColor == hex, onClick = { overlayTextColor = hex }, enabled = !uploading, label = { Text(label) })
                }
            }
            Text("Text Position · preview text को drag करके कहीं भी रखें", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("top" to "Top", "center" to "Center", "bottom" to "Bottom").forEach { (value, label) ->
                    FilterChip(selected = overlayTextPosition == value, onClick = { overlayTextPosition = value; overlayTextY = NativeVideoEditorPolicy.textPositionAnchorY(value); overlayTextX = 0f }, enabled = !uploading, label = { Text(label) })
                }
            }
            Text("Color filter", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedFilter == "none", onClick = { selectedFilter = "none" }, enabled = !uploading, label = { Text("Original") })
                FilterChip(selected = selectedFilter == "grayscale", onClick = { selectedFilter = "grayscale" }, enabled = !uploading, label = { Text("Grayscale") })
                FilterChip(selected = selectedFilter == "inverted", onClick = { selectedFilter = "inverted" }, enabled = !uploading, label = { Text("Inverted") })
            }
            if (uploading && status.contains("edit/export")) {
                LinearProgressIndicator(progress = { editingProgress / 100f }, modifier = Modifier.fillMaxWidth())
                Text("Export $editingProgress%")
            }
            Button(enabled = !uploading && !voiceRecording, onClick = {
                val input = selected ?: return@Button
                val start = trimStartSeconds.toLongOrNull()
                val end = trimEndSeconds.toLongOrNull()
                if (start == null || end == null || start < 0 || end > sourceDurationSeconds || end <= start) {
                    status = "Trim समय सही रखें: Start 0 से शुरू हो और End, Start से बड़ा तथा वीडियो अवधि के अंदर हो।"
                    return@Button
                }
                val subtitleStart = subtitleStartSeconds.toIntOrNull()
                val subtitleEnd = subtitleEndSeconds.toIntOrNull()
                if (overlayText.isNotBlank() && (subtitleStart == null || subtitleEnd == null || subtitleStart < 0 || subtitleEnd <= subtitleStart || subtitleEnd > sourceDurationSeconds)) {
                    status = "Subtitle का समय सही रखें: Start, End से छोटा हो और दोनों वीडियो की अवधि के अंदर हों।"
                    return@Button
                }
                val subtitleWindow = if (overlayText.isNotBlank()) NativeVideoEditorPolicy.subtitleWindow(subtitleStart ?: 0, subtitleEnd ?: sourceDurationSeconds, start * 1000L, end * 1000L) else null
                if (musicCategory == "short_music" && musicUri != null) {
                    val audioMetadata = MediaMetadataRetriever()
                    val audioDuration = try {
                        audioMetadata.setDataSource(context, musicUri!!)
                        audioMetadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    } finally { audioMetadata.release() }
                    if (audioDuration !in 1L..60_000L) {
                        status = "Shorts Music track 60 सेकंड या उससे छोटा होना चाहिए।"
                        return@Button
                    }
                }
                uploading = true
                editingProgress = 0
                status = "वीडियो edit/export हो रहा है…"
                scope.launch {
                    try {
                        val output = NativeVideoEditor.export(
                            context, input, start * 1000L, end * 1000L, rotationDegrees,
                            muteOriginalAudio, selectedFilter, centerCrop, exportSpeed, overlayText,
                            textSizePx = overlayTextSize, textColorHex = overlayTextColor, textPosition = overlayTextPosition,
                            textPositionX = overlayTextX, textPositionY = overlayTextY,
                            subtitleStartMs = subtitleWindow?.first ?: 0L,
                            subtitleEndMs = subtitleWindow?.second ?: 0L,
                            sourceVolume = originalAudioVolume,
                            musicUri = musicUri, voiceoverFile = voiceoverFile,
                            musicVolume = musicVolume, voiceVolume = voiceVolume,
                            onProgress = { value -> editingProgress = value }
                        )
                        val previousSelection = input
                        selected = Uri.fromFile(output)
                        videoInfoExpanded = false
                        if (previousSelection != selected) deleteNativeEditorTemp(context, previousSelection)
                        val editedMetadata = MediaMetadataRetriever()
                        try {
                            editedMetadata.setDataSource(output.absolutePath)
                            sourceDurationSeconds = NativeVideoUploadPolicy.durationSecondsCeiling(editedMetadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L).toInt()
                            sourceWidth = editedMetadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: sourceWidth
                            sourceHeight = editedMetadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: sourceHeight
                            sourceRotationDegrees = editedMetadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                        } finally {
                            editedMetadata.release()
                        }
                        trimStartSeconds = "0"
                        trimEndSeconds = sourceDurationSeconds.toString()
                        splitAtSeconds = ""
                        rotationDegrees = 0
                        muteOriginalAudio = false
                        originalAudioVolume = 1f
                        exportSpeed = 1f
                        overlayText = ""
                        subtitleStartSeconds = "0"
                        subtitleEndSeconds = sourceDurationSeconds.toString()
                        editing = false
                        editingProgress = 100
                        val mixedAudio = musicUri != null || voiceoverFile != null
                        if (mixedAudio) {
                            musicPlayer?.pause()
                            voicePlayer?.pause()
                            musicUri = null
                            voiceoverFile = null
                            audioStatus = "Music और Voiceover final video में mix हो गए।"
                        }
                        // Export creates a new media file, so the prior copyright review no longer applies.
                        rightsConfirmed = false
                        copyrightReviewed = false
                        copyrightReviewStatus = "Edited video तैयार है। Final exported file पर Copyright Check दोबारा चलाएँ।"
                        status = "Edited video तैयार है। अब final file की Copyright Check चलाएँ।"
                    } catch (e: Exception) { status = e.message ?: "Video editing असफल हुई।" }
                    finally { uploading = false }
                }
            }) { Text("Apply edits and save") }
        }
        if (splitParts.isNotEmpty()) {
            Text("Split clips · एक बार में चुनी हुई clip Publish होगी।", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                splitParts.forEachIndexed { index, part ->
                    OutlinedButton(enabled = !uploading, onClick = {
                        selected = part
                        val meta = MediaMetadataRetriever()
                        try {
                            meta.setDataSource(part.path!!)
                            sourceDurationSeconds = NativeVideoUploadPolicy.durationSecondsCeiling(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L).toInt()
                            sourceWidth = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: sourceWidth
                            sourceHeight = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: sourceHeight
                        } finally { meta.release() }
                        status = "Clip ${index + 1} चुनी गई। Publish दबाएँ।"
                    }) { Text("Clip ${index + 1}") }
                }
            }
        }
        OutlinedTextField(
            value = title,
            onValueChange = { title = it.take(NativeVideoUploadPolicy.MAX_TITLE_LENGTH) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Title (optional)") },
            placeholder = { Text("अपने वीडियो का Title लिखें") },
            supportingText = { Text("${title.length}/${NativeVideoUploadPolicy.MAX_TITLE_LENGTH}") },
            singleLine = true,
            enabled = true, // Always allow metadata entry; a stale WorkManager job must not lock the editor.
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default.copy(
                imeAction = androidx.compose.ui.text.input.ImeAction.Next
            ),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.primary),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.primary,
                unfocusedTextColor = MaterialTheme.colorScheme.primary,
                disabledTextColor = MaterialTheme.colorScheme.primary,
                cursorColor = MaterialTheme.colorScheme.primary,
                focusedLabelColor = MaterialTheme.colorScheme.primary,
                unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedBorderColor = MaterialTheme.colorScheme.primary
            )
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it.take(NativeVideoUploadPolicy.MAX_DESCRIPTION_LENGTH) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Description (optional)") },
            placeholder = { Text("वीडियो के बारे में लिखें…") },
            supportingText = { Text("${description.length}/${NativeVideoUploadPolicy.MAX_DESCRIPTION_LENGTH}") },
            minLines = 3,
            maxLines = 6,
            enabled = true, // Always allow metadata entry; a stale WorkManager job must not lock the editor.
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default.copy(
                imeAction = androidx.compose.ui.text.input.ImeAction.Default
            ),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.primary),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.primary,
                unfocusedTextColor = MaterialTheme.colorScheme.primary,
                disabledTextColor = MaterialTheme.colorScheme.primary,
                cursorColor = MaterialTheme.colorScheme.primary,
                focusedLabelColor = MaterialTheme.colorScheme.primary,
                unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedBorderColor = MaterialTheme.colorScheme.primary
            )
        )
        Text("Video format · Auto detected", style = MaterialTheme.typography.titleSmall)
        Text(
            if (uploadFormat == "short") "New Star Short · Portrait/Square · अधिकतम 3 मिनट।"
            else "Long Video · Landscape · अधिकतम 10 मिनट।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = hashtags,
            onValueChange = { hashtags = it.take(500) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("# Hashtags") },
            placeholder = { Text("#gaming #shorts") },
            singleLine = true,
            enabled = !uploading,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.primary),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.primary,
                unfocusedTextColor = MaterialTheme.colorScheme.primary,
                disabledTextColor = MaterialTheme.colorScheme.primary,
                cursorColor = MaterialTheme.colorScheme.primary,
                focusedLabelColor = MaterialTheme.colorScheme.primary,
                unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedBorderColor = MaterialTheme.colorScheme.primary
            )
        )
        Text("Video Privacy", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("public" to "Public", "unlisted" to "Unlisted", "private" to "Private").forEach { (value, label) ->
                FilterChip(selected = visibility == value, onClick = { visibility = value }, enabled = !uploading, label = { Text(label) })
            }
        }
        OutlinedTextField(
            value = affiliateLink,
            onValueChange = { affiliateLink = it.take(NativeVideoUploadPolicy.MAX_AFFILIATE_LENGTH) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Add a link to your post (optional)") },
            placeholder = { Text("https://example.com") },
            supportingText = { Text("Website, source, product or promotion link. HTTPS link only.") },
            singleLine = true,
            enabled = !uploading
        )
        Text("Age / Audience", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = audienceType == "all", onClick = { audienceType = "all" }, enabled = !uploading, label = { Text("Everyone · all ages") })
            FilterChip(selected = audienceType == "kids", onClick = { audienceType = "kids" }, enabled = !uploading, label = { Text("Made for Kids") })
        }
        if (advancedOptionsOpen) {
        Text("Media Type", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("video" to "Video", "movie" to "Film", "music" to "Music", "story" to "Story").forEach { (value, label) ->
                FilterChip(selected = mediaKind == value, onClick = { mediaKind = value }, enabled = !uploading, label = { Text(label) })
            }
        }
        Text("⌖ Location", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = locationQuery,
            onValueChange = {
                locationQuery = it.take(160)
                if (selectedLocation?.optString("name") != it.trim()) selectedLocation = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Search location") },
            singleLine = true,
            enabled = !uploading
        )
        if (locationResults.isNotEmpty()) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                locationResults.forEach { feature ->
                    OutlinedButton(
                        onClick = {
                            selectedLocation = feature
                            locationQuery = feature.optString("name")
                            locationResults = emptyList()
                            locationSearchMessage = feature.optString("name")
                        },
                        enabled = !uploading,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(feature.optString("name"), modifier = Modifier.fillMaxWidth()) }
                }
            }
        } else {
            Text(locationSearchMessage, style = MaterialTheme.typography.bodySmall)
        }
        Text("Location visibility", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = locationVisibility == "public", onClick = { locationVisibility = "public" }, enabled = !uploading, label = { Text("Public location") })
            FilterChip(selected = locationVisibility == "hidden", onClick = { locationVisibility = "hidden" }, enabled = !uploading, label = { Text("Hide exact location") })
        }
        } // advancedOptionsOpen
        if (selected != null) {
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            if (uploading || progress > 0) Text("$progress%", style = MaterialTheme.typography.labelSmall)
        }
        if (pendingAudioEdits) {
            Text(
                "Music या Voiceover चुना गया है, लेकिन अभी final video में mix नहीं हुआ। पहले editor में Apply edits करें, फिर Publish करें।",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Text(
            "Publish दबाकर आप पुष्टि करते हैं कि आपके पास इस वीडियो और इसके audio के उपयोग के अधिकार हैं।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            enabled = selected != null && !preparingSelection && !uploading && activeUploadWork == null && !voiceRecording,
            onClick = { startPublish() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(when {
                uploading && copyrightScanning -> "Checking…"
                uploading -> "Uploading…"
                hasRecoverableUpload -> "Resume Upload"
                else -> "Publish"
            })
        }
        if (activeUploadWork != null) {
            TextButton(onClick = { NativeVideoUploadWork.cancel(context, session.userId) }) {
                Text("Cancel background upload")
            }
        }
        if (hasRecoverableUpload && !uploading) {
            TextButton(onClick = {
                NativeUploadDraftStore.clear(context, session.userId)
                deleteNativeEditorTemp(context, selected)
                selected = null
                hasRecoverableUpload = false
                progress = 0
                status = "Saved upload हटाया गया। आप नया वीडियो चुन सकते हैं।"
            }) { Text("Discard saved upload") }
        }
        Text(
            status,
            color = if (status.contains("असफल", ignoreCase = true) ||
                status.contains("Error", ignoreCase = true) ||
                status.contains("Copyright match", ignoreCase = true) ||
                status.contains("जाँच पूरी नहीं", ignoreCase = true)
            ) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun stableConversationId(first: String, second: String): String {
    val pair = listOf(first, second).sorted().joinToString(":")
    val digest = MessageDigest.getInstance("SHA-256").digest(("new-star-dm:" + pair).toByteArray(Charsets.UTF_8))
    val hex = digest.take(16).joinToString("") { "%02x".format(it) }
    return hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-5" +
        hex.substring(13, 16) + "-a" + hex.substring(17, 20) + "-" + hex.substring(20, 32)
}

@OptIn(UnstableApi::class)
internal object NativeVideoEditor {
    private fun audioEffects(volume: Float): Effects {
        require(volume in 0f..1f) { "Audio volume 0 से 100% के बीच होना चाहिए।" }
        val channelMixer = ChannelMixingAudioProcessor()
        for (channels in 1..6) {
            channelMixer.putChannelMixingMatrix(
                ChannelMixingMatrix.createForConstantPower(channels, 2)
            )
        }
        val gain = GainProcessor(object : GainProcessor.GainProvider {
            override fun getGainFactorAtSamplePosition(samplePosition: Long, sampleRate: Int): Float = volume
            override fun isUnityUntil(samplePosition: Long, sampleRate: Int): Long =
                if (volume == 1f) C.TIME_END_OF_SOURCE else C.TIME_UNSET
        })
        return Effects(listOf(ToInt16PcmAudioProcessor(), channelMixer, gain), emptyList())
    }


    suspend fun remix(
        context: Context,
        input: Uri,
        musicUri: Uri?,
        voiceoverFile: File?,
        onProgress: (Int) -> Unit
    ): File {
        require(musicUri != null || (voiceoverFile?.isFile == true && voiceoverFile.length() > 0L)) {
            "Gallery audio चुनें या voice record करें।"
        }
        val durationMs = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                if (input.scheme == "http" || input.scheme == "https") {
                    retriever.setDataSource(input.toString(), emptyMap())
                } else {
                    retriever.setDataSource(context, input)
                }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    ?: error("Original video duration पढ़ी नहीं जा सकी।")
            } finally {
                retriever.release()
            }
        }
        require(durationMs > 0L) { "Original video की duration अमान्य है।" }
        return export(
            context = context,
            input = input,
            startMs = 0L,
            endMs = durationMs,
            rotation = 0,
            muteAudio = true,
            filter = "none",
            centerCrop = false,
            speed = 1f,
            overlayText = "",
            sourceVolume = 0f,
            musicUri = musicUri,
            voiceoverFile = voiceoverFile,
            musicVolume = 0.85f,
            voiceVolume = 1f,
            onProgress = onProgress
        )
    }

    suspend fun export(
        context: Context,
        input: Uri,
        startMs: Long,
        endMs: Long,
        rotation: Int,
        muteAudio: Boolean,
        filter: String,
        centerCrop: Boolean,
        speed: Float,
        overlayText: String,
        textSizePx: Int = 24,
        textColorHex: String = "#FFFFFF",
        textPosition: String = "center",
        textPositionX: Float = 0f,
        textPositionY: Float = 0f,
        subtitleStartMs: Long = 0L,
        subtitleEndMs: Long = Long.MAX_VALUE,
        sourceVolume: Float = 1f,
        musicUri: Uri? = null,
        voiceoverFile: File? = null,
        musicVolume: Float = 0.4f,
        voiceVolume: Float = 1f,
        onProgress: (Int) -> Unit
    ): File = suspendCancellableCoroutine { continuation ->
        val output = File(context.cacheDir, "newstar-edit-" + System.currentTimeMillis() + ".mp4")
        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(startMs)
            .setEndPositionMs(endMs)
            .build()
        val mediaItem = MediaItem.Builder().setUri(input).setClippingConfiguration(clipping).build()
        val videoEffects = mutableListOf<androidx.media3.common.Effect>()
        if (rotation != 0) {
            videoEffects.add(ScaleAndRotateTransformation.Builder().setRotationDegrees(rotation.toFloat()).build())
        }
        if (centerCrop) videoEffects.add(Crop(-0.8f, 0.8f, -0.8f, 0.8f))
        when (filter) {
            "grayscale" -> videoEffects.add(RgbFilter.createGrayscaleFilter())
            "inverted" -> videoEffects.add(RgbFilter.createInvertedFilter())
            "none" -> Unit
            else -> error("Unsupported video filter.")
        }
        if (overlayText.isNotBlank() && subtitleEndMs > subtitleStartMs) {
            NativeVideoEditorPolicy.requireTextStyle(textSizePx, textColorHex, textPosition)
            NativeVideoEditorPolicy.requireTextCoordinates(textPositionX, textPositionY)
            val text = SpannableString(overlayText.trim().take(100))
            text.setSpan(ForegroundColorSpan(Color.parseColor(textColorHex)), 0, text.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(BackgroundColorSpan(Color.argb(170, 0, 0, 0)), 0, text.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(AbsoluteSizeSpan(textSizePx), 0, text.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            val overlaySettings = StaticOverlaySettings.Builder()
                .setBackgroundFrameAnchor(textPositionX, textPositionY)
                .setOverlayFrameAnchor(0f, 0f)
                .build()
            val timedTextOverlay = object : TextOverlay() {
                override fun getText(presentationTimeUs: Long): SpannableString {
                    val timeMs = presentationTimeUs / 1000L
                    if (timeMs in subtitleStartMs..subtitleEndMs) return text
                    return SpannableString(" ").apply {
                        setSpan(ForegroundColorSpan(Color.TRANSPARENT), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(BackgroundColorSpan(Color.TRANSPARENT), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(AbsoluteSizeSpan(1), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
            }
            videoEffects.add(OverlayEffect(listOf(timedTextOverlay)))
        }
        NativeVideoEditorPolicy.requireSpeed(speed)
        val speedProvider = object : SpeedProvider {
            override fun getSpeed(timeUs: Long): Float = speed
            override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
        }
        val hasExternalAudio = musicUri != null || voiceoverFile != null
        NativeVideoEditorPolicy.requireSourceVolume(sourceVolume)
        val videoAudioEffects = if (muteAudio) emptyList() else audioEffects(sourceVolume).audioProcessors
        val editedVideo = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(videoAudioEffects, videoEffects))
            .setRemoveAudio(muteAudio)
            .setSpeed(speedProvider)
            .build()

        val composition = if (hasExternalAudio) {
            val sequences = mutableListOf<EditedMediaItemSequence>()
            sequences.add(EditedMediaItemSequence.withAudioAndVideoFrom(listOf(editedVideo)))
            musicUri?.let { uri ->
                val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(uri))
                    .setEffects(audioEffects(musicVolume))
                    .build()
                sequences.add(
                    EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
                        .addItem(musicItem)
                        .setIsLooping(true)
                        .build()
                )
            }
            voiceoverFile?.let { file ->
                require(file.isFile && file.length() > 0L) { "Voice recording file उपलब्ध नहीं है। दोबारा रिकॉर्ड करें।" }
                val voiceItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(file)))
                    .setEffects(audioEffects(voiceVolume))
                    .build()
                sequences.add(
                    EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
                        .addItem(voiceItem)
                        .build()
                )
            }
            Composition.Builder(sequences).build()
        } else null

        val progressHandler = android.os.Handler(android.os.Looper.getMainLooper())
        val progressHolder = androidx.media3.transformer.ProgressHolder()
        lateinit var progressPoll: Runnable
        val transformer = Transformer.Builder(context).addListener(object : Transformer.Listener {
            override fun onCompleted(compositionResult: Composition, exportResult: ExportResult) {
                progressHandler.removeCallbacks(progressPoll)
                if (continuation.isActive) {
                    onProgress(100)
                    continuation.resume(output)
                }
            }
            override fun onError(compositionResult: Composition, exportResult: ExportResult, exportException: ExportException) {
                progressHandler.removeCallbacks(progressPoll)
                output.delete()
                if (continuation.isActive) continuation.resumeWithException(exportException)
            }
        }).build()
        progressPoll = object : Runnable {
            override fun run() {
                if (!continuation.isActive) return
                try {
                    transformer.getProgress(progressHolder)
                    onProgress(progressHolder.progress.coerceIn(0, 99))
                } catch (_: Exception) { }
                if (continuation.isActive) progressHandler.postDelayed(this, 300L)
            }
        }
        continuation.invokeOnCancellation {
            progressHandler.removeCallbacks(progressPoll)
            try { transformer.cancel() } catch (_: Exception) { }
            output.delete()
        }
        try {
            if (composition != null) transformer.start(composition, output.absolutePath)
            else transformer.start(editedVideo, output.absolutePath)
            progressHandler.post(progressPoll)
        } catch (e: Exception) {
            progressHandler.removeCallbacks(progressPoll)
            output.delete()
            if (continuation.isActive) continuation.resumeWithException(e)
        }
    }
}
private object NativeUploadDraftStore {
    private const val PREFS = "newstar_native_upload_drafts"
    private const val KEY_ALIAS = "newstar_native_upload_draft_key"

    private fun encryptionKey(): java.security.Key {
        val keyStore = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? java.security.Key)?.let { return it }
        val generator = javax.crypto.KeyGenerator.getInstance(
            android.security.keystore.KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        generator.init(
            android.security.keystore.KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                    android.security.keystore.KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    fun load(context: Context, userId: String): JSONObject? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(userId, null) ?: return null
        return try {
            val envelope = JSONObject(raw)
            val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
            val ciphertext = Base64.decode(envelope.getString("data"), Base64.NO_WRAP)
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                javax.crypto.Cipher.DECRYPT_MODE,
                encryptionKey(),
                javax.crypto.spec.GCMParameterSpec(128, iv)
            )
            JSONObject(String(cipher.doFinal(ciphertext), Charsets.UTF_8))
        } catch (_: Exception) {
            prefs.edit().remove(userId).commit()
            null
        }
    }

    fun save(context: Context, userId: String, draft: JSONObject) {
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, encryptionKey())
        val ciphertext = cipher.doFinal(draft.toString().toByteArray(Charsets.UTF_8))
        val envelope = JSONObject()
            .put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .toString()
        check(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(userId, envelope).commit()) {
            "Upload recovery state डिवाइस पर सुरक्षित नहीं हो सकी।"
        }
    }

    fun clear(context: Context, userId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(userId).commit()
    }
}

internal object NativeVideoUploader {
    /**
     * Delete only the Mux upload/asset owned by the signed-in creator's matching
     * local draft. The Edge Function re-checks ownership against Mux passthrough.
     */
    suspend fun cleanupOrphanedCopyrightUpload(
        context: Context,
        session: NativeSession,
        uri: Uri
    ): Boolean = withContext(Dispatchers.IO) {
        val draft = NativeUploadDraftStore.load(context, session.userId) ?: return@withContext false
        if (draft.optString("user_id") != session.userId ||
            draft.optString("uri") != uri.toString() ||
            draft.optString("video_id").isNotBlank()) return@withContext false

        val assetId = draft.optString("mux_asset_id")
        val uploadId = draft.optString("mux_upload_id")
        val localMuxFile = draft.optString("mux_file_path").takeIf { it.isNotBlank() }?.let {
            runCatching { File(it).canonicalFile }.getOrNull()
        }?.takeIf { it.parentFile == context.cacheDir.canonicalFile && it.name.startsWith("newstar_mux_") }
        var cleaned = false
        if (assetId.matches(Regex("^[A-Za-z0-9_-]{8,128}$"))) {
            val result = NativeSupabase.invokeFunction(
                "mux-video",
                JSONObject().put("action", "delete-asset").put("asset_id", assetId),
                session
            )
            cleaned = result.optBoolean("deleted", false)
        } else if (uploadId.matches(Regex("^[A-Za-z0-9_-]{8,128}$"))) {
            val result = NativeSupabase.invokeFunction(
                "mux-video",
                JSONObject().put("action", "cancel-upload").put("upload_id", uploadId),
                session
            )
            cleaned = result.optBoolean("cancelled", false)
            if (!cleaned && result.optString("status") == "asset_created") {
                val status = NativeSupabase.invokeFunction(
                    "mux-video",
                    JSONObject().put("action", "upload-status").put("upload_id", uploadId),
                    session
                )
                val createdAssetId = status.optString("asset_id")
                if (createdAssetId.matches(Regex("^[A-Za-z0-9_-]{8,128}$"))) {
                    val deleted = NativeSupabase.invokeFunction(
                        "mux-video",
                        JSONObject().put("action", "delete-asset").put("asset_id", createdAssetId),
                        session
                    )
                    cleaned = deleted.optBoolean("deleted", false)
                }
            }
        } else {
            // Compatibility cleanup for an old, not-yet-migrated Cloudflare draft.
            val oldStreamId = draft.optString("stream_id")
            if (oldStreamId.matches(Regex("^[0-9a-fA-F]{32}$"))) {
                val result = NativeSupabase.invokeFunction(
                    "cloudflare-tus-cleanup",
                    JSONObject().put("stream_media_id", oldStreamId),
                    session
                )
                cleaned = result.optBoolean("deleted", false)
            }
        }
        if (cleaned) {
            runCatching { localMuxFile?.delete() }
            NativeUploadDraftStore.clear(context, session.userId)
        }
        cleaned
    }

    suspend fun upload(
        context: Context, uri: Uri, session: NativeSession, title: String, description: String,
        category: String, visibility: String, audienceType: String, mediaKind: String, affiliateLink: String,
        location: JSONObject?, locationVisibility: String,
        licensedMusicTrackId: String?,
        uploadFormat: String,
        checkScan: suspend () -> Unit,
        beforeFinalize: suspend () -> String,
        onProgress: suspend (Int) -> Unit, onStatus: suspend (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        suspend fun licensedTrackAvailable(activeSession: NativeSession, trackId: String?): Boolean {
            if (trackId.isNullOrBlank()) return true
            if (!Regex("^[0-9a-fA-F-]{36}$").matches(trackId)) return false
            val rows = NativeSupabase.get(
                "/rest/v1/licensed_music_tracks?select=id&id=eq.${Uri.encode(trackId)}" +
                    "&is_active=eq.true&license_status=eq.approved&copyright_quarantined=eq.false" +
                    "&catalog_distribution_allowed=eq.true&video_synchronization_allowed=eq.true&limit=1",
                activeSession
            )
            return rows.length() == 1
        }
        require(licensedTrackAvailable(session, licensedMusicTrackId)) {
            "यह licensed music अब उपलब्ध नहीं है या copyright review में quarantine है। दूसरा गाना चुनें।"
        }
        val queriedSize = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        val assetDescriptorSize = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
                descriptor.length
            } ?: -1L
        }.getOrDefault(-1L)
        val parcelDescriptorSize = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                descriptor.statSize
            } ?: -1L
        }.getOrDefault(-1L)
        val fileUriSize = if (uri.scheme == "file") {
            uri.path?.let { java.io.File(it).length() } ?: -1L
        } else -1L
        val size = listOf(queriedSize, assetDescriptorSize, parcelDescriptorSize, fileUriSize)
            .firstOrNull { it > 0 } ?: -1L
        NativeVideoUploadPolicy.requireSupportedFileSize(size)
        val retriever = MediaMetadataRetriever()
        val (dimensions, rotation) = try {
            retriever.setDataSource(context, uri)
            val duration = NativeVideoUploadPolicy.durationSecondsCeiling(
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            )
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            Triple(duration, width, height) to rotation
        } finally { retriever.release() }
        val (duration, width, height) = dimensions
        require(duration in 1..NativeVideoUploadPolicy.MAX_VIDEO_DURATION_SECONDS.toLong() && width > 0 && height > 0) { "वीडियो metadata अमान्य है या अवधि 10 मिनट से अधिक है।" }
        val effectiveFormat = NativeVideoUploadPolicy.videoType(duration, width, height, rotation)
        NativeVideoUploadPolicy.requireUploadFormatDuration(duration, effectiveFormat)
        val normalizedUploadFormat = effectiveFormat
        val selectedAspectRatio = NativeVideoUploadPolicy.aspectRatioSetting(normalizedUploadFormat)
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else "video.mp4"
        } ?: "video.mp4"
        val savedDraft = NativeUploadDraftStore.load(context, session.userId)?.takeIf {
            it.optString("uri") == uri.toString() && it.optLong("size") == size &&
                it.optString("user_id") == session.userId
        }
        val finalizedVideoId = savedDraft?.optString("video_id").orEmpty()
        var streamId = savedDraft?.optString("mux_asset_id").orEmpty()
        val activeSession = NativeSupabase.validSession(context)
            ?.takeIf { it.userId == session.userId }
            ?: throw IllegalStateException("Mux upload शुरू करने के लिए Login session सत्यापित नहीं हुआ।")

        // Check provider configuration before copying a potentially multi-gigabyte
        // video into the temporary cache. Missing server credentials previously
        // let the UI reach 5% and then fail before a Direct Upload URL existed.
        if (streamId.isBlank()) {
            val health = NativeSupabase.invokeFunction(
                "mux-video",
                JSONObject().put("action", "health"),
                activeSession
            )
            if (!health.optBoolean("ok")) {
                val missing = health.optJSONArray("required_secrets")
                val missingNames = if (missing == null) emptyList() else
                    (0 until missing.length()).mapNotNull { missing.optString(it).takeIf { name -> name.isNotBlank() } }
                val detail = when {
                    missingNames.isNotEmpty() ->
                        "Supabase Edge Function Secrets में ${missingNames.joinToString(" और ")} जोड़ें।"
                    health.optString("api") == "not_configured" ->
                        "Mux API credentials Supabase Edge Function तक नहीं पहुँचीं।"
                    health.has("playback_ready") && !health.optBoolean("playback_ready") ->
                        "Mux signed playback keys अधूरी या गलत format में हैं। MUX_SIGNING_KEY_ID और valid unencrypted PKCS8 MUX_SIGNING_PRIVATE_KEY जाँचें।"
                    health.has("diagnostic_upload_cancelled") && !health.optBoolean("diagnostic_upload_cancelled") ->
                        "Mux का test upload cancel होने की पुष्टि नहीं हुई। Supabase logs जाँचें और फिर कोशिश करें।"
                    else ->
                        health.optString("error").takeIf { it.isNotBlank() }
                            ?: "Mux API से कनेक्शन सत्यापित नहीं हुआ। Supabase Edge Function logs जाँचें।"
                }
                throw IllegalStateException("वीडियो upload शुरू नहीं हुआ। $detail वीडियो फ़ाइल अभी फोन से कॉपी या अपलोड नहीं की गई।")
            }
        }

        // Old Cloudflare-only drafts cannot be resumed by the Mux SDK.
        if (savedDraft != null && savedDraft.optString("mux_upload_id").isBlank() &&
            savedDraft.optString("stream_id").isNotBlank() && finalizedVideoId.isBlank()) {
            val oldStreamId = savedDraft.optString("stream_id")
            if (oldStreamId.matches(Regex("^[0-9a-fA-F]{32}$"))) {
                runCatching {
                    NativeSupabase.invokeFunction(
                        "cloudflare-tus-cleanup",
                        JSONObject().put("stream_media_id", oldStreamId),
                        activeSession
                    )
                }
            }
            NativeUploadDraftStore.clear(context, session.userId)
        }

        val draft = (NativeUploadDraftStore.load(context, session.userId)?.takeIf {
            it.optString("uri") == uri.toString() && it.optLong("size") == size &&
                it.optString("user_id") == session.userId &&
                it.optString("mux_upload_id").isNotBlank()
        } ?: JSONObject().apply {
            put("user_id", session.userId)
            put("uri", uri.toString())
            put("size", size)
            put("offset", 0L)
            put("title", title)
            put("description", description)
            put("category", category)
            put("visibility", visibility)
            put("audience_type", audienceType)
            put("media_kind", mediaKind)
            put("affiliate_link", affiliateLink)
            put("location", location ?: JSONObject.NULL)
            put("location_visibility", locationVisibility)
            put("duration", duration)
            put("width", width)
            put("height", height)
            put("file_name", name)
            put("licensed_music_track_id", licensedMusicTrackId ?: JSONObject.NULL)
        })
        draft.put("title", title)
        draft.put("description", description)
        draft.put("category", category)
        draft.put("visibility", visibility)
        draft.put("audience_type", audienceType)
        draft.put("media_kind", mediaKind)
        draft.put("affiliate_link", affiliateLink)
        draft.put("location", location ?: JSONObject.NULL)
        draft.put("location_visibility", locationVisibility)
        draft.put("licensed_music_track_id", licensedMusicTrackId ?: JSONObject.NULL)

        // Mux's native SDK accepts a File and resumes chunk uploads after process death.
        // Copy content:// providers into app-private cache so the SDK can reopen the bytes.
        val cachedPath = draft.optString("mux_file_path")
        var videoFile = cachedPath.takeIf { it.isNotBlank() }
            ?.let { runCatching { File(it).canonicalFile }.getOrNull() }
        val cacheRoot = context.cacheDir.canonicalFile
        val directFile = if (uri.scheme == "file") {
            uri.path?.let { runCatching { File(it).canonicalFile }.getOrNull() }
        } else null
        if (streamId.isBlank() && directFile != null && directFile.isFile && directFile.length() == size) {
            // A provider fallback already created a durable app-private file.
            // Upload it directly instead of copying the same multi-GB video again.
            videoFile = directFile
        } else if (streamId.isBlank() && (videoFile == null || !videoFile.exists() || videoFile.length() != size ||
            videoFile.parentFile != cacheRoot)) {
            val available = android.os.StatFs(context.cacheDir.absolutePath).availableBytes
            require(available >= size + 64L * 1024L * 1024L) {
                "Mux upload के लिए फोन में पर्याप्त अस्थायी खाली जगह नहीं है। कम से कम वीडियो आकार से 64 MB अधिक खाली करें।"
            }
            val stableName = MessageDigest.getInstance("SHA-256")
                .digest((session.userId + "|" + uri + "|" + size).toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            val targetFile = File(cacheRoot, "newstar_mux_$stableName.mp4")
            videoFile = targetFile
            if (!targetFile.exists() || targetFile.length() != size) {
                targetFile.delete()
                withContext(Dispatchers.Main) { onStatus("वीडियो upload के लिए तैयार हो रहा है…") }
                val source = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("चुनी हुई वीडियो फ़ाइल दोबारा पढ़ी नहीं जा सकी।")
                try {
                    source.use { input ->
                        targetFile.outputStream().buffered(1024 * 1024).use { output ->
                            val buffer = ByteArray(1024 * 1024)
                            var copied = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                copied += count
                                val percent = (copied * 5L / size).toInt().coerceIn(0, 5)
                                withContext(Dispatchers.Main) { onProgress(percent) }
                            }
                            output.flush()
                            require(copied == size) { "वीडियो फ़ाइल का आकार बदल गया; upload शुरू नहीं किया गया।" }
                        }
                    }
                } catch (error: Exception) {
                    targetFile.delete()
                    throw error
                }
            }
            require(targetFile.length() == size) { "Mux upload cache फ़ाइल सत्यापित नहीं हुई।" }
            draft.put("mux_file_path", targetFile.absolutePath)
        }
        val resolvedVideoFile = videoFile
        NativeUploadDraftStore.save(context, session.userId, draft)

        var uploadId = draft.optString("mux_upload_id")
        var uploadUrl = draft.optString("mux_upload_url")
        if (uploadId.isBlank() || uploadUrl.isBlank()) {
            val create = NativeSupabase.invokeFunction(
                "mux-video",
                JSONObject()
                    .put("action", "create-upload")
                    .put("size_bytes", size)
                    .put("duration_seconds", duration)
                    .put("client_upload_id", UUID.randomUUID().toString()),
                activeSession
            )
            uploadId = create.optString("upload_id")
            uploadUrl = create.optString("upload_url")
            require(create.optBoolean("ok") && uploadId.matches(Regex("^[A-Za-z0-9_-]{8,128}$")) &&
                uploadUrl.startsWith("https://")) {
                "Mux ने सुरक्षित Direct Upload URL नहीं लौटाया। " + create.optString("error").take(180)
            }
            draft.put("provider", "mux")
            draft.put("mux_upload_id", uploadId)
            draft.put("mux_upload_url", uploadUrl)
            draft.put("offset", 0L)
            NativeUploadDraftStore.save(context, session.userId, draft)
        }

        // Recover the rare case where Mux finished the bytes but Android died
        // before the asset ID was persisted in the encrypted local draft.
        if (streamId.isBlank() && uploadId.matches(Regex("^[A-Za-z0-9_-]{8,128}$"))) {
            val recovered = NativeSupabase.invokeFunction(
                "mux-video",
                JSONObject().put("action", "upload-status").put("upload_id", uploadId),
                NativeSupabase.validSession(context)?.takeIf { it.userId == session.userId } ?: activeSession
            )
            streamId = recovered.optString("asset_id")
            if (streamId.isNotBlank()) {
                draft.put("mux_asset_id", streamId)
                draft.put("stream_id", streamId)
                draft.put("offset", size)
                NativeUploadDraftStore.save(context, session.userId, draft)
            }
        }

        if (streamId.isBlank()) {
            withContext(Dispatchers.Main) { onStatus("Mux Direct Upload शुरू हो रहा है…") }
            val uploadFile = requireNotNull(resolvedVideoFile) { "Mux upload cache फ़ाइल उपलब्ध नहीं है।" }
            val progressScope = kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.SupervisorJob() + Dispatchers.Main.immediate
            )
            try {
                kotlinx.coroutines.coroutineScope {
                    val transfer = async(Dispatchers.IO) {
                        NativeMuxChunkUploader.upload(
                            uploadUrl = uploadUrl,
                            file = uploadFile,
                            totalBytes = size,
                            contentType = context.contentResolver.getType(uri)
                                ?.takeIf { it.startsWith("video/") } ?: "video/mp4",
                            initialOffset = draft.optLong("offset", 0L),
                            onBytesUploaded = { sentBytes ->
                                val percent = NativeMuxChunkUploader.progressPercent(sentBytes, size)
                                progressScope.launch { onProgress(percent) }
                            },
                            onChunkCompleted = { nextOffset ->
                                draft.put("offset", nextOffset)
                                NativeUploadDraftStore.save(context, session.userId, draft)
                            },
                            onStatus = { message ->
                                progressScope.launch { onStatus(message) }
                            }
                        )
                    }
                    while (!transfer.isCompleted) {
                        checkScan()
                        delay(750)
                    }
                    transfer.await()
                }
            } finally {
                progressScope.cancel()
            }
            withContext(Dispatchers.Main) { onProgress(96); onStatus("Mux पर वीडियो पहुँच गया। Asset ID सत्यापित हो रही है…") }
            var uploadState = JSONObject()
            for (attempt in 0 until 8) {
                uploadState = NativeSupabase.invokeFunction(
                    "mux-video",
                    JSONObject().put("action", "upload-status").put("upload_id", uploadId),
                    NativeSupabase.validSession(context)?.takeIf { it.userId == session.userId } ?: activeSession
                )
                streamId = uploadState.optString("asset_id")
                if (streamId.isNotBlank()) break
                val state = uploadState.optString("status")
                require(state !in setOf("cancelled", "errored", "timed_out")) {
                    "Mux Direct Upload समाप्त हो गया: $state"
                }
                if (attempt < 7) delay(2500)
            }
            require(streamId.matches(Regex("^[A-Za-z0-9_-]{8,128}$"))) {
                "Mux ने upload पूरा होने के बाद Asset ID नहीं लौटाई। Status: " + uploadState.optString("status")
            }
            draft.put("mux_asset_id", streamId)
            draft.put("stream_id", streamId)
            draft.put("offset", size)
            NativeUploadDraftStore.save(context, session.userId, draft)
        } else {
            withContext(Dispatchers.Main) { onProgress(96) }
        }
        // Upload bytes and the initial audio fingerprint run concurrently.
        // Do not create a database video row until the scan has returned a
        // valid, one-time publishable session. A match is publishable only when
        // the server policy explicitly allows it; the final Cloudflare-media
        // scan and video-level copyright policy still run server-side.
        val verifiedCopyrightScanId = beforeFinalize()
        require(verifiedCopyrightScanId.matches(Regex("^[0-9a-fA-F-]{36}$"))) {
            "Copyright scan session अमान्य है; वीडियो Public नहीं किया गया।"
        }
        // Long uploads can outlive the original Supabase access token.
        // Refresh from the encrypted session store before creating/finalizing
        // the database row and polling processing status.
        val finalSession = NativeSupabase.validSession(context)
            ?.takeIf { it.userId == session.userId }
            ?: throw IllegalStateException("Upload पूरा हुआ, लेकिन Login session उपलब्ध नहीं है। दोबारा Login करके Resume Upload करें।")
        val musicStillAvailable = licensedTrackAvailable(finalSession, licensedMusicTrackId)
        val effectiveVisibility = if (musicStillAvailable) visibility else "private"
        val effectiveMusicCopyrightStatus = if (musicStillAvailable) "clear" else "needs_replacement"
        val username = runCatching {
            val profileRows = NativeSupabase.get(
                "/rest/v1/profiles?select=username&user_id=eq.${Uri.encode(session.userId)}&limit=1", finalSession
            )
            profileRows.optJSONObject(0)?.optString("username").orEmpty()
        }.getOrDefault("").ifBlank { session.email.substringBefore("@").ifBlank { "New Star Creator" } }
        val caption = listOf(title.trim(), description.trim()).filter { it.isNotBlank() }.joinToString("\n\n").ifBlank { "New Star Video" }
        val safeAffiliate = NativeVideoUploadPolicy.normalizedPostLink(affiliateLink)
        require(visibility in setOf("public", "unlisted", "private")) { "Video privacy setting अमान्य है।" }
        require(audienceType in setOf("all", "kids")) { "Audience setting अमान्य है।" }
        require(mediaKind in setOf("video", "movie", "music", "story")) { "Media type अमान्य है।" }
        val row = JSONObject().apply {
            put("user_id", session.userId); put("video_url", "mux://$streamId")
            put("video_provider", "mux"); put("provider_video_id", streamId)
            put("provider_status", "processing"); put("processing_status", "processing")
            put("caption", caption); put("category", category.trim().ifBlank { "General" })
            put("username", username); put("likes_count", 0); put("views_count", 0)
            put("duration_seconds", duration); put("width", width); put("height", height)
            put("video_type", normalizedUploadFormat)
            put("visibility", effectiveVisibility); put("audience_type", audienceType)
            put("media_kind", mediaKind); put("affiliate_link", safeAffiliate)
            put("aspect_ratio_setting", selectedAspectRatio)
            put("quality_preference", "original"); put("source_quality", "${width}x$height")
            put("frame_fit", if (normalizedUploadFormat == "short") "cover" else "contain")
            put("location_name", location?.optString("name")?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            put("location_latitude", location?.optDouble("latitude")?.takeIf { it.isFinite() } ?: JSONObject.NULL)
            put("location_longitude", location?.optDouble("longitude")?.takeIf { it.isFinite() } ?: JSONObject.NULL)
            put("mapbox_place_id", location?.optString("id")?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            put("location_visibility", if (locationVisibility == "hidden") "hidden" else "public")
            put("licensed_music_track_id", licensedMusicTrackId ?: JSONObject.NULL)
            put("copyright_scan_id", verifiedCopyrightScanId)
            put("music_copyright_status", effectiveMusicCopyrightStatus)
        }
        val videoId = if (finalizedVideoId.isNotBlank()) finalizedVideoId else {
            // A process can die after Postgres commits but before video_id is
            // persisted in the encrypted local draft. Use the provider identity
            // as the database idempotency key so retry never creates a second row.
            val conflictTarget = "video_provider,provider_video_id"
            val savedRows = JSONArray(
                NativeSupabase.upsert(
                    "/rest/v1/videos?on_conflict=$conflictTarget",
                    row,
                    finalSession,
                    ignoreDuplicates = true
                )
            )
            val insertedId = savedRows.optJSONObject(0)?.optString("id").orEmpty()
            val existingId = if (insertedId.isNotBlank()) insertedId else {
                val existingRows = NativeSupabase.get(
                    "/rest/v1/videos?select=id&video_provider=eq.mux" +
                        "&provider_video_id=eq.${Uri.encode(streamId)}" +
                        "&user_id=eq.${Uri.encode(session.userId)}&limit=1",
                    finalSession
                )
                existingRows.optJSONObject(0)?.optString("id").orEmpty()
            }
            require(existingId.isNotBlank()) {
                "Mux upload सुरक्षित है, लेकिन इस account के लिए उसका Video record नहीं मिला। Asset ID: $streamId"
            }
            draft.put("video_id", existingId)
            NativeUploadDraftStore.save(context, session.userId, draft)
            existingId
        }
        withContext(Dispatchers.Main) { onStatus("वीडियो upload हो गया। Mux processing status जाँचा जा रहा है…") }
        var finalStatus = if (musicStillAvailable) {
            "वीडियो upload हो गया। Mux processing जारी है; तैयार होने पर वीडियो प्रोफ़ाइल में दिखेगा।"
        } else {
            "चुना हुआ licensed music upload के दौरान copyright review में quarantine हुआ। वीडियो सुरक्षा के लिए private रखा गया है; नया audio चुनें।"
        }
        for (attempt in 0 until 6) {
            try {
                NativeSupabase.invokeFunction(
                    "video-url",
                    JSONObject().put("video_ids", JSONArray().put(videoId)),
                    finalSession
                )
                val rows = NativeSupabase.get(
                    "/rest/v1/videos?select=processing_status,provider_status&id=eq.${Uri.encode(videoId)}&limit=1",
                    finalSession
                )
                val rowStatus = rows.optJSONObject(0)
                val processing = rowStatus?.optString("processing_status").orEmpty()
                val provider = rowStatus?.optString("provider_status").orEmpty()
                if (processing == "published" && provider == "ready") {
                    finalStatus = if (musicStillAvailable) {
                        "वीडियो सफलतापूर्वक तैयार और प्रकाशित हो गया है।"
                    } else {
                        "वीडियो तैयार है, लेकिन music quarantine होने के कारण private रखा गया है। नया audio चुनकर दोबारा जाँचें।"
                    }
                    break
                }
                if (processing == "failed" || provider == "error") {
                    finalStatus = "Mux processing असफल हुआ। वीडियो रिकॉर्ड सुरक्षित है; Asset ID: $streamId"
                    break
                }
                finalStatus = "वीडियो upload पूरा है। Mux processing जारी है (${attempt + 1}/6)…"
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                finalStatus = "वीडियो upload सुरक्षित है। Processing status अभी नहीं मिल सका: ${error.message?.take(160) ?: "अस्थायी त्रुटि"}"
            }
            if (attempt < 5) kotlinx.coroutines.delay(5000)
        }
        // Keep a completion marker until WorkManager commits SUCCEEDED.
        // If Android kills the process in this tiny interval, the retry sees
        // video_id + upload_complete and cannot create another Mux upload.
        draft.put("upload_complete", true)
        draft.remove("mux_file_path")
        NativeUploadDraftStore.save(context, session.userId, draft)
        runCatching { resolvedVideoFile?.delete() }
        withContext(Dispatchers.Main) { onStatus(finalStatus) }
    }

    private fun readTusOffset(client: OkHttpClient, uploadUrl: URL, expectedSize: Long): Long {
        val request = Request.Builder().url(uploadUrl)
            .header("Tus-Resumable", "1.0.0")
            .head()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Cloudflare resume check failed (${response.code}).")
            }
            val serverLength = response.header("Upload-Length")?.toLongOrNull()
                ?: throw IllegalStateException("Cloudflare ने Upload-Length नहीं लौटाया।")
            require(serverLength == expectedSize) {
                "Cloudflare upload session का file size चुनी गई वीडियो से अलग है।"
            }
            val serverOffset = response.header("Upload-Offset")?.toLongOrNull()
                ?: throw IllegalStateException("Cloudflare ने resumable Upload-Offset नहीं लौटाया।")
            require(serverOffset in 0L..expectedSize) {
                "Cloudflare ने upload session का अमान्य offset लौटाया।"
            }
            return serverOffset
        }
    }

    private fun b64(value: String) = Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
}


@Composable
fun NativeGamingScreen(
    session: NativeSession,
    roomId: String?,
    onStart: (String, Boolean, Int, JSONObject) -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var gameSearchQuery by remember { mutableStateOf("") }
    var submittedGameSearch by remember { mutableStateOf("") }
    var gameLaunchMessage by remember { mutableStateOf("") }
    var shareGameAudio by remember { mutableStateOf(false) }
    var roomDescription by remember { mutableStateOf("") }
    var roomHashtags by remember { mutableStateOf("") }
    var affiliateUrl by remember { mutableStateOf("") }
    var roomLocation by remember { mutableStateOf("") }
    var roomVisibility by remember { mutableStateOf("public") }
    var captureWidth by remember { mutableIntStateOf(1280) }
    val launchableApps = remember(context.packageName) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        context.packageManager.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { resolve ->
                val info = resolve.activityInfo ?: return@mapNotNull null
                if (info.packageName == context.packageName) return@mapNotNull null
                val label = resolve.loadLabel(context.packageManager)?.toString()?.trim().orEmpty()
                if (label.isBlank()) null else label to info.packageName
            }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
    }
    val matchingLaunchableApps = remember(launchableApps, gameSearchQuery, submittedGameSearch) {
        val query = (if (submittedGameSearch.isNotBlank()) submittedGameSearch else gameSearchQuery).trim()
        if (query.isBlank()) launchableApps.take(12)
        else launchableApps.filter { it.first.contains(query, ignoreCase = true) || it.second.contains(query, ignoreCase = true) }.take(20)
    }
    val gamingViewModel: NativeGamingViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "native-gaming-${session.userId}",
        factory = remember(session.userId) { NativeGamingViewModel.Factory(session) }
    )
    val state by gamingViewModel.state.collectAsStateWithLifecycle()
    var confirmBackFromGaming by remember { mutableStateOf(false) }
    var flyingReaction by remember { mutableStateOf("") }
    var reactionAnimationToken by remember { mutableIntStateOf(0) }
    val reactionRise = remember { Animatable(0f) }
    val reactionAlpha = remember { Animatable(0f) }
    LaunchedEffect(reactionAnimationToken) {
        if (reactionAnimationToken > 0) {
            reactionRise.snapTo(0f)
            reactionAlpha.snapTo(1f)
            reactionRise.animateTo(-100f, animationSpec = tween(850))
            reactionAlpha.animateTo(0f, animationSpec = tween(200))
            flyingReaction = ""
        }
    }
    BackHandler(enabled = state.streaming || state.preparing || !roomId.isNullOrBlank()) {
        confirmBackFromGaming = true
    }
    if (confirmBackFromGaming) {
        AlertDialog(
            onDismissRequest = { confirmBackFromGaming = false },
            title = { Text("Gaming LIVE अभी चल रहा है") },
            text = { Text("पीछे जाने से पहले Gaming LIVE बंद करना होगा। क्या आप LIVE बंद करके पिछली स्क्रीन पर जाना चाहते हैं?") },
            confirmButton = {
                TextButton(
                    enabled = !state.pkBusy,
                    onClick = {
                        confirmBackFromGaming = false
                        gamingViewModel.stopLive {
                            onStop()
                            onBack()
                        }
                    }
                ) { Text("LIVE बंद करके Back") }
            },
            dismissButton = {
                TextButton(onClick = { confirmBackFromGaming = false }) { Text("यहीं रहें") }
            }
        )
    }
    val guestCameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val cameraGranted = grants[android.Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (cameraGranted && state.guestRoomId.isNotBlank()) {
            val micGranted = grants[android.Manifest.permission.RECORD_AUDIO] == true ||
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
            gamingViewModel.startGuestPublisher(context, state.guestRoomId, micGranted)
        }
    }
    val guestPreview = remember(context, state.guestPublisherReady) {
        if (state.guestPublisherReady) SurfaceViewRenderer(context) else null
    }
    DisposableEffect(guestPreview, gamingViewModel) {
        guestPreview?.let(gamingViewModel::attachGuestPreview)
        onDispose {
            guestPreview?.let {
                gamingViewModel.detachGuestPreview(it)
                runCatching { it.release() }
            }
        }
    }

    DisposableEffect(context, gamingViewModel) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                gamingViewModel.updateStreamStatus(
                    status = intent?.getStringExtra("status").orEmpty(),
                    message = intent?.getStringExtra("message"),
                    micAvailable = if (intent?.hasExtra("mic_available") == true) intent.getBooleanExtra("mic_available", false) else null,
                    micEnabled = if (intent?.hasExtra("mic_enabled") == true) intent.getBooleanExtra("mic_enabled", false) else null
                )
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(GamingStreamService.STATUS), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
            gamingViewModel.stopPolling()
            gamingViewModel.stopPkPolling()
            gamingViewModel.stopGuestPublisher()
        }
    }

    LaunchedEffect(roomId, state.streaming, state.pkStatus) {
        if (!roomId.isNullOrBlank() && state.streaming) {
            gamingViewModel.startPolling(roomId)
            if (state.pkStatus != "idle") gamingViewModel.startPkPolling(roomId)
        } else {
            gamingViewModel.stopPolling()
            gamingViewModel.stopPkPolling()
        }
    }

    DisposableEffect(session.userId, session.accessToken, gamingViewModel) {
        val invitationRealtime = NativeRealtimeMessages(
            accessToken = session.accessToken,
            userId = session.userId,
            onChange = {},
            onStatus = {},
            includeLiveInvites = true,
            onLiveInvite = { gamingViewModel.refreshInvitations() }
        )
        invitationRealtime.connect()
        onDispose { invitationRealtime.close() }
    }

    LaunchedEffect(session.userId) {
        gamingViewModel.refreshInvitations()
        while (true) {
            delay(60_000)
            gamingViewModel.refreshInvitations()
        }
    }

    LaunchedEffect(session.userId, state.guestRoomId) {
        val guestRoom = state.guestRoomId
        if (guestRoom.isNotBlank()) {
            gamingViewModel.refreshGuestSeat(guestRoom)
            while (true) {
                delay(4_000)
                gamingViewModel.refreshGuestSeat(guestRoom)
            }
        }
    }

    LaunchedEffect(roomId, state.streaming) {
        if (!roomId.isNullOrBlank() && state.streaming) {
            gamingViewModel.refreshMembers(roomId)
            while (true) {
                delay(5_000)
                gamingViewModel.refreshMembers(roomId)
            }
        }
    }

    Column(
        Modifier.fillMaxSize()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("New Star Gaming Stream", style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("अपने फोन में गेम या ऐप खोजें", style = MaterialTheme.typography.titleMedium)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = gameSearchQuery,
                        onValueChange = {
                            gameSearchQuery = it.take(80)
                            submittedGameSearch = ""
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text("गेम या ऐप का नाम लिखें") },
                        placeholder = { Text("जैसे Free Fire, PUBG") },
                        singleLine = true
                    )
                    Button(
                        onClick = { submittedGameSearch = gameSearchQuery.trim() },
                        enabled = gameSearchQuery.isNotBlank()
                    ) { Text("Search") }
                }
                Text(
                    if (state.streaming) "Gaming LIVE चालू है। नीचे Open दबाकर गेम खोलें; स्क्रीन कैप्चर जारी रहेगा।"
                    else "पहले Gaming LIVE शुरू करें, फिर यहाँ से गेम खोलें। Android में installed और launchable ऐप ही दिखेंगे।",
                    style = MaterialTheme.typography.bodySmall
                )
                if (matchingLaunchableApps.isEmpty()) {
                    Text(
                        if (gameSearchQuery.isBlank()) "इस फोन में launchable ऐप नहीं मिले।"
                        else "इस नाम से कोई installed और launchable ऐप नहीं मिला।",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    matchingLaunchableApps.forEach { (appLabel, packageName) ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(appLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(
                                enabled = state.streaming && !state.preparing,
                                onClick = {
                                    val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
                                    if (launchIntent == null) {
                                        gameLaunchMessage = "$appLabel को Android ने launch करने की अनुमति नहीं दी।"
                                    } else {
                                        runCatching {
                                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(launchIntent)
                                            gameLaunchMessage = "$appLabel खोला जा रहा है।"
                                        }.onFailure {
                                            gameLaunchMessage = "$appLabel नहीं खुल सका: ${it.message ?: "Android launch error"}"
                                        }
                                    }
                                }
                            ) { Text("Open") }
                        }
                    }
                }
                if (gameLaunchMessage.isNotBlank()) {
                    Text(gameLaunchMessage, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text("New Star Live Gaming फोन की स्क्रीन और गेम ऑडियो प्रसारित करता है। सूची में फोन के installed और launchable ऐप दिखते हैं; हर ऐप गेम नहीं होता। LIVE eligibility server पर जाँची जाएगी।")
        Card(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = shareGameAudio,
                    onCheckedChange = { shareGameAudio = it },
                    enabled = !state.preparing && !state.streaming && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                )
                Column(Modifier.weight(1f)) {
                    Text("Game का internal audio भी LIVE में भेजें", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                            "Optional · Android 10+ · supported apps only · RECORD_AUDIO permission जरूरी"
                        else "इस Android version पर internal game audio capture उपलब्ध नहीं है।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Text(
            "कुछ games/apps अपनी audio policy के कारण internal audio capture रोक सकते हैं। ऐसे में screen और microphone LIVE जारी रहेंगे; हर game का audio आने की guarantee नहीं है।",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedTextField(
            value = state.title,
            onValueChange = gamingViewModel::setTitle,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Gaming room title") },
            placeholder = { Text("उदाहरण: Free Fire Squad LIVE") },
            supportingText = { Text("यह title LIVE room में दिखेगा।") },
            enabled = !state.preparing && !state.streaming,
            singleLine = true
        )
        Text("LIVE वीडियो: Landscape 16:9", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = captureWidth == 1280, onClick = { captureWidth = 1280 },
                label = { Text("720p · 1280×720") }, enabled = !state.preparing && !state.streaming)
            FilterChip(selected = captureWidth == 1920, onClick = { captureWidth = 1920 },
                label = { Text("1080p · 1920×1080") }, enabled = !state.preparing && !state.streaming)
        }
        OutlinedTextField(roomDescription, { roomDescription = it.take(2000) },
            Modifier.fillMaxWidth(), label = { Text("Description") }, minLines = 2,
            enabled = !state.preparing && !state.streaming)
        OutlinedTextField(roomHashtags, { roomHashtags = it.take(500) },
            Modifier.fillMaxWidth(), label = { Text("Hashtags") },
            placeholder = { Text("#gaming #newstar") }, enabled = !state.preparing && !state.streaming)
        OutlinedTextField(affiliateUrl, { affiliateUrl = it.take(500) },
            Modifier.fillMaxWidth(), label = { Text("Affiliate / Social link") },
            placeholder = { Text("https://…") }, enabled = !state.preparing && !state.streaming,
            singleLine = true)
        OutlinedTextField(roomLocation, { roomLocation = it.take(160) },
            Modifier.fillMaxWidth(), label = { Text("Location (optional)") },
            enabled = !state.preparing && !state.streaming, singleLine = true)
        Text("LIVE visibility", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilterChip(selected = roomVisibility == "public", onClick = { roomVisibility = "public" },
                label = { Text("Public") }, enabled = !state.preparing && !state.streaming)
            FilterChip(selected = roomVisibility == "private", onClick = { roomVisibility = "private" },
                label = { Text("Private · invited viewers") }, enabled = !state.preparing && !state.streaming)
        }
        Button(
            enabled = !state.preparing && !state.streaming && state.title.trim().isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                gamingViewModel.beginPreparing()
                val metadata = JSONObject()
                    .put("room_description", roomDescription.trim())
                    .put("hashtags", roomHashtags.trim())
                    .put("affiliate_url", affiliateUrl.trim())
                    .put("location_name", roomLocation.trim())
                    .put("visibility", roomVisibility)
                onStart(state.title.trim(), shareGameAudio, captureWidth, metadata)
            }
        ) { Text(if (state.preparing) "Preparing…" else "Start New Star Gaming Stream") }

        if (!state.streaming || roomId.isNullOrBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("आने वाले LIVE invitations", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { gamingViewModel.refreshInvitations() }, enabled = !state.invitationsLoading) {
                            Text(if (state.invitationsLoading) "Loading…" else "Refresh")
                        }
                    }
                    if (state.invitationStatusMessage.isNotBlank()) {
                        Text(state.invitationStatusMessage, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.invitationError.isNotBlank()) {
                        Text(state.invitationError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.invitations.isEmpty() && !state.invitationsLoading) {
                        Text("कोई pending LIVE invitation नहीं है।", style = MaterialTheme.typography.bodySmall)
                    }
                    state.invitations.forEach { invite ->
                        val inviteId = invite.optString("id")
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(invite.optString("inviter_name", "New Star Creator"), style = MaterialTheme.typography.titleSmall)
                            Text(invite.optString("room_title", "New Star LIVE"), style = MaterialTheme.typography.bodyMedium)
                            Text("Invitation सीमित समय के लिए मान्य है। स्वीकार करने पर host को guest-seat request मिलेगी।", style = MaterialTheme.typography.bodySmall)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = state.invitationBusyId.isBlank(),
                                    modifier = Modifier.weight(1f),
                                    onClick = { gamingViewModel.respondToCreatorInvite(inviteId, invite.optString("room_id"), true) }
                                ) { Text(if (state.invitationBusyId == inviteId) "Please wait…" else "Accept") }
                                OutlinedButton(
                                    enabled = state.invitationBusyId.isBlank(),
                                    modifier = Modifier.weight(1f),
                                    onClick = { gamingViewModel.respondToCreatorInvite(inviteId, invite.optString("room_id"), false) }
                                ) { Text("Decline") }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }

        if (state.guestRoomId.isNotBlank() && roomId.isNullOrBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("LIVE guest seat", style = MaterialTheme.typography.titleMedium)
                    Text("Seat status: ${state.guestSeatStatus.ifBlank { "checking" }}")
                    if (state.guestSeatStatus in setOf("not_member", "removed", "left")) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !state.guestSeatRequesting,
                            onClick = { gamingViewModel.requestGuestSeatAgain(state.guestRoomId) }
                        ) {
                            if (state.guestSeatRequesting) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Request LIVE seat again")
                            }
                        }
                    }
                    if (state.guestSeatNumber > 0) Text("Seat number: ${state.guestSeatNumber}")
                    Text(
                        "Camera: ${if (state.guestCameraAllowed) "allowed" else "waiting for host permission"} · Microphone: ${if (state.guestMicrophoneAllowed) "allowed" else "not allowed"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (state.guestPublisherError.isNotBlank()) {
                        Text(state.guestPublisherError, color = if (state.guestPublisherReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.guestPublisherReady && guestPreview != null) {
                        if (state.guestPublisherConnectionState == "FAILED" || state.guestPublisherConnectionState == "DISCONNECTED") {
                            Text(
                                if (state.guestPublisherConnectionState == "FAILED") "LIVE connection failed. Retry करने से नया SFU session बनेगा।" else "Network वापस आने की प्रतीक्षा करें; जरूरत हो तो Retry दबाएँ।",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !state.guestPublisherStarting,
                                onClick = {
                                    val micGranted = ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                    gamingViewModel.retryGuestPublisher(context, micGranted)
                                }
                            ) { Text(if (state.guestPublisherStarting) "Reconnecting…" else "Retry camera connection") }
                        }
                        AndroidView(
                            factory = { guestPreview ?: throw IllegalStateException("Guest preview unavailable") },
                            modifier = Modifier.fillMaxWidth().height(240.dp)
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                enabled = !state.guestMediaUpdating,
                                onClick = { gamingViewModel.setGuestCameraEnabled(!state.guestPublisherCameraEnabled) }
                            ) { Text(if (state.guestPublisherCameraEnabled) "Turn camera off" else "Turn camera on") }
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                enabled = state.guestMicrophoneAllowed && state.guestPublisherMicAvailable && !state.guestMediaUpdating,
                                onClick = { gamingViewModel.setGuestMicrophoneEnabled(!state.guestPublisherMicEnabled) }
                            ) { Text(if (state.guestPublisherMicEnabled) "Mute mic" else "Unmute mic") }
                        }
                    } else if (state.guestSeatStatus == "admitted" && state.guestCameraAllowed) {
                        Button(
                            enabled = !state.guestPublisherStarting,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                guestCameraPermission.launch(
                                    arrayOf(android.Manifest.permission.CAMERA, android.Manifest.permission.RECORD_AUDIO)
                                )
                            }
                        ) { Text(if (state.guestPublisherStarting) "Connecting camera…" else "Join LIVE with camera") }
                    } else if (state.guestSeatStatus == "requested") {
                        Text("Host की approval का इंतज़ार करें।")
                    }
                    if (state.guestSeatStatus == "admitted") {
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { gamingViewModel.leaveGuestSeat(state.guestRoomId) }
                        ) { Text("Leave guest seat") }
                    }
                }
            }
        }

        if (state.streaming && state.actorRole == "host" && !roomId.isNullOrBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Gaming LIVE में creator invite करें", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = state.creatorQuery,
                        onValueChange = gamingViewModel::setCreatorQuery,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Username या creator name") },
                        singleLine = true,
                        enabled = !state.creatorSearching
                    )
                    Button(
                        onClick = { gamingViewModel.searchCreators() },
                        enabled = !state.creatorSearching && state.creatorQuery.trim().length >= 2,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (state.creatorSearching) "Searching…" else "Search creators") }
                    if (state.invitationError.isNotBlank()) {
                        Text(state.invitationError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.invitationStatusMessage.isNotBlank()) {
                        Text(state.invitationStatusMessage, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    }
                    state.creatorSearchResults.forEach { creator ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(creator.displayName, style = MaterialTheme.typography.bodyMedium)
                                if (creator.username.isNotBlank()) Text("@" + creator.username, style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(
                                enabled = state.inviteSendingUserId.isBlank(),
                                onClick = { gamingViewModel.sendCreatorInvite(roomId, creator.userId) }
                            ) { Text(if (state.inviteSendingUserId == creator.userId) "Sending…" else "Invite") }
                        }
                    }
                }
            }
        }

        if (state.streaming && state.micAvailable) {
            OutlinedButton(
                onClick = {
                    context.startService(
                        Intent(context, GamingStreamService::class.java)
                            .setAction(GamingStreamService.SET_MIC)
                            .putExtra(GamingStreamService.MIC_ENABLED, !state.micEnabled)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (state.micEnabled) "Mute microphone" else "Unmute microphone") }
        }

        if (state.streaming && !roomId.isNullOrBlank()) {
            HorizontalDivider()
            Text("Gaming LIVE chat", style = MaterialTheme.typography.titleMedium)
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("like" to "👍", "heart" to "❤️", "clap" to "👏", "fire" to "🔥").forEach { (kind, emoji) ->
                        OutlinedButton(
                            enabled = !state.reactionBusy,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                            onClick = {
                                flyingReaction = emoji
                                reactionAnimationToken++
                                gamingViewModel.sendReaction(roomId, kind)
                            }
                        ) { Text("$emoji ${state.reactionCounts[kind] ?: 0}") }
                    }
                }
                if (flyingReaction.isNotBlank()) {
                    Text(
                        flyingReaction,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                            .graphicsLayer { translationY = reactionRise.value; alpha = reactionAlpha.value },
                        fontSize = 42.sp
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.chatText,
                    onValueChange = gamingViewModel::setChatText,
                    modifier = Modifier.weight(1f),
                    label = { Text("Message (max 500)") },
                    enabled = !state.chatSending,
                    maxLines = 3
                )
                Button(
                    enabled = !state.chatSending && state.chatText.isNotBlank(),
                    onClick = { gamingViewModel.sendMessage(roomId) }
                ) { Text(if (state.chatSending) "…" else "Send") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (state.chatLoading) "Chat loading…" else "${state.chatMessages.size} messages")
                TextButton(onClick = { gamingViewModel.refreshChat(true) }) { Text("Refresh") }
            }
            if (state.chatError.isNotBlank()) {
                Text(state.chatError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (state.chatMessages.isEmpty()) {
                Text("अभी कोई message नहीं है।", style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.chatMessages, key = { it.optString("id") }) { item ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Text(item.optString("display_name", "Creator"), style = MaterialTheme.typography.labelMedium)
                            Text(item.optString("message"), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        if (state.streaming && !roomId.isNullOrBlank()) {
            NativeLiveShareButton(session, roomId, state.title, Modifier.fillMaxWidth())
            NativeLiveGiftPanel(session, roomId, "gaming")
        }

        if (state.streaming && !roomId.isNullOrBlank()) {
            NativeLiveBattlePanel(session, roomId, "gaming")
        }

        if (state.streaming && !roomId.isNullOrBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Friendly LIVE PK Battle", style = MaterialTheme.typography.titleMedium)
                    Text("केवल अपने active Gaming LIVE के host के रूप में matchmaking शुरू करें।")
                    when (state.pkStatus) {
                        "waiting" -> Text("🌐 दूसरे वास्तविक LIVE creator का इंतज़ार हो रहा है…")
                        "matched" -> {
                            Text("⚔️ Opponent: ${state.pkOpponentName}")
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("आपके LIVE likes: ${state.pkOwnScore}")
                                Text("Opponent likes: ${state.pkOpponentScore}")
                            }
                        }
                        else -> Text("कोई सक्रिय PK search या battle नहीं है।")
                    }
                    if (state.pkStatus == "idle") {
                        Button(
                            enabled = !state.pkBusy,
                            onClick = { gamingViewModel.joinPkQueue(roomId) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (state.pkBusy) "Joining queue…" else "🌐 Find real opponent") }
                    } else {
                        OutlinedButton(
                            enabled = !state.pkBusy,
                            onClick = { gamingViewModel.cancelPk() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (state.pkBusy) "Please wait…"
                                else if (state.pkStatus == "matched") "End friendly battle"
                                else "Cancel search"
                            )
                        }
                    }
                }
            }
        }

        if (state.streaming && !roomId.isNullOrBlank() &&
            (state.actorRole == "host" || state.actorRole == "moderator" || state.moderationError.isNotBlank())
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Gaming LIVE moderation", style = MaterialTheme.typography.titleMedium)
                        TextButton(
                            enabled = !state.moderationLoading && state.moderationBusyUserId.isBlank(),
                            onClick = { gamingViewModel.refreshMembers(roomId) }
                        ) { Text(if (state.moderationLoading) "Loading…" else "Refresh") }
                    }
                    if (state.moderationError.isNotBlank()) {
                        Text(state.moderationError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.members.isEmpty() && !state.moderationLoading) {
                        Text("अभी कोई requested या admitted participant नहीं है।", style = MaterialTheme.typography.bodySmall)
                    }
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.members, key = { it.optString("user_id") }) { member ->
                            val memberId = member.optString("user_id")
                            val role = member.optString("role", "guest")
                            val canManage = role != "host" && (state.actorRole == "host" || role != "moderator")
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(
                                    "${member.optString("display_name", "Guest")} · $role · ${member.optString("status")}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    "Camera permission: ${if (member.optBoolean("camera_allowed")) "allowed" else "blocked"} · Camera active: ${if (member.optBoolean("camera_enabled")) "yes" else "no"} · Mic permission: ${if (member.optBoolean("microphone_allowed")) "allowed" else "blocked"} · Mic active: ${if (member.optBoolean("microphone_enabled")) "yes" else "no"}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (canManage) {
                                    val busy = state.moderationBusyUserId.isNotBlank()
                                    if (state.actorRole == "host" && member.optString("status") == "requested") {
                                        Button(
                                            enabled = !busy,
                                            modifier = Modifier.fillMaxWidth(),
                                            onClick = { gamingViewModel.admitGuestSeat(roomId, member) }
                                        ) {
                                            Text(if (state.moderationBusyUserId == memberId) "Assigning seat…" else "Admit guest to LIVE seat")
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            enabled = !busy,
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                            onClick = { gamingViewModel.setMemberCamera(roomId, member) }
                                        ) { Text(if (member.optBoolean("camera_allowed")) "Block camera" else "Allow camera") }
                                        OutlinedButton(
                                            enabled = !busy,
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                            onClick = { gamingViewModel.setMemberMicrophone(roomId, member) }
                                        ) { Text(if (member.optBoolean("microphone_allowed")) "Block mic" else "Allow mic") }
                                    }
                                    if (state.actorRole == "host" && member.optString("status") == "admitted") {
                                        OutlinedButton(
                                            enabled = !busy,
                                            modifier = Modifier.fillMaxWidth(),
                                            onClick = { gamingViewModel.toggleMemberModerator(roomId, member) }
                                        ) { Text(if (role == "moderator") "Remove moderator" else "Make moderator") }
                                    }
                                    OutlinedButton(
                                        enabled = !busy,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { gamingViewModel.removeMember(roomId, member) }
                                    ) { Text(if (state.moderationBusyUserId == memberId) "Updating…" else "Remove participant") }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = { gamingViewModel.stopLive(onStop) },
            enabled = !state.pkBusy && (state.preparing || state.streaming || !roomId.isNullOrBlank()),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (state.pkBusy) "Stopping LIVE…" else "Stop Gaming LIVE") }
        Text(state.statusMessage)
        Text(
            "Game का internal audio चुना हो तो Android 10+ पर supported apps की playback audio, microphone के साथ LIVE में mix की जाती है। Audio capture शुरू होने का status ऊपर दिखेगा; कुछ games अपनी policy से audio रोक सकते हैं।",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun NativeWalletScreen(session: NativeSession) {
    var coinBalance by remember { mutableLongStateOf(0L) }
    var giftGross by remember { mutableLongStateOf(0L) }
    var giftNet by remember { mutableLongStateOf(0L) }
    var giftFee by remember { mutableLongStateOf(0L) }
    var ledger by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var orders by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var withdrawals by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var packages by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var packagesError by remember { mutableStateOf("") }
    var earningsError by remember { mutableStateOf("") }
    var ledgerError by remember { mutableStateOf("") }
    var ordersError by remember { mutableStateOf("") }
    var withdrawalsError by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(session.userId, refresh) {
        loading = true
        error = ""
        try {
            val userId = Uri.encode(session.userId)
            var balanceTotal = 0L
            var pageStart = 0
            var pageSize: Int
            do {
                val balancePage = NativeSupabase.getRange(
                    "/rest/v1/wallet_ledger?select=coin_delta&user_id=eq.$userId&order=created_at.asc",
                    session, pageStart, pageStart + 499
                )
                pageSize = balancePage.length()
                balanceTotal += (0 until pageSize).sumOf { balancePage.optJSONObject(it)?.optLong("coin_delta") ?: 0L }
                pageStart += pageSize
            } while (pageSize == 500)
            coinBalance = balanceTotal

            try {
                val ledgerRows = NativeSupabase.get(
                    "/rest/v1/wallet_ledger?select=entry_type,coin_delta,amount_minor,currency,created_at&user_id=eq.$userId&order=created_at.desc&limit=30",
                    session
                )
                ledger = (0 until ledgerRows.length()).mapNotNull { ledgerRows.optJSONObject(it) }
                ledgerError = ""
            } catch (failure: Exception) {
                ledger = emptyList()
                ledgerError = failure.message ?: "Coin ledger history उपलब्ध नहीं है।"
            }

            try {
                val earningsRows = NativeSupabase.get(
                    "/rest/v1/creator_gift_earnings?select=coins,gross_coins,platform_fee_coins&creator_id=eq.$userId",
                    session
                )
                val earnings = (0 until earningsRows.length()).mapNotNull { earningsRows.optJSONObject(it) }
                giftGross = earnings.sumOf { it.optLong("gross_coins", it.optLong("coins")) }
                giftNet = earnings.sumOf { it.optLong("coins") }
                giftFee = earnings.sumOf { it.optLong("platform_fee_coins") }
                earningsError = ""
            } catch (failure: Exception) {
                giftGross = 0L
                giftNet = 0L
                giftFee = 0L
                earningsError = failure.message ?: "Gift earnings अभी उपलब्ध नहीं हैं।"
            }

            try {
                val orderRows = NativeSupabase.get(
                    "/rest/v1/payment_orders?select=id,provider,amount_minor,currency,status,created_at&user_id=eq.$userId&order=created_at.desc&limit=20",
                    session
                )
                orders = (0 until orderRows.length()).mapNotNull { orderRows.optJSONObject(it) }
                ordersError = ""
            } catch (failure: Exception) {
                orders = emptyList()
                ordersError = failure.message ?: "Payment order history उपलब्ध नहीं है।"
            }

            try {
                val withdrawalRows = NativeSupabase.get(
                    "/rest/v1/withdrawal_requests?select=id,amount,currency,country_code,payout_method,status,created_at&creator_id=eq.$userId&order=created_at.desc&limit=20",
                    session
                )
                withdrawals = (0 until withdrawalRows.length()).mapNotNull { withdrawalRows.optJSONObject(it) }
                withdrawalsError = ""
            } catch (failure: Exception) {
                withdrawals = emptyList()
                withdrawalsError = failure.message ?: "Withdrawal history उपलब्ध नहीं है।"
            }

            try {
                val packageRows = NativeSupabase.get(
                    "/rest/v1/coin_packages?select=id,code,coins,bonus_coins,amount_minor,currency,country_code,channel,active&active=eq.true&order=amount_minor.asc",
                    session
                )
                packages = (0 until packageRows.length()).mapNotNull { packageRows.optJSONObject(it) }
                packagesError = ""
            } catch (packageFailure: Exception) {
                packages = emptyList()
                packagesError = packageFailure.message ?: "Coin package catalogue अभी उपलब्ध नहीं है।"
            }
        } catch (e: Exception) {
            error = e.message ?: "Wallet data लोड नहीं हुआ।"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Wallet & Earnings", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = { refresh++ }, enabled = !loading) { Text("Refresh") }
        }
        Text("सिर्फ verified server ledger से मिली जानकारी दिखाई जाती है।")
        if (loading) CircularProgressIndicator()
        Card(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("Verified Coin Balance", style = MaterialTheme.typography.labelLarge)
                Text(coinBalance.toString() + " Coins", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Text("Creator gift earnings", style = MaterialTheme.typography.titleMedium)
                if (earningsError.isNotBlank()) Text("Gift earnings unavailable: $earningsError", color = MaterialTheme.colorScheme.error)
                Text("Gross: $giftGross Coins")
                Text("Your recorded net: $giftNet Coins")
                Text("Platform fee: $giftFee Coins")
            }
        }
        Text("Published Coin Packages", style = MaterialTheme.typography.titleLarge)
        Text(
            "नीचे केवल server-published package जानकारी है। Native app से coin खरीद, payment या payout शुरू नहीं किया जा सकता।",
            style = MaterialTheme.typography.bodySmall
        )
        if (packagesError.isNotBlank()) {
            Text(packagesError, color = MaterialTheme.colorScheme.error)
        }
        if (packages.isEmpty() && !loading && packagesError.isBlank()) {
            Text("अभी कोई active coin package प्रकाशित नहीं है।")
        }
        packages.forEach { packageRow ->
            val baseCoins = packageRow.optLong("coins")
            val bonusCoins = packageRow.optLong("bonus_coins")
            val totalCoins = baseCoins + bonusCoins
            val amountMinor = packageRow.optLong("amount_minor")
            val currencyCode = packageRow.optString("currency").ifBlank { "USD" }.uppercase()
            val fractionDigits = runCatching {
                java.util.Currency.getInstance(currencyCode).defaultFractionDigits
            }.getOrDefault(2).coerceAtLeast(0)
            val formattedAmount = java.math.BigDecimal.valueOf(amountMinor, fractionDigits)
                .setScale(fractionDigits, java.math.RoundingMode.HALF_UP).toPlainString()
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("$baseCoins Coins", style = MaterialTheme.typography.titleMedium)
                    Text("+$bonusCoins bonus · $totalCoins total")
                    Text("$currencyCode $formattedAmount · ${packageRow.optString("country_code").ifBlank { "Global" }}")
                    Text("Channel: ${packageRow.optString("channel").ifBlank { "Not specified" }}")
                    OutlinedButton(onClick = {}, enabled = false) { Text("Purchase unavailable") }
                }
            }
        }
        Text("Coin Ledger", style = MaterialTheme.typography.titleLarge)
        if (ledgerError.isNotBlank()) Text(ledgerError, color = MaterialTheme.colorScheme.error)
        LazyColumn(
            Modifier.weight(1f, fill = true),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(ledger) { entry ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(entry.optString("entry_type").ifBlank { "Ledger entry" },
                            style = MaterialTheme.typography.titleMedium)
                        Text((if (entry.optLong("coin_delta") > 0) "+" else "") +
                            entry.optLong("coin_delta") + " Coins")
                        Text(entry.optString("created_at"), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (ledger.isEmpty() && !loading) item {
                Text("अभी कोई verified Coin Ledger entry नहीं है।")
            }
            item { Text("Payment Orders", style = MaterialTheme.typography.titleLarge) }
            if (ordersError.isNotBlank()) item { Text(ordersError, color = MaterialTheme.colorScheme.error) }
            items(orders) { order ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(order.optString("provider").ifBlank { "Payment order" })
                        Text(order.optString("currency") + " " + order.optString("amount_minor"))
                        Text("Status: " + order.optString("status"))
                        Text(order.optString("created_at"), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (orders.isEmpty() && !loading) item { Text("अभी कोई Payment Order नहीं है।") }
            item { Text("Withdrawal History", style = MaterialTheme.typography.titleLarge) }
            if (withdrawalsError.isNotBlank()) item { Text(withdrawalsError, color = MaterialTheme.colorScheme.error) }
            items(withdrawals) { request ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(request.optString("payout_method").ifBlank { "Payout request" })
                        Text(request.optString("currency") + " " + request.optString("amount"))
                        Text("Status: " + request.optString("status"))
                        Text(request.optString("created_at"), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (withdrawals.isEmpty() && !loading) item { Text("अभी कोई Withdrawal Request नहीं है।") }
        }
if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Text(
            "Coin खरीद और cash payout अभी बंद हैं। किसी payment या payout को इस स्क्रीन से शुरू नहीं किया जा सकता।",
            style = MaterialTheme.typography.bodySmall
        )
    }
}



private data class NativeAiMessage(val role: String, val content: String)

@Composable
fun NativeCreatorAiScreen(session: NativeSession, initialPrompt: String = "") {
    val context = LocalContext.current
    fun currentAppLanguage(): String =
        context.getSharedPreferences("newstar_preferences", Context.MODE_PRIVATE)
            .getString("language", "hi")?.takeIf { it.isNotBlank() } ?: "hi"
    var prompt by remember { mutableStateOf(initialPrompt) }
    var messages by remember { mutableStateOf<List<NativeAiMessage>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var voiceStatus by remember { mutableStateOf("माइक दबाकर बोलें। रिकॉर्डिंग रोकने पर आवाज़ टेक्स्ट में बदलेगी।") }
    var recording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var generatedImage by remember { mutableStateOf<Bitmap?>(null) }
    var generatedImageBytes by remember { mutableStateOf<ByteArray?>(null) }
    var generatedImageMime by remember { mutableStateOf("image/png") }
    var editImageBytes by remember { mutableStateOf<ByteArray?>(null) }
    var editImageMime by remember { mutableStateOf("image/jpeg") }
    var imageRatio by remember { mutableStateOf("16:9") }
    var imageSize by remember { mutableStateOf("1K") }
    var audioPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var speaking by remember { mutableStateOf(false) }
    var speakingFile by remember { mutableStateOf<File?>(null) }
    var providerStatus by remember { mutableStateOf("AI सेवा की स्थिति जाँची जा रही है…") }
    var providerSummary by remember { mutableStateOf("") }
    var privateOnly by remember { mutableStateOf(true) }
    var privateImageReady by remember { mutableStateOf(false) }
    var privateSpeechReady by remember { mutableStateOf(false) }
    var privateVideoReady by remember { mutableStateOf(false) }
    var videoRatio by remember { mutableStateOf("16:9") }
    var videoDuration by remember { mutableStateOf("15s") }
    var generatedVideoFile by remember { mutableStateOf<File?>(null) }
    var videoStatus by remember { mutableStateOf("चुनी गई अवधि का AI वीडियो तैयार करें।") }
    val scope = rememberCoroutineScope()
    val sourceImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val mime = context.contentResolver.getType(uri)?.substringBefore(";")?.lowercase()
                        ?: throw IllegalStateException("चुनी गई image का format नहीं पहचाना गया।")
                    require(mime in setOf("image/png", "image/jpeg", "image/webp")) {
                        "PNG, JPEG या WebP image चुनें।"
                    }
                    val bytes = withContext(Dispatchers.IO) {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("चुनी गई image पढ़ी नहीं जा सकी।")
                        input.use { stream ->
                            val output = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            var total = 0
                            while (true) {
                                val count = stream.read(buffer)
                                if (count < 0) break
                                total += count
                                require(total <= 6 * 1024 * 1024) { "Image 6 MB से छोटी होनी चाहिए।" }
                                output.write(buffer, 0, count)
                            }
                            output.toByteArray()
                        }
                    }
                    require(bytes.size > 100) { "चुनी गई image खाली है।" }
                    editImageBytes = bytes
                    editImageMime = mime
                    error = ""
                } catch (e: Exception) {
                    error = e.message ?: "Image attach नहीं हो सकी।"
                }
            }
        }
    }
    val microphonePermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            try {
                val file = File(context.cacheDir, "creator-ai-voice-${System.currentTimeMillis()}.m4a")
                val activeRecorder = MediaRecorder().apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioEncodingBitRate(96_000)
                    setAudioSamplingRate(44_100)
                    setMaxDuration(60_000)
                    setMaxFileSize(6_500_000L)
                    setOutputFile(file.absolutePath)
                    prepare()
                    start()
                }
                recorder = activeRecorder
                recordingFile = file
                recording = true
                voiceStatus = "रिकॉर्डिंग चालू है… अधिकतम 60 सेकंड। रोकने के लिए Stop recording दबाएँ।"
                error = ""
            } catch (e: Exception) {
                recorder?.runCatching { stop() }
                recorder?.release()
                recorder = null
                recording = false
                voiceStatus = "माइक रिकॉर्डिंग शुरू नहीं हुई।"
                error = e.message ?: "Microphone recording शुरू नहीं हो सकी।"
            }
        } else {
            voiceStatus = "माइक अनुमति नहीं मिली। आप लिखकर भी AI से पूछ सकते हैं।"
        }
    }

    fun stopAndTranscribe() {
        val activeRecorder = recorder ?: return
        val file = recordingFile
        recorder = null
        recording = false
        try {
            activeRecorder.stop()
        } catch (e: Exception) {
            error = "रिकॉर्डिंग बहुत छोटी थी या आवाज़ रिकॉर्ड नहीं हुई। फिर कोशिश करें।"
            voiceStatus = error
        } finally {
            activeRecorder.release()
        }
        if (file == null || !file.exists() || file.length() < 256L) {
            error = "रिकॉर्डिंग खाली है। माइक के पास बोलकर फिर कोशिश करें।"
            return
        }
        voiceStatus = "आवाज़ को टेक्स्ट में बदला जा रहा है…"
        busy = true
        scope.launch {
            try {
                val encoded = withContext(Dispatchers.IO) {
                    Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                }
                require(encoded.length <= 11_000_000) { "रिकॉर्डिंग बहुत बड़ी है। छोटा voice message रिकॉर्ड करें।" }
                val response = NativeSupabase.invokeFunction(
                    "ai-gateway",
                    JSONObject()
                        .put("action", "transcribe")
                        .put("audio", encoded)
                        .put("mimeType", "audio/mp4"),
                    session
                )
                if (!response.optBoolean("ok")) {
                    throw IllegalStateException(response.optString("error", "Voice transcription असफल हुई।"))
                }
                val transcript = response.optString("transcript").trim()
                require(transcript.isNotBlank()) { "आवाज़ से कोई शब्द समझ नहीं आया।" }
                prompt = transcript
                voiceStatus = "आवाज़ टेक्स्ट में बदल गई। जाँचकर Ask AI दबाएँ।"
                error = ""
            } catch (e: Exception) {
                error = e.message ?: "Voice transcription असफल हुई।"
                voiceStatus = "आवाज़ समझ नहीं आई। आप दोबारा बोल सकते हैं या लिख सकते हैं।"
            } finally {
                withContext(Dispatchers.IO) { runCatching { file.delete() } }
                recordingFile = null
                busy = false
            }
        }
    }

    fun speakReply(text: String) {
        if (busy || speaking) return
        speaking = true
        error = ""
        scope.launch {
            var audioFile: File? = null
            try {
                val response = NativeSupabase.invokeFunction(
                    "ai-gateway",
                    JSONObject().put("action", "speak").put("text", text).put("language", currentAppLanguage()),
                    session
                )
                if (!response.optBoolean("ok")) {
                    throw IllegalStateException(response.optString("error", "Spoken reply उपलब्ध नहीं है।"))
                }
                val encoded = response.optString("audio")
                require(encoded.isNotBlank()) { "AI voice ने audio data नहीं लौटाया।" }
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                audioFile = withContext(Dispatchers.IO) {
                    File(context.cacheDir, "creator-ai-reply-${System.currentTimeMillis()}.audio").apply {
                        writeBytes(bytes)
                    }
                }
                speakingFile?.delete()
                speakingFile = audioFile
                audioPlayer?.runCatching { stop() }
                audioPlayer?.release()
                val player = MediaPlayer()
                audioPlayer = player
                player.setDataSource(audioFile.absolutePath)
                player.setOnPreparedListener { it.start() }
                player.setOnCompletionListener {
                    it.release()
                    if (audioPlayer === it) audioPlayer = null
                    speaking = false
                    voiceStatus = "AI का बोलकर जवाब पूरा हुआ।"
                    audioFile?.delete()
                    if (speakingFile == audioFile) speakingFile = null
                }
                player.setOnErrorListener { failed, _, _ ->
                    failed.release()
                    if (audioPlayer === failed) audioPlayer = null
                    speaking = false
                    error = "इस डिवाइस पर AI audio नहीं चल सका।"
                    audioFile?.delete()
                    if (speakingFile == audioFile) speakingFile = null
                    true
                }
                player.prepareAsync()
                voiceStatus = "AI जवाब बोल रहा है…"
            } catch (e: Exception) {
                audioFile?.delete()
                speaking = false
                error = e.message ?: "AI voice उपलब्ध नहीं है।"
            }
        }
    }

    LaunchedEffect(session.userId) {
        providerStatus = "AI सेवा की स्थिति जाँची जा रही है…"
        try {
            val status = NativeSupabase.invokeFunction(
                "ai-gateway",
                JSONObject().put("action", "status"),
                session
            )
            if (!status.optBoolean("ok")) throw IllegalStateException(status.optString("error", "AI status unavailable"))
            privateOnly = status.optString("mode") == "self_hosted"
            val capabilities = status.optJSONObject("capabilities") ?: JSONObject()
            if (privateOnly) {
                imageSize = "1K"
                val chat = capabilities.optJSONObject("chat") ?: JSONObject()
                val image = capabilities.optJSONObject("imageGeneration") ?: JSONObject()
                val speech = capabilities.optJSONObject("speechGeneration") ?: JSONObject()
                val video = capabilities.optJSONObject("videoGeneration") ?: JSONObject()
                val voiceLanguages = speech.optJSONArray("supportedLanguages")
                val voiceLanguageSummary = if (voiceLanguages == null || voiceLanguages.length() == 0) "" else
                    (0 until voiceLanguages.length()).mapNotNull { index -> voiceLanguages.optString(index).takeIf { it.isNotBlank() } }.joinToString(",")
                privateImageReady = image.optBoolean("reachable") && image.optBoolean("healthy")
                privateSpeechReady = speech.optBoolean("reachable") && speech.optBoolean("healthy")
                privateVideoReady = video.optBoolean("reachable") && video.optBoolean("healthy")
                val chatReady = chat.optBoolean("reachable") && chat.optBoolean("modelAvailable")
                providerStatus = if (chatReady) "New Star का अपना private AI engine connected है।" else "New Star private AI backend configured है, लेकिन model अभी online verify नहीं हुआ।"
                providerSummary = listOf(
                    "Chat " + if (chatReady) "ready" else "not ready",
                    "Image " + if (image.optBoolean("reachable") && image.optBoolean("healthy")) "ready · 1K" else "worker not ready",
                    "Voice " + if (speech.optBoolean("reachable") && speech.optBoolean("healthy") && voiceLanguageSummary.isNotBlank()) "ready ($voiceLanguageSummary)" else "worker/voice not ready",
                    "15s Video " + if (video.optBoolean("reachable") && video.optBoolean("healthy")) "worker ready" else "GPU worker not ready"
                ).joinToString(" · ")
            } else {
                val providers = status.optJSONObject("providers") ?: JSONObject()
                val ready = listOf("Gemini" to providers.optBoolean("gemini"), "OpenAI" to providers.optBoolean("openai"))
                    .filter { it.second }.map { it.first }
                providerSummary = if (ready.isEmpty()) "कोई external provider configured नहीं है।" else "Configured: ${ready.joinToString(" · ")}"
                privateImageReady = false
                privateSpeechReady = false
                privateVideoReady = false
                providerStatus = if (ready.isEmpty()) "AI सेवा अभी तैयार नहीं है।" else "New Star AI gateway connected"
            }
        } catch (e: Exception) {
            providerStatus = "AI status जाँच नहीं हो सकी।"
            providerSummary = e.message ?: "कृपया बाद में फिर कोशिश करें।"
        }
    }

    fun generatePrivateVideo() {
        val text = prompt.trim()
        if (busy || text.isBlank()) return
        prompt = ""
        busy = true
        error = ""
        videoStatus = "New Star private GPU पर ${videoDuration.removeSuffix("s")} सेकंड का वीडियो job शुरू हो रहा है…"
        scope.launch {
            try {
                val started = NativeSupabase.invokeFunction(
                    "ai-gateway",
                    JSONObject()
                        .put("action", "video")
                        .put("prompt", text)
                        .put("aspectRatio", videoRatio)
                        .put("resolution", "480p")
                        .put("duration", videoDuration)
                        .put("language", currentAppLanguage()),
                    session
                )
                if (!started.optBoolean("ok")) {
                    throw IllegalStateException(started.optString("error", "Private video job शुरू नहीं हुआ।"))
                }
                var voiceoverStatus = started.optString("voiceoverStatus", "not_requested")
                val jobId = started.optString("jobId")
                require(jobId.isNotBlank()) { "AI gateway ने valid video job ID नहीं दिया।" }
                val deadline = System.currentTimeMillis() + 30L * 60L * 1000L
                var signedVideoUrl = ""
                while (System.currentTimeMillis() < deadline) {
                    delay(5_000)
                    val state = NativeSupabase.invokeFunction(
                        "ai-gateway",
                        JSONObject().put("action", "video-status").put("jobId", jobId),
                        session
                    )
                    if (!state.optBoolean("ok")) {
                        throw IllegalStateException(state.optString("error", "Video progress नहीं मिल सका।"))
                    }
                    when (state.optString("status")) {
                        "completed" -> {
                            signedVideoUrl = state.optString("videoUrl")
                            voiceoverStatus = state.optString("voiceoverStatus", voiceoverStatus)
                            break
                        }
                        "failed" -> throw IllegalStateException(state.optString("error", "New Star video generation असफल हुई।"))
                        else -> {
                            val progress = state.optInt("progress", -1)
                            val segmentsCompleted = state.optInt("segmentsCompleted", 0)
                            val segmentsTotal = state.optInt("segmentsTotal", 0)
                            videoStatus = if (progress >= 0) {
                                "New Star AI वीडियो render कर रहा है… $progress% · दृश्य $segmentsCompleted/$segmentsTotal"
                            } else {
                                "New Star AI वीडियो render कर रहा है… स्थिति: ${state.optString("status", "processing")}"
                            }
                        }
                    }
                }
                require(signedVideoUrl.isNotBlank()) { "Video job अभी पूरा नहीं हुआ। बाद में फिर status check करें।" }
                val outputFile = withContext(Dispatchers.IO) {
                    val outputUrl = URL(signedVideoUrl)
                    require(outputUrl.protocol == "https:" && outputUrl.host.endsWith(".supabase.co")) {
                        "Video storage ने असुरक्षित या अनजान URL लौटाया।"
                    }
                    val connection = outputUrl.openConnection() as HttpURLConnection
                    connection.connectTimeout = 20_000
                    connection.readTimeout = 60_000
                    connection.instanceFollowRedirects = false
                    try {
                        connection.connect()
                        require(connection.responseCode == HttpURLConnection.HTTP_OK) {
                            "Generated video download नहीं हो सका (HTTP ${connection.responseCode})."
                        }
                        require(connection.contentType.orEmpty().substringBefore(";").trim().equals("video/mp4", ignoreCase = true)) {
                            "AI worker ने MP4 video नहीं लौटाया।"
                        }
                        val maxBytes = 50L * 1024L * 1024L
                        require(connection.contentLengthLong in 1..maxBytes) {
                            "Generated video खाली है या 50 MB सीमा से बड़ा है।"
                        }
                        val file = File(context.cacheDir, "new-star-ai-video-${System.currentTimeMillis()}.mp4")
                        var total = 0L
                        try {
                            connection.inputStream.use { input ->
                                file.outputStream().use { output ->
                                    val buffer = ByteArray(16 * 1024)
                                    while (true) {
                                        val count = input.read(buffer)
                                        if (count < 0) break
                                        total += count
                                        require(total <= maxBytes) { "Generated video 50 MB सीमा से बड़ा है।" }
                                        output.write(buffer, 0, count)
                                    }
                                }
                            }
                            require(total >= 12L) { "Generated MP4 file खाली है।" }
                            val header = ByteArray(12)
                            file.inputStream().use { input ->
                                var offset = 0
                                while (offset < header.size) {
                                    val count = input.read(header, offset, header.size - offset)
                                    if (count < 0) break
                                    offset += count
                                }
                                require(offset == header.size) { "Generated MP4 header अधूरा है।" }
                            }
                            require(header.copyOfRange(4, 8).contentEquals("ftyp".toByteArray())) {
                                "Generated file valid MP4 नहीं है।"
                            }
                            file
                        } catch (failure: Exception) {
                            file.delete()
                            throw failure
                        }
                    } finally {
                        connection.disconnect()
                    }
                }
                generatedVideoFile?.delete()
                generatedVideoFile = outputFile
                val voiceoverMessage = when (voiceoverStatus) {
                    "attached" -> "चुनी गई भाषा का voice-over भी वीडियो में जुड़ गया है।"
                    "language_not_configured" -> "इस भाषा की private voice अभी install नहीं है; वीडियो बिना voice-over बना है।"
                    "worker_unavailable" -> "Private voice worker उपलब्ध नहीं था; वीडियो बिना voice-over बना है।"
                    "synthesis_failed", "failed" -> "Voice-over तैयार नहीं हो सका; वीडियो बिना voice-over बना है।"
                    else -> "Voice-over स्थिति: $voiceoverStatus"
                }
                messages = messages + NativeAiMessage("assistant", "New Star AI ने ${videoDuration.removeSuffix("s")} सेकंड का वीडियो तैयार किया। $voiceoverMessage नीचे preview करें या Gallery में save करें।")
                videoStatus = "${videoDuration.removeSuffix("s")} सेकंड का वीडियो तैयार है · 480p"
                error = ""
            } catch (e: Exception) {
                error = e.message ?: "AI video generation असफल हुई।"
                videoStatus = "वीडियो तैयार नहीं हुआ।"
                if (prompt.isBlank()) prompt = text
            } finally {
                busy = false
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            recorder?.runCatching { stop() }
            recorder?.release()
            audioPlayer?.runCatching { stop() }
            audioPlayer?.release()
            generatedVideoFile?.delete()
            speakingFile?.delete()
            recordingFile?.delete()
        }
    }

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(14.dp)) {
        Text("New Star Creator Studio AI", style = MaterialTheme.typography.headlineSmall)
        Text("AI chat · Images · 6–15-second video · Voice · Multilingual", style = MaterialTheme.typography.bodySmall)
        Text(providerStatus, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        if (providerSummary.isNotBlank()) Text(providerSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text("Creator tools", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AssistChip(onClick = { prompt = "Give me 10 original video ideas for my channel." }, label = { Text("Video ideas") })
            AssistChip(onClick = { prompt = "Write an engaging video title, description and hashtags for this topic: " }, label = { Text("Title & tags") })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AssistChip(onClick = { prompt = "Write an original short story about: " }, label = { Text("Story writer") })
            AssistChip(onClick = { prompt = "Create a content plan for my next 7 videos about: " }, label = { Text("7-day plan") })
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
            userScrollEnabled = true,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages.size) { index ->
                val item = messages[index]
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (item.role == "user") "You" else "New Star AI",
                            style = MaterialTheme.typography.labelMedium)
                        Text(item.content)
                        if (item.role == "assistant") {
                            TextButton(
                                enabled = !speaking && !busy && (!privateOnly || privateSpeechReady),
                                onClick = { speakReply(item.content) }
                            ) { Text("🔊 Read aloud") }
                        }
                    }
                }
            }
            if (generatedImage != null) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Image(
                                bitmap = generatedImage!!.asImageBitmap(),
                                contentDescription = "AI generated creator image",
                                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit
                            )
                            Button(onClick = {
                                val imageBytes = generatedImageBytes
                                val imageMime = generatedImageMime
                                if (imageBytes != null) scope.launch {
                                    var insertedUri: Uri? = null
                                    try {
                                        val extension = NativeCreatorImagePolicy.extensionForMimeType(imageMime)
                                        val values = ContentValues().apply {
                                            put(MediaStore.Images.Media.DISPLAY_NAME, "new-star-creator-" + System.currentTimeMillis() + "." + extension)
                                            put(MediaStore.Images.Media.MIME_TYPE, imageMime)
                                            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/New Star")
                                        }
                                        insertedUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                                            ?: throw IllegalStateException("Gallery में image save नहीं हो सकी।")
                                        context.contentResolver.openOutputStream(insertedUri!!)?.use { output ->
                                            output.write(imageBytes)
                                            output.flush()
                                        } ?: throw IllegalStateException("Image file लिखी नहीं जा सकी।")
                                        error = "Original quality image Gallery के Pictures/New Star folder में save हो गई।"
                                    } catch (e: Exception) {
                                        insertedUri?.let { context.contentResolver.delete(it, null, null) }
                                        error = e.message ?: "Image save नहीं हुई।"
                                    }
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Save image to Gallery") }
                        }
                    }
                }
            }
            if (generatedVideoFile != null) {
                item {
                    val videoFile = generatedVideoFile!!
                    val player = remember(videoFile) {
                        ExoPlayer.Builder(context).build().apply {
                            setMediaItem(MediaItem.fromUri(Uri.fromFile(videoFile)))
                            prepare()
                        }
                    }
                    DisposableEffect(player) {
                        onDispose { player.release() }
                    }
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AndroidView(
                                factory = { viewContext ->
                                    PlayerView(viewContext).apply {
                                        this.player = player
                                        useController = true
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                },
                                update = { it.player = player },
                                modifier = Modifier.fillMaxWidth().height(230.dp)
                            )
                            Button(onClick = {
                                scope.launch {
                                    var savedUri: Uri? = null
                                    try {
                                        val values = ContentValues().apply {
                                            put(MediaStore.Video.Media.DISPLAY_NAME, "new-star-ai-video-" + System.currentTimeMillis() + ".mp4")
                                            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                                            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/New Star")
                                        }
                                        savedUri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                                            ?: throw IllegalStateException("Gallery में video save नहीं हो सका।")
                                        withContext(Dispatchers.IO) {
                                            context.contentResolver.openOutputStream(savedUri!!)?.use { output ->
                                                videoFile.inputStream().use { input -> input.copyTo(output) }
                                            } ?: throw IllegalStateException("Video file लिखी नहीं जा सकी।")
                                        }
                                        error = "Video Movies/New Star folder में save हो गया।"
                                    } catch (e: Exception) {
                                        savedUri?.let { context.contentResolver.delete(it, null, null) }
                                        error = e.message ?: "Video save नहीं हुआ।"
                                    }
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Save video to Gallery") }
                        }
                    }
                }
            }

        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Text(voiceStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = prompt,
            onValueChange = { if (it.length <= 3500) prompt = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("अपना सवाल या image prompt लिखें") },
            minLines = 2,
            maxLines = 5,
            enabled = !busy && !recording
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                modifier = Modifier.weight(1f),
                enabled = !busy && !recording && prompt.isNotBlank(),
                onClick = {
                    val text = prompt.trim()
                    val history = (messages + NativeAiMessage("user", text)).takeLast(10)
                    val payload = JSONArray()
                    history.forEach { payload.put(JSONObject().put("role", it.role).put("content", it.content)) }
                    messages = (messages + NativeAiMessage("user", text)).takeLast(40)
                    prompt = ""
                    busy = true
                    error = ""
                    scope.launch {
                        try {
                            val response = NativeSupabase.invokeFunction(
                                "ai-gateway",
                                JSONObject().put("messages", payload).put("mode", "creator").put("language", currentAppLanguage()),
                                session
                            )
                            if (!response.optBoolean("ok")) throw IllegalStateException(response.optString("error", "AI reply उपलब्ध नहीं है।"))
                            val answer = response.optString("answer").trim()
                            require(answer.isNotBlank()) { "AI ने खाली जवाब दिया।" }
                            messages = messages + NativeAiMessage("assistant", answer)
                        } catch (e: Exception) {
                            error = e.message ?: "AI request असफल हुई।"
                            messages = messages.dropLast(1)
                            if (prompt.isBlank()) prompt = text
                        } finally { busy = false }
                    }
                }
            ) { Text(if (busy) "Sending…" else "Send") }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                enabled = !busy && !recording && (prompt.isNotBlank() || editImageBytes != null) && (!privateOnly || privateImageReady),
                onClick = {
                    val text = prompt.trim()
                    val sourceBytes = editImageBytes
                    val imagePrompt = text.ifBlank { "Transform this image into a polished animated cartoon illustration. Preserve the main subject and composition." }
                    busy = true
                    error = ""
                    generatedImage?.recycle()
                    generatedImage = null
                    generatedImageBytes = null
                    scope.launch {
                        try {
                            require(imagePrompt.length <= 1800) { "Image prompt 1,800 characters से छोटा रखें।" }
                            val request = JSONObject()
                                .put("action", "image")
                                .put("prompt", imagePrompt)
                                .put("aspectRatio", imageRatio)
                                .put("imageSize", imageSize)
                                .put("language", currentAppLanguage())
                            if (sourceBytes != null) {
                                request.put("image", Base64.encodeToString(sourceBytes, Base64.NO_WRAP))
                                    .put("mimeType", editImageMime)
                            }
                            val response = NativeSupabase.invokeFunction(
                                "ai-gateway",
                                request,
                                session
                            )
                            if (!response.optBoolean("ok")) throw IllegalStateException(response.optString("error", "Image generation failed"))
                            val encoded = response.optString("image")
                            require(encoded.isNotBlank()) { "AI ने image data नहीं लौटाया।" }
                            require(encoded.length <= NativeCreatorImagePolicy.MAX_BASE64_CHARS) {
                                "Generated image बहुत बड़ी है। 1K या 2K चुनकर फिर कोशिश करें।"
                            }
                            val bytes = Base64.decode(encoded, Base64.DEFAULT)
                            require(bytes.size in 1..NativeCreatorImagePolicy.MAX_IMAGE_BYTES) {
                                "Generated image का आकार समर्थित सीमा से बाहर है।"
                            }
                            val mime = NativeCreatorImagePolicy.normalizeMimeType(response.optString("mimeType"))
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                            require(bounds.outWidth > 0 && bounds.outHeight > 0) {
                                "Generated image का format पढ़ा नहीं जा सका।"
                            }
                            val previewOptions = BitmapFactory.Options().apply {
                                inSampleSize = NativeCreatorImagePolicy.previewSampleSize(bounds.outWidth, bounds.outHeight, 1600)
                                inPreferredConfig = Bitmap.Config.RGB_565
                            }
                            val preview = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, previewOptions)
                                ?: throw IllegalStateException("Generated image preview decode नहीं हुई।")
                            generatedImage?.recycle()
                            generatedImage = preview
                            generatedImageBytes = bytes
                            generatedImageMime = mime
                            editImageBytes = null
                            prompt = ""
                        } catch (e: Exception) {
                            error = e.message ?: "Image generation असफल हुई।"
                        } finally { busy = false }
                    }
                }
            ) { Text("Create Image") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            AssistChip(onClick = { imageRatio = "16:9"; prompt = "Create a professional 16:9 creator video thumbnail with a clear focal subject, bold readable composition, cinematic lighting, and no misspelled text." }, label = { Text("Thumbnail") })
            AssistChip(onClick = { prompt = "Write an engaging short story with a clear beginning, middle, and ending. Include a scene-by-scene visual outline." }, label = { Text("Story") })
            AssistChip(onClick = { prompt = "Write clean, secure, well-commented code for the feature I describe. Explain the implementation and include tests." }, label = { Text("Code") })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedButton(enabled = !busy && !recording, onClick = { sourceImagePicker.launch("image/*") }) {
                Text(if (editImageBytes == null) "Choose image to edit / cartoon" else "Source image selected")
            }
            if (editImageBytes != null) {
                TextButton(enabled = !busy, onClick = { editImageBytes = null }) { Text("Remove") }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Video length", style = MaterialTheme.typography.labelMedium)
            FilterChip(selected = videoDuration == "6s", onClick = { videoDuration = "6s" }, enabled = !busy, label = { Text("6s") })
            FilterChip(selected = videoDuration == "10s", onClick = { videoDuration = "10s" }, enabled = !busy, label = { Text("10s") })
            FilterChip(selected = videoDuration == "15s", onClick = { videoDuration = "15s" }, enabled = !busy, label = { Text("15s") })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Video ratio", style = MaterialTheme.typography.labelMedium)
            FilterChip(selected = videoRatio == "16:9", onClick = { videoRatio = "16:9" }, label = { Text("16:9") })
            FilterChip(selected = videoRatio == "9:16", onClick = { videoRatio = "9:16" }, label = { Text("9:16") })
        }
        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = privateOnly && privateVideoReady && !busy && !recording && prompt.isNotBlank(),
            onClick = { generatePrivateVideo() }
        ) { Text(if (busy) "Generating…" else "Generate ${videoDuration.removeSuffix("s")}-second AI video") }
        Text(if (privateVideoReady) videoStatus else "New Star private video GPU worker अभी ready नहीं है।", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                if (recording) {
                    Button(onClick = { stopAndTranscribe() }, enabled = !busy) { Text("■ Stop recording") }
                } else {
                    OutlinedButton(
                        enabled = !busy && !speaking && (!privateOnly || privateSpeechReady),
                        onClick = { microphonePermission.launch(Manifest.permission.RECORD_AUDIO) }
                    ) { Text("🎙️ Speak") }
                }
                Text(if (recording) "Recording · max 60 sec" else "Voice input", style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Aspect", style = MaterialTheme.typography.labelMedium)
                FilterChip(selected = imageRatio == "16:9", onClick = { imageRatio = "16:9" }, label = { Text("16:9") })
                FilterChip(selected = imageRatio == "9:16", onClick = { imageRatio = "9:16" }, label = { Text("9:16") })
                FilterChip(selected = imageRatio == "1:1", onClick = { imageRatio = "1:1" }, label = { Text("1:1") })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Size", style = MaterialTheme.typography.labelMedium)
                FilterChip(selected = imageSize == "1K", onClick = { imageSize = "1K" }, label = { Text("1K") })
                FilterChip(selected = imageSize == "2K", onClick = { imageSize = "2K" }, enabled = !privateOnly, label = { Text("2K") })
                FilterChip(selected = imageSize == "4K", onClick = { imageSize = "4K" }, enabled = !privateOnly, label = { Text("4K") })
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { messages = emptyList(); generatedImage?.recycle(); generatedImage = null; generatedImageBytes = null; error = "" }, enabled = !busy && !recording) { Text("Clear") }
            }
        }
    }
}
