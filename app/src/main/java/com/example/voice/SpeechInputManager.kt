package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.model.VoiceLanguage
import kotlin.math.pow

private const val TAG = "SpeechInputManager"

class SpeechInputManager(
    private val context: Context,
    private val onReady: () -> Unit,
    private val onRmsChanged: (Float) -> Unit,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onError: (String?) -> Unit,
    private val onFallbackToSystemDialog: (VoiceLanguage) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false

    val isAvailable: Boolean
        get() = try {
            SpeechRecognizer.isRecognitionAvailable(context)
        } catch (e: Exception) {
            Log.e(TAG, "isRecognitionAvailable failed", e)
            false
        }

    fun startListening(language: VoiceLanguage) {
        mainHandler.post {
            val hasPermission = try {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            } catch (e: Exception) {
                Log.e(TAG, "Permission check failed", e)
                false
            }

            if (!hasPermission) {
                onError(
                    if (language == VoiceLanguage.BENGALI) {
                        "মাইক্রোফোন অনুমতি দেওয়া হয়নি।"
                    } else {
                        "Microphone permission is required."
                    }
                )
                return@post
            }

            if (!isAvailable) {
                Log.w(TAG, "Inline SpeechRecognizer unavailable; falling back to system dialog")
                onFallbackToSystemDialog(language)
                return@post
            }

            try {
                stopInternal()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(createListener(language))

                val intent = buildRecognizerIntent(language)
                isListening = true
                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create or start SpeechRecognizer", e)
                stopInternal()
                onRmsChanged(0f)
                onFallbackToSystemDialog(language)
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            if (isListening) {
                try {
                    speechRecognizer?.stopListening()
                } catch (e: Exception) {
                    Log.w(TAG, "stopListening failed", e)
                }
                isListening = false
            }
            onRmsChanged(0f)
        }
    }

    fun cancel() {
        mainHandler.post {
            stopInternal()
            onRmsChanged(0f)
        }
    }

    fun destroy() {
        mainHandler.post {
            stopInternal()
        }
    }

    private fun stopInternal() {
        isListening = false
        val current = speechRecognizer
        speechRecognizer = null
        if (current != null) {
            try {
                current.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Error cancelling SpeechRecognizer", e)
            }
            try {
                current.destroy()
            } catch (e: Exception) {
                Log.w(TAG, "Error destroying SpeechRecognizer", e)
            }
        }
    }

    private fun createListener(language: VoiceLanguage): RecognitionListener =
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onReady()
            }

            override fun onBeginningOfSpeech() {
                onRmsChanged(0.28f)
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (!rmsdB.isFinite()) return
                val normalized = ((rmsdB + 2f) / 11f).coerceIn(0f, 1f)
                val responsive = normalized.pow(0.82f).coerceIn(0f, 1f)
                onRmsChanged(responsive)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isListening = false
                onRmsChanged(0f)
            }

            override fun onError(error: Int) {
                isListening = false
                onRmsChanged(0f)
                Log.w(TAG, "SpeechRecognizer error code=$error")
                val isBengali = language == VoiceLanguage.BENGALI

                // Fall back to system speech dialog when inline recognizer client fails on OEM ROMs.
                if (error == SpeechRecognizer.ERROR_CLIENT ||
                    error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                ) {
                    stopInternal()
                    onFallbackToSystemDialog(language)
                    return
                }

                val message = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null
                    SpeechRecognizer.ERROR_AUDIO ->
                        if (isBengali) "অডিও রেকর্ডে সমস্যা হয়েছে।" else "Audio recording error."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        if (isBengali) "নেটওয়ার্ক সমস্যা হয়েছে।" else "Network error during speech input."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        if (isBengali) "মাইক্রোফোন অনুমতি দেওয়া হয়নি।" else "Microphone permission is required."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                        if (isBengali) "মাইক্রোফোন ব্যস্ত আছে, একটু পরে চেষ্টা করুন।" else "Recognizer is busy. Try again."
                    else ->
                        if (isBengali) "কথা বুঝতে পারিনি, আবার চেষ্টা করুন।" else "Could not hear clearly. Please try again."
                }
                onError(message)
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                onRmsChanged(0f)
                try {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val transcript = matches?.firstOrNull()?.trim().orEmpty()
                    if (transcript.isNotEmpty()) {
                        onFinalResult(transcript)
                    } else {
                        onError(null)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error reading recognition results", e)
                    onError(null)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                try {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        onPartialResult(partial)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Error reading partial results", e)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }

    companion object {
        fun buildRecognizerIntent(language: VoiceLanguage): Intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                    1200L
                )
            }
    }
}
