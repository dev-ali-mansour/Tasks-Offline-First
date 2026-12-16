package dev.alimansour.tasks.domain.repository

import dev.alimansour.tasks.domain.error.SyncOutcome
import dev.alimansour.tasks.domain.model.Task
import kotlinx.coroutines.flow.Flow

interface TaskRepository {
    fun observeTasks(): Flow<List<Task>>
    fun observePendingCount(): Flow<Int>
    suspend fun createTask(title: String): Task
    suspend fun updateTask(id: String, title: String)
    suspend fun deleteTask(id: String)
    suspend fun retryFailedTask(id: String)
    fun syncNow()
    suspend fun reconcileWithRemote(): SyncOutcome
}
