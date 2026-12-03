package com.sorto.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sorto.app.ui.theme.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.sin

/**
 * Material 3 Expressive wavy progress indicator implemented on Compose [Canvas] so it runs
 * identically across API 29-36 without experimental Material 3 alpha dependencies and respects
 * [LocalReduceMotion].
 */
@Composable
fun SortoWavyProgressIndicator(
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.secondaryContainer,
) {
    val reduceMotion = LocalReduceMotion.current
    val transition = rememberInfiniteTransition(label = "sorto_wavy_progress")
    val animatedPhase by if (reduceMotion) {
        rememberStaticZero()
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wave_phase",
        )
    }
    val sweepFraction by if (reduceMotion) {
        rememberStaticSweep()
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "indeterminate_sweep",
        )
    }

    val semanticsModifier = if (progress != null) {
        val clamped = progress().coerceIn(0f, 1f)
        Modifier.semantics(mergeDescendants = true) {
            progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
        }
    } else {
        Modifier.semantics(mergeDescendants = true) {
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        }
    }

    Canvas(
        modifier = modifier
            .then(semanticsModifier)
            .fillMaxWidth()
            .height(14.dp),
    ) {
        val strokePx = 4.dp.toPx()
        val centerY = size.height / 2f
        val inset = strokePx / 2f
        val usableWidth = (size.width - strokePx).coerceAtLeast(1f)
        val waveAmplitude = if (reduceMotion) 0f else (size.height - strokePx) * 0.32f
        val wavelengthPx = 28.dp.toPx().coerceAtLeast(1f)

        val rawValue = progress?.invoke()?.coerceIn(0f, 1f)
        val activeStartX: Float
        val activeEndX: Float
        if (rawValue != null) {
            activeStartX = inset
            activeEndX = inset + usableWidth * rawValue
        } else {
            val segmentWidth = usableWidth * 0.42f
            val cycleOffset = (usableWidth + segmentWidth) * sweepFraction - segmentWidth
            activeStartX = (inset + cycleOffset).coerceIn(inset, inset + usableWidth)
            activeEndX = (inset + cycleOffset + segmentWidth).coerceIn(inset, inset + usableWidth)
        }

        // Background track draws on remaining unfilled regions so active wave stays unobstructed.
        if (activeStartX > inset + 2f) {
            drawLine(
                color = trackColor,
                start = Offset(inset, centerY),
                end = Offset((activeStartX - 4.dp.toPx()).coerceAtLeast(inset), centerY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }
        if (activeEndX < inset + usableWidth - 2f) {
            val trackStart = if (activeEndX <= inset + 1f) inset else (activeEndX + 4.dp.toPx()).coerceAtMost(inset + usableWidth)
            drawLine(
                color = trackColor,
                start = Offset(trackStart, centerY),
                end = Offset(inset + usableWidth, centerY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }

        if (activeEndX - activeStartX > 1f) {
            if (waveAmplitude <= 0.1f) {
                drawLine(
                    color = color,
                    start = Offset(activeStartX, centerY),
                    end = Offset(activeEndX, centerY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
            } else {
                val path = Path()
                val stepPx = 2.dp.toPx().coerceAtLeast(1f)
                var x = activeStartX
                var first = true
                while (x <= activeEndX) {
                    val angle = ((x - inset) / wavelengthPx) * (2f * PI).toFloat() - animatedPhase
                    val y = centerY + sin(angle.toDouble()).toFloat() * waveAmplitude
                    if (first) {
                        path.moveTo(x, y)
                        first = false
                    } else {
                        path.lineTo(x, y)
                    }
                    x += stepPx
                }
                val endAngle = ((activeEndX - inset) / wavelengthPx) * (2f * PI).toFloat() - animatedPhase
                val endY = centerY + sin(endAngle.toDouble()).toFloat() * waveAmplitude
                path.lineTo(activeEndX, endY)

                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(
                        width = strokePx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
    }
}

@Composable
private fun rememberStaticZero() = androidx.compose.runtime.remember {
    androidx.compose.runtime.mutableFloatStateOf(0f)
}

@Composable
private fun rememberStaticSweep() = androidx.compose.runtime.remember {
    androidx.compose.runtime.mutableFloatStateOf(0.35f)
}
