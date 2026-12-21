package com.example

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ZeroAiRepository
import com.example.model.ChatMessage
import com.example.model.OrbPhase
import com.example.model.VoiceLanguage
import com.example.model.ZeroUiState
import com.example.voice.SpeechInputManager
import com.example.voice.SpeechOutputManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ZeroViewModel"

class ZeroViewModel(application: Application) : AndroidViewModel(application) {

    private val aiRepository = ZeroAiRepository()
    private val _uiState = MutableStateFlow(ZeroUiState())
    val uiState: StateFlow<ZeroUiState> = _uiState.asStateFlow()

    private val _systemVoiceEvents = MutableSharedFlow<VoiceLanguage>(extraBufferCapacity = 1)
    val systemVoiceEvents: SharedFlow<VoiceLanguage> = _systemVoiceEvents.asSharedFlow()

    private var activeAiJob: Job? = null
    private var nextMessageId = 1L

    private val speechInput = SpeechInputManager(
        context = application,
        onReady = {
            _uiState.update {
                it.copy(
                    orbPhase = OrbPhase.LISTENING,
                    errorMessage = null,
                    partialTranscript = "",
                )
            }
        },
        onRmsChanged = { amplitude ->
            _uiState.update { state ->
                if (state.orbPhase == OrbPhase.LISTENING) {
                    state.copy(userAmplitude = amplitude)
                } else {
                    state
                }
            }
        },
        onPartialResult = { partial ->
            _uiState.update { state ->
                state.copy(
                    partialTranscript = partial,
                    liveCaption = partial,
                )
            }
        },
        onFinalResult = { transcript ->
            sendUserPrompt(transcript)
        },
        onError = { errorMsg ->
            _uiState.update { state ->
                if (errorMsg == null) {
                    state.copy(
                        orbPhase = OrbPhase.IDLE,
                        userAmplitude = 0f,
                        partialTranscript = "",
                    )
                } else {
                    state.copy(
                        orbPhase = OrbPhase.ERROR,
                        userAmplitude = 0f,
                        errorMessage = errorMsg,
                        partialTranscript = "",
                    )
                }
            }
        },
        onFallbackToSystemDialog = { language ->
            _uiState.update {
                it.copy(
                    orbPhase = OrbPhase.IDLE,
                    userAmplitude = 0f,
                    partialTranscript = "",
                )
            }
            _systemVoiceEvents.tryEmit(language)
        }
    )

    private val speechOutput = SpeechOutputManager(
        context = application,
        onReadyChanged = { ready ->
            _uiState.update { it.copy(ttsReady = ready) }
        },
        onSpeakingStarted = {
            _uiState.update { it.copy(orbPhase = OrbPhase.SPEAKING) }
        },
        onAmplitudeChanged = { amplitude ->
            _uiState.update { state ->
                if (state.orbPhase == OrbPhase.SPEAKING) {
                    state.copy(aiAmplitude = amplitude)
                } else {
                    state
                }
            }
        },
        onSpeakingDone = {
            _uiState.update { state ->
                if (state.orbPhase == OrbPhase.SPEAKING) {
                    state.copy(orbPhase = OrbPhase.IDLE, aiAmplitude = 0f)
                } else {
                    state.copy(aiAmplitude = 0f)
                }
            }
        }
    )

    init {
        _uiState.update { it.copy(isMicAvailable = speechInput.isAvailable) }
    }

    fun updateMicPermission(granted: Boolean) {
        _uiState.update { it.copy(hasMicPermission = granted) }
    }

    fun onOrbTapped() {
        val current = _uiState.value
        when (current.orbPhase) {
            OrbPhase.LISTENING -> {
                speechInput.stopListening()
            }
            OrbPhase.SPEAKING -> {
                // Interrupt AI voice and immediately listen to the user.
                speechOutput.stop()
                if (current.hasMicPermission && current.isMicAvailable) {
                    startListeningInternal()
                } else {
                    _uiState.update { it.copy(orbPhase = OrbPhase.IDLE, aiAmplitude = 0f) }
                }
            }
            OrbPhase.THINKING -> {
                // Cancel pending request and return cleanly to idle.
                activeAiJob?.cancel()
                activeAiJob = null
                _uiState.update { it.copy(orbPhase = OrbPhase.IDLE) }
            }
            OrbPhase.IDLE, OrbPhase.ERROR -> {
                if (current.hasMicPermission && current.isMicAvailable) {
                    startListeningInternal()
                } else if (!current.isMicAvailable) {
                    openInputSheet()
                }
            }
        }
    }

    fun startListening() {
        speechOutput.stop()
        activeAiJob?.cancel()
        startListeningInternal()
    }

    fun onSystemVoiceResult(transcript: String?) {
        val cleaned = transcript?.trim().orEmpty()
        if (cleaned.isNotEmpty()) {
            sendUserPrompt(cleaned)
        } else {
            _uiState.update {
                it.copy(orbPhase = OrbPhase.IDLE, userAmplitude = 0f)
            }
        }
    }

