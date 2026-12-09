package com.newstar.live

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Appwrite profile-image transport using the platform HTTP API.
 * Supabase remains the source of truth; Appwrite API keys stay server-side.
 */
internal object NativeAppwriteMedia {
    private const val ENDPOINT = "https://sgp.cloud.appwrite.io/v1"
    private const val PROJECT_ID = "6b161cb9001f0ea319ad"
    private const val BUCKET_ID = "avatars"
    private const val MAX_PROFILE_IMAGE_BYTES = 5 * 1024 * 1024
    private const val CRLF = "\r\n"

    @Suppress("UNUSED_PARAMETER")
    suspend fun uploadPublicImage(
        context: Context,
        session: NativeSession,
        assetType: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): String = withContext(Dispatchers.IO) {
        require(assetType == "avatar" || assetType == "profile_cover") {
            "Profile asset type अमान्य है।"
        }
        require(bytes.size in 1..MAX_PROFILE_IMAGE_BYTES) {
            "Profile image 5 MB से छोटी होनी चाहिए।"
        }
        val normalizedMime = mimeType.substringBefore(';').trim().lowercase()
        require(normalizedMime in setOf(
            "image/jpeg", "image/png", "image/webp", "image/avif",
            "image/gif", "image/heic", "image/heif"
        )) { "यह image format Appwrite पर समर्थित नहीं है।" }
        require(fileName.matches(Regex("[A-Za-z0-9._-]{1,180}"))) {
            "Image filename अमान्य है।"
        }

        val token = NativeSupabase.invokeFunction(
            "appwrite-auth-bridge",
            JSONObject(),
            session
        )
        require(token.optString("userId") == session.userId) {
            "Appwrite session user और New Star account match नहीं करते।"
        }

        val sessionConnection = (URL("$ENDPOINT/account/sessions/token")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("X-Appwrite-Project", PROJECT_ID)
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        val tokenBody = JSONObject()
            .put("tokenId", token.getString("tokenId"))
            .put("secret", token.getString("secret"))
        sessionConnection.outputStream.use {
            it.write(tokenBody.toString().toByteArray(Charsets.UTF_8))
        }
        val sessionCode = sessionConnection.responseCode
        val sessionResponse = (if (sessionCode in 200..299) {
            sessionConnection.inputStream
        } else {
            sessionConnection.errorStream
        })?.bufferedReader()?.use { it.readText() }.orEmpty()
        val cookies = sessionConnection.headerFields.entries
            .firstOrNull { it.key?.equals("Set-Cookie", ignoreCase = true) == true }
            ?.value.orEmpty()
            .mapNotNull { it.substringBefore(';').takeIf(String::isNotBlank) }
            .joinToString("; ")
        sessionConnection.disconnect()
        if (sessionCode !in 200..299 || cookies.isBlank()) {
            val detail = try { JSONObject(sessionResponse).optString("message") }
            catch (_: Exception) { "" }
            throw IllegalStateException(detail.ifBlank {
                "Appwrite sign-in failed ($sessionCode)."
            })
        }

        val fileId = UUID.randomUUID().toString()
        val boundary = "NewStar-" + UUID.randomUUID().toString()
        val body = ByteArrayOutputStream()
        fun field(name: String, value: String) {
            body.write("--$boundary$CRLF".toByteArray(Charsets.UTF_8))
            body.write("Content-Disposition: form-data; name=\"$name\"$CRLF$CRLF".toByteArray(Charsets.UTF_8))
            body.write(value.toByteArray(Charsets.UTF_8))
            body.write(CRLF.toByteArray(Charsets.UTF_8))
        }
        field("fileId", fileId)
        field("permissions[]", "read(\"any\")")
        body.write("--$boundary$CRLF".toByteArray(Charsets.UTF_8))
        body.write("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"$CRLF".toByteArray(Charsets.UTF_8))
        body.write("Content-Type: $normalizedMime$CRLF$CRLF".toByteArray(Charsets.UTF_8))
        body.write(bytes)
        body.write(CRLF.toByteArray(Charsets.UTF_8))
        body.write("--$boundary--$CRLF".toByteArray(Charsets.UTF_8))

        val upload = (URL("$ENDPOINT/storage/buckets/$BUCKET_ID/files")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 90000
            doOutput = true
            setRequestProperty("X-Appwrite-Project", PROJECT_ID)
            setRequestProperty("Cookie", cookies)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("X-Appwrite-ID", fileId)
            setRequestProperty("Content-Range", "bytes 0-" + (bytes.size - 1) + "/" + bytes.size)
        }
        upload.outputStream.use { it.write(body.toByteArray()) }
        val uploadCode = upload.responseCode
        val uploadResponse = (if (uploadCode in 200..299) {
            upload.inputStream
        } else {
            upload.errorStream
        })?.bufferedReader()?.use { it.readText() }.orEmpty()
        upload.disconnect()
        if (uploadCode !in 200..299) {
            val detail = try { JSONObject(uploadResponse).optString("message") }
            catch (_: Exception) { "" }
            throw IllegalStateException(detail.ifBlank {
                "Appwrite image upload failed ($uploadCode)."
            })
        }

        "$ENDPOINT/storage/buckets/$BUCKET_ID/files/$fileId/view?project=$PROJECT_ID"
    }
}
