package com.todoapp.voice

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.todoapp.voice.ai.GroqAudioTaskInterpreter
import com.todoapp.voice.data.TaskDatabase
import com.todoapp.voice.data.TaskRepository
import com.todoapp.voice.data.VoiceSettingsStore
import com.todoapp.voice.ui.TasksScreen
import com.todoapp.voice.ui.TasksViewModel
import com.todoapp.voice.voice.AudioClipRecorder

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Skip Android 14+ splash screen exit delay straight into live sky & tasks
        splashScreen.setOnExitAnimationListener { splashView -> splashView.remove() }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        val appCtx = applicationContext
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val db = TaskDatabase.getInstance(appCtx)
                val repository = TaskRepository(db.taskDao())
                val settingsStore = VoiceSettingsStore(appCtx)
                return TasksViewModel(
                    repository = repository,
                    settingsStore = settingsStore,
                    audioRecorderFactory = { AudioClipRecorder(appCtx) },
                    groqInterpreterFactory = { GroqAudioTaskInterpreter() },
                    appSizeProvider = { VoiceSettingsStore.getInstalledAppSizeLabel(appCtx) },
                ) as T
            }
        }

        setContent {
            val vm: TasksViewModel = viewModel(factory = factory)
            val state by vm.uiState.collectAsStateWithLifecycle()

            val micPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                if (granted) {
                    vm.openVoiceRecording()
                } else {
                    vm.showNotice("Microphone permission required")
                }
            }

            // Dynamically adapt system bar icon contrast to continuous 24h sky luminance
            LaunchedEffect(state.palette.isLight) {
                val style = if (state.palette.isLight) {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                } else {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            MaterialTheme {
                TasksScreen(
                    state = state,
                    waveformLevelsFlow = vm.waveformLevels,
                    onToggleTask = vm::toggleTaskCompleted,
                    onToggleWhileEditing = vm::toggleTaskWhileEditing,
                    onStartInlineCreate = vm::startInlineCreate,
                    onStartInlineEdit = vm::startInlineEdit,
                    onCommitInlineEdit = vm::commitInlineEdit,
                    onDeleteTask = vm::deleteTask,
                    onSwapTaskInMemory = vm::swapTaskInMemory,
                    onCommitTaskOrder = vm::commitTaskOrder,
                    onShortTapDeleteFab = vm::onShortTapDeleteFab,
                    onHoldDeleteCompleted = vm::deleteCompletedImmediately,
                    onOpenVoice = {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            vm.openVoiceRecording()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onCancelVoice = vm::cancelRecording,
                    onFinishVoice = vm::finishRecording,
                    onUndo = vm::undo,
                    onDismissSnackbar = vm::dismissSnackbar,
                    onOpenDeleteAllDialog = vm::openDeleteAllDialog,
                    onCloseDeleteAllDialog = vm::closeDeleteAllDialog,
                    onConfirmDeleteAll = vm::executeDeleteAll,
                    onOpenHelpDialog = vm::openHelpDialog,
                    onCloseHelpDialog = vm::closeHelpDialog,
                    onOpenVoiceSetupDialog = vm::openVoiceSetupDialog,
                    onCloseVoiceSetupDialog = vm::closeVoiceSetupDialog,
                    onOpenAppInfoDialog = vm::openAppInfoDialog,
                    onCloseAppInfoDialog = vm::closeAppInfoDialog,
                    onSaveApiKey = vm::saveApiKey,
                    onCyclistArrivedAtFinish = vm::onCyclistArrivedAtFinish,
                )
            }
        }
    }
}
