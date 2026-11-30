package com.newstar.live

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal data class LicensedMusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val languageTag: String,
    val countryCode: String,
    val durationSeconds: Int,
    val previewUrl: String?,
    val usageCount: Long,
    val licenseId: String,
    val licenseVersion: String,
    val licenseUrl: String?,
    val sourceUrl: String?,
    val attributionText: String
) {
    companion object {
        fun fromJson(value: JSONObject) = LicensedMusicTrack(
            id = value.optString("id"),
            title = value.optString("title"),
            artist = value.optString("artist"),
            languageTag = value.optString("language_tag", "und"),
            countryCode = value.optString("country_code"),
            durationSeconds = value.optInt("duration_seconds"),
            previewUrl = value.optString("preview_url").takeIf { it.startsWith("https://") },
            usageCount = value.optLong("usage_count"),
            licenseId = value.optString("license_id"),
            licenseVersion = value.optString("license_version"),
            licenseUrl = value.optString("license_url").takeIf { it.startsWith("https://") },
            sourceUrl = value.optString("source_url").takeIf { it.startsWith("https://") },
            attributionText = value.optString("attribution_text")
        )
    }
}

private data class OpenverseAudioCandidate(
    val id: String,
    val title: String,
    val creator: String,
    val provider: String,
    val providerId: String,
    val audioUrl: String?,
    val sourcePage: String,
    val license: String,
    val licenseId: String,
    val licenseVersion: String,
    val licenseUrl: String,
    val attribution: String,
    val durationSeconds: Long?
)

private object OpenverseAudioDiscovery {
    suspend fun search(session: NativeSession, query: String, page: Int = 1): Pair<List<OpenverseAudioCandidate>, Int> {
        val response = NativeSupabase.invokeFunction(
            "openverse-audio-search",
            JSONObject().put("query", query.trim()).put("page", page.coerceIn(1, 5)),
            session
        )
        require(response.optBoolean("ok")) {
            response.optString("error").ifBlank { "Free audio search अभी उपलब्ध नहीं है।" }
        }
        val rows = response.optJSONArray("tracks") ?: JSONArray()
        val candidates = buildList {
            for (index in 0 until rows.length()) {
                val item = rows.optJSONObject(index) ?: continue
                val sourcePage = item.optString("sourcePage").takeIf { it.startsWith("https://") } ?: continue
                val licenseUrl = item.optString("licenseUrl").takeIf { it.startsWith("https://") } ?: continue
                val audioUrl = item.optString("audioUrl").takeIf { it.startsWith("https://") }
                val id = item.optString("id")
                val title = item.optString("title")
                if (id.isBlank() || title.isBlank()) continue
                add(
                    OpenverseAudioCandidate(
                        id = id,
                        title = title,
                        creator = item.optString("creator"),
                        provider = item.optString("source").ifBlank { item.optString("provider") },
                        providerId = item.optString("providerId").ifBlank { "openverse" },
                        audioUrl = audioUrl,
                        sourcePage = sourcePage,
                        license = item.optString("license"),
                        licenseId = item.optString("licenseId").ifBlank {
                            item.optString("license").lowercase(Locale.ROOT)
                        },
                        licenseVersion = item.optString("licenseVersion"),
                        licenseUrl = licenseUrl,
                        attribution = item.optString("attribution"),
                        durationSeconds = item.optLong("duration").takeIf { it > 0L }
                    )
                )
            }
        }
        return candidates to response.optInt("pageCount", 1).coerceIn(1, 5)
    }
}

private object NativeLicensedMusicCatalog {
    suspend fun search(
        session: NativeSession,
        rawQuery: String,
        selectedLanguageTag: String?,
        deviceLanguageTag: String?,
        countryCode: String?
    ): List<LicensedMusicTrack> {
        val request = NativeMusicSearchPolicy.buildRequest(
            rawQuery, selectedLanguageTag, deviceLanguageTag, countryCode
        )
        val response = NativeSupabase.post(
            "/rest/v1/rpc/search_licensed_music",
            JSONObject()
                .put("p_query", request.query)
                .put("p_language_tags", JSONArray(request.preferredLanguageTags))
                .put("p_country_code", request.countryCode ?: JSONObject.NULL)
                .put("p_limit", 30),
            session
        )
        val rows = JSONArray(response)
        return parseTracks(rows)
    }

