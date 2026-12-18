package dev.alimansour.tasks.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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

/**
 * Instrumented Layer 3 test running against real Android SQLite on a device or emulator.
 */
@RunWith(AndroidJUnit4::class)
class TaskDaoInstrumentedTest {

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
    fun observeTasks_emitsReactiveUpdatesAndFiltersSoftDeletes() = runTest {
        dao.observeTasks().test {
            assertThat(awaitItem()).isEqualTo(emptyList())

            val entity = TaskEntity(
                id = "instrumented-uuid-1",
                title = "Verified on Android SQLite",
                syncStatus = SyncStatus.PENDING_CREATE,
                updatedAt = 500L,
            )
            dao.upsert(entity)
            assertThat(awaitItem().map { it.id }).containsExactly("instrumented-uuid-1")

            dao.upsert(entity.copy(isDeleted = true, syncStatus = SyncStatus.PENDING_UPDATE))
            assertThat(awaitItem()).isEqualTo(emptyList())
        }
    }
}
