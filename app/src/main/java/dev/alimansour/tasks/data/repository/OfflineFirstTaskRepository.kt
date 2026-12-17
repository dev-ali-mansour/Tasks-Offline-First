package dev.alimansour.tasks.data.repository

import androidx.room.withTransaction
import dev.alimansour.tasks.data.local.TaskDao
import dev.alimansour.tasks.data.local.TaskEntity
import dev.alimansour.tasks.data.local.TasksDatabase
import dev.alimansour.tasks.data.local.toDomain
import dev.alimansour.tasks.data.local.toRemoteDto
import dev.alimansour.tasks.data.remote.TaskRemoteDataSource
import dev.alimansour.tasks.domain.error.RemoteResult
import dev.alimansour.tasks.domain.error.SyncError
import dev.alimansour.tasks.domain.error.SyncOutcome
import dev.alimansour.tasks.domain.model.SyncStatus
import dev.alimansour.tasks.domain.model.Task
import dev.alimansour.tasks.domain.repository.TaskRepository
import dev.alimansour.tasks.domain.sync.SyncErrorStore
import dev.alimansour.tasks.domain.sync.SyncScheduler
import dev.alimansour.tasks.sync.ConflictResolver
import dev.alimansour.tasks.sync.MergeDecision
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Offline-First Repository (Slides 4, 10, 15, 18):
 * - Room is the single source of truth for all reads.
 * - Writes hit Room first (0ms latency) and enqueue background reconciliation.
 * - Remote responses write exclusively into Room inside [withTransaction] blocks.
 */
class OfflineFirstTaskRepository(
    private val database: TasksDatabase,
    private val taskDao: TaskDao,
    private val remoteDataSource: TaskRemoteDataSource,
    private val syncScheduler: SyncScheduler,
    private val syncErrorStore: SyncErrorStore,
    private val conflictResolver: ConflictResolver,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : TaskRepository {

    override fun observeTasks(): Flow<List<Task>> =
        taskDao.observeTasks().map { entities -> entities.map { it.toDomain() } }

    override fun observePendingCount(): Flow<Int> =
        taskDao.observePendingCount()

    override suspend fun createTask(title: String): Task {
        val trimmed = title.trim()
        val entity = TaskEntity(
            id = idGenerator(),
            title = trimmed,
            syncStatus = SyncStatus.PENDING_CREATE,
            updatedAt = clock(),
            isDeleted = false,
        )
        taskDao.upsert(entity)
        syncScheduler.enqueueSync()
        return entity.toDomain()
    }

    override suspend fun updateTask(id: String, title: String) {
        val existing = taskDao.getById(id) ?: return
        val nextStatus = when (existing.syncStatus) {
            SyncStatus.PENDING_CREATE -> SyncStatus.PENDING_CREATE
            SyncStatus.SYNCED,
            SyncStatus.PENDING_UPDATE,
            SyncStatus.FAILED -> SyncStatus.PENDING_UPDATE
        }
        taskDao.upsert(
            existing.copy(
                title = title.trim(),
                syncStatus = nextStatus,
                updatedAt = clock(),
            ),
        )
        syncScheduler.enqueueSync()
    }

    override suspend fun deleteTask(id: String) {
        val existing = taskDao.getById(id) ?: return
        // Soft delete locally so UI hides the item immediately while waiting for server confirmation (Slide 11)
        taskDao.upsert(
            existing.copy(
                isDeleted = true,
                syncStatus = SyncStatus.PENDING_UPDATE,
                updatedAt = clock(),
            ),
        )
        syncScheduler.enqueueSync()
    }

    override suspend fun retryFailedTask(id: String) {
        val existing = taskDao.getById(id) ?: return
        if (existing.syncStatus != SyncStatus.FAILED) return
        taskDao.upsert(
            existing.copy(
                syncStatus = SyncStatus.PENDING_UPDATE,
                updatedAt = clock(),
            ),
        )
        syncScheduler.enqueueSync()
    }

    override fun syncNow() {
        syncScheduler.enqueueSync()
    }

    override suspend fun reconcileWithRemote(): SyncOutcome {
        val pendingItems = taskDao.getPendingSync()
            .filter { it.syncStatus != SyncStatus.FAILED }

        var pushedCount = 0
        var failedCount = 0
        var transientFailure: SyncError? = null

        for (pending in pendingItems) {
            val result = if (pending.isDeleted) {
                remoteDataSource.deleteTask(pending.id)
            } else {
                remoteDataSource.upsertTask(pending.toRemoteDto())
            }

            when (result) {
                is RemoteResult.Success -> {
                    database.withTransaction {
                        val latestLocal = taskDao.getById(pending.id)
                        // Only mark SYNCED if the user did not edit this row again while the request was in flight
                        if (latestLocal != null && latestLocal.updatedAt == pending.updatedAt) {
                            if (latestLocal.isDeleted) {
                                taskDao.hardDelete(latestLocal.id)
                            } else {
                                taskDao.upsert(latestLocal.copy(syncStatus = SyncStatus.SYNCED))
                            }
                        }
                    }
                    pushedCount++
                }
                is RemoteResult.Failure -> when (val error = result.error) {
                    is SyncError.Rejected -> {
                        database.withTransaction {
                            val latestLocal = taskDao.getById(pending.id)
                            if (latestLocal != null) {
                                taskDao.upsert(latestLocal.copy(syncStatus = SyncStatus.FAILED))
                            }
                        }
                        syncErrorStore.report(
                            taskId = pending.id,
                            message = error.reason,
                        )
                        failedCount++
                    }
                    is SyncError.NetworkUnavailable,
                    is SyncError.Timeout,
                    is SyncError.ServerError -> {
                        transientFailure = error
                    }
                }
            }
        }

        if (transientFailure != null) {
            return SyncOutcome.RetryableFailure(transientFailure)
        }

        var pulledCount = 0
        when (val remoteResult = remoteDataSource.fetchAllTasks()) {
            is RemoteResult.Failure -> return SyncOutcome.RetryableFailure(remoteResult.error)
            is RemoteResult.Success -> {
                database.withTransaction {
                    val toUpsert = mutableListOf<TaskEntity>()
                    val toDelete = mutableListOf<String>()

                    for (remoteDto in remoteResult.data) {
                        val local = taskDao.getById(remoteDto.id)
                        when (val decision = conflictResolver.resolve(local, remoteDto)) {
                            MergeDecision.KeepLocal -> Unit
                            is MergeDecision.AcceptRemote -> {
                                toUpsert += decision.entity
                                pulledCount++
                            }
                            is MergeDecision.HardDeleteLocal -> {
                                toDelete += decision.id
                                pulledCount++
                            }
                        }
                    }

                    if (toUpsert.isNotEmpty()) {
                        taskDao.upsertAll(toUpsert)
                    }
                    for (id in toDelete) {
                        taskDao.hardDelete(id)
                    }
                }
            }
        }

        return SyncOutcome.Completed(
            pushedCount = pushedCount,
            pulledCount = pulledCount,
            failedCount = failedCount,
        )
    }
}
