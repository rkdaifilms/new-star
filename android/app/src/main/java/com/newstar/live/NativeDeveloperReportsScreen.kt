package com.newstar.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class NativeDeveloperReportsState(
    val checkingAccess: Boolean = true,
    val isOwner: Boolean = false,
    val loading: Boolean = false,
    val reports: List<JSONObject> = emptyList(),
    val tickets: List<JSONObject> = emptyList(),
    val musicReviews: List<JSONObject> = emptyList(),
    val copyrightClaims: List<JSONObject> = emptyList(),
    val busyMusicReviewId: String? = null,
    val busyCopyrightClaimId: String? = null,
    val busyReportId: String? = null,
    val busyTicketId: String? = null,
    val error: String? = null,
    val message: String? = null
)

class NativeDeveloperReportsRepository {
    suspend fun load(session: NativeSession): List<JSONObject> {
        val access = NativeSupabase.invokeFunction(
            "admin-overview",
            JSONObject().put("action", "check_owner_access"),
            session
        )
        if (!access.optBoolean("ok") || !access.optBoolean("is_owner")) {
            throw SecurityException("Developer Owner access नहीं है। यह screen केवल verified owner account के लिए है।")
        }
        val response = NativeSupabase.invokeFunction(
            "admin-overview",
            JSONObject().put("action", "list_content_reports"),
            session
        )
        if (!response.optBoolean("ok")) {
            throw IllegalStateException(response.optString("error").ifBlank { "Reports लोड नहीं हुईं।" })
        }
        val rows = response.optJSONArray("reports") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
    }

    suspend fun issueWarning(session: NativeSession, targetUserId: String, reportId: String): Boolean {
        val response = NativeSupabase.invokeFunction(
            "support-desk",
            JSONObject().put("action", "issue_user_warning")
                .put("target_user_id", targetUserId)
                .put("report_id", reportId)
                .put("message", "हमारी अधिकृत टीम ने Community Guidelines से संबंधित report की समीक्षा की है। कृपया New Star के नियमों का पालन करें। यदि आपको लगता है कि यह notice गलती से आया है, तो Help Center में appeal करें।"),
            session
        )
        if (!response.optBoolean("ok")) throw IllegalStateException(response.optString("error").ifBlank { "Warning notification नहीं भेजी गई।" })
        return response.optBoolean("notification_sent")
    }

    suspend fun loadMusicReviews(session: NativeSession): List<JSONObject> {
        val response = NativeSupabase.invokeFunction(
            "music-catalog-admin", JSONObject().put("action", "list_pending"), session
        )
        if (!response.optBoolean("ok")) throw IllegalStateException(
            response.optString("error").ifBlank { "Music rights reviews लोड नहीं हुए।" }
        )
        val rows = response.optJSONArray("reviews") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
    }

    suspend fun decideMusicReview(
        session: NativeSession,
        reviewId: String,
        approve: Boolean,
        rejectionReason: String = ""
    ): Boolean {
        val response = NativeSupabase.invokeFunction(
            "music-catalog-admin",
            JSONObject()
                .put("action", if (approve) "approve_track" else "reject_track")
                .put("review_id", reviewId)
                .put("rejection_reason", rejectionReason)
                .put("catalog_distribution_allowed", true)
                .put("video_synchronization_allowed", true),
            session
        )
        if (!response.optBoolean("ok")) throw IllegalStateException(
            response.optString("error").ifBlank { "Music review update नहीं हुआ।" }
        )
        return true
    }

    suspend fun loadCopyrightClaims(session: NativeSession): List<JSONObject> {
        val response = NativeSupabase.invokeFunction(
            "music-copyright-claims", JSONObject().put("action", "list_pending_claims"), session
        )
        if (!response.optBoolean("ok")) throw IllegalStateException(
            response.optString("error").ifBlank { "Copyright claims लोड नहीं हुए।" }
        )
        val rows = response.optJSONArray("claims") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
    }

    suspend fun reviewCopyrightClaim(
        session: NativeSession,
        claimId: String,
        confirm: Boolean,
        note: String
    ) {
        val response = NativeSupabase.invokeFunction(
            "music-copyright-claims",
            JSONObject().put("action", "review_claim")
                .put("claim_id", claimId)
                .put("decision", if (confirm) "confirm" else "dismiss")
                .put("review_note", note.trim()),
            session
        )
        if (!response.optBoolean("ok")) throw IllegalStateException(
            response.optString("error").ifBlank { "Copyright claim review save नहीं हुई।" }
        )
    }

