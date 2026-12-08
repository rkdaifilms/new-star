package com.newstar.live

import android.content.Context
import io.appwrite.Channel
import io.appwrite.row
import io.appwrite.table
import io.appwrite.Query
import io.appwrite.models.Row
import io.appwrite.services.Realtime
import io.appwrite.services.TablesDB
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * Appwrite-only direct-message repository.
 * Supabase remains the legacy read source during the migration window.
 */
internal class NativeAppwriteChatRepository(
    private val context: Context,
    private val session: NativeSession
) {
    private val tables = TablesDB(NativeAppwrite.client(context))

    private fun rowToMessage(row: Row<Map<String, Any>>): InboxMessage {
        val data = row.data
        return InboxMessage(
            id = "aw:${row.id}",
            conversationId = data["conversation_id"]?.toString().orEmpty(),
            senderId = data["sender_id"]?.toString().orEmpty(),
            recipientId = data["recipient_id"]?.toString().orEmpty(),
            body = data["body"]?.toString().orEmpty(),
            mediaPath = data["media_file_id"]?.toString()?.takeIf { it.isNotBlank() },
            createdAt = data["created_at"]?.toString().orEmpty(),
            readAt = data["read_at"]?.toString()?.takeIf { it.isNotBlank() && it != "null" }
        )
    }

    private suspend fun rowsFor(field: String, value: String, limit: Int = 250): List<Row<Map<String, Any>>> {
        val result = tables.listRows(
            databaseId = NativeAppwrite.ASSET_DATABASE_ID,
            tableId = NativeAppwrite.CHAT_TABLE_ID,
            queries = listOf(
                Query.equal(field, value),
                Query.orderDesc("created_at"),
                Query.limit(limit)
            )
        )
        return result.rows
    }

    private suspend fun attachReadReceipts(messages: List<InboxMessage>): List<InboxMessage> {
        if (messages.none { it.senderId == session.userId }) return messages
        val receiptRows = tables.listRows(
            databaseId = NativeAppwrite.ASSET_DATABASE_ID,
            tableId = NativeAppwrite.CHAT_RECEIPTS_TABLE_ID,
            queries = listOf(
                Query.equal("sender_id", session.userId),
                Query.limit(500)
            )
        ).rows
        val readAtByMessage = receiptRows.associate { row ->
            row.data["message_id"].toString() to row.data["read_at"].toString()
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
        val messages = (sent + received).distinctBy { it.id }.map(::rowToMessage)
            .sortedByDescending { it.createdAt }
        attachReadReceipts(messages)
    }

    suspend fun loadConversation(conversationId: String): List<InboxMessage> = withContext(Dispatchers.IO) {
        verifyIdentity()
        val messages = tables.listRows(
            databaseId = NativeAppwrite.ASSET_DATABASE_ID,
            tableId = NativeAppwrite.CHAT_TABLE_ID,
            queries = listOf(
                Query.equal("conversation_id", conversationId),
                Query.orderAsc("created_at"),
                Query.limit(300)
            )
        ).rows.map(::rowToMessage).sortedBy { it.createdAt }
        attachReadReceipts(messages)
    }

    suspend fun sendText(peerId: String, conversationId: String, text: String) = withContext(Dispatchers.IO) {
        verifyIdentity()
        require(peerId.isNotBlank() && peerId != session.userId) { "Recipient अमान्य है।" }
        val clean = text.trim()
        require(clean.isNotEmpty() && clean.length <= 2000) { "Message 1 से 2000 अक्षर का होना चाहिए।" }
        val payload = org.json.JSONObject()
            .put("recipientId", peerId)
            .put("conversationId", conversationId)
            .put("body", clean)
        NativeSupabase.invokeFunction("appwrite-chat-bridge", payload, session)
    }

    suspend fun markRead(conversationId: String) = withContext(Dispatchers.IO) {
        verifyIdentity()
        val incoming = tables.listRows(
            databaseId = NativeAppwrite.ASSET_DATABASE_ID,
            tableId = NativeAppwrite.CHAT_TABLE_ID,
            queries = listOf(
                Query.equal("conversation_id", conversationId),
                Query.equal("recipient_id", session.userId),
                Query.orderAsc("created_at"),
                Query.limit(300)
            )
        ).rows
        val existingReceipts = tables.listRows(
            databaseId = NativeAppwrite.ASSET_DATABASE_ID,
            tableId = NativeAppwrite.CHAT_RECEIPTS_TABLE_ID,
            queries = listOf(
                Query.equal("reader_id", session.userId),
                Query.equal("conversation_id", conversationId),
                Query.limit(300)
            )
        ).rows.mapNotNull { it.data["message_id"]?.toString() }.toSet()
        incoming.filterNot { it.id in existingReceipts }.forEach { row ->
            NativeSupabase.invokeFunction(
                "appwrite-chat-receipt",
                org.json.JSONObject().put("messageId", row.id),
                session
            )
        }
    }

    suspend fun verifyIdentity() {
        val account = io.appwrite.services.Account(NativeAppwrite.client(context)).get()
        require(account.id == session.userId) {
            "Appwrite account और New Star account अलग हैं।"
        }
    }

    fun subscribe(onChange: () -> Unit): io.appwrite.models.RealtimeSubscription {
        val realtime = Realtime(NativeAppwrite.client(context))
        return realtime.subscribe(
            Channel.tablesdb(NativeAppwrite.ASSET_DATABASE_ID)
                .table(NativeAppwrite.CHAT_TABLE_ID)
                .row(),
            Channel.tablesdb(NativeAppwrite.ASSET_DATABASE_ID)
                .table(NativeAppwrite.CHAT_RECEIPTS_TABLE_ID)
                .row(),
            payloadType = Any::class.java,
            callback = { onChange() }
        )
    }
}