    suspend fun browse(
        session: NativeSession,
        selectedLanguageTag: String?,
        deviceLanguageTag: String?,
        countryCode: String?,
        sort: String
    ): List<LicensedMusicTrack> {
        val languageHints = NativeMusicSearchPolicy.buildRequest(
            rawQuery = "browse",
            selectedLanguageTag = selectedLanguageTag,
            deviceLanguageTag = deviceLanguageTag,
            countryCode = countryCode
        )
        val response = NativeSupabase.post(
            "/rest/v1/rpc/browse_licensed_music",
            JSONObject()
                .put("p_language_tags", JSONArray(languageHints.preferredLanguageTags))
                .put("p_country_code", languageHints.countryCode ?: JSONObject.NULL)
                .put("p_sort", if (sort == "new") "new" else "trending")
                .put("p_limit", 30),
            session
        )
        return parseTracks(JSONArray(response))
    }

    private fun parseTracks(rows: JSONArray): List<LicensedMusicTrack> =
        buildList {
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                val track = LicensedMusicTrack.fromJson(row)
                if (track.id.isNotBlank() && track.title.isNotBlank()) add(track)
            }
        }
}

/** Search only returns tracks approved for catalog distribution and video synchronization. */
@Composable
internal fun NativeLicensedMusicSearch(
    session: NativeSession,
    modifier: Modifier = Modifier,
    onSelectTrack: (LicensedMusicTrack) -> Unit = {}
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var tracks by remember { mutableStateOf<List<LicensedMusicTrack>>(emptyList()) }
    var freeCandidates by remember { mutableStateOf<List<OpenverseAudioCandidate>>(emptyList()) }
    var freePage by remember { mutableStateOf(1) }
    var freePageCount by remember { mutableStateOf(1) }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var browseMode by remember { mutableStateOf("trending") }
    var message by remember { mutableStateOf("गाने का नाम या कलाकार अपनी भाषा में खोजें।") }
    var previewingId by remember { mutableStateOf<String?>(null) }
    var favorites by remember { mutableStateOf<List<NativeMusicFavorite>>(emptyList()) }
    var favoriteBusyKey by remember { mutableStateOf<String?>(null) }
    var reportTrack by remember { mutableStateOf<LicensedMusicTrack?>(null) }
    var reportReference by remember { mutableStateOf("") }
    var reportEvidenceUrl by remember { mutableStateOf("") }
    var reportBusy by remember { mutableStateOf(false) }
    var selectedMusicLanguage by remember { mutableStateOf("auto") }
    val musicLanguages = remember {
        listOf(
            "auto" to "Auto",
            "all" to "All languages",
            "ne-NP" to "नेपाली",
            "hi-IN" to "हिंदी",
            "bho-IN" to "भोजपुरी",
            "pa-IN" to "ਪੰਜਾਬੀ",
            "bn-BD" to "বাংলা",
            "en-US" to "English",
            "ur-PK" to "اردو",
            "ta-IN" to "தமிழ்",
            "ar" to "العربية",
            "es" to "Español",
            "pt" to "Português",
            "fr" to "Français",
            "id" to "Indonesia",
            "ja-JP" to "日本語",
            "ko-KR" to "한국어",
            "zh-CN" to "中文"
        )
    }
    val deviceLocale = remember { Locale.getDefault() }
    val appPreferences = remember {
        context.getSharedPreferences("newstar_preferences", android.content.Context.MODE_PRIVATE)
    }
    val appLanguageTag = remember {
        NativeInboxSpeechLanguage.tag(appPreferences.getString("language", null))
    }
    val selectedCountryHint = remember {
        appPreferences.getString("countryCode", null)
            ?.trim()?.uppercase(Locale.ROOT)
            ?.takeIf { it in Locale.getISOCountries() }
            ?: deviceLocale.country.takeIf { it in Locale.getISOCountries() }
    }
    val player = remember(context) { ExoPlayer.Builder(context).build() }

    LaunchedEffect(session.userId) {
        runCatching { NativeMusicFavorites.load(session) }
            .onSuccess { favorites = it }
            .onFailure { message = "Saved Music लोड नहीं हुआ: ${it.message ?: "network error"}" }
    }

    fun toggleFavorite(
        provider: String,
        trackId: String,
        title: String,
        creator: String,
        previewUrl: String?,
        sourceUrl: String?,
        licenseUrl: String?,
        licenseId: String
    ) {
        val key = NativeMusicFavorites.key(provider, trackId)
        if (favoriteBusyKey != null) return
        scope.launch {
            favoriteBusyKey = key
            try {
                if (favorites.any { it.key == key }) {
                    NativeMusicFavorites.remove(session, provider, trackId)
                } else {
                    NativeMusicFavorites.save(
                        session, provider, trackId, title, creator, previewUrl, sourceUrl, licenseUrl, licenseId
                    )
                }
                favorites = NativeMusicFavorites.load(session)
            } catch (error: Exception) {
                message = error.message ?: "गाना सेव नहीं हो सका।"
            } finally {
                favoriteBusyKey = null
            }
        }
    }

    LaunchedEffect(query, selectedMusicLanguage) {
        val searchTerm = query.trim()
        if (searchTerm.length < 2) return@LaunchedEffect
        delay(700)
        val languageSelection = selectedMusicLanguage
        val hints = NativeMusicSearchPolicy.languageHints(
            languageSelection, appLanguageTag, deviceLocale.toLanguageTag()
        )
        loading = true
        searched = true
        message = "आपकी खोज के अनुसार दुनिया भर के गाने ढूँढ रहे हैं…"
        var approved: List<LicensedMusicTrack> = emptyList()
        var candidates: List<OpenverseAudioCandidate> = emptyList()
        var pages = 1
        val errors = mutableListOf<String>()
        try {
            approved = NativeLicensedMusicCatalog.search(
                session, searchTerm, hints.first, hints.second, selectedCountryHint
            )
        } catch (error: Exception) {
            errors += "New Star catalog: ${error.message ?: "unavailable"}"
        }
        try {
            val result = OpenverseAudioDiscovery.search(session, searchTerm, 1)
            candidates = result.first
            pages = result.second
        } catch (error: Exception) {
            errors += "Free search: ${error.message ?: "unavailable"}"
        }
        if (query.trim() == searchTerm && selectedMusicLanguage == languageSelection) {
            tracks = approved
            freeCandidates = candidates
            freePage = 1
            freePageCount = pages
            message = buildList {
                add("${approved.size} New Star approved songs मिले।")
                add("${candidates.size} global free-license candidates मिले।")
                addAll(errors)
            }.joinToString(" ")
            browseMode = "search"
        }
        loading = false
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text("Global Music Search", style = MaterialTheme.typography.titleMedium)
            Text(
                "किसी भी देश और भाषा में खोजें। भाषा और देश परिणामों की प्राथमिकता हैं, पाबंदी नहीं।",
                style = MaterialTheme.typography.bodySmall
            )
            Text("Free audio discovery", style = MaterialTheme.typography.labelLarge)
            Text(
                "Comedy, funny, meme, background, instrumental, folk और sound effects भी खोजें।",
                style = MaterialTheme.typography.bodySmall
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "Comedy", "Funny", "Meme", "Background music", "Instrumental", "Folk", "Sound effects",
                    "कॉमेडी", "मजेदार", "मीम", "बैकग्राउंड म्यूजिक", "वाद्य संगीत", "लोक संगीत", "ध्वनि प्रभाव",
                    "हास्य", "रमाइलो", "लोकगीत", "पृष्ठभूमि संगीत", "वाद्य सङ्गीत", "ध्वनि प्रभाव"
                ).forEach { term ->
                    FilterChip(
                        selected = query.equals(term, ignoreCase = true),
                        onClick = { query = term },
                        label = { Text(term) }
                    )
                }
            }
            Text("Search language preference", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                musicLanguages.forEach { (tag, label) ->
                    FilterChip(
                        selected = selectedMusicLanguage == tag,
                        onClick = { selectedMusicLanguage = tag },
                        label = { Text(label) }
                    )
                }
            }
            Text(
                "यह सिर्फ परिणामों की प्राथमिकता है। All languages चुनकर या किसी भी लिपि में लिखकर वैश्विक खोज करें।",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(NativeMusicSearchPolicy.MAX_QUERY_LENGTH) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Song / Artist / गाने का नाम") },
                placeholder = { Text("नेपाली, हिंदी, English, বাংলা…") }
            )
            Text(
                "टाइप करते ही खोज अपने-आप अपडेट होगी। भाषा चुनने पर परिणाम उसी भाषा को प्राथमिकता देंगे, लेकिन बाकी दुनिया के गाने भी खुले रहेंगे।",
                style = MaterialTheme.typography.bodySmall
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = browseMode == "trending",
                    onClick = {
                        browseMode = "trending"
                        scope.launch {
                            loading = true
                            searched = true
                            try {
                                val languageHints = NativeMusicSearchPolicy.languageHints(
                                    selectedMusicLanguage, appLanguageTag, deviceLocale.toLanguageTag()
                                )
                                tracks = NativeLicensedMusicCatalog.browse(
                                    session, languageHints.first, languageHints.second,
                                    selectedCountryHint, "trending"
                                )
                                message = if (tracks.isEmpty()) "Trending catalog अभी खाली है।" else "Trending licensed songs"
                            } catch (error: Exception) {
                                tracks = emptyList()
                                message = error.message ?: "Trending songs अभी नहीं मिल सके।"
                            } finally { loading = false }
                        }
                    },
                    label = { Text("Trending") }
                )
                FilterChip(
                    selected = browseMode == "new",
                    onClick = {
                        browseMode = "new"
                        scope.launch {
                            loading = true
                            searched = true
                            try {
                                val languageHints = NativeMusicSearchPolicy.languageHints(
                                    selectedMusicLanguage, appLanguageTag, deviceLocale.toLanguageTag()
                                )
                                tracks = NativeLicensedMusicCatalog.browse(
                                    session, languageHints.first, languageHints.second,
                                    selectedCountryHint, "new"
                                )
                                message = if (tracks.isEmpty()) "New Releases catalog अभी खाली है।" else "New licensed releases"
                            } catch (error: Exception) {
                                tracks = emptyList()
                                message = error.message ?: "New releases अभी नहीं मिल सके।"
                            } finally { loading = false }
                        }
                    },
                    label = { Text("New Releases") }
                )
            }
            Button(
                onClick = {
                    browseMode = "search"
                    scope.launch {
                        loading = true
                        searched = true
                        message = "Licensed songs खोजे जा रहे हैं…"
                        val languageHints = NativeMusicSearchPolicy.languageHints(
                            selectedMusicLanguage, appLanguageTag, deviceLocale.toLanguageTag()
                        )
                        var licensedError: String? = null
                        var freeError: String? = null
                        try {
                            tracks = NativeLicensedMusicCatalog.search(
                                session = session,
                                rawQuery = query,
                                selectedLanguageTag = languageHints.first,
                                deviceLanguageTag = languageHints.second,
                                countryCode = selectedCountryHint
                            )
                        } catch (error: Exception) {
                            tracks = emptyList()
                            licensedError = error.message
                        }
                        try {
                            val (candidates, pages) = OpenverseAudioDiscovery.search(session, query, 1)
                            freeCandidates = candidates
                            freePage = 1
                            freePageCount = pages
                        } catch (error: Exception) {
                            freeCandidates = emptyList()
                            freeError = error.message
                        }
                        message = buildList {
                            add("${tracks.size} New Star approved songs मिले।")
                            add("${freeCandidates.size} free-source candidates मिले।")
                            if (licensedError != null) add("New Star catalog: ${licensedError}")
                            if (freeError != null) add("Free search: ${freeError}")
                        }.joinToString(" ")
                        loading = false
                    }
                },
                enabled = !loading && query.trim().isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (loading) CircularProgressIndicator()
                else Text("Search Music")
            }
            if (searched) Text(message, style = MaterialTheme.typography.bodySmall)
            Text("Saved Music · ${favorites.size}", style = MaterialTheme.typography.titleMedium)
            if (favorites.isEmpty()) {
                Text("पसंदीदा गाने यहाँ सेव होंगे और आपके अकाउंट में उपलब्ध रहेंगे।", style = MaterialTheme.typography.bodySmall)
            } else {
                favorites.forEach { favorite ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(favorite.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                listOf(favorite.creator, favorite.provider, favorite.licenseId)
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(
                                enabled = favorite.previewUrl != null,
                                onClick = {
                                    val url = favorite.previewUrl ?: return@OutlinedButton
                                    val key = "favorite:${favorite.key}"
                                    if (previewingId == key) {
                                        player.pause()
                                        previewingId = null
                                    } else {
                                        player.stop()
                                        player.clearMediaItems()
                                        player.setMediaItem(MediaItem.fromUri(url))
                                        player.prepare()
                                        player.playWhenReady = true
                                        previewingId = key
                                    }
                                }
                            ) { Text(if (previewingId == "favorite:${favorite.key}") "Pause" else "Play") }
                            OutlinedButton(
                                enabled = favoriteBusyKey == null,
                                onClick = {
                                    toggleFavorite(
                                        favorite.provider, favorite.trackId, favorite.title, favorite.creator,
                                        favorite.previewUrl, favorite.sourceUrl, favorite.licenseUrl, favorite.licenseId
                                    )
                                }
                            ) { Text("Remove") }
                        }
                    }
                }
            }
            if (freeCandidates.isNotEmpty()) {
                Text("Global free-audio candidates", style = MaterialTheme.typography.titleMedium)
                Text(
                    "ये Openverse और Internet Archive से मिले संभावित खुले-लाइसेंस वाले स्रोत हैं। स्रोत की असली शर्तें और वीडियो में sync की अनुमति जाँचे बिना इन्हें वीडियो में जोड़ना बंद है।",
                    style = MaterialTheme.typography.bodySmall
                )
                freeCandidates.forEach { track ->
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(track.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            listOf(track.creator, track.provider, track.license, track.licenseVersion)
                                .filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall
                        )
                        val licenseGuidance = NativeOpenverseLicensePolicy.guidance(track.licenseId)
                        Text(
                            licenseGuidance.shortName,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (licenseGuidance.recognized) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error
                        )
                        Text(
                            licenseGuidance.obligations,
                            style = MaterialTheme.typography.bodySmall
                        )
                        track.durationSeconds?.let {
                            Text("Duration: ${it} sec", style = MaterialTheme.typography.labelSmall)
                        }
                        if (track.attribution.isNotBlank()) {
                            Text("Credit: ${track.attribution}", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(
                                enabled = track.audioUrl != null && !loading,
                                onClick = {
                                    val url = track.audioUrl ?: return@OutlinedButton
                                    val key = "${track.providerId}:${track.id}"
                                    if (previewingId == key) {
                                        player.pause()
                                        previewingId = null
                                    } else {
                                        player.stop()
                                        player.clearMediaItems()
                                        player.setMediaItem(MediaItem.fromUri(url))
                                        player.prepare()
                                        player.playWhenReady = true
                                        previewingId = key
                                    }
                                }
                            ) {
                                Text(if (previewingId == "${track.providerId}:${track.id}") "Pause Preview" else "Preview")
                            }
                            Text(
                                "Source",
                                modifier = Modifier.padding(top = 12.dp).clickable {
                                    uriHandler.openUri(track.sourcePage)
                                },
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "License",
                                modifier = Modifier.padding(top = 12.dp).clickable {
                                    uriHandler.openUri(track.licenseUrl)
                                },
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        OutlinedButton(
                            enabled = favoriteBusyKey == null,
                            onClick = {
                                toggleFavorite(
                                    track.providerId, track.id, track.title, track.creator,
                                    track.audioUrl, track.sourcePage, track.licenseUrl, track.licenseId
                                )
                            }
                        ) {
                            val saved = favorites.any { it.key == NativeMusicFavorites.key(track.providerId, track.id) }
                            Text(if (saved) "Saved ✓" else "Save song")
                        }
                        Text(
                            "अभी वीडियो में Add Sound उपलब्ध नहीं — अधिकारों की अलग जाँच बाकी है।",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                if (freePage < freePageCount) {
                    OutlinedButton(
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                loading = true
                                try {
                                    val nextPage = freePage + 1
                                    val (nextCandidates, pages) = OpenverseAudioDiscovery.search(session, query, nextPage)
                                    val knownIds = freeCandidates.mapTo(mutableSetOf()) { it.id }
                                    freeCandidates = freeCandidates + nextCandidates.filterNot { it.id in knownIds }
                                    freePage = nextPage
                                    freePageCount = pages
                                    message = "Free-source candidates: ${freeCandidates.size}"
                                } catch (error: Exception) {
                                    message = error.message ?: "अगले गाने अभी नहीं मिल सके।"
                                } finally {
                                    loading = false
                                }
                            }
                        }
                    ) {
                        Text(if (loading) "Loading…" else "Load more free songs")
                    }
                }
            }

            tracks.forEach { track ->
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(track.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        listOf(track.artist, track.languageTag, track.countryCode, "${track.durationSeconds}s")
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        listOf(track.licenseId.uppercase(), track.licenseVersion, "Uses: ${track.usageCount}")
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = track.previewUrl != null && !loading,
                            onClick = {
                                val url = track.previewUrl ?: return@OutlinedButton
                                if (previewingId == track.id) {
                                    player.pause()
                                    previewingId = null
                                } else {
                                    player.stop()
                                    player.clearMediaItems()
                                    player.setMediaItem(MediaItem.fromUri(url))
                                    player.prepare()
                                    player.playWhenReady = true
                                    previewingId = track.id
                                }
                            }
                        ) {
                            Text(if (previewingId == track.id) "Pause Preview" else "Preview")
                        }
                        OutlinedButton(
                            enabled = track.previewUrl != null && !loading,
                            onClick = { onSelectTrack(track) }
                        ) { Text("Add to Video") }
                        OutlinedButton(
                            enabled = favoriteBusyKey == null,
                            onClick = {
                                toggleFavorite(
                                    "new-star", track.id, track.title, track.artist,
                                    track.previewUrl, null, null, "approved"
                                )
                            }
                        ) {
                            val saved = favorites.any { it.key == NativeMusicFavorites.key("new-star", track.id) }
                            Text(if (saved) "Saved ✓" else "Save song")
                        }
                        OutlinedButton(
                            enabled = !loading && !reportBusy,
                            onClick = {
                                reportTrack = track
                                reportReference = ""
                                reportEvidenceUrl = ""
                            }
                        ) { Text("Report copyright") }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            Text(
                "Preview सुनना final video में गाना इस्तेमाल करने की अनुमति नहीं है। Final Add Sound तभी खुलेगा जब provider का video-sync media access और license verify हो जाएगा।",
                style = MaterialTheme.typography.bodySmall
            )
        }
        reportTrack?.let { track ->
            AlertDialog(
                onDismissRequest = { if (!reportBusy) reportTrack = null },
                title = { Text("Report music copyright claim") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("गाना: ${track.title}")
                        OutlinedTextField(
                            value = reportReference,
                            onValueChange = { reportReference = it.take(180) },
                            label = { Text("Claim reference / notice ID") },
                            singleLine = true,
                            enabled = !reportBusy
                        )
                        OutlinedTextField(
                            value = reportEvidenceUrl,
                            onValueChange = { reportEvidenceUrl = it.take(2048) },
                            label = { Text("HTTPS evidence link") },
                            singleLine = true,
                            enabled = !reportBusy
                        )
                        Text("Evidence link में आधिकारिक claim notice या अधिकार-धारक की सूचना होनी चाहिए। गलत रिपोर्ट पर account action हो सकता है।")
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !reportBusy && reportReference.trim().length >= 3 && reportEvidenceUrl.trim().startsWith("https://"),
                        onClick = {
                            scope.launch {
                                reportBusy = true
                                try {
                                    val response = NativeSupabase.invokeFunction(
                                        "music-copyright-claims",
                                        JSONObject()
                                            .put("action", "report_track")
                                            .put("track_id", track.id)
                                            .put("claim_reference", reportReference.trim())
                                            .put("claim_type", "platform_claim")
                                            .put("evidence_url", reportEvidenceUrl.trim())
                                            .put("details", "Reported from native music catalog"),
                                        session
                                    )
                                    require(response.optBoolean("ok")) {
                                        response.optString("error").ifBlank { "Copyright report submit नहीं हुआ।" }
                                    }
                                    tracks = tracks.filterNot { it.id == track.id }
                                    favorites = NativeMusicFavorites.load(session)
                                    message = "गाना quarantine कर दिया गया है। Owner review के लिए भेज दिया गया।"
                                    reportTrack = null
                                } catch (error: Exception) {
                                    message = error.message ?: "Copyright report submit नहीं हुआ।"
                                } finally {
                                    reportBusy = false
                                }
                            }
                        }
                    ) { Text(if (reportBusy) "Submitting…" else "Submit report") }
                },
                dismissButton = {
                    OutlinedButton(enabled = !reportBusy, onClick = { reportTrack = null }) { Text("Cancel") }
                }
            )
        }
    }
}
