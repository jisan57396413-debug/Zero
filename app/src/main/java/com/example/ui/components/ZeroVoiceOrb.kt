package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.model.OrbPhase
import com.example.ui.theme.DeepCobalt
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.LuminousTeal
import com.example.ui.theme.MintGlow
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlasmaIndigo
import com.example.ui.theme.VioletAurora
import com.example.ui.theme.WarmCoral
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ZeroVoiceOrb(
    orbPhase: OrbPhase,
    amplitude: Float,
    contentDescriptionText: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Spring-damped amplitude so voice spikes feel physical, snappy, and fluid.
    val smoothAmplitude by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "orb_amplitude",
    )

    // Continuous time drivers for fluid organic wobble & swirling internal plasma.
    val infiniteTransition = rememberInfiniteTransition(label = "orb_motion")
    val phaseAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase_angle",
    )
    val fastAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "fast_angle",
    )
    val rippleProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ripple_progress",
    )
    val idleBreath by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "idle_breath",
    )

    // State-mapped luminous color choreography.
    val targetCoreColor = when (orbPhase) {
        OrbPhase.IDLE -> ElectricCyan
        OrbPhase.LISTENING -> ElectricCyan
        OrbPhase.THINKING -> VioletAurora
        OrbPhase.SPEAKING -> MintGlow
        OrbPhase.ERROR -> WarmCoral
    }
    val targetMidColor = when (orbPhase) {
        OrbPhase.IDLE -> DeepCobalt
        OrbPhase.LISTENING -> LuminousTeal
        OrbPhase.THINKING -> PlasmaIndigo
        OrbPhase.SPEAKING -> ElectricCyan
        OrbPhase.ERROR -> PlasmaIndigo
    }
    val targetOuterColor = when (orbPhase) {
        OrbPhase.IDLE -> PlasmaIndigo
        OrbPhase.LISTENING -> DeepCobalt
        OrbPhase.THINKING -> ElectricCyan
        OrbPhase.SPEAKING -> DeepCobalt
        OrbPhase.ERROR -> WarmCoral
    }

    val coreColor by animateColorAsState(
        targetValue = targetCoreColor,
        animationSpec = tween(420),
        label = "orb_core_color",
    )
    val midColor by animateColorAsState(
        targetValue = targetMidColor,
        animationSpec = tween(420),
        label = "orb_mid_color",
    )
    val outerColor by animateColorAsState(
        targetValue = targetOuterColor,
        animationSpec = tween(420),
        label = "orb_outer_color",
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .aspectRatio(1f)
            .semantics { contentDescription = contentDescriptionText }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, color = coreColor.copy(alpha = 0.25f)),
                role = Role.Button,
                onClick = onTap,
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val minDim = size.minDimension
            val baseRadius = minDim * 0.27f

            // Subtle physical displacement/jiggle while speaking or listening.
            val activeMotion = when (orbPhase) {
                OrbPhase.LISTENING -> 0.08f + smoothAmplitude * 0.24f
                OrbPhase.SPEAKING -> 0.07f + smoothAmplitude * 0.22f
                OrbPhase.THINKING -> 0.055f
                OrbPhase.IDLE -> 0.018f
                OrbPhase.ERROR -> 0.03f
            }

            val dynamicOffsetX = if (orbPhase == OrbPhase.LISTENING || orbPhase == OrbPhase.SPEAKING) {
                sin(fastAngle * 1.5f) * minDim * 0.012f * (0.25f + smoothAmplitude)
            } else {
                0f
            }
            val dynamicOffsetY = if (orbPhase == OrbPhase.LISTENING || orbPhase == OrbPhase.SPEAKING) {
                cos(fastAngle * 2f) * minDim * 0.016f * (0.25f + smoothAmplitude)
            } else {
                (idleBreath - 0.5f) * minDim * 0.012f
            }
            val orbCenter = Offset(center.x + dynamicOffsetX, center.y + dynamicOffsetY)

            val scaleBoost = when (orbPhase) {
                OrbPhase.LISTENING -> 1.0f + smoothAmplitude * 0.22f
                OrbPhase.SPEAKING -> 1.0f + smoothAmplitude * 0.20f + idleBreath * 0.03f
                OrbPhase.THINKING -> 0.96f + idleBreath * 0.07f
                OrbPhase.IDLE -> 0.97f + idleBreath * 0.045f
                OrbPhase.ERROR -> 0.95f
            }
            val orbRadius = baseRadius * scaleBoost

            // 1. Deep Ambient Aura Halo
            val haloRadius = orbRadius * (1.85f + smoothAmplitude * 0.45f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreColor.copy(alpha = 0.24f + smoothAmplitude * 0.20f),
                        midColor.copy(alpha = 0.11f + smoothAmplitude * 0.10f),
                        Color.Transparent,
                    ),
                    center = orbCenter,
                    radius = haloRadius,
                ),
                radius = haloRadius,
                center = orbCenter,
            )

            // 2. Expanding Acoustic Ripple Rings (stronger when user or AI speaks)
            val rippleVisibility = when (orbPhase) {
                OrbPhase.LISTENING -> 0.38f + smoothAmplitude * 0.45f
                OrbPhase.SPEAKING -> 0.32f + smoothAmplitude * 0.42f
                OrbPhase.THINKING -> 0.28f
                OrbPhase.IDLE -> 0.14f
                OrbPhase.ERROR -> 0.18f
            }
            for (i in 0 until 3) {
                val staggered = (rippleProgress + i / 3f) % 1f
                val ringRadius = orbRadius * (1.06f + staggered * (0.65f + smoothAmplitude * 0.38f))
                val ringAlpha = (1f - staggered) * rippleVisibility
                drawCircle(
                    color = (if (i % 2 == 0) coreColor else outerColor).copy(alpha = ringAlpha),
                    radius = ringRadius,
                    center = orbCenter,
                    style = Stroke(width = (1.8.dp.toPx() + smoothAmplitude * 2.dp.toPx()) * (1f - staggered * 0.4f)),
                )
            }

            // 3. Outer Morphing Liquid Plasma Blob (primary silhouette)
            val outerWavePath = buildOrganicOrbPath(
                center = orbCenter,
                baseRadius = orbRadius * 1.07f,
                phaseA = phaseAngle,
                phaseB = fastAngle,
                amplitude = activeMotion * 1.15f,
                freqA = 3f,
                freqB = 5f,
            )
            drawPath(
                path = outerWavePath,
                brush = Brush.radialGradient(
                    colors = listOf(
                        midColor.copy(alpha = 0.65f),
                        outerColor.copy(alpha = 0.36f),
                        Color.Transparent,
                    ),
                    center = orbCenter,
                    radius = orbRadius * 1.32f,
                ),
            )

            // 4. Secondary Counter-Rotating Harmonic Blob
            val innerWavePath = buildOrganicOrbPath(
                center = orbCenter,
                baseRadius = orbRadius * 1.02f,
                phaseA = -fastAngle,
                phaseB = phaseAngle * 2f,
                amplitude = activeMotion * 0.92f,
                freqA = 4f,
                freqB = 6f,
            )
            drawPath(
                path = innerWavePath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        coreColor.copy(alpha = 0.78f),
                        midColor.copy(alpha = 0.85f),
                        outerColor.copy(alpha = 0.70f),
                    ),
                    start = Offset(orbCenter.x - orbRadius, orbCenter.y - orbRadius),
                    end = Offset(orbCenter.x + orbRadius, orbCenter.y + orbRadius),
                ),
            )

            // 5. Dense Obsidian Glass Core with Glowing Internal Swirls
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ObsidianVoid.copy(alpha = 0.12f),
                        midColor.copy(alpha = 0.65f),
                        ObsidianVoid.copy(alpha = 0.82f),
                    ),
                    center = Offset(orbCenter.x - orbRadius * 0.15f, orbCenter.y - orbRadius * 0.18f),
                    radius = orbRadius * 1.05f,
                ),
                radius = orbRadius * 0.96f,
                center = orbCenter,
            )

            // 6. Luminous Swirling Internal Energy Lobes
            rotate(degrees = (phaseAngle * 180f / PI.toFloat()), pivot = orbCenter) {
                val lobeOffset = orbRadius * (0.28f + smoothAmplitude * 0.10f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            InkPrimary.copy(alpha = 0.72f + smoothAmplitude * 0.2f),
                            coreColor.copy(alpha = 0.68f),
                            Color.Transparent,
                        ),
                        center = Offset(orbCenter.x - lobeOffset, orbCenter.y - lobeOffset * 0.6f),
                        radius = orbRadius * 0.68f,
                    ),
                    radius = orbRadius * 0.68f,
                    center = Offset(orbCenter.x - lobeOffset, orbCenter.y - lobeOffset * 0.6f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            outerColor.copy(alpha = 0.82f),
                            midColor.copy(alpha = 0.42f),
                            Color.Transparent,
                        ),
                        center = Offset(orbCenter.x + lobeOffset, orbCenter.y + lobeOffset * 0.75f),
                        radius = orbRadius * 0.72f,
                    ),
                    radius = orbRadius * 0.72f,
                    center = Offset(orbCenter.x + lobeOffset, orbCenter.y + lobeOffset * 0.75f),
                )
            }

            // 7. Bright Reactive Heart Core
            val heartRadius = orbRadius * (0.42f + smoothAmplitude * 0.24f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        InkPrimary.copy(alpha = 0.82f + smoothAmplitude * 0.16f),
                        coreColor.copy(alpha = 0.65f),
                        Color.Transparent,
                    ),
                    center = orbCenter,
                    radius = heartRadius,
                ),
                radius = heartRadius,
                center = orbCenter,
            )

            // 8. Orbital Sound Arcs (especially energetic while thinking or speaking)
            drawOrbitalArcs(
                center = orbCenter,
                radius = orbRadius * (1.16f + smoothAmplitude * 0.14f),
                angleDeg = (fastAngle * 180f / PI.toFloat()),
                primaryColor = coreColor,
                secondaryColor = InkPrimary,
                alpha = if (orbPhase == OrbPhase.THINKING) 0.90f else 0.35f + smoothAmplitude * 0.55f,
                strokeWidth = 2.4.dp.toPx() + smoothAmplitude * 1.4.dp.toPx(),
            )

            // 9. Crisp Glass Rim & Specular Highlight
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        InkPrimary.copy(alpha = 0.70f),
                        coreColor.copy(alpha = 0.35f),
                        outerColor.copy(alpha = 0.25f),
                        InkPrimary.copy(alpha = 0.45f),
                    ),
                    start = Offset(orbCenter.x - orbRadius, orbCenter.y - orbRadius),
                    end = Offset(orbCenter.x + orbRadius, orbCenter.y + orbRadius),
                ),
                radius = orbRadius * 0.97f,
                center = orbCenter,
                style = Stroke(width = 1.6.dp.toPx()),
            )

            // Top-left glossy crescent reflection
            drawArc(
                color = InkPrimary.copy(alpha = 0.55f),
                startAngle = 208f,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = Offset(orbCenter.x - orbRadius * 0.82f, orbCenter.y - orbRadius * 0.82f),
                size = Size(orbRadius * 1.64f, orbRadius * 1.64f),
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

private fun buildOrganicOrbPath(
    center: Offset,
    baseRadius: Float,
    phaseA: Float,
    phaseB: Float,
    amplitude: Float,
    freqA: Float,
    freqB: Float,
): Path {
    val path = Path()
    val steps = 72
    val twoPi = (2.0 * PI).toFloat()

    var firstX = 0f
    var firstY = 0f
    for (i in 0 until steps) {
        val theta = (i.toFloat() / steps) * twoPi
        val waveA = sin(theta * freqA + phaseA) * amplitude * 0.62f
        val waveB = cos(theta * freqB - phaseB) * amplitude * 0.38f
        val r = baseRadius * (1f + waveA + waveB)
        val x = center.x + cos(theta) * r
        val y = center.y + sin(theta) * r
        if (i == 0) {
            firstX = x
            firstY = y
            path.moveTo(x, y)
        } else {
            path.lineTo(x, y)
        }
    }
    path.close()
    return path
}

private fun DrawScope.drawOrbitalArcs(
    center: Offset,
    radius: Float,
    angleDeg: Float,
    primaryColor: Color,
    secondaryColor: Color,
    alpha: Float,
    strokeWidth: Float,
) {
    val arcSize = Size(radius * 2f, radius * 2f)
    val topLeft = Offset(center.x - radius, center.y - radius)
    drawArc(
        color = primaryColor.copy(alpha = alpha),
        startAngle = angleDeg,
        sweepAngle = 72f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
    )
    drawArc(
        color = secondaryColor.copy(alpha = alpha * 0.65f),
        startAngle = angleDeg + 180f,
        sweepAngle = 48f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeWidth * 0.8f, cap = StrokeCap.Round),
    )
}
