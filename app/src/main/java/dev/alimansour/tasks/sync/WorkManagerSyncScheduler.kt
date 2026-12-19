package dev.alimansour.tasks.sync

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dev.alimansour.tasks.domain.sync.SyncScheduler
import java.util.concurrent.TimeUnit

/**
 * Enqueues network-gated unique background sync work (Slide 17).
 */
class WorkManagerSyncScheduler(
    private val workManager: WorkManager,
) : SyncScheduler {

    override fun enqueueSync() {
        // TODO: [8] Build NetworkType.CONNECTED constraints, exponential 15s backoff OneTimeWorkRequest<SyncWorker>, and enqueueUniqueWork("tasks_sync", APPEND_OR_REPLACE)
    }

    companion object {
        const val SYNC_WORK_NAME = "tasks_sync"
        private const val BACKOFF_DELAY_SECONDS = 15L
    }
}
