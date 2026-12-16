package dev.alimansour.tasks.domain.model

import java.util.UUID

/**
 * State-backed error entry with an explicit ID for guaranteed delivery and
 * acknowledgment across configuration changes (Slide 16).
 */
data class SyncErrorMessage(
    val id: String = UUID.randomUUID().toString(),
    val taskId: String? = null,
    val message: String,
)
