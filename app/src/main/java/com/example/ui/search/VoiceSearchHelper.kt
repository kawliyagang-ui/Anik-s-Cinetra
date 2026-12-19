package com.example.ui.search

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.search.VoiceSearchPolicy

@Stable
class VoiceSearchController internal constructor(
    val isListening: Boolean,
    val activeLocale: String,
    private val onStartClick: () -> Unit,
    private val onStopClick: () -> Unit,
) {
    fun toggle() {
        if (isListening) onStopClick() else onStartClick()
    }

    fun stop() {
        if (isListening) onStopClick()
    }
}

/**
 * Manages opt-in voice search using Android [SpeechRecognizer] (with [RecognizerIntent] fallback
 * when the in-process recognizer is unavailable). Requests `RECORD_AUDIO` strictly on mic tap,
 * tries Bengali (`bn-BD`) first with automatic fallback to English (`en-US`), and safely cancels
 * and destroys the recognizer on dispose/rotation/dismiss.
 */
@Composable
fun rememberVoiceSearchController(
    onResult: (String) -> Unit,
    onMessage: (String) -> Unit,
): VoiceSearchController {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    val currentOnMessage by rememberUpdatedState(onMessage)

    var isListening by remember { mutableStateOf(false) }
    var activeLocale by remember { mutableStateOf(VoiceSearchPolicy.resolveInitialLocale()) }
    var recognizerRef by remember { mutableStateOf<SpeechRecognizer?>(null) }

    val destroyRecognizer: () -> Unit = remember {
        {
            val existing = recognizerRef
            recognizerRef = null
            if (existing != null) {
                runCatching { existing.cancel() }
                runCatching { existing.destroy() }
            }
            isListening = false
        }
    }

    val intentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { activityResult ->
        isListening = false
        if (activityResult.resultCode == Activity.RESULT_OK) {
            val matches = activityResult.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val best = VoiceSearchPolicy.extractBestSpokenQuery(matches)
            if (best != null) {
                currentOnResult(best)
            } else {
                currentOnMessage(VoiceSearchPolicy.userMessageForError(VoiceSearchPolicy.ERROR_NO_MATCH))
            }
        }
    }

    fun buildRecognizerIntent(locale: String): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (locale == VoiceSearchPolicy.LOCALE_BANGLA) {
                    "বলুন... / Speak a movie or series"
                } else {
                    "Speak a movie or series"
                },
            )
        }

    fun launchSystemRecognizerIntent(locale: String) {
        val intent = buildRecognizerIntent(locale)
        val launched = runCatching {
            intentFallbackLauncher.launch(intent)
        }.isSuccess
        if (!launched) {
            isListening = false
            currentOnMessage(VoiceSearchPolicy.MESSAGE_UNAVAILABLE)
        }
    }

    fun startSpeechRecognizer(locale: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            launchSystemRecognizerIntent(locale)
            return
        }

        destroyRecognizer()
        activeLocale = locale

        val recognizer = runCatching {
            SpeechRecognizer.createSpeechRecognizer(context)
        }.getOrNull()

        if (recognizer == null) {
            launchSystemRecognizerIntent(locale)
            return
        }

        recognizerRef = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
            }

            override fun onBeginningOfSpeech() {
                isListening = true
            }

            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isListening = false
            }

            override fun onError(error: Int) {
                val failedLocale = activeLocale
                val fallbackLocale = VoiceSearchPolicy.resolveFallbackLocale(failedLocale, error)
                if (fallbackLocale != null) {
                    startSpeechRecognizer(fallbackLocale)
                    return
                }
                isListening = false
                destroyRecognizer()
                // Ignore client cancellation errors caused by user stopping or leaving the screen.
                if (error != SpeechRecognizer.ERROR_CLIENT) {
                    currentOnMessage(VoiceSearchPolicy.userMessageForError(error))
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = VoiceSearchPolicy.extractBestSpokenQuery(matches)
                isListening = false
                destroyRecognizer()
                if (best != null) {
                    currentOnResult(best)
                } else {
                    currentOnMessage(VoiceSearchPolicy.userMessageForError(VoiceSearchPolicy.ERROR_NO_MATCH))
                }
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val started = runCatching {
            isListening = true
            recognizer.startListening(buildRecognizerIntent(locale))
        }.isSuccess

        if (!started) {
            destroyRecognizer()
            launchSystemRecognizerIntent(locale)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startSpeechRecognizer(VoiceSearchPolicy.resolveInitialLocale(preferBangla = true))
        } else {
            isListening = false
            currentOnMessage(VoiceSearchPolicy.MESSAGE_PERMISSION_DENIED)
        }
    }

    val startVoiceSearch: () -> Unit = {
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudioPermission) {
            startSpeechRecognizer(VoiceSearchPolicy.resolveInitialLocale(preferBangla = true))
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(context) {
        onDispose {
            destroyRecognizer()
        }
    }

    return VoiceSearchController(
        isListening = isListening,
        activeLocale = activeLocale,
        onStartClick = startVoiceSearch,
        onStopClick = destroyRecognizer,
    )
}
