package com.todoapp.voice.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.todoapp.voice.contract.TaskItem
import kotlin.math.abs

@Composable
fun TaskRowItem(
    task: TaskItem,
    palette: SkyPalette,
    isEditing: Boolean,
    isNewDraft: Boolean,
    isDragged: Boolean,
    anyDragging: Boolean,
    badgeLabel: String?,
    onToggle: () -> Unit,
    onStartEdit: () -> Unit,
    onEditValueChange: (String) -> Unit,
    onEditingBoundsChanged: (Rect) -> Unit,
    onCommitEdit: (String, Boolean) -> Unit,
    onDelete: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.StartToEnd || value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
                true
            } else {
                false
            }
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.34f },
    )

    val currentDragStart by rememberUpdatedState(onDragStart)
    val currentDragDelta by rememberUpdatedState(onDragDelta)
    val currentDragEnd by rememberUpdatedState(onDragEnd)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                if (isEditing) onEditingBoundsChanged(coords.boundsInRoot())
            },
    ) {
        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = !isEditing && !anyDragging,
            enableDismissFromEndToStart = !isEditing && !anyDragging,
            backgroundContent = {
                val offsetPx = try {
                    dismissState.requireOffset()
                } catch (_: Exception) {
                    0f
                }
                val reveal = abs(offsetPx)
                val iconRevealPx = with(LocalDensity.current) { 26.dp.toPx() }
                val iconAlpha = ((reveal - iconRevealPx) / iconRevealPx).coerceIn(0f, 1f)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 2.dp),
                ) {
                    if (reveal > 1f) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val r = 12.dp.toPx()
                            val left = if (offsetPx > 0f) 0f else (size.width + offsetPx).coerceAtLeast(0f)
                            val width = reveal.coerceAtMost(size.width)
                            drawRoundRect(
                                color = Color(0xD9DC3F37),
                                topLeft = Offset(left, 0f),
                                size = Size(width, size.height),
                                cornerRadius = CornerRadius(r, r),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp),
                            contentAlignment = if (offsetPx > 0f) Alignment.CenterStart else Alignment.CenterEnd,
                        ) {
                            Icon(
                                imageVector = AppIcons.DeleteOutline,
                                contentDescription = "Delete",
                                tint = Color.White.copy(alpha = iconAlpha),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            },
        ) {
            val strikeProgress by animateFloatAsState(
                targetValue = if (task.completed) 1f else 0f,
                animationSpec = tween(durationMillis = 280),
                label = "strike",
            )
            val textColor by animateColorAsState(
                targetValue = if (task.completed) palette.textMuted else palette.textPrimary,
                animationSpec = tween(durationMillis = 280),
                label = "text_fade",
            )
            val checkFill by animateColorAsState(
                targetValue = if (task.completed) palette.checkDoneBg else Color.Transparent,
                animationSpec = tween(durationMillis = 200),
                label = "check_fill",
            )
            val rowBg = when {
                isDragged -> palette.surfaceElevated.copy(alpha = 0.92f)
                badgeLabel != null -> palette.primarySoft
                else -> Color.Transparent
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(rowBg)
                    .clickable(enabled = !isEditing && !anyDragging, onClick = onStartEdit)
                    .padding(start = 4.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Circular checkbox — works normally AND while selected for typing
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !anyDragging, onClick = onToggle),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(checkFill)
                            .border(
                                width = 1.8.dp,
                                color = if (task.completed) palette.checkDoneBg else palette.textSecondary,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (task.completed) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = palette.checkDoneFg,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                ) {
                    if (isEditing) {
                        InlineTaskEditor(
                            taskId = task.id,
                            initialText = if (isNewDraft) "" else task.title,
                            placeholder = if (isNewDraft) "New task" else "Rename task",
                            textColor = palette.textPrimary,
                            placeholderColor = palette.textMuted,
                            cursorColor = palette.primary,
                            onValueChange = onEditValueChange,
                            onCommit = onCommitEdit,
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = task.title,
                                color = textColor,
                                fontSize = 15.5.sp,
                                lineHeight = 20.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .drawWithContent {
                                        drawContent()
                                        if (strikeProgress > 0.01f) {
                                            val y = size.height * 0.52f
                                            drawLine(
                                                color = textColor,
                                                start = Offset(0f, y),
                                                end = Offset(size.width * strikeProgress, y),
                                                strokeWidth = 1.5.dp.toPx(),
                                                cap = StrokeCap.Round,
                                            )
                                        }
                                    },
                            )
                            if (badgeLabel != null) {
                                Text(
                                    text = badgeLabel,
                                    color = palette.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(palette.primarySoft)
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                // Instant 1:1 drag handle
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .pointerInput(task.id, isEditing) {
                            if (isEditing) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                currentDragStart()
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: break
                                        if (!change.pressed) {
                                            change.consume()
                                            break
                                        }
                                        val dy = change.positionChange().y
                                        change.consume()
                                        if (dy != 0f) {
                                            currentDragDelta(dy)
                                        }
                                    }
                                } finally {
                                    currentDragEnd()
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AppIcons.DragIndicator,
                        contentDescription = "Reorder ${task.title}",
                        tint = if (isDragged) palette.textPrimary else palette.textMuted.copy(alpha = 0.65f),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        if (!isDragged) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 48.dp, end = 12.dp),
                thickness = 0.5.dp,
                color = palette.divider,
            )
        }
    }
}

@Composable
private fun InlineTaskEditor(
    taskId: String,
    initialText: String,
    placeholder: String,
    textColor: Color,
    placeholderColor: Color,
    cursorColor: Color,
    onValueChange: (String) -> Unit,
    onCommit: (String, Boolean) -> Unit,
) {
    var fieldValue by remember(taskId) {
        mutableStateOf(
            TextFieldValue(
                text = initialText,
                selection = TextRange(initialText.length),
            ),
        )
    }
    var committed by remember(taskId) { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(taskId) {
        try {
            focusRequester.requestFocus()
            keyboardController?.show()
        } catch (_: Exception) {
        }
    }

    Box(contentAlignment = Alignment.CenterStart) {
        if (fieldValue.text.isEmpty()) {
            Text(text = placeholder, color = placeholderColor, fontSize = 15.5.sp)
        }
        BasicTextField(
            value = fieldValue,
            onValueChange = { next ->
                if (next.text.length <= 120) {
                    fieldValue = next
                    onValueChange(next.text)
                }
            },
            singleLine = true,
            textStyle = TextStyle(color = textColor, fontSize = 15.5.sp),
            cursorBrush = SolidColor(cursorColor),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (!committed) {
                        committed = true
                        onCommit(fieldValue.text, true)
                    }
                },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
        )
    }
}
