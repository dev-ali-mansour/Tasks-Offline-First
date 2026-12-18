package dev.alimansour.tasks.presentation

import androidx.compose.runtime.Immutable
import dev.alimansour.tasks.domain.model.SyncErrorMessage
import dev.alimansour.tasks.domain.model.Task
import dev.alimansour.tasks.domain.sync.DemoServerMode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Single immutable screen snapshot (Slides 7, 13, 19).
 * Uses [ImmutableList] from kotlinx.collections.immutable so Compose skips unchanged rows.
 */
@Immutable
data class TasksUiState(
    val tasks: ImmutableList<Task> = persistentListOf(),
    val query: String = "",
    val pendingCount: Int = 0,
    val isSyncing: Boolean = false,
    val syncErrors: ImmutableList<SyncErrorMessage> = persistentListOf(),
    val editor: EditorState = EditorState(),
    val isDemoSheetOpen: Boolean = false,
    val demoServerMode: DemoServerMode = DemoServerMode.ONLINE,
)

@Immutable
data class EditorState(
    val isOpen: Boolean = false,
    val editingTaskId: String? = null,
    val draftTitle: String = "",
) {
    val isEditing: Boolean get() = editingTaskId != null
    val canSubmit: Boolean get() = draftTitle.isNotBlank()
}

/**
 * Exhaustive user action branches checked by the Kotlin 2.x K2 compiler (Slides 8, 13).
 */
sealed interface TasksIntent {
    data class Save(val title: String) : TasksIntent
    data class Update(val id: String, val title: String) : TasksIntent
    data class Delete(val id: String) : TasksIntent
    data class RetryFailed(val id: String) : TasksIntent
    data class QueryChanged(val query: String) : TasksIntent
    data object SyncNow : TasksIntent

    data object OpenCreateEditor : TasksIntent
    data class OpenEditEditor(val task: Task) : TasksIntent
    data class DraftTitleChanged(val value: String) : TasksIntent
    data object SubmitEditor : TasksIntent
    data object CloseEditor : TasksIntent

    data class DismissSyncError(val errorId: String) : TasksIntent

    data object OpenDemoSheet : TasksIntent
    data object CloseDemoSheet : TasksIntent
    data class SetDemoServerMode(val mode: DemoServerMode) : TasksIntent
    data class SimulateRemoteConflict(val newerThanLocal: Boolean) : TasksIntent
    data object SeedRemoteTask : TasksIntent
}

/**
 * One-shot navigation and transient alert effects delivered via buffered Channel (Slides 13, 16).
 */
sealed interface TasksEffect {
    data class ShowSnackbar(val message: String) : TasksEffect
    data object NavigateUp : TasksEffect
}
