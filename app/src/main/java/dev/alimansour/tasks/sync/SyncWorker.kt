package dev.alimansour.tasks.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.alimansour.tasks.domain.error.SyncOutcome
import dev.alimansour.tasks.domain.repository.TaskRepository

/**
 * Background reconciliation worker (Slides 10, 17, 18):
 * - Runs only when connectivity is available via WorkManager constraints.
 * - Retries transient 5xx/network errors with exponential backoff.
 * - Succeeds after triaging permanent 4xx errors to [SyncStatus.FAILED].
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
    private val taskRepository: TaskRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return when (taskRepository.reconcileWithRemote()) {
            is SyncOutcome.Completed -> Result.success()
            is SyncOutcome.RetryableFailure -> Result.retry()
        }
    }
}
