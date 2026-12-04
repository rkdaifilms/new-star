package com.newstar.live

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

private val nsLanguages = listOf(
    "hi" to "हिन्दी — Hindi", "ne" to "नेपाली — Nepali", "en" to "English",
    "zh" to "中文 — Chinese", "es" to "Español — Spanish", "fr" to "Français — French",
    "ar" to "العربية — Arabic", "ja" to "日本語 — Japanese", "de" to "Deutsch — German",
    "ru" to "Русский — Russian", "pt" to "Português — Portuguese", "it" to "Italiano — Italian",
    "ko" to "한국어 — Korean", "tr" to "Türkçe — Turkish", "bn" to "বাংলা — Bengali",
    "ur" to "اردو — Urdu", "id" to "Bahasa Indonesia", "vi" to "Tiếng Việt — Vietnamese",
    "th" to "ไทย — Thai", "fa" to "فارسی — Persian", "sw" to "Kiswahili — Swahili",
    "nl" to "Nederlands — Dutch", "pl" to "Polski — Polish", "uk" to "Українська — Ukrainian",
    "el" to "Ελληνικά — Greek"
)
private val nsThemes = listOf(
    "dark" to "01 · Midnight Dark", "light" to "02 · Clean Light", "ocean" to "03 · Ocean Blue",
    "forest" to "04 · Forest Green", "sunset" to "05 · Sunset Orange", "purple" to "06 · Royal Purple",
    "rose" to "07 · Rose Pink", "crimson" to "08 · Crimson Red", "gold" to "09 · Golden Hour",
    "teal" to "10 · Tropical Teal", "cyan" to "11 · Arctic Cyan", "indigo" to "12 · Deep Indigo",
    "lavender" to "13 · Lavender", "mint" to "14 · Fresh Mint", "emerald" to "15 · Emerald",
    "ruby" to "16 · Ruby", "amber" to "17 · Amber", "coral" to "18 · Coral",
    "slate" to "19 · Slate Grey", "coffee" to "20 · Coffee Brown", "plum" to "21 · Plum",
    "sakura" to "22 · Sakura", "neon" to "23 · Neon Night", "sand" to "24 · Desert Sand",
    "aurora" to "25 · Aurora",
    "ice" to "26 · Ice Blue",
    "berry" to "27 · Berry",
    "cobalt" to "28 · Cobalt",
    "jade" to "29 · Jade",
    "mango" to "30 · Mango",
    "orchid" to "31 · Orchid",
    "lagoon" to "32 · Lagoon",
    "copper" to "33 · Copper",
    "peacock" to "34 · Peacock",
    "cherry" to "35 · Cherry",
    "periwinkle" to "36 · Periwinkle",
    "olive" to "37 · Olive",
    "glacier" to "38 · Glacier",
    "magenta" to "39 · Magenta",
    "citrus" to "40 · Citrus",
    "steel" to "41 · Steel Blue",
    "wine" to "42 · Wine",
    "seafoam" to "43 · Seafoam",
    "tangerine" to "44 · Tangerine",
    "amethyst" to "45 · Amethyst",
    "petrol" to "46 · Petrol",
    "flamingo" to "47 · Flamingo",
    "denim" to "48 · Denim",
    "pistachio" to "49 · Pistachio",
    "cosmic" to "50 · Cosmic"
)

