package com.newstar.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import org.json.JSONArray
import org.json.JSONObject

data class NativeHelpMessage(val role: String, val content: String)

data class NativeHelpCenterUiState(
    val messages: List<NativeHelpMessage> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

class NativeHelpCenterRepository {
    suspend fun ask(session: NativeSession, messages: List<NativeHelpMessage>): String {
        require(messages.isNotEmpty() && messages.size <= 10) { "Help message history अमान्य है।" }
        val payload = JSONArray()
        messages.forEach { message ->
            require(message.role == "user" || message.role == "assistant") {
                "Help message role अमान्य है।"
            }
            require(message.content.isNotBlank() && message.content.length <= 8000) {
                "Message खाली है या 8,000 अक्षरों से लंबा है।"
            }
            payload.put(JSONObject().put("role", message.role).put("content", message.content))
        }
        require(messages.last().role == "user") { "पहले अपना सवाल भेजें।" }
        require(messages.sumOf { it.content.length } <= 20_000) { "Conversation बहुत लंबी है। नया chat शुरू करें।" }

        val response = NativeSupabase.invokeFunction(
            "ai-gateway",
            JSONObject().put("messages", payload).put("mode", "help"),
            session
        )
        if (!response.optBoolean("ok")) {
            throw IllegalStateException(response.optString("error").ifBlank { "Help Center AI अभी उपलब्ध नहीं है।" })
        }
        return response.optString("answer").trim().also {
            require(it.isNotBlank()) { "Help Center AI ने खाली जवाब दिया।" }
        }
    }
}

class NativeHelpCenterViewModel(
    private val repository: NativeHelpCenterRepository = NativeHelpCenterRepository()
) : ViewModel() {
    var uiState by mutableStateOf(NativeHelpCenterUiState())
        private set

    fun clearConversation() {
        if (!uiState.isLoading) uiState = NativeHelpCenterUiState()
    }

    fun send(session: NativeSession, text: String) {
        val message = text.trim()
        if (uiState.isLoading || message.isBlank()) return
        if (message.length > 8000) {
            uiState = uiState.copy(error = "सवाल 8,000 अक्षरों से छोटा रखें।")
            return
        }
        val history = (uiState.messages + NativeHelpMessage("user", message)).takeLast(10)
        submit(session, history)
    }

    fun retry(session: NativeSession) {
        if (uiState.isLoading) return
        val lastUserIndex = uiState.messages.indexOfLast { it.role == "user" }
        if (lastUserIndex < 0) return
        val retryHistory = uiState.messages.take(lastUserIndex + 1).takeLast(10)
        submit(session, retryHistory)
    }

    private fun submit(session: NativeSession, history: List<NativeHelpMessage>) {
        uiState = uiState.copy(messages = history, isLoading = true, error = null)
        viewModelScope.launch {
            try {
                val answer = repository.ask(session, history.takeLast(10))
                uiState = uiState.copy(
                    messages = (history + NativeHelpMessage("assistant", answer)).takeLast(10),
                    isLoading = false,
                    error = null
                )
            } catch (error: Exception) {
                uiState = uiState.copy(
                    isLoading = false,
                    error = error.message ?: "Help Center AI का जवाब नहीं मिला। फिर कोशिश करें।"
                )
            }
        }
    }
}

@Composable
fun NativeHelpCenterScreen(session: NativeSession) {
    val vm: NativeHelpCenterViewModel = viewModel(key = "help-center-${session.userId}")
    val state = vm.uiState
    var draft by remember(session.userId) { mutableStateOf("") }
    var showTicketForm by remember(session.userId) { mutableStateOf(false) }
    var ticketCategory by remember(session.userId) { mutableStateOf("bug") }
    var ticketSubject by remember(session.userId) { mutableStateOf("") }
    var ticketDetails by remember(session.userId) { mutableStateOf("") }
    var ticketBusy by remember(session.userId) { mutableStateOf(false) }
    var ticketMessage by remember(session.userId) { mutableStateOf("") }
    var ticketRows by remember(session.userId) { mutableStateOf<List<String>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val messageListState = rememberLazyListState()

    fun sendDraft() {
        val question = draft.trim()
        if (question.isNotBlank() && !state.isLoading) {
            vm.send(session, question)
            draft = ""
        }
    }

    LaunchedEffect(state.messages.size, state.isLoading) {
        val visibleItems = state.messages.size + if (state.isLoading) 1 else 0
        if (visibleItems > 0) messageListState.animateScrollToItem(visibleItems - 1)
    }

    Column(
        Modifier.fillMaxSize().imePadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("New Star Help Center", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Account support · Safety · Reports · Warnings",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column {
                TextButton(onClick = { vm.clearConversation(); draft = "" }, enabled = !state.isLoading) {
                    Text("New chat")
                }
                OutlinedButton(onClick = { showTicketForm = !showTicketForm; ticketMessage = "" }) {
                    Text(if (showTicketForm) "Close report" else "Report a problem")
                }
            }
        }
        if (showTicketForm) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Report an app problem", style = MaterialTheme.typography.titleMedium)
                    Text("अपनी समस्या चुनें। आपकी request support queue में जाएगी और status बदलने पर notification मिलेगा। Password, OTP या payment details न लिखें।",
                        style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf("bug" to "Bug", "login" to "Login", "upload" to "Upload", "playback" to "Video", "profile" to "Profile", "live" to "Live").forEach { (value,label) ->
                            AssistChip(onClick = { ticketCategory = value }, label = { Text(if (ticketCategory == value) "✓ $label" else label) })
                        }
                    }
                    OutlinedTextField(
                        value = ticketSubject, onValueChange = { if (it.length <= 140) ticketSubject = it },
                        modifier = Modifier.fillMaxWidth(), label = { Text("समस्या का छोटा शीर्षक") }, singleLine = true
                    )
                    OutlinedTextField(
                        value = ticketDetails, onValueChange = { if (it.length <= 4000) ticketDetails = it },
                        modifier = Modifier.fillMaxWidth(), label = { Text("क्या हुआ? विस्तार से लिखें") },
                        minLines = 3, maxLines = 5
                    )
                    Button(
                        onClick = {
                            if (!ticketBusy) scope.launch {
                                ticketBusy = true; ticketMessage = ""
                                try {
                                    val result = NativeSupabase.invokeFunction(
                                        "support-desk",
                                        JSONObject().put("action", "create_ticket").put("category", ticketCategory)
                                            .put("subject", ticketSubject.trim()).put("description", ticketDetails.trim()),
                                        session
                                    )
                                    if (!result.optBoolean("ok")) throw IllegalStateException(result.optString("error").ifBlank { "Request भेजी नहीं जा सकी।" })
                                    val id = result.optJSONObject("ticket")?.optString("id").orEmpty()
                                    ticketMessage = "आपकी request दर्ज हो गई। Ticket ID: $id"
                                    ticketSubject = ""; ticketDetails = ""
                                } catch (error: Exception) {
                                    ticketMessage = error.message ?: "Support request भेजने में समस्या हुई।"
                                } finally { ticketBusy = false }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !ticketBusy && ticketSubject.trim().length >= 4 && ticketDetails.trim().length >= 10
                    ) { Text(if (ticketBusy) "भेजा जा रहा है…" else "Submit support request") }
                    OutlinedButton(
                        onClick = {
                            if (!ticketBusy) scope.launch {
                                ticketBusy = true; ticketMessage = ""
                                try {
                                    val result = NativeSupabase.invokeFunction("support-desk", JSONObject().put("action", "list_my_tickets"), session)
                                    if (!result.optBoolean("ok")) throw IllegalStateException(result.optString("error").ifBlank { "Tickets लोड नहीं हुए।" })
                                    val rows = result.optJSONArray("tickets")
                                    ticketRows = if (rows == null) emptyList() else (0 until rows.length()).mapNotNull { i ->
                                        rows.optJSONObject(i)?.let { "#${it.optString("id")} · ${it.optString("subject")} — ${it.optString("status")}" }
                                    }
                                    if (ticketRows.isEmpty()) ticketMessage = "आपकी कोई पुरानी support request नहीं है।"
                                } catch (error: Exception) { ticketMessage = error.message ?: "Tickets लोड नहीं हुए।" }
                                finally { ticketBusy = false }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(), enabled = !ticketBusy
                    ) { Text("My support requests") }
                    if (ticketMessage.isNotBlank()) Text(ticketMessage, color = MaterialTheme.colorScheme.primary)
                    ticketRows.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                "यह support assistant है, Creator Studio नहीं। यह report लिखने और app के steps समझाने में मदद करता है; किसी account पर खुद warning, ban या content removal नहीं करता। Password, OTP या API key कभी साझा न करें।",
                Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (state.messages.isEmpty()) {
            Text("आप किस चीज़ में मदद चाहते हैं?", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(onClick = { draft = "मेरा account login नहीं हो रहा। मुझे सुरक्षित तरीके से क्या जाँचना चाहिए?" }, label = { Text("Login help") })
                AssistChip(onClick = { draft = "New Star पर किसी video या comment की report कैसे करूँ?" }, label = { Text("Report") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(onClick = { draft = "मेरे upload में समस्या आ रही है। कौन-से troubleshooting steps अपनाऊँ?" }, label = { Text("Upload issue") })
                AssistChip(onClick = { draft = "मुझे New Star की privacy और blocked accounts settings समझाएँ।" }, label = { Text("Privacy") })
            }
        }
        LazyColumn(
            state = messageListState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(state.messages, key = { index, item -> "${index}-${item.role}" }) { _, item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (item.role == "user") MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            if (item.role == "user") "You" else "New Star Help Center AI",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(item.content, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (state.isLoading) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator()
                        Text("आपके सवाल का जवाब तैयार हो रहा है…")
                    }
                }
            }
        }
        state.error?.let { message ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Column(Modifier.padding(10.dp)) {
                    Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
                    TextButton(
                        onClick = { vm.retry(session) },
                        enabled = !state.isLoading && state.messages.lastOrNull()?.role == "user"
                    ) { Text("Retry") }
                }
            }
        }
        OutlinedTextField(
            value = draft,
            onValueChange = { if (it.length <= 8000) draft = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Account या app support के बारे में पूछें") },
            minLines = 2,
            maxLines = 4,
            enabled = !state.isLoading,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { sendDraft() })
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            NativeInboxVoiceInputButton(
                enabled = !state.isLoading,
                onRecognized = { recognized ->
                    val existing = draft.trim()
                    draft = listOf(existing, recognized.trim())
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                }
            )
            Button(
                onClick = { sendDraft() },
                modifier = Modifier.weight(1f),
                enabled = !state.isLoading && draft.isNotBlank()
            ) {
                Text(if (state.isLoading) "Please wait…" else "Send to Help Center")
            }
        }
    }
}
