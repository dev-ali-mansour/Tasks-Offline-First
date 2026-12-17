package dev.alimansour.tasks.data.remote

import dev.alimansour.tasks.domain.error.RemoteResult
import dev.alimansour.tasks.domain.error.SyncError
import dev.alimansour.tasks.domain.sync.DemoServerController
import dev.alimansour.tasks.domain.sync.DemoServerMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

/**
 * In-memory simulated server for conference demos and offline QA without an external backend.
 *
 * Supports:
 * - Idempotent client-UUID upserts
 * - Live switching between Online (200), Offline, 503 Server Error, and 422 Validation Rejected
 * - Injecting remote edits with newer or older timestamps to demonstrate Last-Write-Wins merges
 */
class DemoRemoteTaskDataSource(
    private val simulatedLatencyMs: Long = 450L,
    private val clock: () -> Long = { System.currentTimeMillis() },
    seedInitialTasks: Boolean = true,
) : TaskRemoteDataSource, DemoServerController {

    private val mutex = Mutex()
    private val serverRows = LinkedHashMap<String, RemoteTaskDto>()

    private val _mode = MutableStateFlow(DemoServerMode.ONLINE)
    override val mode: StateFlow<DemoServerMode> = _mode.asStateFlow()

    init {
        if (seedInitialTasks) {
            val now = clock()
            val sample1 = RemoteTaskDto(
                id = "11111111-1111-4111-8111-111111111111",
                title = "Prepare DevFest GDG Cairo live demo",
                updatedAt = now - 120_000L,
            )
            val sample2 = RemoteTaskDto(
                id = "22222222-2222-4222-8222-222222222222",
                title = "Verify Airplane Mode writes persist in Room",
                updatedAt = now - 60_000L,
            )
            serverRows[sample1.id] = sample1
            serverRows[sample2.id] = sample2
        }
    }

    override fun setMode(mode: DemoServerMode) {
        _mode.value = mode
    }

    override suspend fun upsertTask(task: RemoteTaskDto): RemoteResult<RemoteTaskDto> {
        if (simulatedLatencyMs > 0L) delay(simulatedLatencyMs.milliseconds)
        return when (_mode.value) {
            DemoServerMode.OFFLINE -> RemoteResult.Failure(SyncError.NetworkUnavailable)
            DemoServerMode.SERVER_503 -> RemoteResult.Failure(
                SyncError.ServerError(503, "Service temporarily unavailable"),
            )
            DemoServerMode.CLIENT_422 -> RemoteResult.Failure(
                SyncError.Rejected(422, "Server rejected \"${task.title}\" (HTTP 422)"),
            )
            DemoServerMode.ONLINE -> mutex.withLock {
                // Idempotent upsert keyed by client UUID (Slide 11)
                val existing = serverRows[task.id]
                val stored = if (existing != null && existing.updatedAt > task.updatedAt) {
                    existing
                } else {
                    task
                }
                serverRows[task.id] = stored
                RemoteResult.Success(stored)
            }
        }
    }

    override suspend fun deleteTask(id: String): RemoteResult<Unit> {
        if (simulatedLatencyMs > 0L) delay(simulatedLatencyMs.milliseconds)
        return when (_mode.value) {
            DemoServerMode.OFFLINE -> RemoteResult.Failure(SyncError.NetworkUnavailable)
            DemoServerMode.SERVER_503 -> RemoteResult.Failure(
                SyncError.ServerError(503, "Service temporarily unavailable"),
            )
            DemoServerMode.CLIENT_422 -> RemoteResult.Failure(
                SyncError.Rejected(422, "Delete rejected by server policy (HTTP 422)"),
            )
            DemoServerMode.ONLINE -> mutex.withLock {
                val existing = serverRows[id]
                if (existing != null) {
                    serverRows[id] = existing.copy(isDeleted = true, updatedAt = clock())
                }
                RemoteResult.Success(Unit)
            }
        }
    }

    override suspend fun fetchAllTasks(): RemoteResult<List<RemoteTaskDto>> {
        if (simulatedLatencyMs > 0L) delay(simulatedLatencyMs.milliseconds)
        return when (_mode.value) {
            DemoServerMode.OFFLINE -> RemoteResult.Failure(SyncError.NetworkUnavailable)
            DemoServerMode.SERVER_503 -> RemoteResult.Failure(
                SyncError.ServerError(503, "Service temporarily unavailable"),
            )
            DemoServerMode.CLIENT_422,
            DemoServerMode.ONLINE -> mutex.withLock {
                RemoteResult.Success(serverRows.values.toList())
            }
        }
    }

    override suspend fun injectRemoteConflict(newerThanLocal: Boolean): String? {
        return mutex.withLock {
            val target = serverRows.values.firstOrNull { !it.isDeleted } ?: return@withLock null
            val adjustedTimestamp = if (newerThanLocal) {
                maxOf(target.updatedAt, clock()) + 60_000L
            } else {
                minOf(target.updatedAt, clock()) - 60_000L
            }
            val label = if (newerThanLocal) "[Remote Newer]" else "[Remote Older]"
            val cleanTitle = target.title
                .removeSuffix(" [Remote Newer]")
                .removeSuffix(" [Remote Older]")
            val updated = target.copy(
                title = "$cleanTitle $label",
                updatedAt = adjustedTimestamp,
            )
            serverRows[target.id] = updated
            updated.title
        }
    }

    override suspend fun seedRemoteTask(title: String) {
        mutex.withLock {
            val dto = RemoteTaskDto(
                id = UUID.randomUUID().toString(),
                title = title,
                updatedAt = clock(),
            )
            serverRows[dto.id] = dto
        }
    }
}
