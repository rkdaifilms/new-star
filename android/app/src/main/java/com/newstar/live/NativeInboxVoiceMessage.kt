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

/** Records a voice note safely and stages it; the chat send arrow performs the upload. */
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

    fun stopRecording(keep: Boolean) {
        val active = recorder
        recorder = null
        recording = false
        if (active != null) {
            runCatching { active.stop() }
            runCatching { active.reset() }
            runCatching { active.release() }
        }
        val file = outputFile
        outputFile = null
        if (!keep || file == null || !file.exists() || file.length() <= 0L) {
            file?.delete()
            if (keep) status = "Recording खाली थी। फिर रिकॉर्ड करें।"
            return
        }
        busy = true
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                require(bytes.size <= NativeInboxAttachmentPolicy.MAX_BYTES) {
                    "Voice message 20 MB से छोटी होनी चाहिए।"
                }
                onRecorded("voice-message.m4a", bytes, "audio/mp4")
                status = "Voice तैयार है। भेजने के लिए arrow दबाएँ।"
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
            candidate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            candidate.setAudioSource(MediaRecorder.AudioSource.MIC)
            candidate.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            candidate.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            candidate.setAudioEncodingBitRate(96000)
            candidate.setAudioSamplingRate(44100)
            candidate.setMaxDuration(120_000)
            candidate.setMaxFileSize(NativeInboxAttachmentPolicy.MAX_BYTES.toLong())
            candidate.setOutputFile(file.absolutePath)
            candidate.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED ||
                    what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED
                ) stopRecording(true)
            }
            candidate.setOnErrorListener { _, _, _ ->
                status = "Recording में समस्या आई। फिर कोशिश करें।"
                stopRecording(false)
            }
            candidate.prepare()
            candidate.start()
            outputFile = file
            recorder = candidate
            recording = true
            status = "रिकॉर्डिंग चालू है… रोकने के लिए ■ दबाएँ।"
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

    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording()
        else status = "Voice message के लिए Microphone permission चाहिए।"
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

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            enabled = enabled && !busy,
            modifier = Modifier.size(44.dp),
            onClick = {
                if (recording) {
                    stopRecording(true)
                } else if (
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    startRecording()
                } else {
                    permission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        ) {
            Text(if (recording) "■" else "🎙️")
        }
        if (recording) {
            Text(
                "● रिकॉर्डिंग " + (recordingSeconds / 60) + ":" +
                    (recordingSeconds % 60).toString().padStart(2, '0') + " · Stop",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        } else if (status.isNotBlank()) {
            Text(
                status,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
