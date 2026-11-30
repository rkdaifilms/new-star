package com.newstar.live

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

internal fun shareNativeLiveRoom(context: Context, roomId: String, roomTitle: String) {
    if (roomId.isBlank()) return
    val safeTitle = roomTitle.ifBlank { "New Star LIVE" }.take(100)
    val roomLink = "https://new-star-delta.vercel.app/live.html?room_id=$roomId"
    val appLink = "com.newstar.live://live?room_id=$roomId"
    val text = "Join my New Star LIVE: $safeTitle\nRoom ID: $roomId\nOpen in New Star: $appLink\nWeb link: $roomLink"
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, safeTitle)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Share New Star LIVE"))
}

@Composable
internal fun NativeLiveShareButton(
    session: NativeSession,
    roomId: String,
    roomTitle: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    OutlinedButton(
        onClick = {
            scope.launch {
                runCatching {
                    NativeLiveRepository.recordDiscoveryEvent(roomId, "share", session)
                }
                shareNativeLiveRoom(context, roomId, roomTitle)
            }
        },
        enabled = roomId.isNotBlank(),
        modifier = modifier
    ) { Text("↗ Share LIVE") }
}

@Composable
internal fun NativeLiveBattlePanel(session: NativeSession, roomId: String, battleType: String, canCreate: Boolean = true) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var maxParticipants by remember(roomId) { mutableIntStateOf(4) }
    var battleId by remember(roomId) { mutableStateOf("") }
    var inviteBattleId by remember(roomId) { mutableStateOf("") }
    var battleStatus by remember(roomId) { mutableStateOf("idle") }
    var participantCount by remember(roomId) { mutableIntStateOf(0) }
    var participants by remember(roomId) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var remainingSeconds by remember(roomId) { mutableIntStateOf(0) }
    var winnerUserId by remember(roomId) { mutableStateOf("") }
    var battleTie by remember(roomId) { mutableStateOf(false) }
    var busy by remember(roomId) { mutableStateOf(false) }
    var notice by remember(roomId) { mutableStateOf("") }
    var flyingBattleHeart by remember(roomId) { mutableStateOf(false) }
    var battleHeartAnimationToken by remember(roomId) { mutableIntStateOf(0) }
    val battleHeartRise = remember(roomId) { Animatable(0f) }
    val battleHeartAlpha = remember(roomId) { Animatable(0f) }

    LaunchedEffect(battleHeartAnimationToken) {
        if (battleHeartAnimationToken > 0) {
            battleHeartRise.snapTo(0f)
            battleHeartAlpha.snapTo(1f)
            battleHeartRise.animateTo(-105f, animationSpec = tween(900))
            battleHeartAlpha.animateTo(0f, animationSpec = tween(250))
            flyingBattleHeart = false
        }
    }

    suspend fun refreshBattle() {
        if (battleId.isBlank()) return
        val status = NativeLiveRepository.getLiveBattleStatus(battleId, session)
        battleStatus = status.optString("status", "lobby")
        maxParticipants = status.optInt("max_participants", maxParticipants)
        val rows = status.optJSONArray("participants") ?: org.json.JSONArray()
        participants = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
        participantCount = participants.size
        remainingSeconds = status.optInt("remaining_seconds", 0).coerceAtLeast(0)
        winnerUserId = status.optString("winner_user_id").takeUnless { it == "null" }.orEmpty()
        battleTie = status.optBoolean("is_tie")
    }

    LaunchedEffect(battleId, session.userId, session.accessToken) {
        if (battleId.isNotBlank()) {
            while (true) {
                try { refreshBattle(); notice = "" }
                catch (failure: Exception) { notice = failure.message ?: "Battle refresh नहीं हुआ।" }
                delay(4_000)
            }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (battleType == "gaming") "Gaming LIVE · 4 Creator Battle" else "LIVE Room · 4 Creator Battle",
                style = MaterialTheme.typography.titleMedium)
            Text("2, 3 या 4 creators एक battle में। दूसरे creators को पहले LIVE guest seat में host approval लेना होगा.",
                style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2, 3, 4).forEach { size ->
                    androidx.compose.material3.FilterChip(
                        selected = maxParticipants == size,
                        onClick = { maxParticipants = size },
                        label = { Text("${size} Creators") },
                        enabled = battleId.isBlank()
                    )
                }
            }
            Button(
                enabled = canCreate && roomId.isNotBlank() && battleId.isBlank() && !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val created = NativeLiveRepository.createLiveBattle(roomId, battleType, maxParticipants, session)
                            battleId = created.optString("battle_id")
                            battleStatus = created.optString("status", "lobby")
                            participantCount = created.optInt("participant_count", 1)
                            inviteBattleId = battleId
                            notice = "Battle बन गई। Battle ID share करके admitted guests को invite करें।"
                        } catch (failure: Exception) {
                            notice = failure.message ?: "Battle create नहीं हुई।"
                        } finally { busy = false }
                    }
                }
            ) { Text(if (busy) "Please wait…" else "Create ${maxParticipants}-Creator Battle") }

            androidx.compose.material3.OutlinedTextField(
                value = inviteBattleId,
                onValueChange = { inviteBattleId = it.trim().take(80) },
                label = { Text("Battle ID से Join करें") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = battleId.isBlank() && !busy
            )
            OutlinedButton(
                enabled = inviteBattleId.isNotBlank() && battleId.isBlank() && !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val joined = NativeLiveRepository.joinLiveBattle(inviteBattleId, session)
                            battleId = joined.optString("battle_id", inviteBattleId)
                            battleStatus = joined.optString("status", "lobby")
                            participantCount = joined.optInt("participant_count")
                            notice = "Battle में आपकी seat confirm हो गई।"
                        } catch (failure: Exception) {
                            notice = failure.message ?: "Battle join नहीं हुई।"
                        } finally { busy = false }
                    }
                }
            ) { Text("Join Battle") }

            if (battleId.isNotBlank()) {
                Text("Battle ID: ${battleId}", style = MaterialTheme.typography.labelSmall)
                Text("Status: ${battleStatus} · ${participantCount} / ${maxParticipants} creators")
                if (battleStatus == "active") {
                    val minutes = remainingSeconds / 60
                    val seconds = remainingSeconds % 60
                    Text("Battle timer · " + "%d:%02d".format(minutes, seconds),
                        style = MaterialTheme.typography.titleMedium)
                }
                if (battleStatus == "completed") {
                    val winnerName = participants.firstOrNull {
                        it.optString("user_id") == winnerUserId
                    }?.optString("display_name", "Creator").orEmpty()
                    val resultText = when {
                        battleTie -> "Battle Draw · बराबर स्कोर"
                        winnerUserId.isNotBlank() -> "🏆 Winner · " + winnerName
                        else -> "Battle पूरी हुई"
                    }
                    Text(resultText, style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary)
                }
                participants.forEach { creator ->
                    val seat = creator.optInt("seat_number")
                    val displayName = creator.optString("display_name", "Creator")
                    val userId = creator.optString("user_id")
                    val score = creator.optLong("score_points", 0L)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Seat $seat: $displayName", style = MaterialTheme.typography.bodyMedium)
                            Text("Score · $score points", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            enabled = battleStatus == "active" && userId.isNotBlank() &&
                                userId != session.userId && !busy,
                            onClick = {
                                busy = true
                                scope.launch {
                                    try {
                                        NativeLiveRepository.likeLiveBattleCreator(
                                            battleId, userId, UUID.randomUUID().toString(), session
                                        )
                                        flyingBattleHeart = true
                                        battleHeartAnimationToken++
                                        refreshBattle()
                                    } catch (failure: Exception) {
                                        notice = failure.message ?: "Battle like दर्ज नहीं हुआ।"
                                    } finally { busy = false }
                                }
                            }
                        ) { Text("♥ Like +1") }
                    }
                }
                Text("हर मान्य Like = 1 free engagement point. Coin gifts battle score या winner को प्रभावित नहीं करते।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (canCreate && battleStatus == "active") {
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    NativeLiveRepository.finishLiveBattle(battleId, session)
                                    refreshBattle()
                                    notice = "Battle score lock हो गया। Winner result server से मिला।"
                                } catch (failure: Exception) {
                                    notice = failure.message ?: "Battle समाप्त नहीं हुई।"
                                } finally { busy = false }
                            }
                        }
                    ) { Text("Finish Battle · Declare Winner") }
                }
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "New Star LIVE Battle")
                            val battleKind = if (battleType == "gaming") "Gaming LIVE" else "LIVE Room"
                            putExtra(Intent.EXTRA_TEXT, "Join my New Star $battleKind battle.\nBattle ID: $battleId\nRoom ID: $roomId\nOpen New Star and enter this Battle ID after joining the guest seat.")
                        }
                        context.startActivity(Intent.createChooser(send, "Share New Star Battle"))
                    }
                ) { Text("↗ Share Battle Invite") }
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                NativeLiveRepository.leaveLiveBattle(battleId, session)
                                battleId = ""
                                inviteBattleId = ""
                                participants = emptyList()
                                participantCount = 0
                                battleStatus = "idle"
                                notice = "Battle छोड़ दी गई या host ने समाप्त कर दी।"
                            } catch (failure: Exception) {
                                notice = failure.message ?: "Battle से निकलना पूरा नहीं हुआ।"
                            } finally { busy = false }
                        }
                    }
                ) { Text("Leave / End Battle") }
            }
            if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
        if (flyingBattleHeart) {
            Text(
                "❤️",
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp)
                    .graphicsLayer {
                        translationY = battleHeartRise.value
                        alpha = battleHeartAlpha.value
                    },
                fontSize = 54.sp
            )
        }
        }
    }
}

