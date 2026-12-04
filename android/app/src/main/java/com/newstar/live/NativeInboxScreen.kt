package com.newstar.live

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.DateFormat
import java.util.Date

internal data class InboxProfile(
    val id: String,
    val name: String,
    val username: String,
    val avatar: String,
    val isPrivate: Boolean = false
)

internal data class InboxMessage(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val recipientId: String,
    val body: String,
    val mediaPath: String?,
    val createdAt: String,
    val readAt: String?
)

internal data class InboxThread(val peer: InboxProfile, val latest: InboxMessage)
internal data class InboxFollowRequest(val id: String, val requesterId: String, val profile: InboxProfile)

private fun JSONArray.objects(): List<JSONObject> =
    (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONObject.stringOrNull(key: String): String? =
    optString(key).takeIf { it.isNotBlank() && it != "null" }

private fun isStickerOnlyMessage(value: String): Boolean {
    val text = value.trim()
    if (text.isEmpty()) return false
    var index = 0
    var hasEmojiSymbol = false
    while (index < text.length) {
        val codePoint = Character.codePointAt(text, index)
        val type = Character.getType(codePoint)
        if (Character.isLetterOrDigit(codePoint)) return false
        when (type) {
            Character.OTHER_SYMBOL.toInt(), Character.MODIFIER_SYMBOL.toInt() -> hasEmojiSymbol = true
            Character.NON_SPACING_MARK.toInt(), Character.COMBINING_SPACING_MARK.toInt(),
            Character.ENCLOSING_MARK.toInt(), Character.FORMAT.toInt(), Character.SURROGATE.toInt() -> Unit
            else -> if (!Character.isWhitespace(codePoint)) return false
        }
        index += Character.charCount(codePoint)
    }
    return hasEmojiSymbol
}

private class NativeInboxRepository(private val session: NativeSession) {
    private fun q(value: String) = Uri.encode(value)

    private fun profile(row: JSONObject) = InboxProfile(
        id = row.optString("user_id"),
        name = row.stringOrNull("full_name") ?: row.stringOrNull("username") ?: "New Star User",
        username = row.stringOrNull("username").orEmpty(),
        avatar = row.stringOrNull("avatar_url").orEmpty(),
        isPrivate = row.optBoolean("is_private")
    )

    private suspend fun profiles(ids: List<String>): Map<String, InboxProfile> {
        if (ids.isEmpty()) return emptyMap()
        val unique = ids.distinct()
        val filter = unique.joinToString(",") { it }
        val rows = NativeSupabase.get(
            "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url,is_private&user_id=in.($filter)",
            session
        )
        return rows.objects().map(::profile).associateBy { it.id }
    }

    suspend fun loadProfile(userId: String): InboxProfile? {
        val rows = NativeSupabase.get(
            "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url,is_private&user_id=eq.${q(userId)}",
            session
        )
        return rows.optJSONObject(0)?.let(::profile)
    }

    private fun message(row: JSONObject) = InboxMessage(
        id = row.optString("id"),
        conversationId = row.optString("conversation_id"),
        senderId = row.optString("sender_id"),
        recipientId = row.optString("recipient_id"),
        body = row.optString("body"),
        mediaPath = row.stringOrNull("media_url"),
        createdAt = row.optString("created_at"),
        readAt = row.stringOrNull("read_at")
    )

    suspend fun loadThreads(): List<InboxThread> {
        val rows = NativeSupabase.get(
            "/rest/v1/messages?select=id,conversation_id,sender_id,recipient_id,body,media_url,created_at,read_at" +
                "&or=(sender_id.eq.${q(session.userId)},recipient_id.eq.${q(session.userId)})" +
                "&order=created_at.desc&limit=250",
            session
        ).objects().map(::message)
        val latestByPeer = LinkedHashMap<String, InboxMessage>()
        rows.forEach { row ->
            val peerId = if (row.senderId == session.userId) row.recipientId else row.senderId
            if (peerId != session.userId && !latestByPeer.containsKey(peerId)) latestByPeer[peerId] = row
        }
        val profileMap = profiles(latestByPeer.keys.toList())
        return latestByPeer.mapNotNull { (peerId, latest) ->
            profileMap[peerId]?.let { InboxThread(it, latest) }
        }
    }

    suspend fun loadMessages(conversationId: String): List<InboxMessage> {
        val rows = NativeSupabase.get(
            "/rest/v1/messages?select=id,conversation_id,sender_id,recipient_id,body,media_url,created_at,read_at" +
                "&conversation_id=eq.${q(conversationId)}&order=created_at.asc&limit=300",
            session
        )
        return rows.objects().map(::message)
    }

    suspend fun findOrCreateConversation(peerId: String): String {
        require(peerId.isNotBlank() && peerId != session.userId) { "आप खुद को Message नहीं भेज सकते।" }
        val filter = "and(sender_id.eq.${session.userId},recipient_id.eq.$peerId),and(sender_id.eq.$peerId,recipient_id.eq.${session.userId})"
        val rows = NativeSupabase.get(
            "/rest/v1/messages?select=conversation_id,created_at&or=(${q(filter)})&order=created_at.desc&limit=1",
            session
        )
        rows.optJSONObject(0)?.stringOrNull("conversation_id")?.let { return it }
        val pair = listOf(session.userId, peerId).sorted().joinToString(":")
        val digest = MessageDigest.getInstance("SHA-256").digest("new-star-dm:$pair".toByteArray(Charsets.UTF_8))
        val hex = digest.take(16).joinToString("") { "%02x".format(it) }
        return hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-5" +
            hex.substring(13, 16) + "-a" + hex.substring(17, 20) + "-" + hex.substring(20, 32)
    }

    suspend fun sendText(peerId: String, conversationId: String, body: String) {
        val clean = body.trim()
        require(clean.isNotEmpty() && clean.length <= 2000) { "Message 1 से 2000 अक्षर का होना चाहिए।" }
        NativeSupabase.post(
            "/rest/v1/messages",
            JSONObject().put("conversation_id", conversationId)
                .put("sender_id", session.userId).put("recipient_id", peerId).put("body", clean),
            session
        )
    }

    suspend fun sendAttachment(peerId: String, conversationId: String, displayName: String, bytes: ByteArray, mime: String) {
        require(bytes.size in 1..NativeInboxAttachmentPolicy.MAX_BYTES) {
            "Attachment 20 MB से छोटी होनी चाहिए।"
        }
        val normalizedMime = NativeInboxAttachmentPolicy.normalizeMimeType(mime)
        val extension = NativeInboxAttachmentPolicy.extensionForMimeType(normalizedMime)
        val path = "${session.userId}/${System.currentTimeMillis()}_${java.util.UUID.randomUUID()}.$extension"
        val storedPath = NativeSupabase.uploadPrivateObject("message-media", path, bytes, normalizedMime, session)
        NativeSupabase.post(
            "/rest/v1/messages",
            JSONObject().put("conversation_id", conversationId)
                .put("sender_id", session.userId).put("recipient_id", peerId)
                .put("body", "").put("media_url", storedPath),
            session
        )
    }

    suspend fun signedMediaUrl(path: String): String =
        NativeSupabase.createSignedObjectUrl("message-media", path, session)

    suspend fun deleteMessage(messageId: String) {
        require(messageId.isNotBlank()) { "Message ID उपलब्ध नहीं है।" }
        NativeSupabase.delete(
            "/rest/v1/messages?id=eq.${q(messageId)}&sender_id=eq.${q(session.userId)}",
            session
        )
    }

    suspend fun markRead(conversationId: String) {
        NativeSupabase.patch(
            "/rest/v1/messages?conversation_id=eq.${q(conversationId)}" +
                "&recipient_id=eq.${q(session.userId)}&read_at=is.null",
            JSONObject().put("read_at", java.time.Instant.now().toString()),
            session
        )
    }

    suspend fun loadRelations(followers: Boolean): List<InboxProfile> {
        val field = if (followers) "following_id" else "follower_id"
        val peerField = if (followers) "follower_id" else "following_id"
        val rows = NativeSupabase.get(
            "/rest/v1/followers?select=follower_id,following_id,created_at&$field=eq.${q(session.userId)}" +
                "&order=created_at.desc&limit=200",
            session
        ).objects()
        val ids = rows.map { it.optString(peerField) }.filter { it.isNotBlank() }
        val map = profiles(ids)
        return ids.mapNotNull { map[it] }
    }

    suspend fun loadFollowRequests(): List<InboxFollowRequest> {
        val rows = NativeSupabase.get(
            "/rest/v1/follow_requests?select=id,requester_id,created_at,status" +
                "&target_user_id=eq.${q(session.userId)}&status=eq.pending&order=created_at.desc&limit=100",
            session
        ).objects()
        val ids = rows.map { it.optString("requester_id") }
        val map = profiles(ids)
        return rows.mapNotNull { row ->
            val id = row.optString("id")
            val requesterId = row.optString("requester_id")
            map[requesterId]?.let { InboxFollowRequest(id, requesterId, it) }
        }
    }

    suspend fun respondToFollowRequest(requestId: String, requesterId: String, accept: Boolean) {
        val status = if (accept) "accepted" else "rejected"
        NativeSupabase.patch(
            "/rest/v1/follow_requests?id=eq.${q(requestId)}" +
                "&target_user_id=eq.${q(session.userId)}&status=eq.pending",
            JSONObject().put("status", status),
            session
        )
        if (accept) {
            NativeSupabase.upsert(
                "/rest/v1/followers",
                JSONObject().put("follower_id", requesterId).put("following_id", session.userId),
                session,
                ignoreDuplicates = true
            )
        }
    }

    suspend fun unfollow(peerId: String) {
        NativeSupabase.delete(
            "/rest/v1/followers?follower_id=eq.${q(session.userId)}&following_id=eq.${q(peerId)}",
            session
        )
    }
}

internal class NativeInboxViewModel(private val session: NativeSession) : ViewModel() {
    private val repository = NativeInboxRepository(session)
    var threads by mutableStateOf<List<InboxThread>>(emptyList())
        private set
    var followers by mutableStateOf<List<InboxProfile>>(emptyList())
        private set
    var following by mutableStateOf<List<InboxProfile>>(emptyList())
        private set
    var requests by mutableStateOf<List<InboxFollowRequest>>(emptyList())
        private set
    var messages by mutableStateOf<List<InboxMessage>>(emptyList())
        private set
    var activePeer by mutableStateOf<InboxProfile?>(null)
        private set
    var selfProfile by mutableStateOf<InboxProfile?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var sending by mutableStateOf(false)
        private set
    var error by mutableStateOf("")
        private set
    var status by mutableStateOf("Connecting to Inbox…")
        private set
    private val realtime = NativeRealtimeMessages(
        session.accessToken, session.userId,
        onChange = { viewModelScope.launch { refreshCurrent() } },
        onStatus = { value -> status = value }
    )

    init {
        realtime.connect()
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            loading = true
            error = ""
            try {
                selfProfile = repository.loadProfile(session.userId) ?: selfProfile
                threads = repository.loadThreads()
                followers = repository.loadRelations(true)
                following = repository.loadRelations(false)
                requests = repository.loadFollowRequests()
                status = "Inbox updated"
            } catch (e: Exception) {
                error = e.message ?: "Inbox लोड नहीं हुआ।"
            } finally {
                loading = false
            }
        }
    }

    private suspend fun refreshCurrent() {
        try {
            threads = repository.loadThreads()
            followers = repository.loadRelations(true)
            following = repository.loadRelations(false)
            requests = repository.loadFollowRequests()
            val peer = activePeer
            if (peer != null) {
                val conversation = repository.findOrCreateConversation(peer.id)
                messages = repository.loadMessages(conversation)
                repository.markRead(conversation)
            }
        } catch (e: Exception) {
            error = e.message ?: "Inbox refresh नहीं हुआ।"
        }
    }

    fun openConversation(peer: InboxProfile) {
        if (peer.id == "") return
        viewModelScope.launch {
            loading = true
            error = ""
            try {
                require(!peer.isPrivate) {
                    "यह Creator Account Private है। Private Account पर Direct Message नहीं भेज सकते।"
                }
                activePeer = peer
                val conversation = repository.findOrCreateConversation(peer.id)
                messages = repository.loadMessages(conversation)
                repository.markRead(conversation)
                threads = repository.loadThreads()
            } catch (e: Exception) {
                error = e.message ?: "Conversation नहीं खुली।"
            } finally {
                loading = false
            }
        }
    }

    fun openTarget(targetId: String) {
        if (targetId.isBlank() || targetId == sessionUserId()) return
        viewModelScope.launch {
            try {
                val rows = NativeSupabase.get(
                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url,is_private&user_id=eq.${Uri.encode(targetId)}",
                    session
                )
                val row = rows.optJSONObject(0) ?: throw IllegalStateException("यह Creator उपलब्ध नहीं है।")
                val peer = InboxProfile(
                    row.optString("user_id"),
                    row.stringOrNull("full_name") ?: row.stringOrNull("username") ?: "New Star User",
                    row.stringOrNull("username").orEmpty(),
                    row.stringOrNull("avatar_url").orEmpty(),
                    row.optBoolean("is_private")
                )
                openConversation(peer)
            } catch (e: Exception) {
                error = e.message ?: "Creator नहीं मिला।"
            }
        }
    }

    private fun sessionUserId() = session.userId

    fun closeConversation() {
        activePeer = null
        messages = emptyList()
    }

    fun sendText(body: String, onComplete: (Boolean) -> Unit = {}) {
        val peer = activePeer ?: return
        viewModelScope.launch {
            sending = true
            error = ""
            try {
                val conversation = repository.findOrCreateConversation(peer.id)
                repository.sendText(peer.id, conversation, body)
                messages = repository.loadMessages(conversation)
                threads = repository.loadThreads()
                onComplete(true)
            } catch (e: Exception) {
                error = e.message ?: "Message नहीं भेजा गया।"
                onComplete(false)
            } finally {
                sending = false
            }
        }
    }

    fun sendAttachment(name: String, bytes: ByteArray, mime: String, onComplete: (Boolean) -> Unit = {}) {
        val peer = activePeer ?: return
        viewModelScope.launch {
            sending = true
            error = ""
            try {
                val conversation = repository.findOrCreateConversation(peer.id)
                repository.sendAttachment(peer.id, conversation, name, bytes, mime)
                messages = repository.loadMessages(conversation)
                threads = repository.loadThreads()
                onComplete(true)
            } catch (e: Exception) {
                error = e.message ?: "Attachment नहीं भेजा गया।"
                onComplete(false)
            } finally {
                sending = false
            }
        }
    }

    suspend fun signedMediaUrl(path: String): String = repository.signedMediaUrl(path)

    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            sending = true
            error = ""
            try {
                repository.deleteMessage(messageId)
                val peer = activePeer ?: return@launch
                val conversation = repository.findOrCreateConversation(peer.id)
                messages = repository.loadMessages(conversation)
                threads = repository.loadThreads()
            } catch (e: Exception) {
                error = e.message ?: "Message delete नहीं हुआ।"
            } finally {
                sending = false
            }
        }
    }

    fun respond(request: InboxFollowRequest, accept: Boolean) {
        viewModelScope.launch {
            error = ""
            try {
                repository.respondToFollowRequest(request.id, request.requesterId, accept)
                requests = repository.loadFollowRequests()
                followers = repository.loadRelations(true)
            } catch (e: Exception) {
                error = e.message ?: "Follow request update नहीं हुआ।"
            }
        }
    }

    fun unfollow(profile: InboxProfile) {
        viewModelScope.launch {
            try {
                repository.unfollow(profile.id)
                following = repository.loadRelations(false)
            } catch (e: Exception) {
                error = e.message ?: "Unfollow नहीं हुआ।"
            }
        }
    }

    fun close() {
        realtime.close()
        viewModelScope.cancel()
    }

    override fun onCleared() {
        realtime.close()
        super.onCleared()
    }
}

