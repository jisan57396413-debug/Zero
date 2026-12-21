package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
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
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(language: VoiceLanguage) {
        mainHandler.post {
            if (!isAvailable) {
                onError(
                    if (language == VoiceLanguage.BENGALI) {
                        "এই ডিভাইসে ভয়েস রেকগনিশন নেই। কিবোর্ড আইকনে ট্যাপ করে লিখুন।"
                    } else {
                        "Voice recognition is not available on this device. Tap the keyboard icon to type."
                    }
                )
                return@post
            }

            stopInternal()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(createListener(language))

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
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

            try {
                isListening = true
                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start listening", e)
                isListening = false
                onError(e.localizedMessage)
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
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error destroying SpeechRecognizer", e)
        }
        speechRecognizer = null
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
                // Typical SpeechRecognizer RMS ranges roughly from -2 dB (quiet) to 10 dB (loud).
                val normalized = ((rmsdB + 2f) / 11f).coerceIn(0f, 1f)
                // Slight power curve so soft speech visibly moves the orb while loud speech bursts smoothly.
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
                val message = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null // Graceful return to idle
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
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val transcript = matches?.firstOrNull()?.trim().orEmpty()
                if (transcript.isNotEmpty()) {
                    onFinalResult(transcript)
                } else {
                    onError(null)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    onPartialResult(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }
}
