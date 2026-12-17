package dev.alimansour.tasks.data.remote

import dev.alimansour.tasks.domain.error.RemoteResult

data class RemoteTaskDto(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
)

/**
 * Remote API abstraction behind the offline-first repository.
 * Swap [DemoRemoteTaskDataSource] with a Ktor or Retrofit implementation without
 * touching Room, ViewModel, or Compose UI.
 */
interface TaskRemoteDataSource {
    suspend fun upsertTask(task: RemoteTaskDto): RemoteResult<RemoteTaskDto>
    suspend fun deleteTask(id: String): RemoteResult<Unit>
    suspend fun fetchAllTasks(): RemoteResult<List<RemoteTaskDto>>
}