    suspend fun loadTickets(session: NativeSession): List<JSONObject> {
        val response = NativeSupabase.invokeFunction("support-desk", JSONObject().put("action", "list_owner_tickets"), session)
        if (!response.optBoolean("ok")) throw IllegalStateException(response.optString("error").ifBlank { "Support tickets लोड नहीं हुए।" })
        val rows = response.optJSONArray("tickets") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
    }

    suspend fun reviewTicket(session: NativeSession, ticketId: String, status: String, resolution: String): JSONObject {
        require(status in setOf("in_progress", "waiting_for_user", "resolved", "closed"))
        val response = NativeSupabase.invokeFunction(
            "support-desk",
            JSONObject().put("action", "review_ticket").put("ticket_id", ticketId)
                .put("status", status).put("resolution", resolution),
            session
        )
        if (!response.optBoolean("ok")) throw IllegalStateException(response.optString("error").ifBlank { "Ticket update नहीं हुआ।" })
        return response.optJSONObject("ticket") ?: throw IllegalStateException("Updated ticket missing")
    }

    suspend fun review(session: NativeSession, reportId: String, status: String): JSONObject {
        require(status in setOf("reviewing", "actioned", "dismissed"))
        val response = NativeSupabase.invokeFunction(
            "admin-overview",
            JSONObject()
                .put("action", "review_content_report")
                .put("report_id", reportId)
                .put("status", status),
            session
        )
        if (!response.optBoolean("ok")) {
            throw IllegalStateException(response.optString("error").ifBlank { "Review save नहीं हुई।" })
        }
        return response.optJSONObject("report")
            ?: throw IllegalStateException("Server ने updated report वापस नहीं भेजी।")
    }
}