@Composable
fun NativeInboxScreen(
    session: NativeSession,
    targetCreatorId: String?,
    targetRequestId: Int = 0,
    onOpenCreator: (String) -> Unit = {}
) {
    val vm = remember(session.userId) { NativeInboxViewModel(session) }
    var tab by remember { mutableStateOf("Chat") }
    val inboxListState = rememberLazyListState()
    var draft by remember { mutableStateOf("") }
    var pendingAttachmentName by remember { mutableStateOf<String?>(null) }
    var pendingAttachmentBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingAttachmentMime by remember { mutableStateOf<String?>(null) }
    var mediaLoading by remember { mutableStateOf(false) }
    var voiceStatus by remember { mutableStateOf("") }
    var finishVoiceRecording by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingCameraAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showCameraPermissionSettings by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            mediaLoading = true
            try {
                val mime = NativeInboxAttachmentPolicy.normalizeMimeType(context.contentResolver.getType(uri))
                val name = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (cursor.moveToFirst() && index >= 0) cursor.getString(index) else "attachment"
                } ?: "attachment"
                val safeName = NativeInboxAttachmentPolicy.safeDisplayName(name, mime)
                val bytes = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        NativeInboxAttachmentPolicy.readBounded(input)
                    } ?: throw IllegalStateException("Attachment पढ़ी नहीं जा सकी।")
                }
                pendingAttachmentName = safeName
                pendingAttachmentBytes = bytes
                pendingAttachmentMime = mime
                android.widget.Toast.makeText(context, "Attachment तैयार है। भेजने के लिए arrow दबाएँ।", android.widget.Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, e.message ?: "Attachment upload असफल।", android.widget.Toast.LENGTH_LONG).show()
            } finally {
                mediaLoading = false
            }
        }
    }

    val cameraPhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) scope.launch {
            mediaLoading = true
            try {
                val output = java.io.ByteArrayOutputStream()
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, output)
                pendingAttachmentName = "camera-photo.jpg"
                pendingAttachmentBytes = output.toByteArray()
                pendingAttachmentMime = "image/jpeg"
                android.widget.Toast.makeText(context, "Photo तैयार है। भेजने के लिए arrow दबाएँ।", android.widget.Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, e.message ?: "Photo भेजी नहीं गई।", android.widget.Toast.LENGTH_LONG).show()
            } finally { mediaLoading = false }
        }
    }
    val cameraVideo = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == android.app.Activity.RESULT_OK && uri != null) scope.launch {
            mediaLoading = true
            try {
                val mime = NativeInboxAttachmentPolicy.normalizeMimeType(context.contentResolver.getType(uri) ?: "video/mp4")
                val bytes = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { NativeInboxAttachmentPolicy.readBounded(it) }
                        ?: throw IllegalStateException("Camera video पढ़ी नहीं जा सकी।")
                }
                pendingAttachmentName = "camera-video.mp4"
                pendingAttachmentBytes = bytes
                pendingAttachmentMime = mime
                android.widget.Toast.makeText(context, "Video तैयार है। भेजने के लिए arrow दबाएँ।", android.widget.Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, e.message ?: "Video भेजा नहीं गया।", android.widget.Toast.LENGTH_LONG).show()
            } finally { mediaLoading = false }
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingCameraAction
        pendingCameraAction = null
        if (granted) action?.invoke()
        else {
            showCameraPermissionSettings = true
            android.widget.Toast.makeText(
                context,
                "Inbox camera चलाने के लिए Camera permission Allow करें।",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }
    fun launchWithCameraPermission(action: () -> Unit) {
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.CAMERA
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            action()
        } else {
            pendingCameraAction = action
            cameraPermission.launch(android.Manifest.permission.CAMERA)
        }
    }
    var showAttachmentMenu by remember { mutableStateOf(false) }


    LaunchedEffect(targetCreatorId, targetRequestId) {
        if (!targetCreatorId.isNullOrBlank()) {
            tab = "Chat"
            vm.openTarget(targetCreatorId)
        }
    }
    DisposableEffect(vm) { onDispose { vm.close() } }

    LaunchedEffect(inboxListState, tab) {
        var previousTop = false
        var previousBottom = false
        var lastAutoRefresh = 0L
        androidx.compose.runtime.snapshotFlow {
            val info = inboxListState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            Triple(inboxListState.isScrollInProgress, inboxListState.firstVisibleItemIndex == 0, info.totalItemsCount > 0 && lastVisible == info.totalItemsCount - 1)
        }.collect { (scrolling, atTop, atBottom) ->
            if (scrolling) {
                val reachedEdge = (atTop && !previousTop) || (atBottom && !previousBottom)
                val now = android.os.SystemClock.elapsedRealtime()
                if (reachedEdge && !vm.loading && now - lastAutoRefresh > 5000L) {
                    lastAutoRefresh = now
                    vm.refresh()
                }
            }
            previousTop = atTop
            previousBottom = atBottom
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 2.dp)) {
        if (vm.activePeer == null && vm.error.isNotBlank()) {
            Text(vm.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (vm.activePeer == null) {
            ScrollableTabRow(
                selectedTabIndex = listOf("Chat", "Followers", "Following", "Request").indexOf(tab),
                containerColor = Color.Transparent,
                edgePadding = 0.dp,
                indicator = {},
                divider = {}
            ) {
                listOf("Chat", "Followers", "Following", "Request").forEach { name ->
                    Tab(selected = tab == name, onClick = { tab = name }, text = {
                        val count = when (name) {
                            "Followers" -> vm.followers.size
                            "Following" -> vm.following.size
                            "Request" -> vm.requests.size
                            else -> 0
                        }
                        Text(if (count > 0) "$name ($count)" else name)
                    })
                }
            }
            if (vm.loading && vm.threads.isEmpty() && vm.followers.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else when (tab) {
                "Chat" -> {
                    if (vm.threads.isEmpty()) EmptyInbox("अभी कोई बातचीत नहीं है। किसी Creator की Profile से Message शुरू करें।")
                    else LazyColumn(state = inboxListState, modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                        items(vm.threads, key = { it.peer.id }) { thread ->
                            InboxProfileRow(thread.peer, thread.latest.body.ifBlank { "Media message" },
                                onClick = { vm.openConversation(thread.peer); tab = "Chat" })
                        }
                    }
                }
                "Followers" -> RelationList(vm.followers, false, {}, onOpenCreator, inboxListState)
                "Following" -> RelationList(vm.following, true, vm::unfollow, onOpenCreator, inboxListState)
                else -> {
                    if (vm.requests.isEmpty()) EmptyInbox("अभी कोई Follow Request नहीं है।")
                    else LazyColumn(state = inboxListState, modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                        items(vm.requests, key = { it.id }) { request ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                InboxAvatar(request.profile)
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(request.profile.name, fontWeight = FontWeight.SemiBold)
                                    Text("आपको Follow करना चाहते हैं", style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { vm.respond(request, true) }) { Text("Accept") }
                                TextButton(onClick = { vm.respond(request, false) }) { Text("Decline") }
                            }
                        }
                    }
                }
            }
        } else {
            val peer = vm.activePeer!!
            val selfProfile = vm.selfProfile ?: remember(session.userId) {
                InboxProfile(session.userId, "You", "", "")
            }
            Row(
                Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                InboxAvatar(peer)
                Text(peer.name, modifier = Modifier.padding(start = 10.dp),
                    fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth()
                    .shadow(9.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.background)))
                    .padding(horizontal = 8.dp),
                reverseLayout = false,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
            ) {
                items(vm.messages, key = { it.id }) { message ->
                    val mine = message.senderId == session.userId
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                    ) {
                        if (!mine) InboxAvatar(peer)
                        Column(
                            Modifier.weight(1f).padding(horizontal = 8.dp),
                            horizontalAlignment = if (mine) Alignment.End else Alignment.Start
                        ) {
                        val mediaFileName = message.mediaPath?.substringAfterLast('/')?.lowercase().orEmpty()
                        val photoMessage = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".heic", ".heif")
                            .any(mediaFileName::endsWith)
                        val stickerMessage = message.mediaPath.isNullOrBlank() && isStickerOnlyMessage(message.body)
                        var menuExpanded by remember(message.id) { mutableStateOf(false) }
                        var liked by remember(message.id) { mutableStateOf(false) }
                        var signedMedia by remember(message.mediaPath) { mutableStateOf("") }
                        val mediaNameForActions = message.mediaPath?.substringAfterLast('/')?.lowercase().orEmpty()
                        val mediaMimeForActions = when {
                            listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".heic", ".heif").any(mediaNameForActions::endsWith) -> "image/*"
                            listOf(".mp4", ".mov", ".webm").any(mediaNameForActions::endsWith) -> "video/*"
                            listOf(".m4a", ".mp3", ".aac", ".wav").any(mediaNameForActions::endsWith) -> "audio/*"
                            mediaNameForActions.endsWith(".pdf") -> "application/pdf"
                            else -> "*/*"
                        }
                        val sharedLink = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)
                            .find(message.body)?.value?.trimEnd('.', ',', ')', ']', '!')
                        LaunchedEffect(message.mediaPath) {
                            if (!message.mediaPath.isNullOrBlank()) {
                                runCatching { signedMedia = vm.signedMediaUrl(message.mediaPath) }
                            }
                        }
                        Surface(
                            color = if (photoMessage || stickerMessage) androidx.compose.ui.graphics.Color.Transparent
                                else if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = if (photoMessage || stickerMessage) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp),
                            modifier = Modifier.widthIn(max = 300.dp)
                        ) {
                            Column(Modifier.padding(if (photoMessage || stickerMessage) 0.dp else 8.dp)) {
                                if (message.mediaPath.isNullOrBlank() && message.body.isNotBlank()) {
                                    Text(
                                        message.body,
                                        fontSize = if (stickerMessage) 44.sp else MaterialTheme.typography.bodyLarge.fontSize
                                    )
                                }

                                if (!sharedLink.isNullOrBlank()) {
                                    TextButton(onClick = {
                                        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(sharedLink))) }
                                    }) { Text("Open shared link") }
                                }
                                if (!message.mediaPath.isNullOrBlank()) {
                                    val signed = signedMedia
                                    if (signed.isNotBlank()) {
                                        val mediaName = message.mediaPath.substringAfterLast('/').lowercase()
                                        val isImage = mediaName.endsWith(".jpg") || mediaName.endsWith(".jpeg") ||
                                            mediaName.endsWith(".png") || mediaName.endsWith(".webp") ||
                                            mediaName.endsWith(".gif") || mediaName.endsWith(".heic") || mediaName.endsWith(".heif")
                                        val mediaMime = when {
                                            isImage -> "image/*"
                                            mediaName.endsWith(".mp4") || mediaName.endsWith(".mov") || mediaName.endsWith(".webm") -> "video/*"
                                            mediaName.endsWith(".m4a") || mediaName.endsWith(".mp3") || mediaName.endsWith(".aac") || mediaName.endsWith(".wav") -> "audio/*"
                                            mediaName.endsWith(".pdf") -> "application/pdf"
                                            else -> "*/*"
                                        }
                                        when {
                                            isImage -> {
                                                AsyncImage(
                                                    model = signed,
                                                    contentDescription = "Shared photo",
                                                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                                                        .clip(RoundedCornerShape(10.dp)).clickable {
                                                            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(Uri.parse(signed), mediaMime)) }
                                                        }
                                                )
                                            }
                                            mediaMime == "audio/*" -> InboxAudioPlayer(signedUrl = signed)
                                            mediaMime == "video/*" -> InboxVideoPlayer(signedUrl = signed)
                                            else -> TextButton(onClick = {
                                                try {
                                                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW)
                                                        .setDataAndType(Uri.parse(signed), mediaMime)
                                                        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                                } catch (_: Exception) { }
                                            }) { Text("Open attachment") }
                                        }
                                    } else Text("Secure attachment", style = MaterialTheme.typography.labelSmall)
                                }
                                Text(
                                    try { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date.from(java.time.Instant.parse(message.createdAt))) }
                                    catch (_: Exception) { "" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { liked = !liked },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) { Text(if (liked) "♥" else "♡", color = if (liked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
                            Box {
                                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) { Text("⋮") }
                                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Copy") },
                                        onClick = {
                                            menuExpanded = false
                                            val copyText = when {
                                                !sharedLink.isNullOrBlank() -> sharedLink
                                                message.mediaPath.isNullOrBlank() -> message.body
                                                else -> signedMedia
                                            }
                                            if (copyText.isNotBlank()) {
                                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("New Star message", copyText))
                                            }
                                        }
                                    )
                                    if (!message.mediaPath.isNullOrBlank()) {
                                        DropdownMenuItem(
                                            text = { Text("Download") },
                                            enabled = signedMedia.isNotBlank(),
                                            onClick = {
                                                menuExpanded = false
                                                runCatching {
                                                    val request = android.app.DownloadManager.Request(Uri.parse(signedMedia))
                                                        .setTitle(message.mediaPath.substringAfterLast('/'))
                                                        .setDescription("Downloading from New Star")
                                                        .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                                        .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, message.mediaPath.substringAfterLast('/'))
                                                    (context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as android.app.DownloadManager).enqueue(request)
                                                }.onFailure { android.widget.Toast.makeText(context, "Download शुरू नहीं हुआ।", android.widget.Toast.LENGTH_SHORT).show() }
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Share") },
                                        enabled = !message.mediaPath.isNullOrBlank() && signedMedia.isNotBlank() || !sharedLink.isNullOrBlank() || message.body.isNotBlank(),
                                        onClick = {
                                            menuExpanded = false
                                            val shareText = when {
                                                !message.mediaPath.isNullOrBlank() -> signedMedia
                                                !sharedLink.isNullOrBlank() -> sharedLink
                                                else -> message.body
                                            }
                                            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                            }
                                            runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Share with")) }
                                        }
                                    )
                                    if (mine) {
                                        DropdownMenuItem(
                                            text = { Text("Delete") },
                                            enabled = !vm.sending,
                                            onClick = { menuExpanded = false; vm.deleteMessage(message.id) }
                                        )
                                    }
                                }
                            }
                            if (mine && message.readAt != null) Text("Seen", style = MaterialTheme.typography.labelSmall)
                        }
                        }
                        if (mine) InboxAvatar(selfProfile)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(2000) },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(if (pendingAttachmentBytes != null) "Attachment तैयार है" else "Message…") },
                        maxLines = 4,
                        enabled = !vm.sending && pendingAttachmentBytes == null,
                        leadingIcon = {
                            Box {
                                IconButton(
                                    onClick = { showAttachmentMenu = true },
                                    enabled = !vm.sending && !mediaLoading && pendingAttachmentBytes == null
                                ) { Text("＋") }
                                DropdownMenu(expanded = showAttachmentMenu, onDismissRequest = { showAttachmentMenu = false }) {
                                    DropdownMenuItem(text = { Text("Gallery · Photo / Video") }, onClick = {
                                        showAttachmentMenu = false
                                        picker.launch(arrayOf("image/*", "video/*", "audio/*", "application/pdf"))
                                    })
                                    DropdownMenuItem(text = { Text("Camera · Take photo") }, onClick = {
                                        showAttachmentMenu = false
                                        launchWithCameraPermission {
                                            runCatching { cameraPhoto.launch(null) }.onFailure {
                                                android.widget.Toast.makeText(context, "Camera उपलब्ध नहीं है: ${it.message ?: "इसे खोल नहीं सके"}", android.widget.Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    })
                                    DropdownMenuItem(text = { Text("Camera · Record video") }, onClick = {
                                        showAttachmentMenu = false
                                        val intent = android.content.Intent(android.provider.MediaStore.ACTION_VIDEO_CAPTURE)
                                        launchWithCameraPermission {
                                            if (intent.resolveActivity(context.packageManager) == null) {
                                                android.widget.Toast.makeText(context, "इस फोन में compatible video camera app नहीं मिली।", android.widget.Toast.LENGTH_LONG).show()
                                            } else runCatching { cameraVideo.launch(intent) }.onFailure {
                                                android.widget.Toast.makeText(context, "Video camera नहीं खुला: ${it.message ?: "अनजान त्रुटि"}", android.widget.Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    })
                                }
                            }
                        },
                        colors = newStarTextFieldColors()
                    )
                    if (draft.isBlank() && pendingAttachmentBytes == null) {
                        NativeInboxVoiceMessageButton(
                            enabled = !vm.sending && !mediaLoading,
                            onStatusChanged = { voiceStatus = it },
                            onSendActionReady = { action -> finishVoiceRecording = action },
                            onRecorded = { name, bytes, mime ->
                                voiceStatus = "Voice भेजी जा रही है…"
                                vm.sendAttachment(name, bytes, mime) { success ->
                                    if (success) voiceStatus = "Voice भेज दी गई।"
                                }
                            }
                        )
                    }
                    IconButton(
                        onClick = {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            val finishRecording = finishVoiceRecording
                            val attachment = pendingAttachmentBytes
                            if (finishRecording != null) {
                                finishRecording.invoke()
                            } else if (attachment != null) {
                                vm.sendAttachment(
                                    pendingAttachmentName ?: "attachment",
                                    attachment,
                                    pendingAttachmentMime ?: "application/octet-stream"
                                ) { success ->
                                    if (success) {
                                        pendingAttachmentName = null
                                        pendingAttachmentBytes = null
                                        pendingAttachmentMime = null
                                        voiceStatus = ""
                                    }
                                }
                            } else {
                                val text = draft
                                if (text.isNotBlank()) {
                                    vm.sendText(text) { success ->
                                        if (success) draft = ""
                                    }
                                }
                            }
                        },
                        enabled = !vm.sending && !mediaLoading &&
                            (draft.isNotBlank() || pendingAttachmentBytes != null || finishVoiceRecording != null),
                        modifier = Modifier.size(48.dp)
                    ) { Text("➤", style = MaterialTheme.typography.titleLarge) }
                }
                if (voiceStatus.isNotBlank()) {
                    Text(
                        voiceStatus,
                        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (voiceStatus.startsWith("●")) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (vm.error.isNotBlank()) {
                    Text(
                        vm.error,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (mediaLoading || vm.sending) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    if (showCameraPermissionSettings) {
        AlertDialog(
            onDismissRequest = { showCameraPermissionSettings = false },
            title = { Text("Camera permission") },
            text = { Text("Inbox में फोटो खींचने और वीडियो रिकॉर्ड करने के लिए New Star को Camera permission दें। अगर permission पहले मना की है, तो App Settings में इसे Allow करें।") },
            confirmButton = {
                TextButton(onClick = {
                    showCameraPermissionSettings = false
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", context.packageName, null)
                            )
                        )
                    }
                }) { Text("Open Settings") }
            },
            dismissButton = {
                TextButton(onClick = { showCameraPermissionSettings = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EmptyInbox(message: String) {
    Box(Modifier.fillMaxWidth().heightIn(min = 180.dp), contentAlignment = Alignment.Center) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InboxAvatar(profile: InboxProfile) {
    if (profile.avatar.isNotBlank()) {
        AsyncImage(profile.avatar, contentDescription = profile.name,
            modifier = Modifier.size(44.dp).clip(CircleShape))
    } else {
        Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center) {
            Text(profile.name.take(1).uppercase(), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun InboxProfileRow(profile: InboxProfile, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        InboxAvatar(profile)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(profile.name, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            if (profile.username.isNotBlank()) Text("@${profile.username}", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun RelationList(
    profiles: List<InboxProfile>,
    canUnfollow: Boolean,
    onUnfollow: (InboxProfile) -> Unit,
    onOpenCreator: (String) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState
) {
    if (profiles.isEmpty()) {
        EmptyInbox(if (canUnfollow) "आप अभी किसी Creator को Follow नहीं करते।" else "अभी कोई Follower नहीं है।")
    } else LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
        items(profiles, key = { it.id }) { profile ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clickable { onOpenCreator(profile.id) }, verticalAlignment = Alignment.CenterVertically) {
                    InboxAvatar(profile)
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(profile.name, fontWeight = FontWeight.SemiBold)
                        Text(if (profile.username.isNotBlank()) "@${profile.username}" else "Creator",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (canUnfollow) TextButton(onClick = { onUnfollow(profile) }) { Text("Following") }
            }
        }
    }
}
