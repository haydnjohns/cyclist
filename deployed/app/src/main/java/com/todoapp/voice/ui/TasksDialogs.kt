package com.todoapp.voice.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

private const val GROQ_KEYS_URL = "https://console.groq.com/keys"

@Composable
fun DeleteAllDialog(
    palette: SkyPalette,
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text("Delete all tasks?", color = palette.textPrimary) },
        text = {
            Text(
                "This will remove all $count task${if (count == 1) "" else "s"}. You can undo right after.",
                color = palette.textSecondary,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD94B43), contentColor = Color.White),
            ) {
                Text("Delete all")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.textSecondary)
            }
        },
    )
}

@Composable
fun HelpDialog(
    palette: SkyPalette,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text("How to use", color = palette.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Cyclist is a calm, voice-first to-do list. Speak naturally to manage your day, and watch your rider climb the hills as you tick tasks off.",
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )

                HorizontalDivider(color = palette.divider, thickness = 0.5.dp)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HelpIconRow(
                        badgeColor = Color(0xFF1A73E8),
                        icon = AppIcons.Mic,
                        iconTint = Color.White,
                        text = "Speak to manage tasks",
                        palette = palette,
                    )
                    HelpIconRow(
                        badgeColor = Color.White,
                        icon = Icons.Rounded.Add,
                        iconTint = Color(0xFF16181E),
                        text = "Add a task in place",
                        palette = palette,
                    )
                    HelpIconRow(
                        badgeColor = Color(0xFFD94B43),
                        icon = Icons.Rounded.Close,
                        iconTint = Color.White,
                        text = "Hold to clear completed",
                        palette = palette,
                    )
                    HelpSymbolRow("○", "Tap to tick off", palette)
                    HelpSymbolRow("Aa", "Tap text to rename", palette)
                    HelpSymbolRow("↔", "Swipe row to delete", palette)
                    HelpSymbolRow("⋮⋮", "Drag to reorder", palette)
                }

                HorizontalDivider(color = palette.divider, thickness = 0.5.dp)

                Text(
                    text = "Try saying",
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExamplePhrase("Buy oat milk and call Sam — wait no, soy milk", palette)
                    ExamplePhrase("Tick off going to the gym and rename dentist to 3pm", palette)
                    ExamplePhrase("Add groceries, laundry, and fill the car — actually make it two loads of laundry", palette)
                    ExamplePhrase("Clear everything I've finished", palette)
                }

                Text(
                    text = "Voice uses your own free key — set it up anytime in ⋮ → Voice setup.",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A73E8), contentColor = Color.White),
            ) {
                Text("Got it")
            }
        },
    )
}

@Composable
private fun HelpIconRow(
    badgeColor: Color,
    icon: ImageVector,
    iconTint: Color,
    text: String,
    palette: SkyPalette,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(badgeColor)
                .border(0.5.dp, Color(0x22000000), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(text = text, color = palette.textSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun HelpSymbolRow(symbol: String, text: String, palette: SkyPalette) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = symbol,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Text(text = text, color = palette.textSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun ExamplePhrase(phrase: String, palette: SkyPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x14000000))
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(
            text = "“$phrase”",
            color = palette.textPrimary,
            fontSize = 12.5.sp,
            fontStyle = FontStyle.Italic,
            lineHeight = 17.sp,
        )
    }
}

@Composable
fun AppInfoDialog(
    palette: SkyPalette,
    appSizeLabel: String,
    totalTasksCompleted: Int,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = {
            Text("Cyclist", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoLine("Version", "1.0.0", palette)
                InfoLine("Published", "27 Dec 2026", palette)
                InfoLine("App size", appSizeLabel, palette)
                InfoLine("Tasks completed", totalTasksCompleted.toString(), palette)
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A73E8), contentColor = Color.White),
            ) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun InfoLine(label: String, value: String, palette: SkyPalette) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = palette.textSecondary, fontSize = 13.5.sp)
        Text(value, color = palette.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun VoiceSetupDialog(
    palette: SkyPalette,
    currentKey: String,
    onSave: (String) -> Unit,
    onClearKey: () -> Unit,
    onDismiss: () -> Unit,
) {
    var keyDraft by remember(currentKey) { mutableStateOf(currentKey) }
    val active = currentKey.isNotBlank()
    val uriHandler = LocalUriHandler.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text("Voice setup", color = palette.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (active) "Voice is ready" else "Set up your free voice key",
                    color = palette.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text("1.", color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = buildAnnotatedString {
                                append("Open ")
                                withStyle(
                                    SpanStyle(
                                        color = palette.primary,
                                        fontWeight = FontWeight.Medium,
                                        textDecoration = TextDecoration.Underline,
                                    ),
                                ) {
                                    append("console.groq.com/keys")
                                }
                                append(" and sign in (free, no card needed).")
                            },
                            color = palette.textSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.clickable {
                                runCatching { uriHandler.openUri(GROQ_KEYS_URL) }
                            },
                        )
                    }
                    SetupStep("2.", "Tap Create API Key and give it any name, like Cyclist.", palette)
                    SetupStep("3.", "Tap Copy — your key starts with gsk_.", palette)
                    SetupStep("4.", "Paste it below and tap Save.", palette)
                }

                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    label = { Text("API key") },
                    placeholder = { Text("gsk_...") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = palette.primary,
                        unfocusedBorderColor = palette.outline,
                        focusedLabelColor = palette.primary,
                        unfocusedLabelColor = palette.textSecondary,
                        cursorColor = palette.primary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Stored only on your phone and used solely for your voice recordings.",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(keyDraft) },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A73E8), contentColor = Color.White),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (active || keyDraft.isNotBlank()) {
                    TextButton(onClick = onClearKey) {
                        Text("Clear", color = palette.textSecondary)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        },
    )
}

@Composable
private fun SetupStep(number: String, text: String, palette: SkyPalette) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(number, color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        Text(text, color = palette.textSecondary, fontSize = 12.5.sp, lineHeight = 17.sp)
    }
}

@Composable
fun SwipeableUndoSnackbar(
    snackbar: SnackbarState?,
    palette: SkyPalette,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragOffsetX by remember(snackbar) { mutableFloatStateOf(0f) }

    AnimatedVisibility(
        visible = snackbar != null,
        enter = fadeIn(tween(130)) + slideInVertically(tween(180)) { it / 2 },
        exit = fadeOut(tween(120)) + slideOutVertically(tween(150)) { it / 2 },
        modifier = modifier,
    ) {
        if (snackbar != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
                    .alpha((1f - abs(dragOffsetX) / 360f).coerceIn(0.2f, 1f))
                    .shadow(10.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.snackbarBg)
                    .pointerInput(snackbar) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (abs(dragOffsetX) >= 130f) {
                                    onDismiss()
                                } else {
                                    dragOffsetX = 0f
                                }
                            },
                            onDragCancel = { dragOffsetX = 0f },
                            onHorizontalDrag = { _, delta -> dragOffsetX += delta },
                        )
                    }
                    .padding(start = 16.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = snackbar.message,
                    color = palette.snackbarFg,
                    fontSize = 13.5.sp,
                    modifier = Modifier.weight(1f),
                )
                if (snackbar.allowUndo) {
                    TextButton(onClick = onUndo) {
                        Text(
                            text = "Undo",
                            color = palette.snackbarAction,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