@Composable
fun NativeSettingsScreen(session: NativeSession, onBack: () -> Unit, onLogout: () -> Unit, onLogoutAll: () -> Unit, onOpenDeveloperReports: () -> Unit, onOpenHelpCenter: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val local = remember { context.getSharedPreferences("newstar_preferences", Context.MODE_PRIVATE) }
    var language by remember { mutableStateOf(local.getString("language", "hi") ?: "hi") }
    var theme by remember { mutableStateOf(local.getString("theme", "dark") ?: "dark") }
    var threeDColor by remember { mutableStateOf(local.getString("threeDColor", "none") ?: "none") }
    var textScale by remember { mutableStateOf(local.getString("textScale", "1") ?: "1") }
    var reduceMotion by remember { mutableStateOf(local.getBoolean("reducedMotion", false)) }
    var highContrast by remember { mutableStateOf(local.getBoolean("highContrast", false)) }
    var notifyFollow by remember { mutableStateOf(local.getBoolean("notifyFollow", true)) }
    var notifyLike by remember { mutableStateOf(local.getBoolean("notifyLike", true)) }
    var notifyComment by remember { mutableStateOf(local.getBoolean("notifyComment", true)) }
    var notifyMessage by remember { mutableStateOf(local.getBoolean("notifyMessage", true)) }
    var privateAccount by remember { mutableStateOf(false) }
    var newEmail by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var blockedAccounts by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var languageMenu by remember { mutableStateOf(false) }
    var themeMenu by remember { mutableStateOf(false) }
    var threeDMenu by remember { mutableStateOf(false) }
    var scaleMenu by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("स्थानीय सेटिंग तैयार हैं।") }
    var busy by remember { mutableStateOf(false) }
    var autoSyncJob by remember { mutableStateOf<Job?>(null) }


    fun currentPreferencesDocument(): JSONObject {
        val document = JSONObject()
            .put("language", language).put("theme", theme)
            .put("accessibility", JSONObject().put("textScale", textScale.toDouble())
                .put("reducedMotion", reduceMotion).put("highContrast", highContrast))
            .put("notifications", JSONObject().put("follows", notifyFollow).put("likes", notifyLike)
                .put("comments", notifyComment).put("messages", notifyMessage))
        local.getString("_updatedAt", null)?.let { document.put("_updatedAt", it) }
        return document
    }

    fun applySyncedPreferences(document: JSONObject) {
        NativePreferencesSync.validString(document, "language", NativePreferencesSync.languages)?.let { language = it }
        NativePreferencesSync.validString(document, "theme", NativePreferencesSync.themes)?.let { theme = it }
        document.optJSONObject("accessibility")?.let { values ->
            NativePreferencesSync.validTextScale(values)?.let { textScale = it }
            NativePreferencesSync.validBoolean(values, "reducedMotion")?.let { reduceMotion = it }
            NativePreferencesSync.validBoolean(values, "highContrast")?.let { highContrast = it }
        }
        document.optJSONObject("notifications")?.let { values ->
            NativePreferencesSync.validBoolean(values, "follows")?.let { notifyFollow = it }
            NativePreferencesSync.validBoolean(values, "likes")?.let { notifyLike = it }
            NativePreferencesSync.validBoolean(values, "comments")?.let { notifyComment = it }
            NativePreferencesSync.validBoolean(values, "messages")?.let { notifyMessage = it }
        }
        local.edit()
            .putString("language", language)
            .putString("theme", theme)
            .putString("textScale", textScale)
            .putBoolean("reducedMotion", reduceMotion)
            .putBoolean("highContrast", highContrast)
            .putBoolean("notifyFollow", notifyFollow)
            .putBoolean("notifyLike", notifyLike)
            .putBoolean("notifyComment", notifyComment)
            .putBoolean("notifyMessage", notifyMessage)
            .putString("_updatedAt", document.optString("_updatedAt").takeIf { it.isNotBlank() })
            .apply()
    }


    suspend fun syncPreferences() {
        val synced = NativePreferencesSync.synchronize(session, currentPreferencesDocument())
        applySyncedPreferences(synced)
    }

    fun localSave() {
        local.edit().putString("language", language).putString("theme", theme)
            .putString("threeDColor", threeDColor)
            .putString("textScale", textScale).putBoolean("reducedMotion", reduceMotion)
            .putBoolean("highContrast", highContrast).putBoolean("notifyFollow", notifyFollow)
            .putBoolean("notifyLike", notifyLike).putBoolean("notifyComment", notifyComment)
            .putBoolean("notifyMessage", notifyMessage)
            .putString("_updatedAt", java.time.Instant.now().toString()).apply()
        autoSyncJob?.cancel()
        autoSyncJob = scope.launch {
            delay(750)
            try {
                syncPreferences()
                status = "Settings अपने account के साथ sync हो गईं।"
            } catch (e: Exception) {
                status = e.message ?: "Cloud sync असफल रही; local settings सुरक्षित हैं।"
            }
        }
    }


    LaunchedEffect(session.userId) {
        try {
            val synced = NativePreferencesSync.synchronize(session, currentPreferencesDocument())
            applySyncedPreferences(synced)
            status = "आपकी settings account के साथ sync हो गईं।"
            val rows = NativeSupabase.get(
                "/rest/v1/profiles?select=is_private&user_id=eq.${session.userId}", session
            )
            if (rows.length() > 0) privateAccount = rows.optJSONObject(0)?.optBoolean("is_private") == true
            val blocked = NativeSupabase.get(
                "/rest/v1/user_blocks?select=id,blocked_id&blocker_id=eq.${Uri.encode(session.userId)}&order=created_at.desc", session
            )
            val ids = (0 until blocked.length()).mapNotNull { blocked.optJSONObject(it)?.optString("blocked_id")?.takeIf { id -> id.isNotBlank() } }
            if (ids.isEmpty()) {
                blockedAccounts = emptyList()
            } else {
                val safeIds = ids.joinToString(",") { Uri.encode(it) }
                val profiles = NativeSupabase.get("/rest/v1/profiles?select=user_id,username&user_id=in.($safeIds)", session)
                val names = (0 until profiles.length()).mapNotNull { index ->
                    profiles.optJSONObject(index)?.let { it.optString("user_id") to it.optString("username") }
                }.toMap()
                blockedAccounts = (0 until blocked.length()).mapNotNull { index ->
                    blocked.optJSONObject(index)?.let { row ->
                        val blockedId = row.optString("blocked_id")
                        row.optString("id") to (names[blockedId]?.takeIf { it.isNotBlank() } ?: "User " + blockedId.take(8))
                    }
                }
            }
        } catch (e: Exception) {
            status = e.message ?: "Settings load या sync नहीं हो सकीं।"
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back") }
            Spacer(Modifier.weight(1f))
            Text("⚙️ Main Settings", style = MaterialTheme.typography.headlineSmall)
        }
        Text("Account: ${session.email}", style = MaterialTheme.typography.bodyMedium)
        HorizontalDivider()
        Text("01 · Notifications", style = MaterialTheme.typography.titleLarge)
        Text("In-app notification preferences")
        SettingToggle("New followers and follow requests", notifyFollow) { notifyFollow = it; localSave() }
        SettingToggle("Video likes", notifyLike) { notifyLike = it; localSave() }
        SettingToggle("Video comments", notifyComment) { notifyComment = it; localSave() }
        SettingToggle("Direct messages", notifyMessage) { notifyMessage = it; localSave() }
        Text("Browser push notifications अभी उपलब्ध नहीं हैं; Inbox की in-app notifications अलग हैं.",
            style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("02 · Account", style = MaterialTheme.typography.titleLarge)
        Text("Signed-in email: ${session.email}")
        OutlinedTextField(value = newEmail, onValueChange = { newEmail = it },
            modifier = Modifier.fillMaxWidth(), label = { Text("New email address") }, singleLine = true,
    colors = newStarTextFieldColors(),)
        Button(onClick = {
            val email = newEmail.trim()
            if (!email.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))) {
                status = "कृपया सही ईमेल पता डालें।"
            } else scope.launch {
                busy = true
                try {
                    NativeSupabase.updateAuthUser(JSONObject().put("email", email), session)
                    newEmail = ""
                    status = "Email update request भेजा गया। नए ईमेल पर verification पूरा करें।"
                } catch (e: Exception) { status = e.message ?: "Email update नहीं हुआ।" }
                busy = false
            }
        }, enabled = !busy) { Text("Change Email") }
        OutlinedTextField(value = newPassword, onValueChange = { newPassword = it },
            modifier = Modifier.fillMaxWidth(), label = { Text("New password (minimum 8 characters)") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
    colors = newStarTextFieldColors(),)
        OutlinedTextField(value = confirmPassword, onValueChange = { confirmPassword = it },
            modifier = Modifier.fillMaxWidth(), label = { Text("Confirm new password") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
    colors = newStarTextFieldColors(),)
        Button(onClick = {
            when {
                newPassword.length < 8 -> status = "Password कम-से-कम 8 अक्षर का होना चाहिए।"
                newPassword != confirmPassword -> status = "दोनों Password एक जैसे नहीं हैं।"
                else -> scope.launch {
                    busy = true
                    try {
                        NativeSupabase.updateAuthUser(JSONObject().put("password", newPassword), session)
                        newPassword = ""; confirmPassword = ""
                        status = "Password अपडेट हो गया।"
                    } catch (e: Exception) { status = e.message ?: "Password update नहीं हुआ।" }
                    busy = false
                }
            }
        }, enabled = !busy) { Text("Change Password") }
        Button(onClick = onLogout) { Text("Log out this device") }
        OutlinedButton(onClick = onLogoutAll, enabled = !busy) { Text("Log out all sessions") }
        HorizontalDivider()
        Text("03 · Privacy & Security", style = MaterialTheme.typography.titleLarge)
        SettingToggle("Private account", privateAccount) { enabled ->
            privateAccount = enabled
            scope.launch {
                busy = true
                try {
                    val response = NativeSupabase.patch(
                        "/rest/v1/profiles?user_id=eq.${Uri.encode(session.userId)}",
                        JSONObject().put("is_private", enabled), session
                    )
                    if (response.isBlank() || response == "[]") {
                        throw IllegalStateException("Profile row नहीं मिला; privacy setting सेव नहीं हुई।")
                    }
                    status = "Private account सेटिंग सेव हो गई।"
                } catch (e: Exception) { privateAccount = !enabled; status = e.message ?: "Privacy setting सेव नहीं हुई।" }
                busy = false
            }
        }
        Text("Blocked Accounts", style = MaterialTheme.typography.titleMedium)
        if (blockedAccounts.isEmpty()) Text("अभी कोई blocked account नहीं है।", style = MaterialTheme.typography.bodySmall)
        blockedAccounts.forEach { (blockId, label) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    scope.launch {
                        busy = true
                        try {
                            NativeSupabase.delete("/rest/v1/user_blocks?id=eq." + Uri.encode(blockId) + "&blocker_id=eq." + Uri.encode(session.userId), session)
                            blockedAccounts = blockedAccounts.filterNot { it.first == blockId }
                            status = "Account unblock हो गया।"
                        } catch (e: Exception) { status = e.message ?: "Unblock नहीं हुआ।" }
                        busy = false
                    }
                }, enabled = !busy) { Text("Unblock") }
            }
        }
        HorizontalDivider()
        Text("04 · Language & Appearance", style = MaterialTheme.typography.titleLarge)
        Text("App Language")
        Box {
            OutlinedButton(onClick = { languageMenu = true }, modifier = Modifier.fillMaxWidth()) {
                Text(nsLanguages.firstOrNull { it.first == language }?.second ?: language)
            }
            DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                nsLanguages.forEach { item -> DropdownMenuItem(
                    text = { Text(item.second) }, onClick = {
                        language = item.first; languageMenu = false; localSave()
                    }
                ) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Text Color · 50 रंग")
                Box {
                    OutlinedButton(onClick = { themeMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(nsThemes.firstOrNull { it.first == theme }?.second ?: theme)
                    }
                    DropdownMenu(expanded = themeMenu, onDismissRequest = { themeMenu = false }) {
                        nsThemes.forEach { item ->
                            val swatch = nativeThemeAccent(item.first)
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(18.dp).background(androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(swatch)), androidx.compose.foundation.shape.CircleShape))
                                        Spacer(Modifier.width(9.dp))
                                        Text(item.second)
                                    }
                                },
                                onClick = { theme = item.first; themeMenu = false; localSave() }
                            )
                        }
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text("3D Color · 50 रंग")
                Box {
                    OutlinedButton(onClick = { threeDMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(native3dPalettes.firstOrNull { it.key == threeDColor }?.label ?: "Default · ऐप का रंग")
                    }
                    DropdownMenu(expanded = threeDMenu, onDismissRequest = { threeDMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("कोई कलर नहीं चुना गया (ऐप का अपना डिफ़ॉल्ट कलर)") },
                            onClick = { threeDColor = "none"; threeDMenu = false; localSave() }
                        )
                        native3dPalettes.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(18.dp).background(
                                            androidx.compose.ui.graphics.Brush.verticalGradient(listOf(
                                                androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(item.top)),
                                                androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(item.bottom))
                                            )), androidx.compose.foundation.shape.CircleShape
                                        ))
                                        Spacer(Modifier.width(9.dp))
                                        Text(item.label)
                                    }
                                },
                                onClick = { threeDColor = item.key; threeDMenu = false; localSave() }
                            )
                        }
                    }
                }
            }
        }
        Text("05 · Accessibility & Display", style = MaterialTheme.typography.titleLarge)
        Text("Text size")
        Box {
            OutlinedButton(onClick = { scaleMenu = true }, modifier = Modifier.fillMaxWidth()) {
                Text(when (textScale) {
                    "0.8" -> "Extra small"; "0.9" -> "Small"; "1.1" -> "Large"
                    "1.2" -> "Extra large"; "1.3" -> "Very large"; "1.4" -> "Largest"
                    else -> "Default"
                })
            }
            DropdownMenu(expanded = scaleMenu, onDismissRequest = { scaleMenu = false }) {
                listOf(
                    "0.8" to "Extra small",
                    "0.9" to "Small",
                    "1" to "Default",
                    "1.1" to "Large",
                    "1.2" to "Extra large",
                    "1.3" to "Very large",
                    "1.4" to "Largest"
                ).forEach {
                    DropdownMenuItem(text = { Text(it.second) }, onClick = { textScale = it.first; scaleMenu = false; localSave() })
                }
            }
        }
        SettingToggle("Reduce motion", reduceMotion) { reduceMotion = it; localSave() }
        SettingToggle("High contrast", highContrast) { highContrast = it; localSave() }
        HorizontalDivider()
        Text("06 · Developer Tools", style = MaterialTheme.typography.titleLarge)
        OutlinedButton(
            onClick = onOpenDeveloperReports,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Open Content Safety Review") }
        Text("06 · Creator & Monetization", style = MaterialTheme.typography.titleLarge)
        Text("Creator Monetization Hub और Wallet के native screens अलग से उपलब्ध हैं। Provider/payment setup केवल अधिकृत वयस्क account owner के माध्यम से होना चाहिए.")
        Text("07 · Ads & Policies", style = MaterialTheme.typography.titleLarge)
        Text("Website AdSense approval और Android AdMob integration अलग प्रक्रियाएँ हैं; अभी native Settings से कोई approval या earning verified नहीं है.")
        Text("AdMob Configuration (Play Store release के लिए)", style = MaterialTheme.typography.titleMedium)
        val admobAppIdConfigured = BuildConfig.ADMOB_APP_ID.isNotBlank()
        val admobBannerConfigured = BuildConfig.ADMOB_BANNER_AD_UNIT_ID.isNotBlank()
        val admobInterstitialConfigured = BuildConfig.ADMOB_INTERSTITIAL_AD_UNIT_ID.isNotBlank()
        val admobRewardedConfigured = BuildConfig.ADMOB_REWARDED_AD_UNIT_ID.isNotBlank()
        Text(
            if (admobAppIdConfigured) "AdMob App ID: configured" else "AdMob App ID: अभी खाली है",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "Banner: ${if (admobBannerConfigured) "configured" else "pending"} · " +
                "Interstitial: ${if (admobInterstitialConfigured) "configured" else "pending"} · " +
                "Rewarded: ${if (admobRewardedConfigured) "configured" else "pending"}",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "यह केवल configuration slot है। अभी कोई Ads SDK initialize नहीं होता और कोई विज्ञापन नहीं दिखता। Play Store release से पहले AdMob App ID और Ad Unit IDs build environment में ADMOB_APP_ID, ADMOB_BANNER_AD_UNIT_ID, ADMOB_INTERSTITIAL_AD_UNIT_ID और ADMOB_REWARDED_AD_UNIT_ID नामों से सेट किए जा सकेंगे।",
            style = MaterialTheme.typography.bodySmall
        )
        Text("08 · Help & About", style = MaterialTheme.typography.titleLarge)
        Text("New Star Creator Hub · Native Android")
        OutlinedButton(onClick = onOpenHelpCenter, modifier = Modifier.fillMaxWidth()) {
            Text("Open New Star Help Center AI")
        }
        Button(onClick = {
            autoSyncJob?.cancel()
            local.edit().putString("_updatedAt", java.time.Instant.now().toString()).apply()
            scope.launch {
                busy = true
                status = "Account preferences sync हो रही हैं…"
                try { syncPreferences(); status = "Preferences account के साथ sync हो गईं।" }
                catch (e: Exception) { status = e.message ?: "Cloud sync असफल रही। स्थानीय सेटिंग सेव हैं।" }
                busy = false
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            else Text("Save & Sync Preferences")
        }
        Text(status, style = MaterialTheme.typography.bodySmall)
        Text("नोट: भाषा, थीम, account email/password update, blocked accounts और logout-all controls native Settings में उपलब्ध हैं। कुछ स्क्रीन का अनुवाद और हर Android device पर व्यवहार अलग से जाँचना बाकी है.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SettingToggle(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChecked(!checked) }.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
