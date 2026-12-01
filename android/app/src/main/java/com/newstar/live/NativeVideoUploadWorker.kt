package com.newstar.live

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.ExistingWorkPolicy
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

object NativeVideoUploadWork {
    private const val CHANNEL_ID = "new_star_video_upload"
    private const val CHANNEL_NAME = "Video uploads"

    fun uniqueName(userId: String): String = NativeVideoUploadPolicy.uniqueWorkName(userId)

    fun enqueue(
        context: Context,
        uri: Uri,
        userId: String,
        title: String,
        description: String,
        category: String,
        visibility: String,
        audienceType: String,
        mediaKind: String,
        affiliateLink: String,
        location: String?,
        locationVisibility: String,
        licensedMusicTrackId: String? = null,
        copyrightScanId: String? = null,
        uploadFormat: String = "long"
    ): UUID {
        val dataBuilder = Data.Builder()
            .putString(KEY_URI, uri.toString())
            .putString(KEY_USER_ID, userId)
            .putString(KEY_TITLE, NativeVideoUploadPolicy.bounded(title, NativeVideoUploadPolicy.MAX_TITLE_LENGTH))
            .putString(KEY_DESCRIPTION, NativeVideoUploadPolicy.bounded(description, NativeVideoUploadPolicy.MAX_DESCRIPTION_LENGTH))
            .putString(KEY_CATEGORY, NativeVideoUploadPolicy.bounded(category, NativeVideoUploadPolicy.MAX_CATEGORY_LENGTH))
            .putString(KEY_VISIBILITY, visibility)
            .putString(KEY_AUDIENCE, audienceType)
            .putString(KEY_MEDIA_KIND, mediaKind)
            .putString(KEY_UPLOAD_FORMAT, NativeVideoUploadPolicy.normalizeUploadFormat(uploadFormat))
            .putString(KEY_AFFILIATE, NativeVideoUploadPolicy.bounded(affiliateLink, NativeVideoUploadPolicy.MAX_AFFILIATE_LENGTH))
            .putString(KEY_LOCATION, location?.let { NativeVideoUploadPolicy.bounded(it, NativeVideoUploadPolicy.MAX_LOCATION_LENGTH) })
            .putString(KEY_LOCATION_VISIBILITY, locationVisibility)
            .putString(KEY_LICENSED_MUSIC_TRACK_ID, licensedMusicTrackId)
        putCopyrightScanId(dataBuilder, copyrightScanId)
        val data = dataBuilder.build()
        val request = OneTimeWorkRequestBuilder<NativeVideoUploadWorker>()
            .setInputData(data)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(
                androidx.work.BackoffPolicy.EXPONENTIAL,
                30,
                java.util.concurrent.TimeUnit.SECONDS
            )
            .addTag(uniqueName(userId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueName(userId),
            ExistingWorkPolicy.KEEP,
            request
        )
        return request.id
    }

    fun cancel(context: Context, userId: String): androidx.work.Operation {
        return WorkManager.getInstance(context).cancelUniqueWork(uniqueName(userId))
    }

    internal fun foregroundInfo(context: Context, progress: Int, message: String): ForegroundInfo {
        ensureChannel(context)
        val notification = buildNotification(context, progress, message)
        val serviceType = if (Build.VERSION.SDK_INT >= 29) {
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else 0
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(NOTIFICATION_ID, notification, serviceType)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_LOW
                    ).apply { description = "Shows progress for native New Star video uploads." }
                )
            }
        }
    }

    private fun buildNotification(context: Context, progress: Int, message: String): Notification {
        val safeProgress = progress.coerceIn(0, 100)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("New Star · Video upload")
            .setContentText(message.take(120))
            .setProgress(100, safeProgress, safeProgress == 0)
            .setOngoing(safeProgress < 100)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    internal const val KEY_URI = "video_uri"
    internal const val KEY_USER_ID = "user_id"
    internal const val KEY_TITLE = "title"
    internal const val KEY_DESCRIPTION = "description"
    internal const val KEY_CATEGORY = "category"
    internal const val KEY_VISIBILITY = "visibility"
    internal const val KEY_AUDIENCE = "audience_type"
    internal const val KEY_MEDIA_KIND = "media_kind"
    internal const val KEY_UPLOAD_FORMAT = "upload_format"
    internal const val KEY_AFFILIATE = "affiliate_link"
    internal const val KEY_LOCATION = "location_json"
    internal const val KEY_LOCATION_VISIBILITY = "location_visibility"
    internal const val KEY_LICENSED_MUSIC_TRACK_ID = "licensed_music_track_id"
    internal const val KEY_COPYRIGHT_SCAN_ID = "copyright_scan_id"

    internal fun putCopyrightScanId(builder: Data.Builder, scanId: String?) {
        builder.putString(KEY_COPYRIGHT_SCAN_ID, scanId)
    }
    private const val NOTIFICATION_ID = 7318
}