@Composable
internal fun NativeLiveGiftPanel(session: NativeSession, roomId: String, roomType: String, onBuyCoins: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var enabled by remember(roomId) { mutableStateOf(false) }
    var commissionBps by remember(roomId) { mutableIntStateOf(-1) }
    var balance by remember(session.userId) { mutableIntStateOf(0) }
    var gifts by remember(roomId) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember(roomId) { mutableStateOf(true) }
    var busyGift by remember(roomId) { mutableStateOf("") }
    var notice by remember(roomId) { mutableStateOf("") }
    var error by remember(roomId) { mutableStateOf("") }
    var flyingGift by remember(roomId) { mutableStateOf("") }
    var giftAnimationToken by remember(roomId) { mutableIntStateOf(0) }
    val giftRise = remember(roomId) { Animatable(0f) }
    val giftAlpha = remember(roomId) { Animatable(0f) }

    LaunchedEffect(giftAnimationToken) {
        if (giftAnimationToken > 0) {
            giftRise.snapTo(0f)
            giftAlpha.snapTo(1f)
            giftRise.animateTo(-110f, animationSpec = tween(1000))
            giftAlpha.animateTo(0f, animationSpec = tween(250))
            flyingGift = ""
        }
    }

    suspend fun refresh() {
        try {
            val status = NativeLiveRepository.getLiveGiftStatus(roomId, session)
            enabled = status.optBoolean("enabled")
            commissionBps = status.optInt("commission_basis_points", -1)
            balance = NativeLiveRepository.getLiveGiftBalance(session)
            gifts = NativeLiveRepository.listLiveGifts(roomId, session)
            error = ""
        } catch (failure: Exception) {
            error = failure.message ?: "LIVE gifts अभी लोड नहीं हुए।"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(roomId, session.userId, session.accessToken) {
        try {
            val status = NativeLiveRepository.getLiveGiftStatus(roomId, session)
            enabled = status.optBoolean("enabled")
            commissionBps = status.optInt("commission_basis_points", -1)
            balance = NativeLiveRepository.getLiveGiftBalance(session)
            gifts = NativeLiveRepository.listLiveGifts(roomId, session)
            error = ""
        } catch (failure: Exception) {
            error = failure.message ?: "LIVE gifts अभी लोड नहीं हुए।"
        } finally {
            loading = false
        }
        while (true) {
            delay(10_000)
            try {
                val status = NativeLiveRepository.getLiveGiftStatus(roomId, session)
                enabled = status.optBoolean("enabled")
                commissionBps = status.optInt("commission_basis_points", -1)
                gifts = NativeLiveRepository.listLiveGifts(roomId, session)
                error = ""
            } catch (failure: Exception) {
                error = failure.message ?: "LIVE gifts अभी refresh नहीं हुए।"
            }
        }
    }

    Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (roomType == "gaming") "Gaming LIVE Gifts" else "LIVE Room Gifts",
                    style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { scope.launch { loading = true; refresh() } }, enabled = !loading) {
                    Text(if (loading) "Loading…" else "Refresh")
                }
            }
            Text("आपका coin balance: $balance", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(
                onClick = onBuyCoins,
                modifier = Modifier.fillMaxWidth()
            ) { Text("🪙 Open Creator Wallet · Buy Coins") }
            if (!enabled) {
                Text(
                    "Gift sending अभी बंद है। Platform commission और creator eligibility की server approval pending है। कोई coin नहीं कटेगा।",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                Text("Server-approved LIVE gift commission: $commissionBps basis points. हर gift की eligibility और coin balance server पर जाँची जाएगी。",
                    style = MaterialTheme.typography.bodySmall)
            }
            if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (balance < (NativeLiveRepository.LIVE_GIFT_PRICES.values.minOrNull() ?: 1)) {
                Button(onClick = onBuyCoins, modifier = Modifier.fillMaxWidth()) { Text("Buy Coins · Open Creator Wallet") }
            }
            NativeLiveRepository.LIVE_GIFT_PRICES.entries.forEach { (name, coins) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("$name · $coins coins", style = MaterialTheme.typography.bodyMedium)
                    if (balance < coins) {
                        OutlinedButton(onClick = onBuyCoins) { Text("Buy Coins") }
                    } else Button(
                        enabled = enabled && busyGift.isBlank() && balance >= coins,
                        onClick = {
                            busyGift = name
                            notice = ""
                            error = ""
                            scope.launch {
                                try {
                                    val result = NativeLiveRepository.sendLiveGift(
                                        roomId, name, coins, UUID.randomUUID().toString(), session
                                    )
                                    balance = result.optInt("remaining_coins", balance - coins)
                                    notice = "$name gift server ने स्वीकार किया।"
                                    flyingGift = when (name.lowercase()) {
                                        "rose" -> "🌹"; "coffee" -> "☕"; "heart" -> "💖"; "glasses" -> "🕶️"
                                        "car" -> "🚗"; "yacht" -> "🛥️"; "lion" -> "🦁"; "diamond" -> "💎"
                                        "crown" -> "👑"; "jet" -> "✈️"; "castle" -> "🏰"; "dragon" -> "🐉"
                                        "galaxy" -> "🌌"; "universe" -> "🌠"; else -> "🎁"
                                    }
                                    giftAnimationToken++
                                    refresh()
                                } catch (failure: Exception) {
                                    error = failure.message ?: "Gift नहीं भेजा गया।"
                                } finally { busyGift = "" }
                            }
                        }
                    ) { Text(if (busyGift == name) "Sending…" else "Send") }
                }
            }
            Text("Recent LIVE gifts", style = MaterialTheme.typography.titleSmall)
            if (gifts.isEmpty() && !loading) {
                Text("अभी इस LIVE में कोई gift नहीं आया।", style = MaterialTheme.typography.bodySmall)
            } else {
                gifts.take(5).forEach { gift ->
                    Text(
                        "${gift.optString("sender_name", "Viewer")} sent ${gift.optString("gift_name")} · ${gift.optInt("coins")} coins",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        if (flyingGift.isNotBlank()) {
            Text(
                flyingGift,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp)
                    .graphicsLayer { translationY = giftRise.value; alpha = giftAlpha.value },
                fontSize = 58.sp
            )
        }
        }
    }
}
