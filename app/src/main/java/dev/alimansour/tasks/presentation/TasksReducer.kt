package dev.alimansour.tasks.presentation

import dev.alimansour.tasks.domain.model.SyncErrorMessage
import dev.alimansour.tasks.domain.model.Task
import dev.alimansour.tasks.domain.sync.DemoServerMode
import kotlinx.collections.immutable.toImmutableList

/**
 * Pure deterministic reducer (Slides 7, 20, 21).
 * Contains zero Android dependencies so Layer 1 JUnit tests execute directly on the JVM.
 */
class TasksReducer {

    fun reduce(
        tasks: List<Task>,
        query: String,
        pendingCount: Int,
        isSyncing: Boolean,
        syncErrors: List<SyncErrorMessage> = emptyList(),
        editor: EditorState = EditorState(),
        isDemoSheetOpen: Boolean = false,
        demoServerMode: DemoServerMode = DemoServerMode.ONLINE,
    ): TasksUiState {
        val normalizedQuery = query.trim()
        val visibleTasks = if (normalizedQuery.isEmpty()) {
            tasks
        } else {
            tasks.filter { task ->
                task.title.contains(normalizedQuery, ignoreCase = true)
            }
        }
        val safePendingCount = pendingCount.coerceAtLeast(0)

        return TasksUiState(
            tasks = visibleTasks.toImmutableList(),
            query = query,
            pendingCount = safePendingCount,
            isSyncing = isSyncing,
            syncErrors = syncErrors.toImmutableList(),
            editor = editor,
            isDemoSheetOpen = isDemoSheetOpen,
            demoServerMode = demoServerMode,
        )
    }

    fun reduceEditor(current: EditorState, intent: TasksIntent): EditorState = when (intent) {
        TasksIntent.OpenCreateEditor -> EditorState(
            isOpen = true,
            editingTaskId = null,
            draftTitle = "",
        )
        is TasksIntent.OpenEditEditor -> EditorState(
            isOpen = true,
            editingTaskId = intent.task.id,
            draftTitle = intent.task.title,
        )
        is TasksIntent.DraftTitleChanged -> current.copy(draftTitle = intent.value)
        TasksIntent.CloseEditor,
        is TasksIntent.Save,
        is TasksIntent.Update -> EditorState()
        TasksIntent.SubmitEditor -> if (current.canSubmit) EditorState() else current
        is TasksIntent.Delete,
        is TasksIntent.RetryFailed,
        is TasksIntent.QueryChanged,
        TasksIntent.SyncNow,
        is TasksIntent.DismissSyncError,
        TasksIntent.OpenDemoSheet,
        TasksIntent.CloseDemoSheet,
        is TasksIntent.SetDemoServerMode,
        is TasksIntent.SimulateRemoteConflict,
        TasksIntent.SeedRemoteTask -> current
    }
}
