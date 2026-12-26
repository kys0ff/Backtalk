package com.iremindme.app.presentation.screen.messages.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.iremindme.app.R
import com.iremindme.app.presentation.theme.LocalAppHaptics
import java.util.concurrent.TimeUnit

import kotlinx.collections.immutable.PersistentList

@Composable
fun VoiceMessageBubbleContent(
    modifier: Modifier = Modifier,
    duration: Long,
    waveformData: PersistentList<Float>,
    contentColor: Color,
    isPlaying: Boolean,
    progress: Float,
    onTogglePlay: () -> Unit,
    playbackSpeed: Float = 1.0f,
    onCycleSpeed: (() -> Unit)? = null,
    onSeekToFraction: ((Float) -> Unit)? = null
) {
    val haptics = LocalAppHaptics.current
    val barWidth = 2.dp
    val gapWidth = 2.dp

    val rawWidth = (waveformData.size * (barWidth.value + gapWidth.value)).dp
    val dynamicWidth = rawWidth.coerceIn(40.dp, 200.dp)

    val displayTime = if (isPlaying || progress > 0f) {
        (duration * progress).toLong()
    } else {
        duration
    }

    val speedLabel = when {
        playbackSpeed >= 1.9f -> "2x"
        playbackSpeed >= 1.4f -> "1.5x"
        else -> "1x"
    }

    Row(
        modifier = modifier
            .padding(vertical = 4.dp, horizontal = 8.dp)
            .animateContentSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(
            onClick = {
                haptics.performSelection()
                onTogglePlay()
            },
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painter = painterResource(
                    if (isPlaying) R.drawable.round_pause_24
                    else R.drawable.round_play_arrow_24
                ),
                contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                tint = contentColor
            )
        }

        WaveformVisualizer(
            waveformData = waveformData,
            modifier = Modifier
                .height(32.dp)
                .width(dynamicWidth),
            color = contentColor,
            progress = progress,
            barWidth = barWidth,
            gapWidth = gapWidth,
            onSeekToFraction = onSeekToFraction
        )

        Text(
            text = formatDuration(displayTime),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.copy(alpha = 0.7f)
        )

        if (onCycleSpeed != null) {
            Surface(
                onClick = {
                    haptics.performSelection()
                    onCycleSpeed()
                },
                shape = CircleShape,
                color = contentColor.copy(alpha = if (playbackSpeed > 1.05f) 0.22f else 0.10f),
                modifier = Modifier.semantics {
                    contentDescription = "Playback speed $speedLabel"
                }
            ) {
                Text(
                    text = speedLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun WaveformVisualizer(
    waveformData: List<Float>,
    modifier: Modifier = Modifier,
    color: Color,
    progress: Float = 1f,
    barWidth: Dp = 2.dp,
    gapWidth: Dp = 2.dp,
    onSeekToFraction: ((Float) -> Unit)? = null
) {
    val density = LocalDensity.current
    val barWidthPx = with(density) { barWidth.toPx() }
    val gapWidthPx = with(density) { gapWidth.toPx() }
    val totalBarWidthPx = barWidthPx + gapWidthPx

    val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
    val scrubModifier = if (onSeekToFraction != null) {
        modifier
            .pointerInput(onSeekToFraction, isRtl) {
                detectTapGestures { offset ->
                    val raw = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeekToFraction(if (isRtl) 1f - raw else raw)
                }
            }
            .pointerInput(onSeekToFraction, isRtl) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val raw = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeekToFraction(if (isRtl) 1f - raw else raw)
                }
            }
    } else {
        modifier
    }

    Canvas(modifier = scrubModifier) {
        val canvasHeight = size.height
        val canvasWidth = size.width

        val maxBarsThatFit = (canvasWidth / totalBarWidthPx).toInt()

        val barsToDraw = if (waveformData.size > maxBarsThatFit) {
            waveformData.takeLast(maxBarsThatFit)
        } else {
            waveformData
        }

        val isRtl = layoutDirection == LayoutDirection.Rtl

        barsToDraw.forEachIndexed { index, amplitude ->
            val x = if (isRtl) {
                canvasWidth - (index * totalBarWidthPx) - barWidthPx
            } else {
                index * totalBarWidthPx
            }

            val barHeight = (amplitude * canvasHeight).coerceAtLeast(2.dp.toPx())
            val y = (canvasHeight - barHeight) / 2

            val barProgress = index.toFloat() / (barsToDraw.size - 1).coerceAtLeast(1)
            val barColor = if (barProgress <= progress) color else color.copy(alpha = 0.3f)

            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, y),
                size = Size(barWidthPx, barHeight),
                cornerRadius = CornerRadius(barWidthPx / 2)
            )
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val minutes = TimeUnit.MILLISECONDS.toMinutes(durationMs)
    val seconds = TimeUnit.MILLISECONDS.toSeconds(durationMs) % 60
    return String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
}