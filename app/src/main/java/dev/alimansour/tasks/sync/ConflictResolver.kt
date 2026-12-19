package dev.alimansour.tasks.sync

import dev.alimansour.tasks.data.local.TaskEntity
import dev.alimansour.tasks.data.local.toSyncedEntity
import dev.alimansour.tasks.data.remote.RemoteTaskDto
import dev.alimansour.tasks.domain.model.SyncStatus

sealed interface MergeDecision {
    data object KeepLocal : MergeDecision
    data class AcceptRemote(val entity: TaskEntity) : MergeDecision
    data class HardDeleteLocal(val id: String) : MergeDecision
}

/**
 * Deterministic Last-Write-Wins merge policy driven by [TaskEntity.updatedAt] (Slide 18).
 */
class ConflictResolver {
    fun resolve(local: TaskEntity?, remote: RemoteTaskDto): MergeDecision {
        // TODO: [9] Compare updatedAt timestamps (Last-Write-Wins), protect newer local pending edits, and handle remote soft deletes
        return if (remote.isDeleted) {
            MergeDecision.KeepLocal
        } else {
            MergeDecision.AcceptRemote(remote.toSyncedEntity())
        }
    }
}
