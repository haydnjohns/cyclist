package com.todoapp.voice.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.todoapp.voice.contract.TaskItem
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private fun canMoveInGroup(
    tasks: List<TaskItem>,
    draftTaskId: String?,
    taskId: String,
    direction: Int,
): Boolean {
    val active = tasks.filter { it.id != draftTaskId && !it.completed }
    val completed = tasks.filter { it.id != draftTaskId && it.completed }
    val activeIdx = active.indexOfFirst { it.id == taskId }
    val group = if (activeIdx != -1) active else completed
    val idx = if (activeIdx != -1) activeIdx else completed.indexOfFirst { it.id == taskId }
    if (idx == -1) return false
    return (idx + direction) in group.indices
}

@Composable
fun TasksScreen(
    state: TasksUiState,
    waveformLevelsFlow: StateFlow<FloatArray?>,
    onToggleTask: (String) -> Unit,
    onToggleWhileEditing: (String, String) -> Unit,
    onStartInlineCreate: () -> Unit,
    onStartInlineEdit: (String) -> Unit,
    onCommitInlineEdit: (String, String, Boolean) -> Unit,
    onDeleteTask: (String) -> Unit,
    onSwapTaskInMemory: (String, Int) -> Boolean,
    onCommitTaskOrder: () -> Unit,
    onShortTapDeleteFab: () -> Unit,
    onHoldDeleteCompleted: () -> Unit,
    onOpenVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    onFinishVoice: () -> Unit,
    onUndo: () -> Unit,
    onDismissSnackbar: () -> Unit,
    onOpenDeleteAllDialog: () -> Unit,
    onCloseDeleteAllDialog: () -> Unit,
    onConfirmDeleteAll: () -> Unit,
    onOpenHelpDialog: () -> Unit,
    onCloseHelpDialog: () -> Unit,
    onOpenVoiceSetupDialog: () -> Unit,
    onCloseVoiceSetupDialog: () -> Unit,
    onOpenAppInfoDialog: () -> Unit,
    onCloseAppInfoDialog: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onCyclistArrivedAtFinish: () -> Unit,
) {
    val palette = state.palette
    var menuExpanded by remember { mutableStateOf(false) }

    // Keep screen awake & app active while recording audio
    val currentView = LocalView.current
    DisposableEffect(state.voiceSheetOpen) {
        val prev = currentView.keepScreenOn
        currentView.keepScreenOn = state.voiceSheetOpen
        onDispose { currentView.keepScreenOn = prev }
    }

    // Release microphone immediately if the app moves to background while recording
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentVoiceOpen by rememberUpdatedState(state.voiceSheetOpen)
    val currentProcessing by rememberUpdatedState(state.isProcessingVoice)
    val currentCancelVoice by rememberUpdatedState(onCancelVoice)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && currentVoiceOpen && !currentProcessing) {
                currentCancelVoice()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val listState = rememberLazyListState()
    var draggedTaskId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val fallbackRowHeightPx = remember(density) { with(density) { 54.dp.toPx() } }
    val haptic = LocalHapticFeedback.current
    val currentSwap by rememberUpdatedState(onSwapTaskInMemory)
    val currentCommitOrder by rememberUpdatedState(onCommitTaskOrder)
    val currentTasks by rememberUpdatedState(state.tasks)
    val currentDraftId by rememberUpdatedState(state.draftTaskId)

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val editingTask = remember(state.editingTaskId, state.tasks, state.draftTaskId) {
        state.editingTaskId?.let { id -> state.tasks.firstOrNull { it.id == id } }
    }
    val initialEditText = if (state.editingTaskId == state.draftTaskId) "" else editingTask?.title.orEmpty()
    var activeEditDraft by remember(state.editingTaskId) { mutableStateOf(initialEditText) }
    var editingRowBounds by remember(state.editingTaskId) { mutableStateOf<Rect?>(null) }
    var imeShown by remember(state.editingTaskId) { mutableStateOf(false) }
    val imeBottom = WindowInsets.ime.getBottom(density)
    val currentCommitEdit by rememberUpdatedState(onCommitInlineEdit)
    val currentToggleWhileEditing by rememberUpdatedState(onToggleWhileEditing)
    val currentEditDraft by rememberUpdatedState(activeEditDraft)
    val currentEditingId by rememberUpdatedState(state.editingTaskId)

    LaunchedEffect(imeBottom, state.editingTaskId) {
        val id = state.editingTaskId ?: return@LaunchedEffect
        if (imeBottom > 0) {
            imeShown = true
        } else if (imeShown && imeBottom == 0) {
            focusManager.clearFocus(force = true)
            currentCommitEdit(id, currentEditDraft, true)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(state.editingTaskId) {
                val activeId = state.editingTaskId ?: return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    val bounds = editingRowBounds
                    if (bounds != null && !bounds.contains(down.position)) {
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        currentCommitEdit(activeId, currentEditDraft, true)
                    }
                }
            },
    ) {
        SkyBackdropCanvas(palette = palette, modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Cyclist",
                        color = palette.textPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.5).sp,
                    )
                    val subtitle = if (state.doneCount > 0) {
                        "${state.activeCount} active · ${state.doneCount} done"
                    } else {
                        "${state.activeCount} task${if (state.activeCount == 1) "" else "s"}"
                    }
                    Text(text = subtitle, color = palette.textSecondary, fontSize = 13.sp)
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            tint = palette.textPrimary,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(palette.surfaceElevated),
                    ) {
                        DropdownMenuItem(
                            text = { Text("How to use", color = palette.textPrimary) },
                            leadingIcon = { Icon(AppIcons.HelpOutline, null, tint = palette.textPrimary) },
                            onClick = {
                                menuExpanded = false
                                onOpenHelpDialog()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Voice setup", color = palette.textPrimary) },
                            leadingIcon = { Icon(AppIcons.Tune, null, tint = palette.textPrimary) },
                            onClick = {
                                menuExpanded = false
                                onOpenVoiceSetupDialog()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete all tasks", color = Color(0xFFE5534B)) },
                            leadingIcon = { Icon(AppIcons.DeleteOutline, null, tint = Color(0xFFE5534B)) },
                            onClick = {
                                menuExpanded = false
                                onOpenDeleteAllDialog()
                            },
                        )
                        HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                        DropdownMenuItem(
                            text = { Text("App info", color = palette.textPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Info, null, tint = palette.textPrimary) },
                            onClick = {
                                menuExpanded = false
                                onOpenAppInfoDialog()
                            },
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                if (state.tasks.isNotEmpty()) {
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = draggedTaskId == null,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.0f to Color.Black,
                                        0.74f to Color.Black,
                                        0.92f to Color.Transparent,
                                        1.0f to Color.Transparent,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 216.dp),
                    ) {
                        items(
                            items = state.tasks,
                            key = { it.id },
                        ) { task ->
                            val isDragged = draggedTaskId == task.id
                            val isEditingThis = state.editingTaskId == task.id
                            val itemModifier = if (isDragged) {
                                Modifier
                                    .zIndex(10f)
                                    .graphicsLayer {
                                        translationY = dragOffsetY
                                        scaleX = 1.015f
                                        scaleY = 1.015f
                                        shadowElevation = 12f
                                    }
                            } else {
                                Modifier.animateItem(
                                    placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                )
                            }

                            TaskRowItem(
                                task = task,
                                palette = palette,
                                isEditing = isEditingThis,
                                isNewDraft = state.draftTaskId == task.id,
                                isDragged = isDragged,
                                anyDragging = draggedTaskId != null,
                                badgeLabel = state.highlights[task.id],
                                onToggle = {
                                    if (isEditingThis) {
                                        focusManager.clearFocus(force = true)
                                        keyboardController?.hide()
                                        currentToggleWhileEditing(task.id, currentEditDraft)
                                    } else {
                                        onToggleTask(task.id)
                                    }
                                },
                                onStartEdit = { onStartInlineEdit(task.id) },
                                onEditValueChange = { updated ->
                                    if (currentEditingId == task.id) {
                                        activeEditDraft = updated
                                    }
                                },
                                onEditingBoundsChanged = { rect ->
                                    if (isEditingThis) editingRowBounds = rect
                                },
                                onCommitEdit = { text, save ->
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    currentCommitEdit(task.id, text, save)
                                },
                                onDelete = { onDeleteTask(task.id) },
                                onDragStart = {
                                    draggedTaskId = task.id
                                    dragOffsetY = 0f
                                },
                                onDragDelta = { deltaY ->
                                    val itemHeight = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.key == task.id }
                                        ?.size
                                        ?.toFloat()
                                        ?: fallbackRowHeightPx
                                    val threshold = itemHeight * 0.50f
                                    val maxWall = itemHeight * 0.12f

                                    val nextOffset = dragOffsetY + deltaY
                                    val canDown = canMoveInGroup(currentTasks, currentDraftId, task.id, +1)
                                    val canUp = canMoveInGroup(currentTasks, currentDraftId, task.id, -1)

                                    dragOffsetY = when {
                                        nextOffset > 0f && !canDown -> nextOffset.coerceAtMost(maxWall)
                                        nextOffset < 0f && !canUp -> nextOffset.coerceAtLeast(-maxWall)
                                        else -> nextOffset
                                    }

                                    while (dragOffsetY > threshold) {
                                        if (canMoveInGroup(currentTasks, currentDraftId, task.id, +1) &&
                                            currentSwap(task.id, 1)
                                        ) {
                                            dragOffsetY -= itemHeight
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        } else {
                                            dragOffsetY = dragOffsetY.coerceAtMost(maxWall)
                                            break
                                        }
                                    }
                                    while (dragOffsetY < -threshold) {
                                        if (canMoveInGroup(currentTasks, currentDraftId, task.id, -1) &&
                                            currentSwap(task.id, -1)
                                        ) {
                                            dragOffsetY += itemHeight
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        } else {
                                            dragOffsetY = dragOffsetY.coerceAtLeast(-maxWall)
                                            break
                                        }
                                    }
                                },
                                onDragEnd = {
                                    draggedTaskId = null
                                    dragOffsetY = 0f
                                    currentCommitOrder()
                                },
                                modifier = itemModifier,
                            )
                        }
                    }
                }
            }
        }

        // Centered empty / all-complete state with inline mic icon + underlined clickable undo
        AnimatedVisibility(
            visible = state.tasks.isEmpty(),
            enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.94f),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.94f),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 28.dp)
                .padding(bottom = 84.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(palette.surfaceElevated)
                        .border(1.dp, palette.outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = palette.textPrimary,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text(
                    text = if (state.isCelebrating) "All tasks complete" else "No tasks",
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                val inlineContent = mapOf(
                    "mic" to InlineTextContent(
                        Placeholder(16.sp, 16.sp, PlaceholderVerticalAlign.Center),
                    ) {
                        Icon(
                            imageVector = AppIcons.Mic,
                            contentDescription = "mic",
                            tint = palette.textSecondary,
                            modifier = Modifier.fillMaxSize(),
                        )
                    },
                )
                val helperText = buildAnnotatedString {
                    append("Tap + or ")
                    appendInlineContent("mic", "[mic]")
                    append(if (state.isCelebrating) " to add more" else " to add one")
                    if (state.canUndo) {
                        append(", or ")
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = "undo",
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = palette.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        textDecoration = TextDecoration.Underline,
                                    ),
                                ),
                                linkInteractionListener = { onUndo() },
                            ),
                        ) {
                            append("undo")
                        }
                    }
                }
                Text(
                    text = helperText,
                    inlineContent = inlineContent,
                    color = palette.textSecondary,
                    fontSize = 13.5.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }

        TinyWingsHillsAndCyclistCanvas(
            palette = palette,
            targetProgress = state.progressRatio,
            isCelebrating = state.isCelebrating,
            onArriveAtFinish = onCyclistArrivedAtFinish,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(224.dp),
        )

        SwipeableUndoSnackbar(
            snackbar = state.snackbar,
            palette = palette,
            onUndo = onUndo,
            onDismiss = onDismissSnackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 14.dp, bottom = 180.dp),
        )

        BottomActionDock(
            onShortTapDelete = onShortTapDeleteFab,
            onHoldDeleteCompleted = onHoldDeleteCompleted,
            onAddTask = onStartInlineCreate,
            onStartVoice = onOpenVoice,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 22.dp),
        )

        VoiceRecordingOverlay(
            visible = state.voiceSheetOpen,
            isProcessing = state.isProcessingVoice,
            recordingSeconds = state.recordingSeconds,
            waveformLevelsFlow = waveformLevelsFlow,
            onCancel = onCancelVoice,
            onFinish = onFinishVoice,
        )

        if (state.showDeleteAllDialog) {
            DeleteAllDialog(
                palette = palette,
                count = state.tasks.count { it.id != state.draftTaskId },
                onConfirm = onConfirmDeleteAll,
                onDismiss = onCloseDeleteAllDialog,
            )
        }
        if (state.showHelpDialog) {
            HelpDialog(palette = palette, onDismiss = onCloseHelpDialog)
        }
        if (state.showVoiceSetupDialog) {
            VoiceSetupDialog(
                palette = palette,
                currentKey = state.apiKey,
                onSave = onSaveApiKey,
                onClearKey = { onSaveApiKey("") },
                onDismiss = onCloseVoiceSetupDialog,
            )
        }
        if (state.showAppInfoDialog) {
            AppInfoDialog(
                palette = palette,
                appSizeLabel = state.appSizeLabel,
                totalTasksCompleted = state.totalTasksCompleted,
                onDismiss = onCloseAppInfoDialog,
            )
        }
    }
}

