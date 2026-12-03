package com.newstar.live

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

/**
 * Continuous segmented speech-to-text input.
 * The recognizer may close an individual speech segment; while the user session
 * remains active, the next segment starts automatically and appends its text.
 */
@Composable
internal fun NativeInboxVoiceInputButton(
    enabled: Boolean,
    stopSignal: Int = 0,
    onRecognized: (String) -> Unit
) {
    val context = LocalContext.current
    val currentOnRecognized by rememberUpdatedState(onRecognized)
    var sessionActive by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var recordingSeconds by remember { mutableStateOf(0) }
    val handler = remember { Handler(Looper.getMainLooper()) }
    val available = remember(context) { SpeechRecognizer.isRecognitionAvailable(context) }
    val recognizer = remember(context, available) {
        if (!available) null else runCatching {
            // Prefer Android on-device recognition where supported; it avoids handing
            // speech to a cloud recognizer and generally avoids its start/stop chimes.
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            ) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        }.getOrElse { SpeechRecognizer.createSpeechRecognizer(context) }
    }

    lateinit var startRecognition: () -> Unit
    startRecognition = {
        val engine = recognizer
        if (!sessionActive) {
            listening = false
        } else if (engine == null) {
            sessionActive = false
            listening = false
            status = "इस डिवाइस पर voice typing उपलब्ध नहीं है।"
        } else {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                val selectedLanguage = context.getSharedPreferences("newstar_preferences", android.content.Context.MODE_PRIVATE)
                    .getString("language", "hi") ?: "hi"
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, NativeInboxSpeechLanguage.tag(selectedLanguage))
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, NativeInboxSpeechLanguage.tag(selectedLanguage))
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }
            try {
                listening = true
                status = "सुन रहा है… बोलते रहें।"
                engine.startListening(intent)
            } catch (error: Exception) {
                listening = false
                if (sessionActive) {
                    status = "Voice फिर शुरू हो रही है…"
                    handler.postDelayed({ if (sessionActive) startRecognition() }, 900L)
                } else {
                    status = error.message ?: "Voice typing शुरू नहीं हुई।"
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            sessionActive = true
            startRecognition()
        } else {
            sessionActive = false
            status = "Voice typing के लिए Microphone permission चाहिए।"
        }
    }

    androidx.compose.runtime.LaunchedEffect(sessionActive) {
        recordingSeconds = 0
        while (sessionActive) {
            delay(1000)
            recordingSeconds += 1
        }
    }

    androidx.compose.runtime.LaunchedEffect(stopSignal) {
        if (stopSignal > 0) {
            sessionActive = false
            handler.removeCallbacksAndMessages(null)
            runCatching { recognizer?.cancel() }
            listening = false
            status = "रिकॉर्डिंग रोक दी गई।"
        }
    }

    DisposableEffect(recognizer) {
        val engine = recognizer
        if (engine != null) {
            engine.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    listening = true
                    status = "सुन रहा है… बोलते रहें।"
                }
                override fun onBeginningOfSpeech() {
                    listening = true
                    status = "सुन रहा है…"
                }
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    status = "आवाज़ समझ रहा है…"
                }
                override fun onError(error: Int) {
                    listening = false
                    sessionActive = false
                    status = when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission नहीं मिली।"
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "आवाज़ नहीं मिली। फिर रिकॉर्ड करने के लिए माइक दबाएँ।"
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice service उपलब्ध नहीं है। फिर कोशिश करें।"
                        else -> "रिकॉर्डिंग रुक गई। फिर शुरू करने के लिए माइक दबाएँ।"
                    }
                }
                override fun onResults(results: android.os.Bundle?) {
                    listening = false
                    val recognized = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    sessionActive = false
                    if (recognized.isNotBlank()) {
                        currentOnRecognized(recognized)
                        status = "टेक्स्ट जुड़ गया। Send arrow दबाएँ।"
                    } else {
                        status = "कोई टेक्स्ट नहीं मिला। फिर रिकॉर्ड करने के लिए माइक दबाएँ।"
                    }
                }
                override fun onPartialResults(partialResults: android.os.Bundle?) {
                    if (sessionActive) status = "सुन रहा है… बोलते रहें।"
                }
                override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
            })
        }
        onDispose {
            sessionActive = false
            handler.removeCallbacksAndMessages(null)
            runCatching { engine?.cancel() }
            runCatching { engine?.destroy() }
            listening = false
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = {
                if (sessionActive) {
                    sessionActive = false
                    handler.removeCallbacksAndMessages(null)
                    runCatching { recognizer?.stopListening() }
                    listening = false
                    status = "Voice typing रोक दी गई।"
                } else if (ContextCompat.checkSelfPermission(
                        context, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    sessionActive = true
                    startRecognition()
                } else {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            enabled = enabled && available,
            modifier = Modifier.size(44.dp)
        ) {
            Text(if (sessionActive) "■" else "🎙️")
        }
        if (sessionActive) {
            Text(
                "● रिकॉर्डिंग ${recordingSeconds / 60}:${(recordingSeconds % 60).toString().padStart(2, '0')}",
                maxLines = 1,
                color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall
            )
        } else if (status.isNotBlank()) {
            Text(status, maxLines = 2, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
        }
    }
}