internal object NativeUploadProgressStore {
    private const val PREFS = "newstar_upload_progress"
    private fun key(id: UUID) = "work_" + id.toString()

    fun load(context: Context, id: UUID): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(key(id), 0).coerceIn(0, 95)

    fun save(context: Context, id: UUID, progress: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val safe = progress.coerceIn(0, 95)
        val previous = prefs.getInt(key(id), 0)
        if (safe > previous) prefs.edit().putInt(key(id), safe).apply()
    }

    fun clear(context: Context, id: UUID) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(key(id)).apply()
    }
}

class NativeVideoUploadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val expectedUserId = inputData.getString(NativeVideoUploadWork.KEY_USER_ID)
            ?: return Result.failure(workDataOf("error" to "Login account missing."))
        val uriText = inputData.getString(NativeVideoUploadWork.KEY_URI)
            ?: return Result.failure(workDataOf("error" to "Video file reference missing."))
        val session = NativeSupabase.validSession(applicationContext)
            ?: return Result.failure(workDataOf("error" to "Login session समाप्त हो गई। दोबारा Login करें।"))
        if (session.userId != expectedUserId) {
            return Result.failure(workDataOf("error" to "Upload draft दूसरे account का है। सही account से login करें।"))
        }

        val uri = runCatching { Uri.parse(uriText) }.getOrNull()
            ?: return Result.failure(workDataOf("error" to "Video file URI अमान्य है।"))
        val location = inputData.getString(NativeVideoUploadWork.KEY_LOCATION)
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }

        // WorkManager reruns the same request after a transient network failure.
        // Keep the last visible percentage instead of flashing back to 0 on every retry.
        var latestProgress = if (runAttemptCount > 0) {
            NativeUploadProgressStore.load(applicationContext, id)
        } else 0
        var latestMessage = if (runAttemptCount > 0) {
            "नेटवर्क दोबारा जुड़ रहा है… पिछली अपलोड प्रगति सुरक्षित है।"
        } else "Upload शुरू हो रहा है…"
        val copyrightStatus = AtomicReference("Copyright Scan शुरू हो रहा है…")
        setForeground(NativeVideoUploadWork.foregroundInfo(applicationContext, latestProgress, latestMessage))
        setProgress(workDataOf(
            "progress" to latestProgress,
            "message" to latestMessage,
            "copyright_status" to copyrightStatus.get()
        ))

        return try {
            coroutineScope {
            val licensedMusicTrackId = inputData.getString(NativeVideoUploadWork.KEY_LICENSED_MUSIC_TRACK_ID)
            // Start fingerprinting and the resumable Mux byte transfer together.
            // The uploader checks this deferred result between chunks and again before
            // creating the database row. A confirmed match may publish only when the
            // server explicitly allows it; the video-level copyright badge and
            // monetization restrictions are applied by the publish policy.
            val scanDeferred = async(Dispatchers.IO) {
                NativeCopyrightScan.scan(
                    applicationContext,
                    uri,
                    session,
                    rightsAttested = true,
                    licensedMusicTrackId = licensedMusicTrackId,
                    onStatus = { scanMessage ->
                        copyrightStatus.set(scanMessage)
                        setProgress(workDataOf(
                            "progress" to latestProgress,
                            "message" to scanMessage,
                            "copyright_status" to scanMessage
                        ))
                        setForeground(
                            NativeVideoUploadWork.foregroundInfo(
                                applicationContext,
                                latestProgress,
                                scanMessage
                            )
                        )
                    }
                )
            }
            suspend fun resolveCopyrightScanSession(): String? {
                val scanOutcome = try {
                    scanDeferred.await()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (scanError: Exception) {
                    android.util.Log.w("NewStarUpload", "Copyright scan failed; upload will remain private", scanError)
                    copyrightStatus.set("Copyright जाँच उपलब्ध नहीं; वीडियो Private रहेगा")
                    latestMessage = "वीडियो upload पूरा किया जा रहा है… Copyright review बाकी है।"
                    setProgress(workDataOf(
                        "progress" to latestProgress,
                        "message" to latestMessage,
                        "copyright_status" to copyrightStatus.get()
                    ))
                    setForeground(NativeVideoUploadWork.foregroundInfo(applicationContext, latestProgress, latestMessage))
                    return null
                }
                val scanSessionId = scanOutcome.scanSessionId
                    ?.takeIf { it.matches(Regex("^[0-9a-fA-F-]{36}$")) }
                val allowed = scanOutcome.publishAllowed && !scanOutcome.holdUpload &&
                    scanOutcome.scanStatus in setOf("no_match", "match_found") && scanSessionId != null
                if (!allowed) {
                    val reason = when {
                        scanOutcome.scanStatus == "match_found" -> "Copyright match मिला; वीडियो Private review में रहेगा"
                        else -> "Copyright जाँच अधूरी; वीडियो Private review में रहेगा"
                    }
                    copyrightStatus.set(reason)
                    latestMessage = "वीडियो upload पूरा किया जा रहा है… $reason"
                    setProgress(workDataOf(
                        "progress" to latestProgress,
                        "message" to latestMessage,
                        "copyright_status" to copyrightStatus.get()
                    ))
                    setForeground(NativeVideoUploadWork.foregroundInfo(applicationContext, latestProgress, latestMessage))
                    return null
                }
                copyrightStatus.set(
                    if (scanOutcome.scanStatus == "match_found")
                        "Copyright match: server policy ने publish की अनुमति दी"
                    else "Copyright Scan: शुरुआती जाँच पूरी"
                )
                return scanSessionId
            }
            NativeVideoUploader.upload(
                applicationContext,
                uri,
                session,
                inputData.getString(NativeVideoUploadWork.KEY_TITLE).orEmpty(),
                inputData.getString(NativeVideoUploadWork.KEY_DESCRIPTION).orEmpty(),
                inputData.getString(NativeVideoUploadWork.KEY_CATEGORY) ?: "General",
                inputData.getString(NativeVideoUploadWork.KEY_VISIBILITY) ?: "public",
                inputData.getString(NativeVideoUploadWork.KEY_AUDIENCE) ?: "all",
                inputData.getString(NativeVideoUploadWork.KEY_MEDIA_KIND) ?: "video",
                inputData.getString(NativeVideoUploadWork.KEY_AFFILIATE).orEmpty(),
                location,
                inputData.getString(NativeVideoUploadWork.KEY_LOCATION_VISIBILITY) ?: "public",
                licensedMusicTrackId,
                uploadFormat = inputData.getString(NativeVideoUploadWork.KEY_UPLOAD_FORMAT) ?: "long",
                beforeFinalize = { resolveCopyrightScanSession() },
                onProgress = { value ->
                    latestProgress = maxOf(latestProgress, value.coerceIn(0, 100))
                    NativeUploadProgressStore.save(applicationContext, id, latestProgress)
                    latestMessage = "वीडियो upload हो रहा है: $latestProgress%"
                    setProgress(workDataOf(
                        "progress" to latestProgress,
                        "message" to latestMessage,
                        "copyright_status" to copyrightStatus.get()
                    ))
                    setForeground(
                        NativeVideoUploadWork.foregroundInfo(
                            applicationContext,
                            latestProgress,
                            latestMessage
                        )
                    )
                },
                onStatus = { message ->
                    latestMessage = message
                    NativeUploadProgressStore.save(applicationContext, id, latestProgress)
                    setProgress(workDataOf(
                        "progress" to latestProgress,
                        "message" to message.take(500),
                        "copyright_status" to copyrightStatus.get()
                    ))
                    setForeground(
                        NativeVideoUploadWork.foregroundInfo(
                            applicationContext,
                            latestProgress,
                            message
                        )
                    )
                }
            )
            // Gallery providers that cannot persist URI access are copied into
            // app-private storage. Remove that duplicate only after the complete
            // upload and publish flow has returned successfully.
            if (uri.scheme == "file") {
                runCatching {
                    val uploadRoot = java.io.File(applicationContext.filesDir, "video-upload-source").canonicalFile
                    val sourceFile = uri.path?.let { java.io.File(it).canonicalFile }
                    if (sourceFile != null && sourceFile.parentFile == uploadRoot &&
                        sourceFile.name.startsWith("upload-")) {
                        sourceFile.delete()
                    }
                }.onFailure {
                    android.util.Log.w("NewStarUpload", "Could not remove completed private gallery copy", it)
                }
            }
            NativeUploadProgressStore.clear(applicationContext, id)
            Result.success(workDataOf("progress" to 100, "message" to latestMessage))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = error.message ?: "Video upload असफल हुआ।"
            if (NativeVideoUploadPolicy.shouldRetry(error, runAttemptCount)) {
                Result.retry()
            } else {
                val cleanupMessage = if (
                    message.contains("Copyright match", ignoreCase = true) ||
                    message.contains("Copyright जाँच", ignoreCase = true) ||
                    message.contains("Copyright scan session", ignoreCase = true)
                ) {
                    runCatching {
                        if (NativeVideoUploader.cleanupOrphanedCopyrightUpload(applicationContext, session, uri)) {
                            " सुरक्षित रूप से सत्यापित अधूरा Mux upload साफ किया गया।"
                        } else {
                            " Mux cleanup की पुष्टि नहीं हुई; स्थानीय recovery draft सुरक्षित रखा गया।"
                        }
                    }.getOrElse {
                        android.util.Log.w("NewStarUpload", "Could not clean up copyright-blocked orphan upload", it)
                        " Mux cleanup अभी सत्यापित नहीं हो सका; recovery draft सुरक्षित रखा गया।"
                    }
                } else ""
                Result.failure(workDataOf(
                    "error" to (message + cleanupMessage).take(1500),
                    "progress" to latestProgress,
                    "copyright_status" to copyrightStatus.get()
                ))
            }
        }
    }
}
