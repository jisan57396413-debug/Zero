package com.example.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.VoiceLanguage
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private const val TAG = "SpeechOutputManager"
private const val PULSE_INTERVAL_MS = 45L

class SpeechOutputManager(
    context: Context,
    private val onReadyChanged: (Boolean) -> Unit,
    private val onSpeakingStarted: () -> Unit,
    private val onAmplitudeChanged: (Float) -> Unit,
    private val onSpeakingDone: () -> Unit,
) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var isCurrentlySpeaking = false
    private var activeUtteranceId: String? = null
    private var pulseStartMs: Long = 0L
    private var wordBoost: Float = 0f

    private val pulseRunnable = object : Runnable {
        override fun run() {
            if (!isCurrentlySpeaking) return
            val elapsedSec = (System.currentTimeMillis() - pulseStartMs) / 1000f
            // Multi-harmonic speech cadence oscillator reinforced by real TTS word-range pulses.
            val primary = abs(sin(elapsedSec * 2.0 * PI * 2.35)).toFloat()
            val secondary = abs(sin(elapsedSec * 2.0 * PI * 5.1 + 0.7)).toFloat()
            val envelope = (0.28f + 0.42f * primary + 0.2f * secondary + wordBoost * 0.36f)
                .coerceIn(0.18f, 1.0f)
            wordBoost = (wordBoost * 0.80f).coerceAtLeast(0f)
            onAmplitudeChanged(envelope)
            mainHandler.postDelayed(this, PULSE_INTERVAL_MS)
        }
    }

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
            onReadyChanged(false)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isReady = true
            tts?.setPitch(1.0f)
            tts?.setSpeechRate(0.98f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    mainHandler.post {
                        if (utteranceId == activeUtteranceId) {
                            startPulseLoop()
                            onSpeakingStarted()
                        }
                    }
                }

                override fun onRangeStart(
                    utteranceId: String?,
                    start: Int,
                    end: Int,
                    frame: Int
                ) {
                    mainHandler.post {
                        if (utteranceId == activeUtteranceId && isCurrentlySpeaking) {
                            // Spike orb energy on every spoken word boundary.
                            val wordLen = (end - start).coerceIn(1, 12)
                            wordBoost = (0.45f + (wordLen / 12f) * 0.55f).coerceIn(0f, 1f)
                        }
                    }
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post {
                        if (utteranceId == activeUtteranceId) {
                            stopPulseLoop()
                            onSpeakingDone()
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post {
                        if (utteranceId == activeUtteranceId) {
                            stopPulseLoop()
                            onSpeakingDone()
                        }
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    mainHandler.post {
                        if (utteranceId == activeUtteranceId) {
                            Log.w(TAG, "TTS utterance error code=$errorCode")
                            stopPulseLoop()
                            onSpeakingDone()
                        }
                    }
                }
            })
            onReadyChanged(true)
        } else {
            Log.e(TAG, "TextToSpeech init failed with status=$status")
            isReady = false
            onReadyChanged(false)
        }
    }

    fun speak(text: String, language: VoiceLanguage) {
        mainHandler.post {
            val engine = tts
            if (!isReady || engine == null || text.isBlank()) {
                onSpeakingDone()
                return@post
            }

            // Detect whether text contains Bengali Unicode characters to pick the matching voice.
            val hasBengaliScript = text.any { it in '\u0980'..'\u09FF' }
            val desiredLocale = if (hasBengaliScript || language == VoiceLanguage.BENGALI) {
                Locale.forLanguageTag("bn-BD")
            } else {
                Locale.US
            }

            val availability = engine.setLanguage(desiredLocale)
            if (availability == TextToSpeech.LANG_MISSING_DATA ||
                availability == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                // Fallback to bn-IN if Bengali, else US English.
                val fallbackLocale = if (desiredLocale.language == "bn") {
                    Locale.forLanguageTag("bn-IN")
                } else {
                    Locale.US
                }
                val fallbackAvailability = engine.setLanguage(fallbackLocale)
                if (fallbackAvailability == TextToSpeech.LANG_MISSING_DATA ||
                    fallbackAvailability == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    engine.setLanguage(Locale.US)
                }
            }

            val utteranceId = UUID.randomUUID().toString()
            activeUtteranceId = utteranceId
            startPulseLoop()
            onSpeakingStarted()
            val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                Log.w(TAG, "TTS speak() returned $result")
                stopPulseLoop()
                onSpeakingDone()
            }
        }
    }

    fun stop() {
        mainHandler.post {
            activeUtteranceId = null
            stopPulseLoop()
            try {
                tts?.stop()
            } catch (e: Exception) {
                Log.w(TAG, "TTS stop failed", e)
            }
        }
    }

    fun destroy() {
        mainHandler.post {
            activeUtteranceId = null
            stopPulseLoop()
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (e: Exception) {
                Log.w(TAG, "TTS shutdown failed", e)
            }
            tts = null
            isReady = false
        }
    }

    private fun startPulseLoop() {
        mainHandler.removeCallbacks(pulseRunnable)
        isCurrentlySpeaking = true
        pulseStartMs = System.currentTimeMillis()
        wordBoost = 0.6f
        mainHandler.post(pulseRunnable)
    }

    private fun stopPulseLoop() {
        isCurrentlySpeaking = false
        wordBoost = 0f
        mainHandler.removeCallbacks(pulseRunnable)
        onAmplitudeChanged(0f)
    }
}
