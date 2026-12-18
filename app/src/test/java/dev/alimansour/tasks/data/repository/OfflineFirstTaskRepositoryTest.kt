package dev.alimansour.tasks.data.repository

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import dev.alimansour.tasks.data.local.TasksDatabase
import dev.alimansour.tasks.data.remote.DemoRemoteTaskDataSource
import dev.alimansour.tasks.domain.error.SyncOutcome
import dev.alimansour.tasks.domain.model.SyncStatus
import dev.alimansour.tasks.domain.sync.DemoServerMode
import dev.alimansour.tasks.fakes.FakeSyncErrorStore
import dev.alimansour.tasks.fakes.FakeSyncScheduler
import dev.alimansour.tasks.sync.ConflictResolver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Layer 3 integration tests verifying optimistic writes, 5xx retry triage,
 * 4xx permanent FAILED marking, soft-delete confirmation, and atomic LWW merges
 * against a real in-memory Room database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OfflineFirstTaskRepositoryTest {

    private lateinit var database: TasksDatabase
    private lateinit var remote: DemoRemoteTaskDataSource
    private lateinit var scheduler: FakeSyncScheduler
    private lateinit var errorStore: FakeSyncErrorStore
    private lateinit var repository: OfflineFirstTaskRepository
    private var nowMillis = 1_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TasksDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        remote = DemoRemoteTaskDataSource(
            simulatedLatencyMs = 0L,
            clock = { nowMillis },
            seedInitialTasks = false,
        )
        scheduler = FakeSyncScheduler()
        errorStore = FakeSyncErrorStore()
        repository = OfflineFirstTaskRepository(
            database = database,
            taskDao = database.taskDao(),
            remoteDataSource = remote,
            syncScheduler = scheduler,
            syncErrorStore = errorStore,
            conflictResolver = ConflictResolver(),
            clock = { nowMillis },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun optimisticCreate_writesPendingLocally_andSyncMarksRowSynced() = runTest {
        val created = repository.createTask("Build for the elevator")

        assertThat(created.syncStatus).isEqualTo(SyncStatus.PENDING_CREATE)
        assertThat(scheduler.enqueuedCount).isEqualTo(1)
        assertThat(repository.observePendingCount().first()).isEqualTo(1)

        val outcome = repository.reconcileWithRemote()

        assertThat(outcome).isInstanceOf(SyncOutcome.Completed::class)
        assertThat(repository.observePendingCount().first()).isEqualTo(0)
        assertThat(database.taskDao().getById(created.id)?.syncStatus).isEqualTo(SyncStatus.SYNCED)
    }

    @Test
    fun server503_returnsRetryableFailure_andKeepsRowPending() = runTest {
        remote.setMode(DemoServerMode.SERVER_503)
        val created = repository.createTask("Retry me with backoff")

        val outcome = repository.reconcileWithRemote()

        assertThat(outcome).isInstanceOf(SyncOutcome.RetryableFailure::class)
        assertThat(database.taskDao().getById(created.id)?.syncStatus).isEqualTo(SyncStatus.PENDING_CREATE)
        assertThat(errorStore.errors.value).isEmpty()
    }

    @Test
    fun client422_marksRowFailed_andQueuesStateBackedSyncError() = runTest {
        remote.setMode(DemoServerMode.CLIENT_422)
        val created = repository.createTask("Invalid payload")

        val outcome = repository.reconcileWithRemote()

        assertThat(outcome).isInstanceOf(SyncOutcome.Completed::class)
        assertThat(database.taskDao().getById(created.id)?.syncStatus).isEqualTo(SyncStatus.FAILED)
        assertThat(errorStore.errors.value).hasSize(1)
        assertThat(errorStore.errors.value.first().taskId).isEqualTo(created.id)
    }

    @Test
    fun softDelete_hidesLocallyImmediately_andHardDeletesAfterServerConfirms() = runTest {
        val created = repository.createTask("Temporary task")
        repository.reconcileWithRemote()

        nowMillis += 1_000L
        repository.deleteTask(created.id)

        // Hidden from UI Flow immediately, still present in Room as soft-deleted pending sync
        assertThat(repository.observeTasks().first()).isEmpty()
        assertThat(database.taskDao().getById(created.id)?.isDeleted).isEqualTo(true)

        // After remote confirms delete, Room hard-deletes the row inside withTransaction
        repository.reconcileWithRemote()
        assertThat(database.taskDao().getById(created.id)).isNull()
    }

    @Test
    fun conflictMerge_appliesLastWriteWinsByTimestamp() = runTest {
        val created = repository.createTask("Original title")
        repository.reconcileWithRemote()

        // Remote edit with newer timestamp wins on pull
        remote.injectRemoteConflict(newerThanLocal = true)
        repository.reconcileWithRemote()
        assertThat(database.taskDao().getById(created.id)?.title).isEqualTo("Original title [Remote Newer]")
    }
}
