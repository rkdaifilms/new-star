package com.newstar.live

import android.content.Context
import io.appwrite.Channel
import io.appwrite.ID
import io.appwrite.Permission
import io.appwrite.Query
import io.appwrite.Role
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

    suspend fun loadForUser(): List<InboxMessage> = withContext(Dispatchers.IO) {
        verifyIdentity()
        val sent = rowsFor("sender_id", session.userId)
        val received = rowsFor("recipient_id", session.userId)
        (sent + received).distinctBy { it.id }.map(::rowToMessage)
            .sortedByDescending { it.createdAt }
    }

    suspend fun loadConversation(conversationId: String): List<InboxMessage> = withContext(Dispatchers.IO) {
        verifyIdentity()
        tables.listRows(
            databaseId = NativeAppwrite.ASSET_DATABASE_ID,
            tableId = NativeAppwrite.CHAT_TABLE_ID,
            queries = listOf(
                Query.equal("conversation_id", conversationId),
                Query.orderAsc("created_at"),
                Query.limit(300)
            )
        ).rows.map(::rowToMessage).sortedBy { it.createdAt }
    }

    suspend fun sendText(peerId: String, conversationId: String, text: String) = withContext(Dispatchers.IO) {
        verifyIdentity()
        require(peerId.isNotBlank() && peerId != session.userId) { "Recipient अमान्य है।" }
        val clean = text.trim()
        require(clean.isNotEmpty() && clean.length <= 2000) { "Message 1 से 2000 अक्षर का होना चाहिए।" }
        tables.createRow(
            databaseId = NativeAppwrite.ASSET_DATABASE_ID,
            tableId = NativeAppwrite.CHAT_TABLE_ID,
            rowId = ID.unique(),
            data = mapOf(
                "conversation_id" to conversationId,
                "sender_id" to session.userId,
                "recipient_id" to peerId,
                "body" to clean,
                "created_at" to Instant.now().toString()
            ),
            permissions = listOf(
                Permission.read(Role.user(session.userId)),
                Permission.read(Role.user(peerId)),
                Permission.update(Role.user(peerId))
            )
        )
    }

    suspend fun markRead(conversationId: String) = withContext(Dispatchers.IO) {
        verifyIdentity()
        val unread = tables.listRows(
            databaseId = NativeAppwrite.ASSET_DATABASE_ID,
            tableId = NativeAppwrite.CHAT_TABLE_ID,
            queries = listOf(
                Query.equal("conversation_id", conversationId),
                Query.equal("recipient_id", session.userId),
                Query.isNull("read_at"),
                Query.limit(300)
            )
        ).rows
        val now = Instant.now().toString()
        unread.forEach { row ->
            tables.updateRow(
                databaseId = NativeAppwrite.ASSET_DATABASE_ID,
                tableId = NativeAppwrite.CHAT_TABLE_ID,
                rowId = row.id,
                data = mapOf("read_at" to now)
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
                .row()
        ) {
            onChange()
        }
    }
}
