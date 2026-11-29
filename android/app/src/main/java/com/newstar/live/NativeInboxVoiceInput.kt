package com.newstar.live

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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

/**
 * Device speech-to-text control for the native Inbox composer.
 * It never sends audio to New Star; recognized text is returned to the editable draft.
 */
@Composable
internal fun NativeInboxVoiceInputButton(
    enabled: Boolean,
    onRecognized: (String) -> Unit
) {
    val context = LocalContext.current
    val currentOnRecognized by rememberUpdatedState(onRecognized)
    var listening by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val available = remember(context) { SpeechRecognizer.isRecognitionAvailable(context) }
    val recognizer = remember(context, available) {
        if (available) SpeechRecognizer.createSpeechRecognizer(context) else null
    }

    val startRecognition: () -> Unit = {
        val engine = recognizer
        if (engine == null) {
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
                status = "सुन रहा है…"
                engine.startListening(intent)
            } catch (error: Exception) {
                listening = false
                status = error.message ?: "Voice typing शुरू नहीं हुई।"
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecognition()
        else status = "Voice typing के लिए Microphone permission चाहिए।"
    }

    DisposableEffect(recognizer) {
        val engine = recognizer
        if (engine != null) {
            engine.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    listening = true
                    status = "सुन रहा है…"
                }
                override fun onBeginningOfSpeech() {
                    listening = true
                }
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    listening = false
                    status = "आवाज़ को टेक्स्ट में बदल रहा है…"
                }
                override fun onError(error: Int) {
                    listening = false
                    status = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "आवाज़ समझ नहीं आई। फिर कोशिश करें।"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "कोई आवाज़ नहीं मिली। फिर कोशिश करें।"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission नहीं मिली।"
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice service के लिए Internet जाँचें।"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice service व्यस्त है। थोड़ी देर बाद कोशिश करें।"
                        else -> "Voice typing पूरी नहीं हुई। फिर कोशिश करें।"
                    }
                }
                override fun onResults(results: android.os.Bundle?) {
                    listening = false
                    val recognized = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (recognized.isNotBlank()) {
                        currentOnRecognized(recognized)
                        status = "टेक्स्ट जुड़ गया — भेजने से पहले जाँच लें।"
                    } else {
                        status = "कोई टेक्स्ट नहीं मिला। फिर कोशिश करें।"
                    }
                }
                override fun onPartialResults(partialResults: android.os.Bundle?) {
                    if (listening) status = "सुन रहा है…"
                }
                override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
            })
        }
        onDispose {
            runCatching { engine?.cancel() }
            runCatching { engine?.destroy() }
            listening = false
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = {
                if (listening) {
                    runCatching { recognizer?.stopListening() }
                    listening = false
                    status = "आवाज़ प्रोसेस हो रही है…"
                } else if (ContextCompat.checkSelfPermission(
                        context, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    startRecognition()
                } else {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            enabled = enabled && available,
            modifier = Modifier.size(44.dp)
        ) {
            Text(if (listening) "■" else "🎙️")
        }
        if (status.isNotBlank()) {
            Text(status, maxLines = 2, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
        }
    }
}
