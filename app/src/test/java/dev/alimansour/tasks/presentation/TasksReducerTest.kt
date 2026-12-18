package dev.alimansour.tasks.presentation

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import dev.alimansour.tasks.domain.model.SyncErrorMessage
import dev.alimansour.tasks.domain.model.SyncStatus
import dev.alimansour.tasks.domain.model.Task
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/**
 * Layer 1 (Slide 20): Pure Reducer Unit Tests running directly on the JVM with JUnit Jupiter.
 */
@DisplayName("Layer 1: TasksReducer pure unit tests")
class TasksReducerTest {

    private val reducer = TasksReducer()

    private val sampleTasks = listOf(
        Task("id-1", "Buy Espresso Beans", SyncStatus.SYNCED, 300L),
        Task("id-2", "Write Room DAO tests", SyncStatus.PENDING_CREATE, 200L),
        Task("id-3", "Review Room migration", SyncStatus.PENDING_UPDATE, 100L),
    )

    @Nested
    inner class StateReduction {

        @Test
        fun `returns all tasks when query is blank`() {
            val state = reducer.reduce(
                tasks = sampleTasks,
                query = "   ",
                pendingCount = 2,
                isSyncing = false,
            )

            assertThat(state.tasks.map { it.id }).containsExactly("id-1", "id-2", "id-3")
            assertThat(state.pendingCount).isEqualTo(2)
            assertThat(state.isSyncing).isFalse()
        }

        @Test
        fun `filters tasks case-insensitively and trims query`() {
            val state = reducer.reduce(
                tasks = sampleTasks,
                query = "  room ",
                pendingCount = 2,
                isSyncing = true,
            )

            assertThat(state.tasks.map { it.id }).containsExactly("id-2", "id-3")
            assertThat(state.query).isEqualTo("  room ")
            assertThat(state.isSyncing).isTrue()
        }

        @Test
        fun `clamps negative pending counts and preserves sync error queue`() {
            val error = SyncErrorMessage(id = "e-1", taskId = "id-2", message = "HTTP 422")
            val state = reducer.reduce(
                tasks = emptyList(),
                query = "",
                pendingCount = -4,
                isSyncing = false,
                syncErrors = listOf(error),
            )

            assertThat(state.tasks).isEmpty()
            assertThat(state.pendingCount).isEqualTo(0)
            assertThat(state.syncErrors).containsExactly(error)
        }
    }

    @Nested
    inner class EditorTransitions {

        @Test
        fun `opening create editor resets draft and editing id`() {
            val next = reducer.reduceEditor(EditorState(), TasksIntent.OpenCreateEditor)

            assertThat(next.isOpen).isTrue()
            assertThat(next.editingTaskId).isNull()
            assertThat(next.draftTitle).isEqualTo("")
            assertThat(next.canSubmit).isFalse()
        }

        @Test
        fun `opening edit editor pre-populates task title and id`() {
            val target = sampleTasks.first()
            val next = reducer.reduceEditor(EditorState(), TasksIntent.OpenEditEditor(target))

            assertThat(next.isOpen).isTrue()
            assertThat(next.editingTaskId).isEqualTo(target.id)
            assertThat(next.draftTitle).isEqualTo(target.title)
            assertThat(next.isEditing).isTrue()
            assertThat(next.canSubmit).isTrue()
        }

        @Test
        fun `submit closes editor only when draft is non-blank`() {
            val openBlank = EditorState(isOpen = true, draftTitle = "   ")
            assertThat(reducer.reduceEditor(openBlank, TasksIntent.SubmitEditor).isOpen).isTrue()

            val openValid = openBlank.copy(draftTitle = "Ship talk demo")
            assertThat(reducer.reduceEditor(openValid, TasksIntent.SubmitEditor).isOpen).isFalse()
        }
    }
}