@Composable
private fun BottomActionDock(
    onShortTapDelete: () -> Unit,
    onHoldDeleteCompleted: () -> Unit,
    onAddTask: () -> Unit,
    onStartVoice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val holdProgress = remember { Animatable(0f) }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(Color(0xFFD94B43))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            var completedHold = false
                            val job = scope.launch {
                                holdProgress.snapTo(0f)
                                holdProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(
                                        durationMillis = TasksViewModel.HOLD_DURATION_MS.toInt(),
                                        easing = LinearEasing,
                                    ),
                                )
                                completedHold = true
                                holdProgress.snapTo(0f)
                                onHoldDeleteCompleted()
                            }
                            val released = tryAwaitRelease()
                            job.cancel()
                            if (released && !completedHold) {
                                scope.launch { holdProgress.snapTo(0f) }
                                onShortTapDelete()
                            } else if (!completedHold) {
                                scope.launch { holdProgress.snapTo(0f) }
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            if (holdProgress.value > 0.01f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = Color.White.copy(alpha = 0.92f),
                        startAngle = -90f,
                        sweepAngle = 360f * holdProgress.value,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Hold to delete completed tasks",
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(onClick = onAddTask),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add task",
                    tint = Color(0xFF16181E),
                    modifier = Modifier.size(25.dp),
                )
            }

            Box(
                modifier = Modifier
                    .size(56.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xFF1A73E8))
                    .clickable(onClick = onStartVoice),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AppIcons.Mic,
                    contentDescription = "Start voice recording",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
