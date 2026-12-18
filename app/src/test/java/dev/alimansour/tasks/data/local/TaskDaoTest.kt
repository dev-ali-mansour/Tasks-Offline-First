package dev.alimansour.tasks.data.local

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import dev.alimansour.tasks.domain.model.SyncStatus
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Layer 3 (Slide 20): In-Memory Room Database Tests validating DAO queries,
 * @Upsert semantics, soft deletes, and syncStatus flags on the JVM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TaskDaoTest {

    private lateinit var database: TasksDatabase
    private lateinit var dao: TaskDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TasksDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.taskDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun observeTasks_excludesSoftDeletedRows_andOrdersByUpdatedAtDescending() = runTest {
        dao.observeTasks().test {
            assertThat(awaitItem()).isEqualTo(emptyList())

            dao.upsert(TaskEntity(id = "a", title = "Older", updatedAt = 100L))
            assertThat(awaitItem().map { it.id }).containsExactly("a")

            dao.upsert(TaskEntity(id = "b", title = "Newer", updatedAt = 200L))
            assertThat(awaitItem().map { it.id }).containsExactly("b", "a")

            // Soft-deleting "b" hides it immediately from observeTasks()
            dao.upsert(
                TaskEntity(
                    id = "b",
                    title = "Newer",
                    syncStatus = SyncStatus.PENDING_UPDATE,
                    updatedAt = 300L,
                    isDeleted = true,
                ),
            )
            assertThat(awaitItem().map { it.id }).containsExactly("a")
        }
    }

    @Test
    fun getPendingSync_returnsOnlyRowsWhereSyncStatusIsNotSynced() = runTest {
        dao.upsert(TaskEntity(id = "synced", title = "Synced", syncStatus = SyncStatus.SYNCED, updatedAt = 100L))
        dao.upsert(TaskEntity(id = "create", title = "Create", syncStatus = SyncStatus.PENDING_CREATE, updatedAt = 200L))
        dao.upsert(TaskEntity(id = "update", title = "Update", syncStatus = SyncStatus.PENDING_UPDATE, updatedAt = 300L))
        dao.upsert(TaskEntity(id = "failed", title = "Failed", syncStatus = SyncStatus.FAILED, updatedAt = 400L))

        val pendingIds = dao.getPendingSync().map { it.id }.toSet()

        assertThat(pendingIds).isEqualTo(setOf("create", "update", "failed"))
    }

    @Test
    fun upsert_updatesExistingRowInPlaceWithoutDuplicatingClientUuid() = runTest {
        val original = TaskEntity(
            id = "client-uuid-42",
            title = "Draft",
            syncStatus = SyncStatus.PENDING_CREATE,
            updatedAt = 100L,
        )
        dao.upsert(original)
        dao.upsert(original.copy(title = "Final", syncStatus = SyncStatus.SYNCED, updatedAt = 200L))

        val stored = dao.getById("client-uuid-42")
        assertThat(stored?.title).isEqualTo("Final")
        assertThat(stored?.syncStatus).isEqualTo(SyncStatus.SYNCED)
        assertThat(dao.getPendingSync()).isEqualTo(emptyList())
    }
}
