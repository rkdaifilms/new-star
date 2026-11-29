package com.newstar.live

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
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private data class LicensedMusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val languageTag: String,
    val countryCode: String,
    val durationSeconds: Int,
    val previewUrl: String?,
    val usageCount: Long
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
            usageCount = value.optLong("usage_count")
        )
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
internal fun NativeLicensedMusicSearch(session: NativeSession, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var tracks by remember { mutableStateOf<List<LicensedMusicTrack>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var browseMode by remember { mutableStateOf("trending") }
    var message by remember { mutableStateOf("गाने का नाम या कलाकार अपनी भाषा में खोजें।") }
    var previewingId by remember { mutableStateOf<String?>(null) }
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
                        try {
                            val languageHints = NativeMusicSearchPolicy.languageHints(
                                selectedMusicLanguage, appLanguageTag, deviceLocale.toLanguageTag()
                            )
                            tracks = NativeLicensedMusicCatalog.search(
                                session = session,
                                rawQuery = query,
                                selectedLanguageTag = languageHints.first,
                                deviceLanguageTag = languageHints.second,
                                countryCode = selectedCountryHint
                            )
                            message = if (tracks.isEmpty()) {
                                "इस खोज के लिए अभी कोई licensed song उपलब्ध नहीं है। Catalog में केवल अधिकार-जाँचे हुए गाने दिखेंगे।"
                            } else {
                                "${tracks.size} licensed results मिले।"
                            }
                        } catch (error: Exception) {
                            tracks = emptyList()
                            message = error.message ?: "Music Search अभी पूरा नहीं हो सका।"
                        } finally {
                            loading = false
                        }
                    }
                },
                enabled = !loading && query.trim().isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (loading) CircularProgressIndicator()
                else Text("Search Music")
            }
            if (searched) Text(message, style = MaterialTheme.typography.bodySmall)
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
                    Text("Uses: ${track.usageCount}", style = MaterialTheme.typography.labelSmall)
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
                        Text(
                            "Licensed catalog track",
                            modifier = Modifier.padding(top = 12.dp),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            Text(
                "Preview सुनना final video में गाना इस्तेमाल करने की अनुमति नहीं है। Final Add Sound तभी खुलेगा जब provider का video-sync media access और license verify हो जाएगा।",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
