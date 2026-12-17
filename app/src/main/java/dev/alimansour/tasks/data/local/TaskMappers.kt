package dev.alimansour.tasks.data.local

import dev.alimansour.tasks.data.remote.RemoteTaskDto
import dev.alimansour.tasks.domain.model.SyncStatus
import dev.alimansour.tasks.domain.model.Task

fun TaskEntity.toDomain(): Task = Task(
    id = id,
    title = title,
    syncStatus = syncStatus,
    updatedAt = updatedAt,
    isDeleted = isDeleted,
)

fun Task.toEntity(): TaskEntity = TaskEntity(
    id = id,
    title = title,
    syncStatus = syncStatus,
    updatedAt = updatedAt,
    isDeleted = isDeleted,
)

fun TaskEntity.toRemoteDto(): RemoteTaskDto = RemoteTaskDto(
    id = id,
    title = title,
    updatedAt = updatedAt,
    isDeleted = isDeleted,
)

fun RemoteTaskDto.toSyncedEntity(): TaskEntity = TaskEntity(
    id = id,
    title = title,
    syncStatus = SyncStatus.SYNCED,
    updatedAt = updatedAt,
    isDeleted = isDeleted,
)
