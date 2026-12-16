package dev.alimansour.tasks.domain.sync

import dev.alimansour.tasks.domain.model.SyncErrorMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface SyncScheduler {
    fun enqueueSync()
}

interface SyncMonitor {
    val isSyncing: Flow<Boolean>
}

interface SyncErrorStore {
    val errors: StateFlow<List<SyncErrorMessage>>
    fun report(taskId: String?, message: String)
    fun acknowledge(errorId: String)
}

enum class DemoServerMode(val label: String, val description: String) {
    ONLINE("Online (200 OK)", "Idempotent upserts, deletes, and remote pulls succeed."),
    OFFLINE("Offline (No Network)", "Simulates dropped connectivity; writes stay queued in Room."),
    SERVER_503("Server 503 (Retry)", "Transient 5xx error; WorkManager schedules exponential backoff."),
    CLIENT_422("Client 422 (Failed)", "Permanent 4xx rejection; row marked FAILED + error queued."),
}

interface DemoServerController {
    val mode: StateFlow<DemoServerMode>
    fun setMode(mode: DemoServerMode)
    suspend fun injectRemoteConflict(newerThanLocal: Boolean): String?
    suspend fun seedRemoteTask(title: String)
}
