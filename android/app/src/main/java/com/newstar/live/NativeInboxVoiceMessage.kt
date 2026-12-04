package com.newstar.live

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Keeps recording until the chat arrow is pressed, then finalizes the note for immediate sending. */
@Composable
internal fun NativeInboxVoiceMessageButton(
    enabled: Boolean,
    onStatusChanged: (String) -> Unit,
    onSendActionReady: ((() -> Unit)?) -> Unit,
    onRecorded: (String, ByteArray, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var outputFile by remember { mutableStateOf<File?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var showPermissionSettings by remember { mutableStateOf(false) }

    fun stopRecording(keep: Boolean) {
        val active = recorder
        recorder = null
        recording = false
        onSendActionReady(null)
        var stopSucceeded = active == null
        if (active != null) {
            stopSucceeded = runCatching { active.stop() }.isSuccess
            runCatching { active.reset() }
            runCatching { active.release() }
        }
        val file = outputFile
        outputFile = null
        if (!keep || !stopSucceeded || file == null || !file.exists() || file.length() < 256L) {
            file?.delete()
            status = if (keep) "आवाज़ रिकॉर्ड नहीं हुई। Mic permission और microphone जाँचें, फिर दोबारा कोशिश करें।"
                else "Recording रुक गई। फिर कोशिश करें।"
            return
        }
        busy = true
        status = "Voice तैयार हो रही है…"
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                require(bytes.size <= NativeInboxAttachmentPolicy.MAX_BYTES) {
                    "Voice message 20 MB से छोटी होनी चाहिए।"
                }
                onRecorded("voice-message.m4a", bytes, "audio/mp4")
                status = "Voice भेजी जा रही है…"
            } catch (error: Exception) {
                status = error.message ?: "Voice recording तैयार नहीं हुई।"
            } finally {
                file.delete()
                busy = false
            }
        }
    }

    fun startRecording() {
        val file = File(context.cacheDir, "voice-${System.currentTimeMillis()}.m4a")
        var candidate: MediaRecorder? = null
        try {
            candidate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            candidate.setAudioSource(MediaRecorder.AudioSource.MIC)
            candidate.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            candidate.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            candidate.setMaxDuration(120_000)
            candidate.setMaxFileSize(NativeInboxAttachmentPolicy.MAX_BYTES.toLong())
            candidate.setOutputFile(file.absolutePath)
            candidate.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED ||
                    what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED
                ) stopRecording(true)
            }
            candidate.setOnErrorListener { _, _, _ ->
                status = "Microphone recording में त्रुटि आई। दोबारा कोशिश करें।"
                stopRecording(false)
            }
            candidate.prepare()
            candidate.start()
            outputFile = file
            recorder = candidate
            recordingSeconds = 0
            recording = true
            status = "Recording चालू है…"
            onSendActionReady { if (recording) stopRecording(true) }
        } catch (error: Exception) {
            runCatching { candidate?.reset() }
            runCatching { candidate?.release() }
            file.delete()
            recording = false
            recorder = null
            outputFile = null
            status = error.message ?: "Microphone शुरू नहीं हुआ। Permission जाँचें।"
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording()
        else {
            status = "Voice message के लिए Microphone permission Allow करें।"
            showPermissionSettings = true
        }
    }

    LaunchedEffect(recording) {
        while (recording) {
            delay(1000)
            recordingSeconds += 1
            if (recording) onStatusChanged("● Recording ${recordingSeconds / 60}:${(recordingSeconds % 60).toString().padStart(2, '0')} · भेजने के लिए arrow दबाएँ")
        }
    }
    LaunchedEffect(recording, status) {
        if (!recording && status.isNotBlank()) onStatusChanged(status)
        if (recording) onStatusChanged("● Recording 0:00 · भेजने के लिए arrow दबाएँ")
    }
    LaunchedEffect(recording) {
        if (recording) {
            delay(120_000)
            if (recording) stopRecording(true)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val active = recorder
            recorder = null
            if (active != null) {
                runCatching { active.stop() }
                runCatching { active.reset() }
                runCatching { active.release() }
            }
            outputFile?.delete()
            outputFile = null
        }
    }

    Row {
        IconButton(
            enabled = enabled && !busy && !recording,
            onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    startRecording()
                } else permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        ) { Text("🎙️") }
        if (recording) {
            IconButton(
                enabled = !busy,
                onClick = { stopRecording(keep = false) }
            ) { Text("✕") }
        }
    }

    if (showPermissionSettings) {
        AlertDialog(
            onDismissRequest = { showPermissionSettings = false },
            title = { Text("Microphone permission") },
            text = { Text("Voice message रिकॉर्ड करने के लिए New Star को Microphone permission दें। अगर permission पहले मना की है, तो App Settings में इसे Allow करें।") },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionSettings = false
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", context.packageName, null)
                            )
                        )
                    }
                }) { Text("Open Settings") }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionSettings = false }) { Text("Cancel") }
            }
        )
    }
}
