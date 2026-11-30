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
private fun resolveMusicCountryCode(context: android.content.Context): String? {
    val preferences = context.getSharedPreferences(
        "newstar_preferences",
        android.content.Context.MODE_PRIVATE
    )
    val networkAndSimCountry = runCatching {
        val telephony = context.getSystemService(android.content.Context.TELEPHONY_SERVICE)
            as? android.telephony.TelephonyManager
        telephony?.networkCountryIso to telephony?.simCountryIso
    }.getOrNull()
    return NativeMusicSearchPolicy.resolveCountryCode(
        savedCountry = preferences.getString("countryCode", null),
        networkCountry = networkAndSimCountry?.first,
        simCountry = networkAndSimCountry?.second,
        localeCountry = Locale.getDefault().country
    )
}

/** Minimal creator music picker: local licensed catalog first, global title/artist search. */
@Composable
internal fun NativeLicensedMusicSearch(
    session: NativeSession,
    modifier: Modifier = Modifier,
    onSelectTrack: (LicensedMusicTrack) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val deviceLocale = remember { Locale.getDefault() }
    val countryCode = remember(context) { resolveMusicCountryCode(context) }
    val preferences = remember {
        context.getSharedPreferences("newstar_preferences", android.content.Context.MODE_PRIVATE)
    }
    val appLanguageTag = remember {
        NativeInboxSpeechLanguage.tag(preferences.getString("language", null))
    }
    val player = remember(context) { ExoPlayer.Builder(context).build() }
    val uriHandler = LocalUriHandler.current
    var query by remember { mutableStateOf("") }
    var tracks by remember { mutableStateOf<List<LicensedMusicTrack>>(emptyList()) }
    var discoveryTracks by remember { mutableStateOf<List<OpenverseAudioCandidate>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var previewingId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(query, session.userId, countryCode) {
        val term = query.trim()
        if (term.isNotEmpty() && term.length < 2) {
            tracks = emptyList()
            loading = false
            return@LaunchedEffect
        }
        delay(if (term.isBlank()) 0L else 450L)
        loading = true
        error = ""
        tracks = emptyList()
        discoveryTracks = emptyList()
        try {
            val hints = NativeMusicSearchPolicy.languageHints(
                "auto", appLanguageTag, deviceLocale.toLanguageTag()
            )
            if (term.isBlank()) {
                tracks = NativeLicensedMusicCatalog.browse(
                    session, hints.first, hints.second, countryCode, "trending"
                )
            } else {
                // A missing or empty curated catalog must not prevent the
                // independent open-license provider search from running.
                tracks = runCatching {
                    NativeLicensedMusicCatalog.search(
                        session, term, hints.first, hints.second, countryCode
                    )
                }.getOrDefault(emptyList())
                if (tracks.isEmpty()) {
                    val fallbackTerms = when {
                        term.contains("bhojpuri", ignoreCase = true) || term.contains("भोजपुरी") ->
                            listOf(term, "Bhojpuri music")
                        term.contains("hindi", ignoreCase = true) || term.contains("हिंदी") ->
                            listOf(term, "Hindi music")
                        else -> listOf(term)
                    }.distinct()
                    discoveryTracks = fallbackTerms.flatMap { fallbackTerm ->
                        runCatching { OpenverseAudioDiscovery.search(session, fallbackTerm).first }
                            .getOrDefault(emptyList())
                    }.filter { !it.audioUrl.isNullOrBlank() }
                        .distinctBy { it.id }
                        .take(20)
                }
            }
        } catch (failure: Exception) {
            if (tracks.isEmpty() && discoveryTracks.isEmpty()) {
                error = failure.message ?: "Music search अभी उपलब्ध नहीं है।"
            }
        } finally {
            loading = false
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(NativeMusicSearchPolicy.MAX_QUERY_LENGTH) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Search music") },
            shape = RoundedCornerShape(14.dp)
        )

        if (loading) {
            CircularProgressIndicator()
        } else if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
        } else if (tracks.isEmpty() && discoveryTracks.isEmpty()) {
            Text(
                if (query.isBlank()) "इस क्षेत्र में अभी approved music उपलब्ध नहीं है।"
                else "इस नाम से approved गाना नहीं मिला। दूसरा नाम या spelling आज़माएँ।"
            )
        }

        if (discoveryTracks.isNotEmpty()) {
            Text(
                "Open-license search · Preview only",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                "ये बाहरी खोज के नतीजे हैं। अधिकार और attribution की जाँच पूरी होने तक इन्हें वीडियो में Add नहीं किया जा सकता।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            discoveryTracks.forEach { candidate ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(candidate.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text(
                            listOf(candidate.creator, candidate.provider, candidate.license).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2
                        )
                    }
                    OutlinedButton(
                        enabled = candidate.audioUrl != null,
                        onClick = {
                            val url = candidate.audioUrl ?: return@OutlinedButton
                            if (previewingId == candidate.id) {
                                player.pause()
                                previewingId = null
                            } else {
                                player.stop()
                                player.clearMediaItems()
                                player.setMediaItem(MediaItem.fromUri(url))
                                player.prepare()
                                player.playWhenReady = true
                                previewingId = candidate.id
                            }
                        }
                    ) { Text(if (previewingId == candidate.id) "Pause" else "Preview") }
                    OutlinedButton(onClick = { uriHandler.openUri(candidate.sourcePage) }) {
                        Text("Source")
                    }
                }
            }
        }

        tracks.forEach { track ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(track.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                OutlinedButton(
                    enabled = track.previewUrl != null,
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
                    Text(if (previewingId == track.id) "Pause" else "Play")
                }
                Button(
                    enabled = track.previewUrl != null,
                    onClick = { onSelectTrack(track) }
                ) {
                    Text("Add")
                }
            }
        }
    }
}
