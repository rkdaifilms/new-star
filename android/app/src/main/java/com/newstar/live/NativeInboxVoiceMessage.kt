package com.newstar.live

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Records a real AAC voice note and sends it through the existing private inbox media bucket. */
@Composable
internal fun NativeInboxVoiceMessageButton(
    enabled: Boolean,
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

    fun finishRecording(send: Boolean) {
        val active = recorder
        recorder = null
        recording = false
        runCatching { active?.stop() }
        runCatching { active?.reset() }
        runCatching { active?.release() }
        val file = outputFile
        outputFile = null
        if (!send || file == null || !file.exists() || file.length() <= 0L) {
            file?.delete()
            if (send) status = "Voice recording खाली थी। फिर रिकॉर्ड करें।"
            return
        }
        busy = true
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                require(bytes.size <= NativeInboxAttachmentPolicy.MAX_BYTES) { "Voice message 20 MB से छोटी होनी चाहिए।" }
                onRecorded("voice-message.m4a", bytes, "audio/mp4")
                status = "Voice तैयार है। भेजने के लिए Send arrow दबाएँ।"
            } catch (e: Exception) {
                status = e.message ?: "Voice message नहीं भेजा गया।"
            } finally {
                file.delete()
                busy = false
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            status = "Voice message के लिए Microphone permission चाहिए।"
        } else {
            runCatching {
                val file = File(context.cacheDir, "voice-${System.currentTimeMillis()}.m4a")
                val active = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
                active.setAudioSource(MediaRecorder.AudioSource.MIC)
                active.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                active.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                active.setAudioEncodingBitRate(96000)
                active.setAudioSamplingRate(44100)
                active.setMaxDuration(120_000)
                active.setMaxFileSize(NativeInboxAttachmentPolicy.MAX_BYTES.toLong())
                active.setOutputFile(file.absolutePath)
                active.setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED ||
                        what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED
                    ) finishRecording(true)
                }
                active.prepare()
                active.start()
                outputFile = file
                recorder = active
                recording = true
                status = "रिकॉर्डिंग चालू है… रोकने के लिए बटन दबाएँ।"
            }.onFailure {
                status = it.message ?: "Recording शुरू नहीं हुई।"
            }
        }
    }

    LaunchedEffect(recording) {
        recordingSeconds = 0
        while (recording) {
            delay(1000)
            recordingSeconds += 1
        }
    }
    LaunchedEffect(recording) {
        if (recording) {
            delay(120_000)
            if (recording) finishRecording(true)
        }
    }
    DisposableEffect(Unit) {
        onDispose { finishRecording(false) }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            enabled = enabled && !busy,
            modifier = Modifier.size(44.dp),
            onClick = {
                if (recording) finishRecording(true)
                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    runCatching {
                        val file = File(context.cacheDir, "voice-${System.currentTimeMillis()}.m4a")
                        val active = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
                        active.setAudioSource(MediaRecorder.AudioSource.MIC)
                        active.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                        active.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                        active.setAudioEncodingBitRate(96000)
                        active.setAudioSamplingRate(44100)
                        active.setMaxDuration(120_000)
                        active.setMaxFileSize(NativeInboxAttachmentPolicy.MAX_BYTES.toLong())
                        active.setOutputFile(file.absolutePath)
                        active.setOnInfoListener { _, what, _ ->
                            if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED ||
                                what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED
                            ) finishRecording(true)
                        }
                        active.prepare()
                        active.start()
                        outputFile = file
                        recorder = active
                        recording = true
                        status = "रिकॉर्डिंग चालू है… रोकने के लिए बटन दबाएँ।"
                    }.onFailure { status = it.message ?: "Recording शुरू नहीं हुई।" }
                } else permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        ) { Text(if (recording) "■" else "🎙️") }
        if (recording) {
            Text("● रिकॉर्डिंग " + (recordingSeconds / 60) + ":" + (recordingSeconds % 60).toString().padStart(2, '0') + " · Stop दबाएँ",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        } else if (status.isNotBlank()) {
            Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
