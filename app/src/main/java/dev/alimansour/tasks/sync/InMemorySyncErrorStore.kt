package dev.alimansour.tasks.sync

import dev.alimansour.tasks.domain.model.SyncErrorMessage
import dev.alimansour.tasks.domain.sync.SyncErrorStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * State-backed queue for sync errors with explicit ID acknowledgment (Slide 16).
 */
class InMemorySyncErrorStore : SyncErrorStore {

    private val _errors = MutableStateFlow<List<SyncErrorMessage>>(emptyList())
    override val errors: StateFlow<List<SyncErrorMessage>> = _errors.asStateFlow()

    override fun report(taskId: String?, message: String) {
        _errors.update { current ->
            // Deduplicate active error for the same task so retries don't spam banners
            val filtered = if (taskId != null) current.filterNot { it.taskId == taskId } else current
            filtered + SyncErrorMessage(taskId = taskId, message = message)
        }
    }

    override fun acknowledge(errorId: String) {
        _errors.update { current -> current.filterNot { it.id == errorId } }
    }
}
