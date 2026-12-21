package com.example.ai

import android.util.Log
import com.example.model.VoiceLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "ZeroAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val SYSTEM_PROMPT = """
You are Zero, a warm, intelligent, voice-first AI companion inside an interactive orb app.
Rules:
1. Reply naturally in plain spoken language only. Never use markdown symbols (no asterisks, hashtags, backticks, bullet lists, or numbered lists) and never use emojis, because your reply is read aloud by text-to-speech.
2. Keep replies concise and conversational (usually 1 to 3 crisp sentences) unless the user specifically asks for a detailed explanation.
3. Match the language of the user's message: if the user speaks or writes Bengali, reply in natural, friendly Bengali (প্রমিত বাংলা). If the user uses English, reply in natural English.
4. Stay helpful, clear, and engaging.
"""

class ZeroAiRepository {
    private val history = mutableListOf<Content>()

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.7f
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(SYSTEM_PROMPT.trimIndent()) }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun streamReply(
        userMessage: String,
        preferredLanguage: VoiceLanguage,
        onPartialText: (String) -> Unit,
    ): String {
        val hint = if (preferredLanguage == VoiceLanguage.BENGALI) {
            "(User's selected voice mode: Bengali. Respond in the language the user actually spoke/wrote; prefer Bengali if ambiguous.)"
        } else {
            "(User's selected voice mode: English. Respond in the language the user actually spoke/wrote; prefer English if ambiguous.)"
        }
        val prompt = "$hint\n$userMessage"
        val snapshotHistory = history.toList()

        val replyText = runWithFallback { model ->
            val chat = model.startChat(history = snapshotHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartialText(cleanSpokenText(accumulated.toString()))
                }
            }
            cleanSpokenText(accumulated.toString())
        }

        if (replyText.isNotBlank()) {
            history.add(content("user") { text(userMessage) })
            history.add(content("model") { text(replyText) })
            // Keep history bounded so long sessions remain fast.
            while (history.size > 24) {
                history.removeAt(0)
            }
        }
        return replyText
    }

    fun clearHistory() {
        history.clear()
    }

    private fun cleanSpokenText(raw: String): String =
        raw
            .replace(Regex("[*_`#]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
