package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.configureAppCheck
import com.example.ui.ZeroScreen
import com.example.ui.theme.ZeroTheme

class MainActivity : ComponentActivity() {
    private val viewModel: ZeroViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            ZeroTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                ZeroScreen(
                    uiState = uiState,
                    systemVoiceEvents = viewModel.systemVoiceEvents,
                    onOrbTapped = viewModel::onOrbTapped,
                    onStartListening = viewModel::startListening,
                    onSystemVoiceResult = viewModel::onSystemVoiceResult,
                    onSystemVoiceUnavailable = viewModel::onSystemVoiceUnavailable,
                    onSendPrompt = viewModel::sendUserPrompt,
                    onPermissionResult = viewModel::updateMicPermission,
                    onToggleLanguage = viewModel::toggleLanguage,
                    onToggleMute = viewModel::toggleMute,
                    onOpenTranscript = viewModel::openTranscriptSheet,
                    onCloseTranscript = viewModel::closeTranscriptSheet,
                    onOpenInput = viewModel::openInputSheet,
                    onCloseInput = viewModel::closeInputSheet,
                    onClearConversation = viewModel::clearConversation,
                    onDismissError = viewModel::dismissError,
                )
            }
        }
    }
}