class NativeDeveloperReportsViewModel(
    private val repository: NativeDeveloperReportsRepository = NativeDeveloperReportsRepository()
) : ViewModel() {
    var state by mutableStateOf(NativeDeveloperReportsState())
        private set

    fun load(session: NativeSession) {
        if (state.loading) return
        state = state.copy(checkingAccess = true, loading = true, error = null, message = null)
        viewModelScope.launch {
            try {
                val reports = repository.load(session)
                val tickets = repository.loadTickets(session)
                val musicReviews = repository.loadMusicReviews(session)
                val copyrightClaims = repository.loadCopyrightClaims(session)
                state = NativeDeveloperReportsState(
                    checkingAccess = false,
                    isOwner = true,
                    reports = reports,
                    tickets = tickets,
                    musicReviews = musicReviews,
                    copyrightClaims = copyrightClaims,
                    message = if (reports.isEmpty() && tickets.isEmpty() && musicReviews.isEmpty() && copyrightClaims.isEmpty()) "अभी कोई report, support ticket या music review pending नहीं है।" else null
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                state = NativeDeveloperReportsState(
                    checkingAccess = false,
                    isOwner = false,
                    error = error.message ?: "Developer reports लोड नहीं हुईं।"
                )
            }
        }
    }

    fun decideMusicReview(session: NativeSession, review: JSONObject, approve: Boolean) {
        if (state.busyMusicReviewId != null || state.busyReportId != null || state.busyTicketId != null) return
        val id = review.optString("id")
        state = state.copy(busyMusicReviewId = id, error = null, message = null)
        viewModelScope.launch {
            try {
                repository.decideMusicReview(
                    session, id, approve,
                    if (approve) "" else "Rights evidence is incomplete or could not be verified by the owner."
                )
                state = state.copy(
                    musicReviews = state.musicReviews.filterNot { it.optString("id") == id },
                    busyMusicReviewId = null,
                    message = if (approve) "Track को catalog और video-sync permission के लिए approve किया गया।" else "Track reject हुआ और inactive रहेगा।"
                )
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                state = state.copy(busyMusicReviewId = null, error = error.message ?: "Music review update नहीं हुआ।")
            }
        }
    }

    fun reviewCopyrightClaim(session: NativeSession, claim: JSONObject, confirm: Boolean, note: String) {
        if (state.busyCopyrightClaimId != null || state.busyReportId != null || state.busyTicketId != null || state.busyMusicReviewId != null) return
        val id = claim.optString("id")
        state = state.copy(busyCopyrightClaimId = id, error = null, message = null)
        viewModelScope.launch {
            try {
                repository.reviewCopyrightClaim(session, id, confirm, note)
                state = state.copy(
                    copyrightClaims = state.copyrightClaims.filterNot { it.optString("id") == id },
                    busyCopyrightClaimId = null,
                    message = if (confirm) {
                        "Copyright claim confirm हुआ। Track और उससे जुड़े वीडियो unavailable रहेंगे।"
                    } else {
                        "Claim dismiss हुआ; track फिर भी सुरक्षित रूप से unavailable रहेगा।"
                    }
                )
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                state = state.copy(busyCopyrightClaimId = null, error = error.message ?: "Copyright claim review save नहीं हुई।")
            }
        }
    }

    fun issueWarning(session: NativeSession, report: JSONObject) {
        if (state.busyReportId != null || state.busyTicketId != null) return
        val reportId = report.optString("id")
        state = state.copy(busyReportId = reportId, error = null, message = null)
        viewModelScope.launch {
            try {
                val sent = repository.issueWarning(session, report.optString("target_id"), reportId)
                state = state.copy(busyReportId = null, message = if (sent) "Community warning notification भेज दी गई।" else "Warning भेजने की पुष्टि नहीं मिली।")
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { state = state.copy(busyReportId = null, error = error.message ?: "Warning नहीं भेजी गई।") }
        }
    }

    fun reviewTicket(session: NativeSession, ticketId: String, status: String, resolution: String = "") {
        if (state.busyTicketId != null || state.busyReportId != null) return
        state = state.copy(busyTicketId = ticketId, error = null, message = null)
        viewModelScope.launch {
            try {
                val updated = repository.reviewTicket(session, ticketId, status, resolution)
                val tickets = state.tickets.map { row ->
                    if (row.optString("id") == ticketId) JSONObject(row.toString())
                        .put("status", updated.optString("status"))
                        .put("resolution", updated.optString("resolution")) else row
                }
                state = state.copy(tickets = tickets, busyTicketId = null,
                    message = "Support ticket की स्थिति अपडेट हुई। यूज़र को notification भेजने का प्रयास किया गया।")
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                state = state.copy(busyTicketId = null, error = error.message ?: "Ticket update नहीं हुआ।")
            }
        }
    }

    fun review(session: NativeSession, reportId: String, status: String) {
        if (state.busyReportId != null) return
        state = state.copy(busyReportId = reportId, error = null, message = null)
        viewModelScope.launch {
            try {
                val updated = repository.review(session, reportId, status)
                val reports = state.reports.map { row ->
                    if (row.optString("id") == reportId) {
                        JSONObject(row.toString())
                            .put("status", updated.optString("status"))
                            .put("reviewed_by", updated.optString("reviewed_by"))
                            .put("reviewed_at", updated.optString("reviewed_at"))
                    } else row
                }
                state = state.copy(
                    reports = reports,
                    busyReportId = null,
                    message = if (updated.optBoolean("audit_logged")) {
                        "Report status '${status}' सेव हुआ और audit log दर्ज है।"
                    } else {
                        updated.optString("audit_warning").ifBlank {
                            "Report status सेव हुआ, लेकिन audit log की जाँच जरूरी है।"
                        }
                    }
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                state = state.copy(
                    busyReportId = null,
                    error = error.message ?: "Review save नहीं हुई।"
                )
            }
        }
    }
}

@Composable
fun NativeDeveloperReportsScreen(
    session: NativeSession,
    onBack: () -> Unit,
    viewModel: NativeDeveloperReportsViewModel = viewModel(key = "developer-reports-${session.userId}")
) {
    val state = viewModel.state
    var warningConfirmation by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<JSONObject?>(null) }
    var copyrightReviewSelection by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Pair<JSONObject, Boolean>?>(null) }
    var copyrightReviewNote by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    LaunchedEffect(session.userId) { viewModel.load(session) }

    Column(
        Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Developer · Safety & Music Rights", style = MaterialTheme.typography.titleLarge)
                Text("Owner-only reports, support and music-license review", style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(onClick = onBack) { Text("Back") }
        }
        if (state.loading) {
            CircularProgressIndicator()
            Text(if (state.checkingAccess) "Owner access जाँचा जा रहा है…" else "Reports लोड हो रही हैं…")
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (!state.loading && state.isOwner) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${state.reports.size} recent reports", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { viewModel.load(session) }, enabled = state.busyReportId == null && state.busyTicketId == null && state.busyMusicReviewId == null && state.busyCopyrightClaimId == null) {
                    Text("Refresh")
                }
            }
            LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text("Copyright claims · ${state.copyrightClaims.size}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "नई claim मिलने पर track और उससे जुड़े वीडियो पहले ही quarantine हो चुके होते हैं। यहाँ केवल evidence review और audit decision होता है; dismiss करने से भी गाना अपने-आप दोबारा चालू नहीं होगा।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                items(state.copyrightClaims, key = { "claim-${it.optString("id")}" }) { claim ->
                    val claimId = claim.optString("id")
                    val track = claim.optJSONObject("track") ?: JSONObject()
                    val busy = state.busyCopyrightClaimId == claimId
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(track.optString("title", "Unknown track"), style = MaterialTheme.typography.titleMedium)
                            Text(track.optString("artist"), style = MaterialTheme.typography.bodyMedium)
                            Text("Provider: ${claim.optString("provider")} · ${claim.optString("provider_track_id")}", style = MaterialTheme.typography.bodySmall)
                            Text("Claim: ${claim.optString("claim_reference")} · ${claim.optString("claim_type")}", style = MaterialTheme.typography.labelLarge)
                            Text("Evidence: ${claim.optString("evidence_url")}", style = MaterialTheme.typography.bodySmall)
                            Text("Reported: ${claim.optString("created_at")}", style = MaterialTheme.typography.bodySmall)
                            Text("Track status: quarantined · License revoked · Linked videos private", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            if (busy) CircularProgressIndicator() else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        copyrightReviewSelection = claim to true
                                        copyrightReviewNote = ""
                                    }) { Text("Confirm claim") }
                                    OutlinedButton(onClick = {
                                        copyrightReviewSelection = claim to false
                                        copyrightReviewNote = ""
                                    }) { Text("Dismiss claim") }
                                }
                            }
                        }
                    }
                }
                item {
                    Text("Music rights approval queue · ${state.musicReviews.size}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "सिर्फ तभी approve करें जब license, rights holder, New Star catalog distribution और creator video synchronization की अनुमति असली स्रोत पर जाँच ली गई हो।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(state.musicReviews, key = { "music-${it.optString("id")}" }) { review ->
                    val reviewId = review.optString("id")
                    val track = review.optJSONObject("track") ?: JSONObject()
                    val busy = state.busyMusicReviewId == reviewId
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(track.optString("title", "Untitled track"), style = MaterialTheme.typography.titleMedium)
                            Text(track.optString("artist"), style = MaterialTheme.typography.bodyMedium)
                            Text("Provider: ${track.optString("provider")} · ${track.optString("duration_seconds")} sec", style = MaterialTheme.typography.bodySmall)
                            Text("Rights holder: ${review.optString("rights_holder")}", style = MaterialTheme.typography.bodySmall)
                            Text("License: ${review.optString("license_reference")}", style = MaterialTheme.typography.bodySmall)
                            Text("Evidence: ${review.optString("evidence_url")}", style = MaterialTheme.typography.bodySmall)
                            Text("Source: ${review.optString("provider_track_page")}", style = MaterialTheme.typography.bodySmall)
                            Text("Status: pending · Video use remains blocked", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "Activation locked: final rights approval must be completed by an adult-authorized legal reviewer. This queue does not grant music rights.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
                item {
                    Text("Support tickets · ${state.tickets.size}", style = MaterialTheme.typography.titleMedium)
                }
                items(state.tickets, key = { "ticket-${it.optString("id")}" }) { ticket ->
                    val id = ticket.optString("id")
                    val busy = state.busyTicketId == id
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(ticket.optString("subject"), style = MaterialTheme.typography.titleMedium)
                            Text("${ticket.optString("category")} · ${ticket.optString("priority")} · ${ticket.optString("status")}", style = MaterialTheme.typography.labelLarge)
                            Text(ticket.optString("description"))
                            Text("User: ${ticket.optString("user_id")} · ${ticket.optString("created_at")}", style = MaterialTheme.typography.bodySmall)
                            if (busy) CircularProgressIndicator() else {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { viewModel.reviewTicket(session,id,"in_progress") }) { Text("In progress") }
                                    OutlinedButton(onClick = { viewModel.reviewTicket(session,id,"waiting_for_user") }) { Text("Need info") }
                                    Button(onClick = { viewModel.reviewTicket(session,id,"resolved","Support team ने आपकी request की समीक्षा कर समाधान अपडेट किया है।") }) { Text("Resolve") }
                                }
                                OutlinedButton(onClick = { viewModel.reviewTicket(session,id,"closed") }) { Text("Close ticket") }
                            }
                            ticket.optString("resolution").takeIf { it.isNotBlank() && it!="null" }?.let { Text("Resolution: $it") }
                        }
                    }
                }
                item { Text("Content reports · ${state.reports.size}", style = MaterialTheme.typography.titleMedium) }
                items(state.reports, key = { it.optString("id") }) { report ->
                    val id = report.optString("id")
                    val busy = state.busyReportId == id
                    Card(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "${report.optString("target_type")} · ${report.optString("reason")}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text("Target: ${report.optString("target_id")}", style = MaterialTheme.typography.bodySmall)
                            Text("Status: ${report.optString("status")}", style = MaterialTheme.typography.labelLarge)
                            val details = report.optString("details")
                            if (details.isNotBlank() && details != "null") Text(details)
                            Text("Reporter: ${report.optString("reporter_id")}", style = MaterialTheme.typography.bodySmall)
                            Text("Submitted: ${report.optString("created_at")}", style = MaterialTheme.typography.bodySmall)
                            if (busy) {
                                CircularProgressIndicator()
                            } else {
                                Text("Review decision", style = MaterialTheme.typography.labelLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { viewModel.review(session, id, "reviewing") }) { Text("Reviewing") }
                                    Button(onClick = { viewModel.review(session, id, "actioned") }) { Text("Actioned") }
                                    OutlinedButton(onClick = { viewModel.review(session, id, "dismissed") }) { Text("Dismiss") }
                                    if (report.optString("target_type") == "user" && report.optString("status") == "actioned") {
                                        OutlinedButton(onClick = { warningConfirmation = report }) { Text("Send warning") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Text(
                "Status update audit होता है। 'Actioned' status अपने-आप content delete या account suspend नहीं करता।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (!state.loading && !state.isOwner && state.error == null) {
            Text("यह सुविधा केवल verified Developer Owner के लिए उपलब्ध है।")
        }
    }
    copyrightReviewSelection?.let { (claim, confirm) ->
        AlertDialog(
            onDismissRequest = { copyrightReviewSelection = null },
            title = { Text(if (confirm) "Confirm copyright claim" else "Dismiss copyright claim") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Claim ${claim.optString("claim_reference")} · ${claim.optString("claim_type")}")
                    Text(
                        if (confirm) "Evidence के आधार पर claim valid है। Track और affected videos unavailable रहेंगे।"
                        else "Evidence के आधार पर यह claim dismiss किया जा रहा है। Safety के लिए track फिर भी unavailable रहेगा।",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = copyrightReviewNote,
                        onValueChange = { copyrightReviewNote = it.take(1000) },
                        label = { Text("Review note (required)") },
                        minLines = 2,
                        enabled = state.busyCopyrightClaimId == null
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = copyrightReviewNote.trim().length >= 5 && state.busyCopyrightClaimId == null,
                    onClick = {
                        viewModel.reviewCopyrightClaim(session, claim, confirm, copyrightReviewNote)
                        copyrightReviewSelection = null
                    }
                ) { Text(if (confirm) "Confirm" else "Dismiss") }
            },
            dismissButton = {
                TextButton(onClick = { copyrightReviewSelection = null }) { Text("Cancel") }
            }
        )
    }
    warningConfirmation?.let { report ->
        AlertDialog(
            onDismissRequest = { warningConfirmation = null },
            title = { Text("Send community warning?") },
            text = { Text("यह notice केवल actioned user report पर भेजा जाएगा। पहले report की निष्पक्ष समीक्षा की पुष्टि करें।") },
            confirmButton = {
                Button(onClick = {
                    warningConfirmation = null
                    viewModel.issueWarning(session, report)
                }) { Text("Confirm and send") }
            },
            dismissButton = { TextButton(onClick = { warningConfirmation = null }) { Text("Cancel") } }
        )
    }
}
