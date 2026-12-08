package com.newstar.live

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Appwrite direct-message data access. Profile and social graph data remain in Supabase.
 */
internal class NativeAppwriteChatRepository(
    private val context: Context,
    private val session: NativeSession
) {
    private fun equal(attribute: String, value: String) =
        JSONObject().put("method", "equal")
            .put("attribute", attribute)
            .put("values", JSONArray().put(value))

    private fun order(method: String, attribute: String) =
        JSONObject().put("method", method).put("attribute", attribute)

    private fun limit(value: Int) =
        JSONObject().put("method", "limit").put("values", JSONArray().put(value))

    private fun rowToMessage(row: JSONObject): InboxMessage {
        val data = row.optJSONObject("data") ?: JSONObject()
        val rowId = row.optString("\$id").ifBlank { row.optString("id") }
        return InboxMessage(
            id = "aw:$rowId",
            conversationId = data.optString("conversation_id"),
            senderId = data.optString("sender_id"),
            recipientId = data.optString("recipient_id"),
            body = data.optString("body"),
            mediaPath = data.optString("media_file_id").takeIf { it.isNotBlank() && it != "null" },
            createdAt = data.optString("created_at"),
            readAt = data.optString("read_at").takeIf { it.isNotBlank() && it != "null" }
        )
    }

    private suspend fun rowsFor(field: String, value: String, max: Int = 250) =
        NativeAppwrite.listRows(
            NativeAppwrite.CHAT_TABLE_ID,
            listOf(equal(field, value), order("orderDesc", "created_at"), limit(max))
        )

    private suspend fun attachReadReceipts(messages: List<InboxMessage>): List<InboxMessage> {
        if (messages.none { it.senderId == session.userId }) return messages
        val receipts = NativeAppwrite.listRows(
            NativeAppwrite.CHAT_RECEIPTS_TABLE_ID,
            listOf(equal("sender_id", session.userId), limit(500))
        )
        val readAtByMessage = receipts.associate { row ->
            val data = row.optJSONObject("data") ?: JSONObject()
            data.optString("message_id") to data.optString("read_at")
        }
        return messages.map { message ->
            if (message.senderId == session.userId && message.readAt == null) {
                message.copy(readAt = readAtByMessage[message.id.removePrefix("aw:")])
            } else message
        }
    }

    suspend fun loadForUser(): List<InboxMessage> = withContext(Dispatchers.IO) {
        verifyIdentity()
        val sent = rowsFor("sender_id", session.userId)
        val received = rowsFor("recipient_id", session.userId)
        val messages = (sent + received).distinctBy { it.optString("\$id") }
            .map(::rowToMessage)
            .sortedByDescending { it.createdAt }
        attachReadReceipts(messages)
    }

    suspend fun loadConversation(conversationId: String): List<InboxMessage> = withContext(Dispatchers.IO) {
        verifyIdentity()
        val rows = NativeAppwrite.listRows(
            NativeAppwrite.CHAT_TABLE_ID,
            listOf(
                equal("conversation_id", conversationId),
                order("orderAsc", "created_at"),
                limit(300)
            )
        )
        attachReadReceipts(rows.map(::rowToMessage).sortedBy { it.createdAt })
    }

    suspend fun sendText(peerId: String, conversationId: String, text: String) = withContext(Dispatchers.IO) {
        verifyIdentity()
        require(peerId.isNotBlank() && peerId != session.userId) { "Recipient अमान्य है।" }
        val clean = text.trim()
        require(clean.isNotEmpty() && clean.length <= 2000) {
            "Message 1 से 2000 अक्षर का होना चाहिए।"
        }
        NativeSupabase.invokeFunction(
            "appwrite-chat-bridge",
            JSONObject()
                .put("recipientId", peerId)
                .put("conversationId", conversationId)
                .put("body", clean),
            session
        )
    }

    suspend fun markRead(conversationId: String) = withContext(Dispatchers.IO) {
        verifyIdentity()
        val incoming = NativeAppwrite.listRows(
            NativeAppwrite.CHAT_TABLE_ID,
            listOf(
                equal("conversation_id", conversationId),
                equal("recipient_id", session.userId),
                order("orderAsc", "created_at"),
                limit(300)
            )
        )
        val existingReceipts = NativeAppwrite.listRows(
            NativeAppwrite.CHAT_RECEIPTS_TABLE_ID,
            listOf(
                equal("reader_id", session.userId),
                equal("conversation_id", conversationId),
                limit(300)
            )
        ).mapNotNull { row ->
            row.optJSONObject("data")?.optString("message_id")?.takeIf { it.isNotBlank() }
        }.toSet()

        incoming.forEach { row ->
            val messageId = row.optString("\$id").ifBlank { row.optString("id") }
            if (messageId.isNotBlank() && messageId !in existingReceipts) {
                NativeSupabase.invokeFunction(
                    "appwrite-chat-receipt",
                    JSONObject().put("messageId", messageId),
                    session
                )
            }
        }
    }

    suspend fun verifyIdentity() {
        val accountId = NativeAppwrite.accountId()
        require(accountId == session.userId) {
            "Appwrite account और New Star account अलग हैं।"
        }
    }

    fun subscribe(onChange: () -> Unit): AutoCloseable =
        NativeAppwrite.subscribeChat(onChange)
}
