package dev.alimansour.tasks.sync

import androidx.work.WorkInfo
import androidx.work.WorkManager
import dev.alimansour.tasks.domain.sync.SyncMonitor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Exposes live WorkManager running status to [TasksViewModel] (Slide 14).
 */
class WorkManagerSyncMonitor(
    workManager: WorkManager,
) : SyncMonitor {

    override val isSyncing: Flow<Boolean> = workManager
        .getWorkInfosForUniqueWorkFlow(WorkManagerSyncScheduler.SYNC_WORK_NAME)
        .map { workInfos ->
            workInfos.any { it.state == WorkInfo.State.RUNNING }
        }
        .distinctUntilChanged()
}
