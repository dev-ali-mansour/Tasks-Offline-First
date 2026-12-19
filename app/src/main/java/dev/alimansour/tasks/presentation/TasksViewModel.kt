package dev.alimansour.tasks.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alimansour.tasks.domain.model.SyncErrorMessage
import dev.alimansour.tasks.domain.model.Task
import dev.alimansour.tasks.domain.repository.TaskRepository
import dev.alimansour.tasks.domain.sync.DemoServerController
import dev.alimansour.tasks.domain.sync.DemoServerMode
import dev.alimansour.tasks.domain.sync.SyncErrorStore
import dev.alimansour.tasks.domain.sync.SyncMonitor
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Reactive MVI ViewModel (Slides 13, 14, 15, 16):
 * - Composes Room tasks, SavedStateHandle query, WorkManager sync state, and error queue
 *   through [TasksReducer] into a single immutable [StateFlow].
 * - Delivers transient navigation/snackbar effects via a buffered [Channel].
 * - Keeps sync errors in a state-backed queue until explicitly acknowledged by ID.
 */
class TasksViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val repository: TaskRepository,
    private val syncMonitor: SyncMonitor,
    private val syncErrorStore: SyncErrorStore,
    private val demoServerController: DemoServerController,
    private val reducer: TasksReducer = TasksReducer(),
) : ViewModel() {

    private val editorState = MutableStateFlow(EditorState())
    private val isDemoSheetOpen = MutableStateFlow(false)

    private val _effects = Channel<TasksEffect>(Channel.BUFFERED)
    val effects: Flow<TasksEffect> = _effects.receiveAsFlow()

    private val queryFlow: StateFlow<String> = savedStateHandle.getStateFlow(KEY_QUERY, "")

    // TODO: [5] Combine repository.observeTasks(), queryFlow from SavedStateHandle, pendingCount, syncMonitor.isSyncing, and syncErrorStore.errors
    private val coreInputs = combine(
        repository.observeTasks(),
        MutableStateFlow(""),
        repository.observePendingCount(),
        MutableStateFlow(false),
        syncErrorStore.errors,
    ) { tasks, query, pendingCount, isSyncing, syncErrors ->
        CoreInputs(tasks, query, pendingCount, isSyncing, syncErrors)
    }

    val uiState: StateFlow<TasksUiState> = combine(
        coreInputs,
        editorState,
        isDemoSheetOpen,
        demoServerController.mode,
    ) { core, editor, demoSheetOpen, serverMode ->
        reducer.reduce(
            tasks = core.tasks,
            query = core.query,
            pendingCount = core.pendingCount,
            isSyncing = core.isSyncing,
            syncErrors = core.syncErrors,
            editor = editor,
            isDemoSheetOpen = demoSheetOpen,
            demoServerMode = serverMode,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = TasksUiState(),
    )

    init {
        // Trigger initial pull/reconciliation so remote tasks appear in Room when online
        repository.syncNow()
    }

    fun onIntent(intent: TasksIntent) {
        when (intent) {
            is TasksIntent.Save -> saveTask(intent.title)
            is TasksIntent.Update -> updateTask(intent.id, intent.title)
            is TasksIntent.Delete -> deleteTask(intent.id)
            is TasksIntent.RetryFailed -> retryFailed(intent.id)
            is TasksIntent.QueryChanged -> savedStateHandle[KEY_QUERY] = intent.query
            TasksIntent.SyncNow -> {
                repository.syncNow()
                emitEffect(TasksEffect.ShowSnackbar("Background sync queued"))
            }

            TasksIntent.OpenCreateEditor,
            is TasksIntent.OpenEditEditor,
            is TasksIntent.DraftTitleChanged,
            TasksIntent.CloseEditor -> {
                editorState.update { reducer.reduceEditor(it, intent) }
            }

            TasksIntent.SubmitEditor -> submitEditor()
            // TODO: [6a] Acknowledge the dismissed sync error by explicit ID in syncErrorStore
            is TasksIntent.DismissSyncError -> Unit

            TasksIntent.OpenDemoSheet -> isDemoSheetOpen.value = true
            TasksIntent.CloseDemoSheet -> isDemoSheetOpen.value = false
            is TasksIntent.SetDemoServerMode -> setDemoServerMode(intent.mode)
            is TasksIntent.SimulateRemoteConflict -> simulateConflict(intent.newerThanLocal)
            TasksIntent.SeedRemoteTask -> seedRemoteTask()
        }
    }

    private fun submitEditor() {
        val current = editorState.value
        if (!current.canSubmit) return
        val editingId = current.editingTaskId
        val title = current.draftTitle
        editorState.value = reducer.reduceEditor(current, TasksIntent.SubmitEditor)
        if (editingId == null) {
            saveTask(title)
        } else {
            updateTask(editingId, title)
        }
    }

    private fun saveTask(title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.createTask(trimmed)
            editorState.value = EditorState()
            // TODO: [6b] Send NavigateUp and ShowSnackbar effects through the buffered Channel
        }
    }

    private fun updateTask(id: String, title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.updateTask(id, trimmed)
            editorState.value = EditorState()
            _effects.send(TasksEffect.NavigateUp)
            _effects.send(TasksEffect.ShowSnackbar("Updated locally — queued for sync"))
        }
    }

    private fun deleteTask(id: String) {
        viewModelScope.launch {
            repository.deleteTask(id)
            _effects.send(TasksEffect.ShowSnackbar("Removed locally — delete queued"))
        }
    }

    private fun retryFailed(id: String) {
        viewModelScope.launch {
            repository.retryFailedTask(id)
            _effects.send(TasksEffect.ShowSnackbar("Retrying task sync"))
        }
    }

    private fun setDemoServerMode(mode: DemoServerMode) {
        demoServerController.setMode(mode)
        if (mode == DemoServerMode.ONLINE) {
            repository.syncNow()
        }
        emitEffect(TasksEffect.ShowSnackbar("Demo server: ${mode.label}"))
    }

    private fun simulateConflict(newerThanLocal: Boolean) {
        viewModelScope.launch {
            val updatedTitle = demoServerController.injectRemoteConflict(newerThanLocal)
            if (updatedTitle == null) {
                _effects.send(TasksEffect.ShowSnackbar("Sync at least one task online first"))
            } else {
                repository.syncNow()
                val winner = if (newerThanLocal) "Remote timestamp is newer" else "Local timestamp is newer"
                _effects.send(TasksEffect.ShowSnackbar("Conflict queued: $winner"))
            }
        }
    }

    private fun seedRemoteTask() {
        viewModelScope.launch {
            val suffix = (System.currentTimeMillis() % 1000).toString()
            demoServerController.seedRemoteTask("Remote task #$suffix from another device")
            repository.syncNow()
            _effects.send(TasksEffect.ShowSnackbar("Added remote task — pulling into Room"))
        }
    }

    private fun emitEffect(effect: TasksEffect) {
        viewModelScope.launch {
            _effects.send(effect)
        }
    }

    private data class CoreInputs(
        val tasks: List<Task>,
        val query: String,
        val pendingCount: Int,
        val isSyncing: Boolean,
        val syncErrors: List<SyncErrorMessage>,
    )

    companion object {
        const val KEY_QUERY = "query"
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
