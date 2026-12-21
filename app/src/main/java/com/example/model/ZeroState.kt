package com.example.model

enum class VoiceLanguage(val localeTag: String) {
    BENGALI("bn-BD"),
    ENGLISH("en-US"),
}

enum class OrbPhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR,
}

data class ChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class ZeroUiState(
    val orbPhase: OrbPhase = OrbPhase.IDLE,
    val language: VoiceLanguage = VoiceLanguage.BENGALI,
    val userAmplitude: Float = 0f,
    val aiAmplitude: Float = 0f,
    val liveCaption: String = "",
    val partialTranscript: String = "",
    val isMuted: Boolean = false,
    val isMicAvailable: Boolean = true,
    val hasMicPermission: Boolean = false,
    val errorMessage: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val showTranscriptSheet: Boolean = false,
    val showInputSheet: Boolean = false,
    val ttsReady: Boolean = false,
) {
    val activeAmplitude: Float
        get() = when (orbPhase) {
            OrbPhase.LISTENING -> userAmplitude
            OrbPhase.SPEAKING -> aiAmplitude
            OrbPhase.THINKING -> 0.32f
            OrbPhase.IDLE -> 0f
            OrbPhase.ERROR -> 0.08f
        }
}
