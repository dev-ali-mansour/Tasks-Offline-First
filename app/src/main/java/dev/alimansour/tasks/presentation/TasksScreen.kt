package dev.alimansour.tasks.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alimansour.tasks.R
import dev.alimansour.tasks.domain.model.SyncErrorMessage
import dev.alimansour.tasks.domain.model.SyncStatus
import dev.alimansour.tasks.domain.model.Task
import dev.alimansour.tasks.domain.sync.DemoServerMode
import dev.alimansour.tasks.presentation.components.DemoServerSheet
import dev.alimansour.tasks.presentation.components.SyncErrorBanner
import dev.alimansour.tasks.presentation.components.SyncStatusBanner
import dev.alimansour.tasks.presentation.components.TaskEditorSheet
import dev.alimansour.tasks.presentation.components.TaskRow
import dev.alimansour.tasks.ui.theme.TasksTheme
import kotlinx.collections.immutable.persistentListOf
import org.koin.androidx.compose.koinViewModel

/**
 * Stateful entry composable that connects [TasksViewModel] to the stateless [TasksContent].
 */
@Composable
fun TasksScreen(
    viewModel: TasksViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    ObserveAsEvents(viewModel.effects) { effect ->
        when (effect) {
            is TasksEffect.ShowSnackbar -> snackbarHostState.showSnackbar(effect.message)
            TasksEffect.NavigateUp -> viewModel.onIntent(TasksIntent.CloseEditor)
        }
    }

    TasksContent(
        state = uiState,
        snackbarHostState = snackbarHostState,
        onIntent = viewModel::onIntent,
    )
}

/**
 * Stateless screen composable (Slides 7, 19):
 * - Renders a single immutable [TasksUiState] snapshot.
 * - Uses stable client UUID keys in [LazyColumn] to keep recompositions under the 16ms budget.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksContent(
    state: TasksUiState,
    snackbarHostState: SnackbarHostState,
    onIntent: (TasksIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.tasks_screen_title),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                actions = {
                    IconButton(onClick = { onIntent(TasksIntent.SyncNow) }) {
                        Icon(
                            imageVector = Icons.Outlined.Sync,
                            contentDescription = stringResource(R.string.cd_sync_now),
                        )
                    }
                    IconButton(onClick = { onIntent(TasksIntent.OpenDemoSheet) }) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.cd_demo_server),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onIntent(TasksIntent.OpenCreateEditor) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.cd_add_task),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SyncStatusBanner(
                pendingCount = state.pendingCount,
                isSyncing = state.isSyncing,
                demoServerMode = state.demoServerMode,
                onOpenDemoSheet = { onIntent(TasksIntent.OpenDemoSheet) },
            )

            OutlinedTextField(
                value = state.query,
                onValueChange = { onIntent(TasksIntent.QueryChanged(it)) },
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onIntent(TasksIntent.QueryChanged("")) }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.syncErrors.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.syncErrors.forEach { error ->
                        SyncErrorBanner(
                            error = error,
                            onRetryTask = { taskId ->
                                onIntent(TasksIntent.DismissSyncError(error.id))
                                onIntent(TasksIntent.RetryFailed(taskId))
                            },
                            onDismiss = { onIntent(TasksIntent.DismissSyncError(error.id)) },
                        )
                    }
                }
            }

            if (state.tasks.isEmpty()) {
                EmptyTasksPlaceholder(
                    hasActiveQuery = state.query.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(
                        items = state.tasks,
                        key = { it.id },
                        contentType = { "task_row" },
                    ) { task ->
                        TaskRow(
                            task = task,
                            onEditClick = { onIntent(TasksIntent.OpenEditEditor(task)) },
                            onDeleteClick = { onIntent(TasksIntent.Delete(task.id)) },
                            onRetryClick = { onIntent(TasksIntent.RetryFailed(task.id)) },
                        )
                    }
                }
            }
        }
    }

    if (state.editor.isOpen) {
        TaskEditorSheet(
            editorState = state.editor,
            onDraftTitleChanged = { onIntent(TasksIntent.DraftTitleChanged(it)) },
            onSubmit = { onIntent(TasksIntent.SubmitEditor) },
            onDismiss = { onIntent(TasksIntent.CloseEditor) },
        )
    }

    if (state.isDemoSheetOpen) {
        DemoServerSheet(
            currentMode = state.demoServerMode,
            onSelectMode = { onIntent(TasksIntent.SetDemoServerMode(it)) },
            onSimulateConflict = { onIntent(TasksIntent.SimulateRemoteConflict(it)) },
            onSeedRemoteTask = { onIntent(TasksIntent.SeedRemoteTask) },
            onDismiss = { onIntent(TasksIntent.CloseDemoSheet) },
        )
    }
}

@Composable
private fun EmptyTasksPlaceholder(
    hasActiveQuery: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (hasActiveQuery) {
                    stringResource(R.string.empty_search_title)
                } else {
                    stringResource(R.string.empty_tasks_title)
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = if (hasActiveQuery) {
                    stringResource(R.string.empty_search_subtitle)
                } else {
                    stringResource(R.string.empty_tasks_subtitle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TasksContentPopulatedPreview() {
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

@Preview(showBackground = true)
@Composable
private fun TasksContentOfflineSyncPreview() {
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
                isSyncing = true,
                demoServerMode = DemoServerMode.OFFLINE,
            ),
            snackbarHostState = SnackbarHostState(),
            onIntent = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun TasksContentEmptyPreview() {
    TasksTheme {
        TasksContent(
            state = TasksUiState(),
            snackbarHostState = SnackbarHostState(),
            onIntent = {},
        )
    }
}
