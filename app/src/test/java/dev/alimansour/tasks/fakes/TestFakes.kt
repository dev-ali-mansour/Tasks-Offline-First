package dev.alimansour.tasks.fakes

import dev.alimansour.tasks.domain.error.SyncOutcome
import dev.alimansour.tasks.domain.model.SyncErrorMessage
import dev.alimansour.tasks.domain.model.SyncStatus
import dev.alimansour.tasks.domain.model.Task
import dev.alimansour.tasks.domain.repository.TaskRepository
import dev.alimansour.tasks.domain.sync.DemoServerController
import dev.alimansour.tasks.domain.sync.DemoServerMode
import dev.alimansour.tasks.domain.sync.SyncErrorStore
import dev.alimansour.tasks.domain.sync.SyncMonitor
import dev.alimansour.tasks.domain.sync.SyncScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.UUID

class FakeTaskRepository : TaskRepository {
    private val tasksFlow = MutableStateFlow<List<Task>>(emptyList())
    var syncNowInvocations: Int = 0
        private set

    fun emitTasks(tasks: List<Task>) {
        tasksFlow.value = tasks
    }

    override fun observeTasks(): Flow<List<Task>> =
        tasksFlow.map { list -> list.filterNot { it.isDeleted } }

    override fun observePendingCount(): Flow<Int> =
        tasksFlow.map { list -> list.count { it.syncStatus != SyncStatus.SYNCED } }

    override suspend fun createTask(title: String): Task {
        val task = Task(
            id = UUID.randomUUID().toString(),
            title = title,
            syncStatus = SyncStatus.PENDING_CREATE,
            updatedAt = System.currentTimeMillis(),
        )
        tasksFlow.update { listOf(task) + it }
        syncNowInvocations++
        return task
    }

    override suspend fun updateTask(id: String, title: String) {
        tasksFlow.update { list ->
            list.map { if (it.id == id) it.copy(title = title, syncStatus = SyncStatus.PENDING_UPDATE) else it }
        }
        syncNowInvocations++
    }

    override suspend fun deleteTask(id: String) {
        tasksFlow.update { list ->
            list.map { if (it.id == id) it.copy(isDeleted = true, syncStatus = SyncStatus.PENDING_UPDATE) else it }
        }
        syncNowInvocations++
    }

    override suspend fun retryFailedTask(id: String) {
        tasksFlow.update { list ->
            list.map { if (it.id == id) it.copy(syncStatus = SyncStatus.PENDING_UPDATE) else it }
        }
        syncNowInvocations++
    }

    override fun syncNow() {
        syncNowInvocations++
    }

    override suspend fun reconcileWithRemote(): SyncOutcome = SyncOutcome.Completed(0, 0, 0)
}

class FakeSyncMonitor : SyncMonitor {
    private val _isSyncing = MutableStateFlow(false)
    override val isSyncing: Flow<Boolean> = _isSyncing.asStateFlow()

    fun setSyncing(syncing: Boolean) {
        _isSyncing.value = syncing
    }
}

class FakeSyncScheduler : SyncScheduler {
    var enqueuedCount: Int = 0
        private set

    override fun enqueueSync() {
        enqueuedCount++
    }
}

class FakeSyncErrorStore : SyncErrorStore {
    private val _errors = MutableStateFlow<List<SyncErrorMessage>>(emptyList())
    override val errors: StateFlow<List<SyncErrorMessage>> = _errors.asStateFlow()

    override fun report(taskId: String?, message: String) {
        _errors.update { it + SyncErrorMessage(taskId = taskId, message = message) }
    }

    override fun acknowledge(errorId: String) {
        _errors.update { current -> current.filterNot { it.id == errorId } }
    }
}

class FakeDemoServerController : DemoServerController {
    private val _mode = MutableStateFlow(DemoServerMode.ONLINE)
    override val mode: StateFlow<DemoServerMode> = _mode.asStateFlow()

    override fun setMode(mode: DemoServerMode) {
        _mode.value = mode
    }

    override suspend fun injectRemoteConflict(newerThanLocal: Boolean): String =
        if (newerThanLocal) "Conflict [Remote Newer]" else "Conflict [Remote Older]"

    override suspend fun seedRemoteTask(title: String) = Unit
}
