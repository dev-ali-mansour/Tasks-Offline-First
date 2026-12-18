package dev.alimansour.tasks.presentation

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import dev.alimansour.tasks.domain.model.SyncErrorMessage
import dev.alimansour.tasks.domain.model.SyncStatus
import dev.alimansour.tasks.domain.model.Task
import dev.alimansour.tasks.domain.sync.DemoServerMode
import dev.alimansour.tasks.ui.theme.TasksTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xxhdpi", application = Application::class)
class TasksContentUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun maybeSaveScreenshot(fileName: String) {
        val outputDir = System.getProperty("codelab.screenshots.dir") ?: return
        val dir = File(outputDir).apply { mkdirs() }
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir, fileName)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    @Test
    fun rendersPopulatedStateWithSyncStatusesAndErrorBanner() {
        composeRule.setContent {
            TasksTheme {
                TasksContent(
                    state = TasksUiState(
                        tasks = persistentListOf(
                            Task(
                                id = "11111111-1111-4111-8111-111111111111",
                                title = "Prepare DevFest GDG Cairo live demo",
                                syncStatus = SyncStatus.SYNCED,
                                updatedAt = 1_760_000_000_000L,
                            ),
                            Task(
                                id = "22222222-2222-4222-8222-222222222222",
                                title = "Verify Airplane Mode writes persist in Room",
                                syncStatus = SyncStatus.PENDING_CREATE,
                                updatedAt = 1_760_000_120_000L,
                            ),
                            Task(
                                id = "33333333-3333-4333-8333-333333333333",
                                title = "Update conflict merge slides",
                                syncStatus = SyncStatus.FAILED,
                                updatedAt = 1_760_000_240_000L,
                            ),
                        ),
                        pendingCount = 2,
                        isSyncing = false,
                        syncErrors = persistentListOf(
                            SyncErrorMessage(
                                id = "err-1",
                                taskId = "33333333-3333-4333-8333-333333333333",
                                message = "Server rejected \"Update conflict merge slides\" (HTTP 422)",
                            ),
                        ),
                        demoServerMode = DemoServerMode.CLIENT_422,
                    ),
                    snackbarHostState = SnackbarHostState(),
                    onIntent = {},
                )
            }
        }

        composeRule.onNodeWithText("Prepare DevFest GDG Cairo live demo").assertIsDisplayed()
        composeRule.onNodeWithText("2 pending in Room").assertIsDisplayed()
        maybeSaveScreenshot("populated.png")
    }

    @Test
    fun rendersOfflineModeWithQueryFilterAndPendingTasks() {
        composeRule.setContent {
            TasksTheme {
                TasksContent(
                    state = TasksUiState(
                        tasks = persistentListOf(
                            Task(
                                id = "11111111-1111-4111-8111-111111111111",
                                title = "Verify Airplane Mode writes persist in Room",
                                syncStatus = SyncStatus.PENDING_CREATE,
                                updatedAt = 1_760_000_120_000L,
                            ),
                            Task(
                                id = "22222222-2222-4222-8222-222222222222",
                                title = "Review Room withTransaction merge",
                                syncStatus = SyncStatus.PENDING_UPDATE,
                                updatedAt = 1_760_000_060_000L,
                            ),
                        ),
                        query = "Room",
                        pendingCount = 2,
                        isSyncing = false,
                        demoServerMode = DemoServerMode.OFFLINE,
                    ),
                    snackbarHostState = SnackbarHostState(),
                    onIntent = {},
                )
            }
        }

        composeRule.onNodeWithText("Review Room withTransaction merge").assertIsDisplayed()
        composeRule.onNodeWithText("Server: Offline (No Network)").assertIsDisplayed()
        maybeSaveScreenshot("offline.png")
    }

    @Test
    fun rendersEmptyStatePlaceholder() {
        composeRule.setContent {
            TasksTheme {
                TasksContent(
                    state = TasksUiState(),
                    snackbarHostState = SnackbarHostState(),
                    onIntent = {},
                )
            }
        }

        composeRule.onNodeWithText("No tasks yet").assertIsDisplayed()
        maybeSaveScreenshot("empty.png")
    }
}
