package dev.alimansour.tasks.domain.model

/**
 * Pure domain model exposed to the presentation layer.
 */
data class Task(
    val id: String,
    val title: String,
    val syncStatus: SyncStatus,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
)
