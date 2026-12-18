package dev.alimansour.tasks.presentation

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import dev.alimansour.tasks.domain.model.SyncStatus
import dev.alimansour.tasks.domain.model.Task
import dev.alimansour.tasks.fakes.FakeDemoServerController
import dev.alimansour.tasks.fakes.FakeSyncErrorStore
import dev.alimansour.tasks.fakes.FakeSyncMonitor
import dev.alimansour.tasks.fakes.FakeTaskRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * Layer 2 (Slide 20): ViewModel Stream Tests with Turbine asserting ordered StateFlow & UiEffect emissions.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@DisplayName("Layer 2: TasksViewModel Turbine stream tests")
class TasksViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var repository: FakeTaskRepository
    private lateinit var syncMonitor: FakeSyncMonitor
    private lateinit var errorStore: FakeSyncErrorStore
    private lateinit var demoServerController: FakeDemoServerController

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        repository = FakeTaskRepository()
        syncMonitor = FakeSyncMonitor()
        errorStore = FakeSyncErrorStore()
        demoServerController = FakeDemoServerController()
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()): TasksViewModel =
        TasksViewModel(
            savedStateHandle = savedStateHandle,
            repository = repository,
            syncMonitor = syncMonitor,
            syncErrorStore = errorStore,
            demoServerController = demoServerController,
        )

    @Test
    fun `combines Room tasks, SavedStateHandle query, and SyncMonitor state into single UiState`() = runTest {
        val restoredHandle = SavedStateHandle(mapOf(TasksViewModel.KEY_QUERY to "Room"))
        repository.emitTasks(
            listOf(
                Task("1", "Configure Room SSOT", SyncStatus.SYNCED, 200L),
                Task("2", "Pack charger", SyncStatus.PENDING_CREATE, 100L),
            ),
        )
        val viewModel = createViewModel(restoredHandle)

        viewModel.uiState.test {
            val initial = awaitItem()
            assertThat(initial.query).isEqualTo("Room")
            assertThat(initial.tasks.map { it.id }).containsExactly("1")
            assertThat(initial.pendingCount).isEqualTo(1)
            assertThat(initial.isSyncing).isFalse()

            syncMonitor.setSyncing(true)
            assertThat(awaitItem().isSyncing).isTrue()

            viewModel.onIntent(TasksIntent.QueryChanged(""))
            val unfiltered = awaitItem()
            assertThat(unfiltered.tasks.map { it.id }).containsExactly("1", "2")
        }
    }

    @Test
    fun `saving a task writes optimistically and emits NavigateUp then ShowSnackbar effects`() = runTest {
        val viewModel = createViewModel()

        viewModel.effects.test {
            viewModel.onIntent(TasksIntent.Save("Test Airplane Mode"))

            assertThat(awaitItem()).isEqualTo(TasksEffect.NavigateUp)
            assertThat(awaitItem()).isEqualTo(TasksEffect.ShowSnackbar("Saved locally — queued for sync"))
        }

        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.tasks).hasSize(1)
            assertThat(state.tasks.first().title).isEqualTo("Test Airplane Mode")
            assertThat(state.tasks.first().syncStatus).isEqualTo(SyncStatus.PENDING_CREATE)
            assertThat(state.pendingCount).isEqualTo(1)
        }
    }

    @Test
    fun `state-backed sync error queue clears only the acknowledged error id`() = runTest {
        val viewModel = createViewModel()
        errorStore.report("t-1", "First error")
        errorStore.report("t-2", "Second error")

        viewModel.uiState.test {
            val withErrors = awaitItem()
            assertThat(withErrors.syncErrors).hasSize(2)

            val firstId = withErrors.syncErrors.first().id
            viewModel.onIntent(TasksIntent.DismissSyncError(firstId))

            val afterAck = awaitItem()
            assertThat(afterAck.syncErrors).hasSize(1)
            assertThat(afterAck.syncErrors.first().message).isEqualTo("Second error")

            viewModel.onIntent(TasksIntent.DismissSyncError(afterAck.syncErrors.first().id))
            assertThat(awaitItem().syncErrors).isEmpty()
        }
    }
}
