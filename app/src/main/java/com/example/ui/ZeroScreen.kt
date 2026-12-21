package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.OrbPhase
import com.example.model.VoiceLanguage
import com.example.model.ZeroUiState
import com.example.ui.components.TextPromptBottomSheet
import com.example.ui.components.TranscriptBottomSheet
import com.example.ui.components.ZeroVoiceOrb
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.MintGlow
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlasmaIndigo
import com.example.ui.theme.VioletAurora
import com.example.ui.theme.WarmCoral
import com.example.voice.SpeechInputManager
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collectLatest

private const val TAG_SCREEN = "ZeroScreen"

@Composable
fun ZeroScreen(
    uiState: ZeroUiState,
    systemVoiceEvents: SharedFlow<VoiceLanguage>,
    onOrbTapped: () -> Unit,
    onStartListening: () -> Unit,
    onSystemVoiceResult: (String?) -> Unit,
    onSystemVoiceUnavailable: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onPermissionResult: (Boolean) -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenTranscript: () -> Unit,
    onCloseTranscript: () -> Unit,
    onOpenInput: () -> Unit,
    onCloseInput: () -> Unit,
    onClearConversation: () -> Unit,
    onDismissError: () -> Unit,
) {
    val context = LocalContext.current
    val isBengali = uiState.language == VoiceLanguage.BENGALI

    val systemVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            onSystemVoiceResult(matches?.firstOrNull())
        } else {
            onSystemVoiceResult(null)
        }
    }

    val launchSystemVoice: (VoiceLanguage) -> Unit = remember(systemVoiceLauncher) {
        { lang ->
            try {
                systemVoiceLauncher.launch(SpeechInputManager.buildRecognizerIntent(lang))
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG_SCREEN, "No system speech activity found", e)
                onSystemVoiceUnavailable()
            } catch (e: Exception) {
                Log.e(TAG_SCREEN, "System speech dialog failed", e)
                onSystemVoiceUnavailable()
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onPermissionResult(granted)
        if (granted) {
            onStartListening()
        }
    }

    val requestMicPermission: () -> Unit = remember(permissionLauncher) {
        {
            try {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } catch (e: Exception) {
                Log.e(TAG_SCREEN, "Failed to request RECORD_AUDIO permission", e)
                onSystemVoiceUnavailable()
            }
        }
    }

    LaunchedEffect(Unit) {
        val granted = try {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
        } catch (e: Exception) {
            Log.e(TAG_SCREEN, "Permission check failed on launch", e)
            false
        }
        onPermissionResult(granted)
    }

    LaunchedEffect(systemVoiceEvents) {
        systemVoiceEvents.collectLatest { lang ->
            launchSystemVoice(lang)
        }
    }

    val handleVoiceAction = remember(
        context,
        uiState.isMicAvailable,
        uiState.orbPhase,
        uiState.language,
    ) {
        {
            if (uiState.orbPhase == OrbPhase.LISTENING ||
                uiState.orbPhase == OrbPhase.SPEAKING ||
                uiState.orbPhase == OrbPhase.THINKING
            ) {
                onOrbTapped()
            } else {
                val hasPermissionNow = try {
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED
                } catch (e: Exception) {
                    false
                }
                onPermissionResult(hasPermissionNow)
                if (!hasPermissionNow) {
                    requestMicPermission()
                } else if (!uiState.isMicAvailable) {
                    launchSystemVoice(uiState.language)
                } else {
                    onOrbTapped()
                }
            }
        }
    }

    val ambientTint by animateColorAsState(
        targetValue = when (uiState.orbPhase) {
            OrbPhase.IDLE -> ElectricCyan.copy(alpha = 0.08f)
            OrbPhase.LISTENING -> ElectricCyan.copy(alpha = 0.16f)
            OrbPhase.THINKING -> VioletAurora.copy(alpha = 0.16f)
            OrbPhase.SPEAKING -> MintGlow.copy(alpha = 0.15f)
            OrbPhase.ERROR -> WarmCoral.copy(alpha = 0.12f)
        },
        animationSpec = tween(600),
        label = "bg_ambient_tint",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        ambientTint,
                        ObsidianVoid,
                    ),
                    radius = 1250f,
                )
            )
            .background(ObsidianVoid.copy(alpha = 0.25f))
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            val isExpanded = maxWidth >= 680.dp

            Column(
                modifier = Modifier.fillMaxSize(),
            ) {
                ZeroTopBar(
                    uiState = uiState,
                    onToggleLanguage = onToggleLanguage,
                    onOpenTranscript = onOpenTranscript,
                )

                if (isExpanded) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.weight(1f),
                        ) {
                            ZeroVoiceOrb(
                                orbPhase = uiState.orbPhase,
                                amplitude = uiState.activeAmplitude,
                                contentDescriptionText = stringResource(R.string.cd_zero_orb),
                                onTap = handleVoiceAction,
                                modifier = Modifier
                                    .widthIn(max = 360.dp)
                                    .fillMaxWidth(0.88f)
                                    .testTag("zero_orb"),
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(max = 460.dp),
                        ) {
                            OrbStatusAndCaption(
                                uiState = uiState,
                                isBengali = isBengali,
                                onRequestPermission = requestMicPermission,
                                onRetry = {
                                    onDismissError()
                                    handleVoiceAction()
                                },
                            )
                            Spacer(modifier = Modifier.height(32.dp))
                            ZeroBottomDock(
                                uiState = uiState,
                                onMicOrOrbAction = handleVoiceAction,
                                onOpenInput = onOpenInput,
                                onToggleMute = onToggleMute,
                            )
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                    ) {
                        Spacer(modifier = Modifier.weight(0.55f))

                        ZeroVoiceOrb(
                            orbPhase = uiState.orbPhase,
                            amplitude = uiState.activeAmplitude,
                            contentDescriptionText = stringResource(R.string.cd_zero_orb),
                            onTap = handleVoiceAction,
                            modifier = Modifier
                                .widthIn(max = 340.dp)
                                .fillMaxWidth(0.86f)
                                .testTag("zero_orb"),
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        OrbStatusAndCaption(
                            uiState = uiState,
                            isBengali = isBengali,
                            onRequestPermission = requestMicPermission,
                            onRetry = {
                                onDismissError()
                                handleVoiceAction()
                            },
                        )

                        Spacer(modifier = Modifier.weight(0.85f))

                        ZeroBottomDock(
                            uiState = uiState,
                            onMicOrOrbAction = handleVoiceAction,
                            onOpenInput = onOpenInput,
                            onToggleMute = onToggleMute,
                        )

                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    if (uiState.showTranscriptSheet) {
        TranscriptBottomSheet(
            messages = uiState.messages,
            language = uiState.language,
            onDismiss = onCloseTranscript,
            onClear = onClearConversation,
        )
    }

    if (uiState.showInputSheet) {
        TextPromptBottomSheet(
            language = uiState.language,
            onDismiss = onCloseInput,
            onSend = onSendPrompt,
        )
    }
}

@Composable
private fun ZeroTopBar(
    uiState: ZeroUiState,
    onToggleLanguage: () -> Unit,
    onOpenTranscript: () -> Unit,
) {
    val dotColor by animateColorAsState(
        targetValue = when (uiState.orbPhase) {
            OrbPhase.IDLE -> ElectricCyan.copy(alpha = 0.7f)
            OrbPhase.LISTENING -> ElectricCyan
            OrbPhase.THINKING -> VioletAurora
            OrbPhase.SPEAKING -> MintGlow
            OrbPhase.ERROR -> WarmCoral
        },
        animationSpec = tween(320),
        label = "status_dot",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.brand_title),
                style = MaterialTheme.typography.displaySmall,
                color = InkPrimary,
            )
        }

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = ObsidianSurfaceHigh.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, GlassStroke),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onToggleLanguage)
                .testTag("language_toggle"),
        ) {
            Text(
                text = stringResource(
                    if (uiState.language == VoiceLanguage.BENGALI) R.string.lang_bn else R.string.lang_en
                ),
                style = MaterialTheme.typography.labelLarge,
                color = ElectricCyan,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        IconButton(
            onClick = onOpenTranscript,
            modifier = Modifier.testTag("transcript_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.ChatBubbleOutline,
                contentDescription = stringResource(R.string.cd_open_transcript),
                tint = InkPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun OrbStatusAndCaption(
    uiState: ZeroUiState,
    isBengali: Boolean,
    onRequestPermission: () -> Unit,
    onRetry: () -> Unit,
) {
    val statusText = when (uiState.orbPhase) {
        OrbPhase.IDLE -> stringResource(if (isBengali) R.string.status_idle_bn else R.string.status_idle_en)
        OrbPhase.LISTENING -> stringResource(if (isBengali) R.string.status_listening_bn else R.string.status_listening_en)
        OrbPhase.THINKING -> stringResource(if (isBengali) R.string.status_thinking_bn else R.string.status_thinking_en)
        OrbPhase.SPEAKING -> stringResource(if (isBengali) R.string.status_speaking_bn else R.string.status_speaking_en)
        OrbPhase.ERROR -> stringResource(if (isBengali) R.string.status_error_bn else R.string.status_error_en)
    }

    val statusColor by animateColorAsState(
        targetValue = when (uiState.orbPhase) {
            OrbPhase.IDLE -> InkSecondary
            OrbPhase.LISTENING -> ElectricCyan
            OrbPhase.THINKING -> VioletAurora
            OrbPhase.SPEAKING -> MintGlow
            OrbPhase.ERROR -> WarmCoral
        },
        animationSpec = tween(300),
        label = "status_color",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp),
    ) {
        AnimatedContent(
            targetState = statusText,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            label = "status_label",
        ) { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                color = statusColor,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        val displayCaption = when {
            !uiState.errorMessage.isNullOrBlank() -> uiState.errorMessage
            uiState.partialTranscript.isNotBlank() -> uiState.partialTranscript
            uiState.liveCaption.isNotBlank() -> uiState.liveCaption
            !uiState.isMicAvailable -> stringResource(
                if (isBengali) R.string.mic_unavailable_bn else R.string.mic_unavailable_en
            )
            else -> stringResource(
                if (isBengali) R.string.hint_say_something_bn else R.string.hint_say_something_en
            )
        }

        val captionColor = when {
            !uiState.errorMessage.isNullOrBlank() -> WarmCoral
            uiState.liveCaption.isNotBlank() || uiState.partialTranscript.isNotBlank() -> InkPrimary
            else -> InkTertiary
        }

        AnimatedContent(
            targetState = displayCaption,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(160)) },
            label = "caption_text",
        ) { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = captionColor,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            )
        }

        AnimatedVisibility(visible = !uiState.hasMicPermission && uiState.isMicAvailable && uiState.orbPhase == OrbPhase.IDLE) {
            TextButton(
                onClick = onRequestPermission,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .testTag("allow_mic_button"),
            ) {
                Text(
                    text = stringResource(
                        if (isBengali) R.string.permission_allow_bn else R.string.permission_allow_en
                    ),
                    color = ElectricCyan,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        AnimatedVisibility(visible = uiState.orbPhase == OrbPhase.ERROR) {
            TextButton(
                onClick = onRetry,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .testTag("retry_button"),
            ) {
                Text(
                    text = stringResource(if (isBengali) R.string.retry_bn else R.string.retry_en),
                    color = ElectricCyan,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun ZeroBottomDock(
    uiState: ZeroUiState,
    onMicOrOrbAction: () -> Unit,
    onOpenInput: () -> Unit,
    onToggleMute: () -> Unit,
) {
    val primaryColor by animateColorAsState(
        targetValue = when (uiState.orbPhase) {
            OrbPhase.LISTENING -> ElectricCyan
            OrbPhase.SPEAKING -> MintGlow
            OrbPhase.THINKING -> PlasmaIndigo
            OrbPhase.IDLE, OrbPhase.ERROR -> ElectricCyan
        },
        animationSpec = tween(300),
        label = "dock_primary_color",
    )

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = ObsidianSurfaceHigh.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, GlassStroke),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            IconButton(
                onClick = onOpenInput,
                modifier = Modifier.testTag("input_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Keyboard,
                    contentDescription = stringResource(R.string.cd_open_keyboard),
                    tint = InkSecondary,
                    modifier = Modifier.size(24.dp),
                )
            }

            Surface(
                shape = CircleShape,
                color = primaryColor,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMicOrOrbAction)
                    .testTag("mic_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val icon = when (uiState.orbPhase) {
                        OrbPhase.LISTENING -> Icons.Rounded.Stop
                        OrbPhase.SPEAKING -> Icons.Rounded.GraphicEq
                        OrbPhase.THINKING -> Icons.Rounded.Stop
                        OrbPhase.IDLE, OrbPhase.ERROR -> Icons.Rounded.Mic
                    }
                    val cd = if (uiState.orbPhase == OrbPhase.LISTENING) {
                        R.string.cd_mic_stop
                    } else {
                        R.string.cd_mic_start
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = stringResource(cd),
                        tint = ObsidianVoid,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.testTag("mute_button"),
            ) {
                Icon(
                    imageVector = if (uiState.isMuted) {
                        Icons.AutoMirrored.Outlined.VolumeOff
                    } else {
                        Icons.AutoMirrored.Outlined.VolumeUp
                    },
                    contentDescription = stringResource(R.string.cd_toggle_mute),
                    tint = if (uiState.isMuted) WarmCoral else InkSecondary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
