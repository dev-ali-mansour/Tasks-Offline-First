package dev.alimansour.tasks.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Reactive Room DAO (Slide 12):
 * - [observeTasks] pushes live Flow emissions whenever the table mutates.
 * - [upsert] inserts or updates without conflict boilerplate.
 * - [getPendingSync] lets WorkManager fetch only unsynced rows.
 */
@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Upsert
    suspend fun upsert(task: TaskEntity)

    @Query("SELECT * FROM tasks WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<TaskEntity>

    @Query("SELECT COUNT(*) FROM tasks WHERE syncStatus != 'SYNCED'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: String): TaskEntity?

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun hardDelete(id: String)

    @Upsert
    suspend fun upsertAll(tasks: List<TaskEntity>)
}
