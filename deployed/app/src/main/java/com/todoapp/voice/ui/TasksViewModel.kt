package com.todoapp.voice.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todoapp.voice.ai.GroqAudioTaskInterpreter
import com.todoapp.voice.contract.TaskItem
import com.todoapp.voice.contract.TaskOperation
import com.todoapp.voice.data.TaskRepository
import com.todoapp.voice.data.VoiceSettingsStore
import com.todoapp.voice.voice.AudioClipRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Immutable
data class SnackbarState(
    val message: String,
    val allowUndo: Boolean,
)

@Immutable
data class TasksUiState(
    val tasks: List<TaskItem> = emptyList(),
    val draftTaskId: String? = null,
    val editingTaskId: String? = null,
    val palette: SkyPalette = SkyPaletteEngine.samplePaletteAtHour(SkyPaletteEngine.currentLocalHour()),
    val progressRatio: Float = 0f,
    val isCelebrating: Boolean = false,
    val celebrationPending: Boolean = false,
    val canUndo: Boolean = false,
    val snackbar: SnackbarState? = null,
    val highlights: Map<String, String> = emptyMap(),
    val voiceSheetOpen: Boolean = false,
    val isProcessingVoice: Boolean = false,
    val recordingSeconds: Int = 0,
    val showDeleteAllDialog: Boolean = false,
    val showHelpDialog: Boolean = false,
    val showAppInfoDialog: Boolean = false,
    val apiKey: String = "",
    val showVoiceSetupDialog: Boolean = false,
    val totalTasksCompleted: Int = 0,
    val appSizeLabel: String = "2.2 MB",
) {
    val activeCount: Int get() = tasks.count { it.id != draftTaskId && !it.completed }
    val doneCount: Int get() = tasks.count { it.id != draftTaskId && it.completed }
    val isVoiceConfigured: Boolean get() = apiKey.isNotBlank()
}