    fun onSystemVoiceUnavailable() {
        _uiState.update { state ->
            state.copy(
                isMicAvailable = false,
                orbPhase = OrbPhase.ERROR,
                userAmplitude = 0f,
                showInputSheet = true,
                errorMessage = if (state.language == VoiceLanguage.BENGALI) {
                    "এই ফোনে ভয়েস রেকগনিশন চালু নেই। নিচে লিখে Zero-এর সাথে কথা বলুন।"
                } else {
                    "Voice recognition isn't active on this phone. Type below to talk with Zero."
                },
            )
        }
    }

    private fun startListeningInternal() {
        val state = _uiState.value
        _uiState.update {
            it.copy(
                orbPhase = OrbPhase.LISTENING,
                userAmplitude = 0.08f,
                errorMessage = null,
                partialTranscript = "",
            )
        }
        speechInput.startListening(state.language)
    }

    fun sendUserPrompt(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        speechInput.cancel()
        speechOutput.stop()
        activeAiJob?.cancel()

        val userMessage = ChatMessage(
            id = nextMessageId++,
            isUser = true,
            text = text,
        )
        _uiState.update { state ->
            state.copy(
                orbPhase = OrbPhase.THINKING,
                userAmplitude = 0f,
                aiAmplitude = 0f,
                partialTranscript = "",
                liveCaption = text,
                errorMessage = null,
                showInputSheet = false,
                messages = state.messages + userMessage,
            )
        }

        val currentLanguage = _uiState.value.language
        activeAiJob = viewModelScope.launch {
            try {
                val reply = aiRepository.streamReply(
                    userMessage = text,
                    preferredLanguage = currentLanguage,
                    onPartialText = { partial ->
                        _uiState.update { state ->
                            if (state.orbPhase == OrbPhase.THINKING) {
                                state.copy(liveCaption = partial)
                            } else {
                                state
                            }
                        }
                    }
                )

                if (reply.isBlank()) {
                    _uiState.update {
                        it.copy(
                            orbPhase = OrbPhase.ERROR,
                            errorMessage = if (it.language == VoiceLanguage.BENGALI) {
                                "উত্তর পাওয়া যায়নি, আবার চেষ্টা করুন।"
                            } else {
                                "No response received. Please try again."
                            }
                        )
                    }
                    return@launch
                }

                val aiMessage = ChatMessage(
                    id = nextMessageId++,
                    isUser = false,
                    text = reply,
                )
                _uiState.update { state ->
                    state.copy(
                        liveCaption = reply,
                        messages = state.messages + aiMessage,
                        errorMessage = null,
                    )
                }

                val latestState = _uiState.value
                if (!latestState.isMuted && latestState.ttsReady) {
                    speechOutput.speak(reply, latestState.language)
                } else {
                    _uiState.update { it.copy(orbPhase = OrbPhase.IDLE, aiAmplitude = 0f) }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                _uiState.update {
                    it.copy(
                        orbPhase = OrbPhase.ERROR,
                        errorMessage = if (it.language == VoiceLanguage.BENGALI) {
                            "সময় শেষ হয়ে গেছে, আবার চেষ্টা করুন।"
                        } else {
                            "Request timed out. Please try again."
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                _uiState.update {
                    it.copy(
                        orbPhase = OrbPhase.ERROR,
                        errorMessage = e.localizedMessage
                            ?: if (it.language == VoiceLanguage.BENGALI) {
                                "AI সংযোগে সমস্যা হয়েছে।"
                            } else {
                                "Failed to reach Zero AI."
                            }
                    )
                }
            }
        }
    }

    fun toggleLanguage() {
        _uiState.update { state ->
            val next = if (state.language == VoiceLanguage.BENGALI) {
                VoiceLanguage.ENGLISH
            } else {
                VoiceLanguage.BENGALI
            }
            state.copy(language = next, errorMessage = null)
        }
    }

    fun toggleMute() {
        _uiState.update { state ->
            val nextMuted = !state.isMuted
            if (nextMuted) {
                speechOutput.stop()
            }
            state.copy(
                isMuted = nextMuted,
                orbPhase = if (nextMuted && state.orbPhase == OrbPhase.SPEAKING) {
                    OrbPhase.IDLE
                } else {
                    state.orbPhase
                },
                aiAmplitude = if (nextMuted) 0f else state.aiAmplitude,
            )
        }
    }

    fun openTranscriptSheet() {
        _uiState.update { it.copy(showTranscriptSheet = true) }
    }

    fun closeTranscriptSheet() {
        _uiState.update { it.copy(showTranscriptSheet = false) }
    }

    fun openInputSheet() {
        _uiState.update { it.copy(showInputSheet = true) }
    }

    fun closeInputSheet() {
        _uiState.update { it.copy(showInputSheet = false) }
    }

    fun clearConversation() {
        speechOutput.stop()
        speechInput.cancel()
        activeAiJob?.cancel()
        aiRepository.clearHistory()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                liveCaption = "",
                partialTranscript = "",
                errorMessage = null,
                orbPhase = OrbPhase.IDLE,
                userAmplitude = 0f,
                aiAmplitude = 0f,
            )
        }
    }

    fun dismissError() {
        _uiState.update {
            it.copy(
                errorMessage = null,
                orbPhase = if (it.orbPhase == OrbPhase.ERROR) OrbPhase.IDLE else it.orbPhase,
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeAiJob?.cancel()
        speechInput.destroy()
        speechOutput.destroy()
    }
}
