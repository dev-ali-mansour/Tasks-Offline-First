package dev.alimansour.tasks.domain.model

/**
 * Tracks the exact upload state per record in Room (Slide 11).
 */
enum class SyncStatus {
    SYNCED,
    PENDING_CREATE,
    PENDING_UPDATE,
    FAILED,
}
