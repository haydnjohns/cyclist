package com.todoapp.voice.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.todoapp.voice.voice.ScrollingWaveformBuffer
import kotlinx.coroutines.flow.StateFlow

/**
 * Approved dark-studio voice recording sheet with an isolated StateFlow subscription
 * so the 18Hz scrolling waveform NEVER recomposes the sky, hills, or task list.
 */
@Composable
fun VoiceRecordingOverlay(
    visible: Boolean,
    isProcessing: Boolean,
    recordingSeconds: Int,
    waveformLevelsFlow: StateFlow<FloatArray?>,
    onCancel: () -> Unit,
    onFinish: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x850A0C12))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = { if (!isProcessing) onCancel() },
                    ),
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)) + scaleIn(
                initialScale = 0.22f,
                transformOrigin = TransformOrigin(0.88f, 0.92f),
                animationSpec = tween(290),
            ),
            exit = fadeOut(tween(150)) + scaleOut(
                targetScale = 0.22f,
                transformOrigin = TransformOrigin(0.88f, 0.92f),
                animationSpec = tween(200),
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 20.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xFF1B1F29))
                    .border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(26.dp))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = {},
                    )
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!isProcessing) {
                    RecordingView(
                        recordingSeconds = recordingSeconds,
                        waveformLevelsFlow = waveformLevelsFlow,
                        onCancel = onCancel,
                        onFinish = onFinish,
                    )
                } else {
                    ProcessingView()
                }
            }
        }
    }
}

@Composable
private fun RecordingView(
    recordingSeconds: Int,
    waveformLevelsFlow: StateFlow<FloatArray?>,
    onCancel: () -> Unit,
    onFinish: () -> Unit,
) {
    val externalLevels by waveformLevelsFlow.collectAsStateWithLifecycle()
    val infinite = rememberInfiniteTransition(label = "rec_dot")
    val dotAlpha by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 0.32f,
        animationSpec = infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse),
        label = "rec_dot_alpha",
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(Color(0xFFEF5350)),
            )
            Text(
                text = "Recording",
                color = Color(0xFFEEF1F7),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        val mm = (recordingSeconds / 60).toString().padStart(2, '0')
        val ss = (recordingSeconds % 60).toString().padStart(2, '0')
        Text(
            text = "$mm:$ss",
            color = Color(0xFF9AA2B2),
            fontSize = 13.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
        )
    }

    val levels = externalLevels ?: remember { ScrollingWaveformBuffer.baseline() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(82.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF11141A))
            .border(1.dp, Color(0x0FFFFFFF), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val count = levels.size.coerceAtLeast(1)
            val barWidth = 2.6.dp.toPx()
            val gap = if (count > 1) (size.width - barWidth * count) / (count - 1) else 0f
            val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
            val maxBarH = size.height
            val centerY = size.height / 2f

            for (i in 0 until count) {
                val lvl = levels[i].coerceIn(ScrollingWaveformBuffer.MIN_LEVEL, ScrollingWaveformBuffer.MAX_LEVEL)
                val barH = (maxBarH * lvl).coerceAtLeast(barWidth)
                val x = i * (barWidth + gap)
                val edgeFade = if (i < 8) (i + 1) / 8f else 1f
                val alpha = ((0.38f + lvl * 0.62f) * edgeFade).coerceIn(0.08f, 1f)
                drawRoundRect(
                    color = Color.White.copy(alpha = alpha),
                    topLeft = Offset(x, centerY - barH / 2f),
                    size = Size(barWidth, barH),
                    cornerRadius = corner,
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(
            onClick = onCancel,
            modifier = Modifier
                .weight(1f)
                .height(44.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0x1FFFFFFF),
                contentColor = Color(0xFFEEF1F7),
            ),
        ) {
            Text("Cancel", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Button(
            onClick = onFinish,
            modifier = Modifier
                .weight(1.25f)
                .height(44.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF1A73E8),
                contentColor = Color.White,
            ),
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Finish", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ProcessingView() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = Color.White,
                trackColor = Color(0x33FFFFFF),
                strokeWidth = 2.dp,
            )
            Text(
                text = "Interpreting…",
                color = Color(0xFFEEF1F7),
                fontSize = 16.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape),
            color = Color.White,
            trackColor = Color(0x24FFFFFF),
        )
        Text(
            text = "Groq LPU · Free tier",
            color = Color(0xFF8890A0),
            fontSize = 12.sp,
        )
    }
}
