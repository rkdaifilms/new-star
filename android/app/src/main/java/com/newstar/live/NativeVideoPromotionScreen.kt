package com.newstar.live

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
fun NativeVideoPromotionScreen(session: NativeSession) {
    var videos by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var drafts by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var selectedVideoId by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf("") }
    var targetCountries by remember { mutableStateOf("NP") }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        loading = true
        error = ""
        try {
            val ownVideos = NativeSupabase.get(
                "/rest/v1/videos?select=id,caption,video_type,views_count,created_at,processing_status,visibility,audience_type,music_copyright_status&user_id=eq.${Uri.encode(session.userId)}&processing_status=eq.published&visibility=eq.public&audience_type=eq.all&music_copyright_status=eq.clear&order=created_at.desc&limit=100",
                session
            )
            videos = (0 until ownVideos.length()).mapNotNull { ownVideos.optJSONObject(it) }
            if (videos.none { it.optString("id") == selectedVideoId }) selectedVideoId = ""
        } catch (e: Exception) {
            videos = emptyList()
            error = e.message ?: "आपके प्रकाशित वीडियो लोड नहीं हो सके।"
        }
        try {
            val ownDrafts = NativeSupabase.get(
                "/rest/v1/star_campaigns?select=id,title,video_id,budget_minor,currency,status,payment_status,created_at&owner_id=eq.${Uri.encode(session.userId)}&campaign_kind=eq.video_promotion&order=created_at.desc&limit=30",
                session
            )
            drafts = (0 until ownDrafts.length()).mapNotNull { ownDrafts.optJSONObject(it) }
        } catch (e: Exception) {
            if (error.isBlank()) error = e.message ?: "Promotion drafts लोड नहीं हुए।"
        }
        loading = false
    }

    LaunchedEffect(session.userId) { reload() }

    val filteredVideos = remember(videos, search) {
        val term = search.trim()
        if (term.isBlank()) videos else videos.filter {
            it.optString("caption").contains(term, ignoreCase = true) ||
                it.optString("id").contains(term, ignoreCase = true)
        }
    }
    val selectedVideo = videos.firstOrNull { it.optString("id") == selectedVideoId }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Promote & Boost Video", style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = { scope.launch { reload() } }, enabled = !loading && !saving) { Text("Refresh") }
            }
            Text("अपने प्रकाशित वीडियो को New Star पर प्रमोट करने के लिए सुरक्षित campaign draft बनाएँ।")
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. अपना वीडियो चुनें", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it.take(120) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("अपने वीडियो का नाम या ID खोजें") },
                        singleLine = true
                    )
                    if (filteredVideos.isEmpty() && !loading) {
                        Text("कोई eligible public/published वीडियो नहीं मिला। Copyright status clear होना जरूरी है।",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    filteredVideos.forEach { video ->
                        val id = video.optString("id")
                        Card(
                            Modifier.fillMaxWidth().clickable(enabled = !saving) { selectedVideoId = id },
                            colors = CardDefaults.cardColors(
                                containerColor = if (id == selectedVideoId) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(video.optString("caption").ifBlank { "Untitled video" }, fontWeight = FontWeight.SemiBold)
                                    Text("${video.optString("video_type", "video")} · ${video.optLong("views_count")} views",
                                        style = MaterialTheme.typography.bodySmall)
                                    Text("ID: $id", style = MaterialTheme.typography.labelSmall)
                                }
                                RadioButton(selected = id == selectedVideoId, onClick = { selectedVideoId = id }, enabled = !saving)
                            }
                        }
                    }
                    if (selectedVideo != null) {
                        Text("Selected: ${selectedVideo.optString("caption").ifBlank { "Untitled video" }}",
                            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("2. Promotion settings", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = budget,
                        onValueChange = { value -> budget = value.filter { it.isDigit() || it == '.' }.take(12) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Total budget (NPR)") },
                        supportingText = { Text("यह अभी केवल draft budget है; कोई payment नहीं कटेगा।") },
                        singleLine = true,
                        enabled = !saving
                    )
                    OutlinedTextField(
                        value = targetCountries,
                        onValueChange = { targetCountries = it.uppercase().take(100) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Target countries (ISO-2, comma separated)") },
                        singleLine = true,
                        enabled = !saving
                    )
                    Text("Goal: video discovery and views. वास्तविक reach, views या likes की गारंटी नहीं दी जाती।",
                        style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = {
                            scope.launch {
                                saving = true
                                error = ""
                                notice = ""
                                try {
                                    val video = selectedVideo ?: throw IllegalArgumentException("पहले अपना वीडियो चुनें।")
                                    val amount = budget.toBigDecimalOrNull()
                                        ?: throw IllegalArgumentException("सही NPR budget डालें।")
                                    require(amount > BigDecimal.ZERO && amount <= BigDecimal("1000000")) {
                                        "Budget 0 से अधिक और 1,000,000 NPR तक होना चाहिए।"
                                    }
                                    val codes = targetCountries.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct()
                                    require(codes.isNotEmpty() && codes.all { it.matches(Regex("[A-Z]{2}")) }) {
                                        "Target country ISO-2 code में डालें, जैसे NP या IN।"
                                    }
                                    val minor = amount.multiply(BigDecimal("100"))
                                        .setScale(0, RoundingMode.HALF_UP).longValueExact()
                                    val caption = video.optString("caption").ifBlank { "Creator video" }
                                    val payload = JSONObject()
                                        .put("owner_id", session.userId)
                                        .put("campaign_kind", "video_promotion")
                                        .put("title", "Promote: " + caption.take(100))
                                        .put("description", "Creator self-promotion draft. Goal: video discovery and views. Target countries: ${codes.joinToString(",")}. No payment has been collected and no promotion delivery is active.")
                                        .put("brand_name", "Creator self-promotion")
                                        .put("video_id", video.optString("id"))
                                        .put("budget_minor", minor)
                                        .put("currency", "NPR")
                                        .put("target_countries", JSONArray(codes))
                                        .put("status", "draft")
                                        .put("payment_status", "unpaid")
                                        .put("platform_fee_minor", 0)
                                    NativeSupabase.post("/rest/v1/star_campaigns", payload, session)
                                    budget = ""
                                    notice = "Promotion draft सेव हो गया। अभी payment, boost delivery या views खरीदना सक्रिय नहीं है।"
                                    reload()
                                } catch (e: Exception) {
                                    error = e.message ?: "Promotion draft सेव नहीं हुआ।"
                                } finally {
                                    saving = false
                                }
                            }
                        },
                        enabled = !saving && !loading && selectedVideo != null,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (saving) "Saving…" else "Save promotion draft") }
                    if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.primary)
                    Text("Payment gateway और ad-delivery verification जुड़ने के बाद ही paid promotion चालू होगा।",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Text("आपके Promotion Drafts", style = MaterialTheme.typography.titleLarge) }
        if (drafts.isEmpty() && !loading) item { Text("अभी कोई promotion draft नहीं है।") }
        items(drafts, key = { it.optString("id") }) { draft ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(draft.optString("title"), fontWeight = FontWeight.SemiBold)
                    Text("Budget: ${draft.optLong("budget_minor") / 100.0} ${draft.optString("currency", "NPR")}")
                    Text("Status: ${draft.optString("status")} · ${draft.optString("payment_status")}",
                        style = MaterialTheme.typography.bodySmall)
                    Text("Video ID: ${draft.optString("video_id")}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