class TasksViewModel(
    private val repository: TaskRepository,
    private val settingsStore: VoiceSettingsStore,
    private val audioRecorderFactory: () -> AudioClipRecorder,
    private val groqInterpreterFactory: () -> GroqAudioTaskInterpreter,
    private val appSizeProvider: (() -> String)? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TasksUiState())
    val uiState: StateFlow<TasksUiState> = _uiState.asStateFlow()

    private val _waveformLevels = MutableStateFlow<FloatArray?>(null)
    val waveformLevels: StateFlow<FloatArray?> = _waveformLevels.asStateFlow()

    // Lazy voice/HTTP allocation keeps cold launch fast and touches zero audio classes until Mic tap
    private var audioRecorderInstance: AudioClipRecorder? = null
    private var groqInterpreterInstance: GroqAudioTaskInterpreter? = null
    private var waveformMirrorJob: Job? = null

    private var settleJob: Job? = null
    private var snackbarJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var highlightClearJob: Job? = null
    private var isDraggingOrder: Boolean = false

    companion object {
        const val BATCH_SETTLE_DELAY_MS = 500L
        const val HOLD_DURATION_MS = 550L
        const val NOTICE_DURATION_MS = 1800L
        const val UNDO_DURATION_MS = 3600L
        const val MAX_RECORDING_SECONDS = 180
    }

    init {
        // Load SharedPreferences and installed app size off the main thread during cold start
        viewModelScope.launch {
            val (savedKey, savedCount, sizeLabel) = withContext(Dispatchers.IO) {
                Triple(
                    settingsStore.getApiKey(),
                    settingsStore.getCompletedCount(),
                    appSizeProvider?.invoke() ?: "2.2 MB",
                )
            }
            _uiState.update {
                it.copy(
                    apiKey = savedKey,
                    totalTasksCompleted = savedCount,
                    appSizeLabel = sizeLabel,
                )
            }
        }

        viewModelScope.launch {
            repository.tasks.collect { list ->
                if (isDraggingOrder) return@collect
                _uiState.update { state ->
                    val preservedDraft = state.draftTaskId?.let { draftId ->
                        state.tasks.firstOrNull { it.id == draftId }
                    }
                    val merged = if (preservedDraft != null) listOf(preservedDraft) + list else list
                    val real = merged.filter { it.id != state.draftTaskId }
                    val ratio = if (real.isEmpty()) {
                        if (state.isCelebrating) 1f else 0f
                    } else {
                        real.count { it.completed }.toFloat() / real.size.toFloat()
                    }
                    state.copy(
                        tasks = merged,
                        progressRatio = if (state.celebrationPending) 1f else ratio,
                        canUndo = repository.hasUndoSnapshot(),
                    )
                }
            }
        }

        // Refresh continuous 24-hour sky & sun/moon every 60s
        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                _uiState.update {
                    it.copy(palette = SkyPaletteEngine.samplePaletteAtHour(SkyPaletteEngine.currentLocalHour()))
                }
            }
        }
    }

    private fun getOrCreateRecorder(): AudioClipRecorder {
        audioRecorderInstance?.let { return it }
        return audioRecorderFactory().also { rec ->
            audioRecorderInstance = rec
            waveformMirrorJob = viewModelScope.launch {
                rec.waveformLevels.collect { levels ->
                    _waveformLevels.value = levels
                }
            }
        }
    }

    private fun getOrCreateGroq(): GroqAudioTaskInterpreter =
        groqInterpreterInstance ?: groqInterpreterFactory().also { groqInterpreterInstance = it }

    private fun recordCompletedDelta(delta: Int) {
        if (delta == 0) return
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) { settingsStore.adjustCompletedCount(delta) }
            _uiState.update { it.copy(totalTasksCompleted = updated) }
        }
    }

    // --- Task Check / Synchronized 500ms Settle Delay ---

    fun toggleTaskCompleted(taskId: String) {
        if (_uiState.value.editingTaskId == taskId || _uiState.value.draftTaskId == taskId) return
        val existing = _uiState.value.tasks.firstOrNull { it.id == taskId } ?: return
        val delta = if (existing.completed) -1 else 1
        _uiState.update { state ->
            val updated = state.tasks.map {
                if (it.id == taskId) it.copy(completed = !it.completed) else it
            }
            state.copy(tasks = updated, celebrationPending = false)
        }
        recordCompletedDelta(delta)
        scheduleOrderSettle()
    }

    fun toggleTaskWhileEditing(taskId: String, currentEditText: String) {
        val state = _uiState.value
        val trimmed = currentEditText.trim()
        val isDraft = taskId == state.draftTaskId

        if (isDraft) {
            if (trimmed.isEmpty()) {
                _uiState.update {
                    it.copy(
                        tasks = it.tasks.filter { t -> t.id != taskId },
                        draftTaskId = null,
                        editingTaskId = null,
                    )
                }
                return
            }
            val realId = "t_${UUID.randomUUID().toString().take(8)}"
            val newItem = TaskItem(id = realId, title = trimmed, completed = true, sortOrder = 0)
            val next = listOf(newItem) + state.tasks.filter { it.id != taskId }
            _uiState.update {
                it.copy(
                    tasks = next,
                    draftTaskId = null,
                    editingTaskId = null,
                    isCelebrating = false,
                    celebrationPending = false,
                )
            }
            viewModelScope.launch { repository.replaceTasks(next, recordUndo = false) }
            recordCompletedDelta(1)
            scheduleOrderSettle()
            return
        }

        val existing = state.tasks.firstOrNull { it.id == taskId } ?: return
        if (trimmed.isEmpty()) {
            commitInlineEdit(taskId, "", shouldSave = true)
            return
        }
        val delta = if (existing.completed) -1 else 1
        val next = state.tasks.map {
            if (it.id == taskId) it.copy(title = trimmed, completed = !existing.completed) else it
        }
        _uiState.update {
            it.copy(
                tasks = next,
                editingTaskId = null,
                celebrationPending = false,
            )
        }
        viewModelScope.launch { repository.replaceTasks(next.filter { it.id != state.draftTaskId }, recordUndo = false) }
        recordCompletedDelta(delta)
        scheduleOrderSettle()
    }

    private fun scheduleOrderSettle() {
        settleJob?.cancel()
        settleJob = viewModelScope.launch {
            delay(BATCH_SETTLE_DELAY_MS)
            settleCompletedOrder()
        }
    }

    private suspend fun settleCompletedOrder() {
        val state = _uiState.value
        if (state.editingTaskId != null || state.draftTaskId != null || state.celebrationPending) return

        val real = state.tasks
        val done = real.count { it.completed }
        if (real.isNotEmpty() && done == real.size) {
            _uiState.update { it.copy(progressRatio = 1f, celebrationPending = true) }
            return
        }

        val sorted = (real.filter { !it.completed } + real.filter { it.completed })
            .mapIndexed { idx, item -> item.copy(sortOrder = idx) }
        val ratio = if (sorted.isEmpty()) 0f else sorted.count { it.completed }.toFloat() / sorted.size.toFloat()

        _uiState.update { it.copy(tasks = sorted, progressRatio = ratio) }
        repository.replaceTasks(sorted, recordUndo = false)
    }

    fun onCyclistArrivedAtFinish() {
        val state = _uiState.value
        if (!state.celebrationPending) return
        viewModelScope.launch {
            val snapshot = state.tasks.filter { it.id != state.draftTaskId }
            repository.replaceTasks(snapshot, recordUndo = false)
            repository.replaceTasks(emptyList(), recordUndo = true)
            dismissSnackbar()
            _uiState.update {
                it.copy(
                    tasks = emptyList(),
                    highlights = emptyMap(),
                    isCelebrating = true,
                    celebrationPending = false,
                    progressRatio = 1f,
                    canUndo = true,
                )
            }
        }
    }

    // --- Inline Create & Rename (blank deletes task) ---

    fun startInlineCreate() {
        settleJob?.cancel()
        val state = _uiState.value
        if (state.draftTaskId != null) return
        val draftId = "draft_${UUID.randomUUID().toString().take(8)}"
        val draft = TaskItem(id = draftId, title = "", completed = false, sortOrder = -1)
        _uiState.update {
            it.copy(
                tasks = listOf(draft) + it.tasks,
                draftTaskId = draftId,
                editingTaskId = draftId,
                isCelebrating = false,
                celebrationPending = false,
            )
        }
    }

    fun startInlineEdit(taskId: String) {
        settleJob?.cancel()
        _uiState.update { it.copy(editingTaskId = taskId) }
    }

    fun commitInlineEdit(taskId: String, rawText: String, shouldSave: Boolean) {
        val state = _uiState.value
        if (state.editingTaskId != taskId && state.draftTaskId != taskId) return

        val isDraft = taskId == state.draftTaskId
        val trimmed = rawText.trim()

        if (isDraft) {
            if (shouldSave && trimmed.isNotEmpty()) {
                val realId = "t_${UUID.randomUUID().toString().take(8)}"
                val newItem = TaskItem(id = realId, title = trimmed, completed = false, sortOrder = 0)
                val next = listOf(newItem) + state.tasks.filter { it.id != taskId }
                val ratio = next.count { it.completed }.toFloat() / next.size.coerceAtLeast(1).toFloat()
                _uiState.update {
                    it.copy(
                        tasks = next,
                        draftTaskId = null,
                        editingTaskId = null,
                        isCelebrating = false,
                        progressRatio = ratio,
                    )
                }
                viewModelScope.launch { repository.replaceTasks(next, recordUndo = false) }
            } else {
                _uiState.update {
                    it.copy(
                        tasks = state.tasks.filter { t -> t.id != taskId },
                        draftTaskId = null,
                        editingTaskId = null,
                    )
                }
            }
            return
        }

        val existing = state.tasks.firstOrNull { it.id == taskId }
        if (existing == null) {
            _uiState.update { it.copy(editingTaskId = null) }
            return
        }

        if (shouldSave && trimmed.isEmpty()) {
            val remaining = state.tasks.filter { it.id != taskId && it.id != state.draftTaskId }
            val allDone = remaining.isNotEmpty() && remaining.all { it.completed }
            _uiState.update {
                it.copy(
                    tasks = remaining,
                    editingTaskId = null,
                    progressRatio = if (allDone) 1f else if (remaining.isEmpty()) 0f else remaining.count { t -> t.completed }.toFloat() / remaining.size.toFloat(),
                    celebrationPending = allDone,
                )
            }
            viewModelScope.launch {
                repository.replaceTasks(remaining, recordUndo = true)
                _uiState.update { it.copy(canUndo = repository.hasUndoSnapshot()) }
                if (!allDone) {
                    showSnackbar("Deleted \"${existing.title}\"", allowUndo = true)
                }
            }
            return
        }

        if (shouldSave && trimmed != existing.title) {
            val next = state.tasks.map {
                if (it.id == taskId) it.copy(title = trimmed) else it
            }
            _uiState.update { it.copy(tasks = next, editingTaskId = null) }
            viewModelScope.launch { repository.replaceTasks(next.filter { it.id != state.draftTaskId }, recordUndo = false) }
        } else {
            _uiState.update { it.copy(editingTaskId = null) }
        }
    }

    // --- Swipe Delete, Hold-X Delete Completed, Delete All, Reset ---

    fun deleteTask(taskId: String) {
        settleJob?.cancel()
        val state = _uiState.value
        val target = state.tasks.firstOrNull { it.id == taskId } ?: return
        val remaining = state.tasks.filter { it.id != taskId && it.id != state.draftTaskId }
        viewModelScope.launch {
            repository.replaceTasks(remaining, recordUndo = true)
            val allDone = remaining.isNotEmpty() && remaining.all { it.completed }
            if (allDone) {
                _uiState.update { it.copy(progressRatio = 1f, celebrationPending = true, canUndo = true) }
            } else {
                val ratio = if (remaining.isEmpty()) 0f else remaining.count { it.completed }.toFloat() / remaining.size.toFloat()
                _uiState.update { it.copy(progressRatio = ratio, canUndo = true) }
                showSnackbar("Deleted \"${target.title}\"", allowUndo = true)
            }
        }
    }

    fun onShortTapDeleteFab() {
        val count = _uiState.value.doneCount
        showSnackbar(
            if (count > 0) "Hold × to delete completed" else "No completed tasks",
            allowUndo = false,
        )
    }

    fun deleteCompletedImmediately() {
        settleJob?.cancel()
        val state = _uiState.value
        val count = state.doneCount
        if (count == 0) {
            showSnackbar("No completed tasks", allowUndo = false)
            return
        }
        val remaining = state.tasks.filter { it.id != state.draftTaskId && !it.completed }
        viewModelScope.launch {
            repository.replaceTasks(remaining, recordUndo = true)
            _uiState.update {
                it.copy(
                    isCelebrating = remaining.isEmpty(),
                    progressRatio = if (remaining.isEmpty()) 1f else 0f,
                    canUndo = true,
                )
            }
            if (remaining.isNotEmpty()) {
                showSnackbar("Deleted $count completed", allowUndo = true)
            }
        }
    }

    fun openDeleteAllDialog() = _uiState.update { it.copy(showDeleteAllDialog = true) }
    fun closeDeleteAllDialog() = _uiState.update { it.copy(showDeleteAllDialog = false) }

    fun executeDeleteAll() {
        settleJob?.cancel()
        val count = _uiState.value.tasks.count { it.id != _uiState.value.draftTaskId }
        _uiState.update { it.copy(showDeleteAllDialog = false) }
        if (count == 0) return
        viewModelScope.launch {
            repository.replaceTasks(emptyList(), recordUndo = true)
            dismissSnackbar()
            _uiState.update {
                it.copy(
                    isCelebrating = true,
                    progressRatio = 1f,
                    highlights = emptyMap(),
                    canUndo = true,
                )
            }
        }
    }

    // --- Instant In-Memory Drag-to-Reorder (commit once on drop) ---

    fun swapTaskInMemory(taskId: String, direction: Int): Boolean {
        if (direction == 0) return false
        isDraggingOrder = true
        val state = _uiState.value
        val active = state.tasks.filter { it.id != state.draftTaskId && !it.completed }.toMutableList()
        val completed = state.tasks.filter { it.id != state.draftTaskId && it.completed }.toMutableList()

        val activeIdx = active.indexOfFirst { it.id == taskId }
        val group = if (activeIdx != -1) active else completed
        val fromIdx = if (activeIdx != -1) activeIdx else completed.indexOfFirst { it.id == taskId }
        if (fromIdx == -1) return false
        val toIdx = (fromIdx + direction).coerceIn(0, group.lastIndex)
        if (fromIdx == toIdx) return false

        val moved = group.removeAt(fromIdx)
        group.add(toIdx, moved)

        val preservedDraft = state.draftTaskId?.let { id -> state.tasks.firstOrNull { it.id == id } }
        val reordered = (active + completed).mapIndexed { idx, item -> item.copy(sortOrder = idx) }
        val merged = if (preservedDraft != null) listOf(preservedDraft) + reordered else reordered
        _uiState.update { it.copy(tasks = merged) }
        return true
    }

    fun commitTaskOrder() {
        isDraggingOrder = false
        val state = _uiState.value
        val real = state.tasks.filter { it.id != state.draftTaskId }
            .mapIndexed { idx, item -> item.copy(sortOrder = idx) }
        viewModelScope.launch { repository.replaceTasks(real, recordUndo = false) }
    }

    // --- Dialogs & Tightened Snackbar ---

    fun openVoiceSetupDialog() = _uiState.update { it.copy(showVoiceSetupDialog = true) }
    fun closeVoiceSetupDialog() = _uiState.update { it.copy(showVoiceSetupDialog = false) }
    fun openAppInfoDialog() = _uiState.update { it.copy(showAppInfoDialog = true) }
    fun closeAppInfoDialog() = _uiState.update { it.copy(showAppInfoDialog = false) }
    fun openHelpDialog() = _uiState.update { it.copy(showHelpDialog = true) }
    fun closeHelpDialog() = _uiState.update { it.copy(showHelpDialog = false) }
    fun showNotice(message: String) = showSnackbar(message, allowUndo = false)

    fun saveApiKey(key: String) {
        val trimmed = VoiceSettingsStore.sanitizeApiKey(key)
        settingsStore.setApiKey(trimmed)
        _uiState.update { it.copy(apiKey = trimmed, showVoiceSetupDialog = false) }
        showSnackbar(
            if (trimmed.isNotEmpty()) "Voice key saved" else "Voice key cleared",
            allowUndo = false,
        )
    }

    fun dismissSnackbar() {
        snackbarJob?.cancel()
        snackbarJob = null
        _uiState.update { it.copy(snackbar = null) }
    }

    private fun showSnackbar(message: String, allowUndo: Boolean) {
        snackbarJob?.cancel()
        _uiState.update {
            it.copy(
                snackbar = SnackbarState(
                    message = message,
                    allowUndo = allowUndo && repository.hasUndoSnapshot(),
                ),
            )
        }
        snackbarJob = viewModelScope.launch {
            delay(if (allowUndo) UNDO_DURATION_MS else NOTICE_DURATION_MS)
            _uiState.update { it.copy(snackbar = null) }
        }
    }

    fun undo() {
        settleJob?.cancel()
        dismissSnackbar()
        viewModelScope.launch {
            val restored = repository.undo()
            if (restored) {
                val snap = repository.getSnapshot()
                val ratio = if (snap.isEmpty()) 0f else snap.count { it.completed }.toFloat() / snap.size.toFloat()
                _uiState.update {
                    it.copy(
                        isCelebrating = false,
                        celebrationPending = false,
                        progressRatio = ratio,
                        canUndo = false,
                    )
                }
            }
        }
    }

    // --- Voice Sheet (100% Groq Whisper + LPU) ---

    fun openVoiceRecording() {
        if (!_uiState.value.isVoiceConfigured) {
            _uiState.update { it.copy(showVoiceSetupDialog = true) }
            showSnackbar("Add a free API key to use voice", allowUndo = false)
            return
        }
        settleJob?.cancel()
        dismissSnackbar()
        _uiState.update {
            it.copy(
                voiceSheetOpen = true,
                isProcessingVoice = false,
                recordingSeconds = 0,
            )
        }
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val next = _uiState.value.recordingSeconds + 1
                if (next >= MAX_RECORDING_SECONDS) {
                    finishRecording()
                    break
                }
                _uiState.update { it.copy(recordingSeconds = next) }
            }
        }
        val groq = getOrCreateGroq()
        viewModelScope.launch { groq.prewarmConnection() }

        getOrCreateRecorder().startRecording { errorMsg ->
            recordingTimerJob?.cancel()
            _uiState.update { it.copy(voiceSheetOpen = false, isProcessingVoice = false) }
            showSnackbar(errorMsg, allowUndo = false)
        }
    }

    fun cancelRecording() {
        recordingTimerJob?.cancel()
        audioRecorderInstance?.cancel()
        _uiState.update { it.copy(voiceSheetOpen = false, isProcessingVoice = false) }
    }

    fun finishRecording() {
        if (_uiState.value.isProcessingVoice) return
        recordingTimerJob?.cancel()
        val apiKey = _uiState.value.apiKey

        _uiState.update { it.copy(isProcessingVoice = true) }
        viewModelScope.launch {
            try {
                val current = repository.getSnapshot()
                val audioBytes = audioRecorderInstance?.stopAndReadBytes()
                if (audioBytes == null || audioBytes.size < 400) {
                    showSnackbar("No audio captured — try again", allowUndo = false)
                    return@launch
                }

                val interpreted = getOrCreateGroq().interpretAudio(apiKey, audioBytes, current)

                if (interpreted.source == "groq-error") {
                    val note = interpreted.notes.firstOrNull().orEmpty()
                    val userMsg = when {
                        note.contains("Invalid Groq API key", ignoreCase = true) ->
                            "Invalid API key — check ⋮ → Voice setup"
                        note.contains("rate limit", ignoreCase = true) ->
                            "Rate limit reached — try again"
                        note.contains("network", ignoreCase = true) ->
                            "No internet connection"
                        else -> note.ifBlank { "Voice request failed — try again" }
                    }
                    showSnackbar(userMsg, allowUndo = false)
                    return@launch
                }

                if (interpreted.operations.isEmpty()) {
                    showSnackbar("No task change detected", allowUndo = false)
                    return@launch
                }

                applyInterpretedOperations(interpreted.operations)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                showSnackbar("Voice request failed — try again", allowUndo = false)
            } finally {
                _uiState.update {
                    it.copy(
                        voiceSheetOpen = false,
                        isProcessingVoice = false,
                    )
                }
            }
        }
    }

    private suspend fun applyInterpretedOperations(operations: List<TaskOperation>) {
        val beforeById = repository.getSnapshot().associateBy { it.id }
        val applied = repository.applyOperations(operations)
        var completedDelta = 0
        for (task in applied.tasks) {
            val before = beforeById[task.id]
            when {
                before == null && task.completed -> completedDelta += 1
                before != null && !before.completed && task.completed -> completedDelta += 1
                before != null && before.completed && !task.completed -> completedDelta -= 1
            }
        }
        recordCompletedDelta(completedDelta)
        _uiState.update {
            it.copy(
                highlights = applied.highlights,
                isCelebrating = false,
                canUndo = true,
            )
        }
        highlightClearJob?.cancel()
        highlightClearJob = viewModelScope.launch {
            delay(3600L)
            _uiState.update { it.copy(highlights = emptyMap()) }
        }
        val remaining = applied.tasks
        if (remaining.isNotEmpty() && remaining.all { it.completed }) {
            _uiState.update { it.copy(progressRatio = 1f, celebrationPending = true) }
        } else {
            showSnackbar(applied.summary, allowUndo = true)
        }
    }

    override fun onCleared() {
        super.onCleared()
        waveformMirrorJob?.cancel()
        audioRecorderInstance?.release()
    }
}
