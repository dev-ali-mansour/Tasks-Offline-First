package dev.alimansour.tasks.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import dev.alimansour.tasks.domain.model.SyncStatus
import java.util.UUID

/**
 * Sync-aware Room schema (Slide 11):
 * - Client UUID acts as an idempotency key to prevent duplicate server rows.
 * - [syncStatus] tracks exact upload state per record.
 * - [updatedAt] drives deterministic Last-Write-Wins conflict resolution.
 * - [isDeleted] hides records locally until the server confirms removal.
 */
@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
)
