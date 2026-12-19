id: offline-first-mvi-tasks-codelab
summary: "Build a resilient offline-first Android app with Kotlin 2.x, Unidirectional MVI, Room as Single Source of Truth, and WorkManager."
authors: Ali Mansour
updated: 2026-12-19
status: Published
categories: android, kotlin, room, mvi, compose
tags: android, offline-first, mvi, kotlin, room, workmanager, compose
environments: web
source: https://github.com/dev-ali-mansour/Tasks-Offline-First
feedback link: https://github.com/dev-ali-mansour/Tasks-Offline-First/issues
analytics account: ""
home: https://dev-ali-mansour.github.io/Tasks-Offline-First/

# Offline-First MVI: Building Resilient Apps with Kotlin 2.x and Room

## Introduction

Duration: 4:00

### About this codelab

**Last Updated:** December 19, 2026

**Author:** Ali Mansour

**Source:** [GitHub Repository](https://github.com/dev-ali-mansour/Tasks-Offline-First)

**Feedback:** [Submit Issues](https://github.com/dev-ali-mansour/Tasks-Offline-First/issues)

---

Online-only mobile apps fail as soon as the user steps into an elevator or rides a subway: screens freeze on endless spinners, flaky 4G drops unsaved edits, and users abandon the app.

In this hands-on codelab, companion to the DevFest GDG Cairo 2026 talk *"Offline-First MVI: Building Resilient Apps with Kotlin 2.x and Room"*, you will take the compiling `starter` branch of the **Offline Tasks** Android app and complete 10 numbered `TODO` checkpoints to make every read, write, sync retry, and conflict merge resilient offline.

<p>
  <img src="./images/populated.png" width="260" alt="Tasks screen with synced, pending, and failed items"/>
  <img src="./images/offline.png" width="260" alt="Offline mode with active search filter and syncing banner"/>
  <img src="./images/empty.png" width="260" alt="Empty state explaining offline-first Room writes"/>
</p>

### What you'll build

* A sync-aware **Room** schema using client-generated UUIDs, `SyncStatus` tracking, timestamps, and soft deletes.
* Reactive `Flow` DAOs and `@Upsert` writes with zero UI spinners waiting on HTTP.
* A pure **MVI Reducer** and reactive `TasksViewModel` combining Room, `SavedStateHandle`, WorkManager status, and a state-backed error queue.
* A network-gated **WorkManager** `SyncWorker` with exponential backoff, 5xx vs 4xx error triage, Last-Write-Wins timestamp merges, and atomic `withTransaction` writes.
* A passing 3-layer test suite (**JUnit Jupiter**, **Turbine**, and **Room in-memory testing**).

### What you'll learn

- The difference between read-only caching and true offline-first architecture (Room as Single Source of Truth).
- How Kotlin 2.x (K2 compiler, exhaustive `when`, Strong Skipping, KSP 2 + Room) removes MVI and Compose boilerplate.
- How to handle one-time UI effects safely with a buffered `Channel` vs a state-backed error queue with explicit ID acknowledgment.
- How to test pure reducers, `StateFlow` streams, and Room DAOs deterministically without an emulator.

### What you'll need

* Kotlin and Jetpack Compose fundamentals.
* Android Studio (or command-line JDK 21+ with Android SDK 37.2).
* Git installed locally.

---

## Getting Set Up

Duration: 6:00

### 1. Clone the repository and switch to `starter`

Clone the repository and check out the `starter` branch, which compiles out of the box and contains 10 numbered `TODO` markers:

```bash
git clone https://github.com/dev-ali-mansour/Tasks-Offline-First.git
cd Tasks-Offline-First
git checkout starter
```

> aside positive
> **Tip:** The completed reference solution lives on the `main` branch if you ever want to compare your changes.

### 2. Verify Java and Gradle build

Ensure JDK 21 or newer is active:

```bash
java -version
```

Build the debug APK to confirm your environment is ready:

```bash
./gradlew :app:assembleDebug
```

### 3. Run the 3-layer test suite (baseline)

Run the JVM unit and in-memory Room tests:

```bash
./gradlew :app:testDebugUnitTest
```

On the `starter` branch, the project compiles cleanly, while tests in `TasksReducerTest`, `ConflictResolverTest`, `TasksViewModelTest`, `TaskDaoTest`, and `OfflineFirstTaskRepositoryTest` fail because the 10 `TODO` items are still stubs. By the end of this codelab, every single test will pass.

---

## Sync-Aware Room Schema

Duration: 5:00

True offline-first apps never wait on the backend to assign primary keys or track upload progress. Every row in Room carries four metadata pieces:

1. **Client UUID (`id`)**: Acts as an idempotency key so retrying an upload never creates duplicate server rows.
2. **`syncStatus`**: Tracks whether a record is `SYNCED`, `PENDING_CREATE`, `PENDING_UPDATE`, or `FAILED`.
3. **`updatedAt`**: Epoch timestamp driving deterministic Last-Write-Wins conflict resolution.
4. **`isDeleted`**: Soft-delete flag that hides rows locally until the server confirms removal.

### Complete `TODO [1]` in `TaskEntity.kt`

Open `app/src/main/java/dev/alimansour/tasks/data/local/TaskEntity.kt`.

**Replace this:**

```kotlin
@Entity(tableName = "tasks")
data class TaskEntity(
    // TODO: [1] Add sync-aware defaults: Client UUID id, PENDING_CREATE syncStatus, and System.currentTimeMillis() updatedAt
    @PrimaryKey val id: String = "",
    val title: String,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val updatedAt: Long = 0L,
    val isDeleted: Boolean = false,
)
```

**With this:**

```kotlin
@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
)
```

`SyncStatusConverter` stores `SyncStatus.name` as text (`SYNCED`, `PENDING_CREATE`, `PENDING_UPDATE`, `FAILED`), which keeps SQL queries human-readable.

---

## Reactive DAO with Flow & @Upsert

Duration: 5:00

Room pushes live emissions whenever the `tasks` table changes. The UI only ever observes non-deleted rows, while WorkManager queries only rows that still need upload.

Open `app/src/main/java/dev/alimansour/tasks/data/local/TaskDao.kt`.

### Complete `TODO [2]` — Exclude soft-deleted rows and order newest first

**Replace this:**

```kotlin
    // TODO: [2] Exclude soft-deleted rows (isDeleted = 0) and order by updatedAt DESC
    @Query("SELECT * FROM tasks")
    fun observeTasks(): Flow<List<TaskEntity>>
```

**With this:**

```kotlin
    @Query("SELECT * FROM tasks WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun observeTasks(): Flow<List<TaskEntity>>
```

### Complete `TODO [3]` — Query only unsynced rows for the background worker

**Replace this:**

```kotlin
    // TODO: [3] Fetch only rows that are not yet synced (syncStatus != 'SYNCED')
    @Query("SELECT * FROM tasks")
    suspend fun getPendingSync(): List<TaskEntity>
```

**With this:**

```kotlin
    @Query("SELECT * FROM tasks WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<TaskEntity>
```

### Verify Layer 3 DAO tests

Run `TaskDaoTest` now:

```bash
./gradlew :app:testDebugUnitTest --tests "dev.alimansour.tasks.data.local.TaskDaoTest"
```

All three in-memory Room DAO tests should now pass.

---

## Pure MVI Reducer

Duration: 6:00

Loose MVVM screens often spread UI flags across four independent `MutableStateFlow`s (`items`, `isLoading`, `isSyncing`, `errorMsg`), making contradictory states like `isLoading = true` and `errorMsg = "Timeout"` easy to hit.

Unidirectional MVI replaces those streams with one immutable `TasksUiState` computed by a pure, deterministic `TasksReducer`. Because `TasksReducer` has zero Android dependencies, Layer 1 tests run in milliseconds on the JVM.

### Complete `TODO [4]` in `TasksReducer.kt`

Open `app/src/main/java/dev/alimansour/tasks/presentation/TasksReducer.kt`.

**Replace this:**

```kotlin
        // TODO: [4] Filter tasks case-insensitively using trimmed query and clamp negative pendingCount
        val visibleTasks = tasks
        val safePendingCount = pendingCount
```

**With this:**

```kotlin
        val normalizedQuery = query.trim()
        val visibleTasks = if (normalizedQuery.isEmpty()) {
            tasks
        } else {
            tasks.filter { task ->
                task.title.contains(normalizedQuery, ignoreCase = true)
            }
        }
        val safePendingCount = pendingCount.coerceAtLeast(0)
```

Notice `TasksUiState` is annotated with `@Immutable` and stores `ImmutableList<Task>` (`kotlinx-collections-immutable`) so Compose's Strong Skipping mode avoids recomposing unchanged rows during rapid Room emissions.

### Verify Layer 1 Reducer tests

```bash
./gradlew :app:testDebugUnitTest --tests "dev.alimansour.tasks.presentation.TasksReducerTest"
```

All pure reducer tests should pass.

---

## Reactive State Composition & Safe One-Time Events

Duration: 8:00

In `TasksViewModel`, Room's reactive `Flow`, the process-death-safe search query from `SavedStateHandle`, WorkManager's `isSyncing` stream, and the state-backed `SyncErrorStore` are merged via `combine(...)` into a single `StateFlow<TasksUiState>`.

For one-time events, we use two different mechanisms depending on criticality:

| Mechanism | Rotation Safe | Best Fit |
|---|---|---|
| `SharedFlow(replay = 0)` | Drops events | Avoid for critical UI |
| Buffered `Channel` | Suspends safely | Navigation (`NavigateUp`) & transient snackbars |
| State-backed queue | Guaranteed delivery | Sync errors with explicit ID acknowledgment |

Open `app/src/main/java/dev/alimansour/tasks/presentation/TasksViewModel.kt`.

### Complete `TODO [5]` — Wire `queryFlow` and `syncMonitor.isSyncing` into `combine`

**Replace this:**

```kotlin
    // TODO: [5] Combine repository.observeTasks(), queryFlow from SavedStateHandle, pendingCount, syncMonitor.isSyncing, and syncErrorStore.errors
    private val coreInputs = combine(
        repository.observeTasks(),
        MutableStateFlow(""),
        repository.observePendingCount(),
        MutableStateFlow(false),
        syncErrorStore.errors,
    ) { tasks, query, pendingCount, isSyncing, syncErrors ->
        CoreInputs(tasks, query, pendingCount, isSyncing, syncErrors)
    }
```

**With this:**

```kotlin
    private val coreInputs = combine(
        repository.observeTasks(),
        queryFlow,
        repository.observePendingCount(),
        syncMonitor.isSyncing,
        syncErrorStore.errors,
    ) { tasks, query, pendingCount, isSyncing, syncErrors ->
        CoreInputs(tasks, query, pendingCount, isSyncing, syncErrors)
    }
```

### Complete `TODO [6a]` & `TODO [6b]` — Acknowledge sync errors by ID and emit buffered `Channel` effects

In `onIntent`, **replace this:**

```kotlin
            // TODO: [6a] Acknowledge the dismissed sync error by explicit ID in syncErrorStore
            is TasksIntent.DismissSyncError -> Unit
```

**With this:**

```kotlin
            is TasksIntent.DismissSyncError -> syncErrorStore.acknowledge(intent.errorId)
```

In `saveTask`, **replace this:**

```kotlin
        viewModelScope.launch {
            repository.createTask(trimmed)
            editorState.value = EditorState()
            // TODO: [6b] Send NavigateUp and ShowSnackbar effects through the buffered Channel
        }
```

**With this:**

```kotlin
        viewModelScope.launch {
            repository.createTask(trimmed)
            editorState.value = EditorState()
            _effects.send(TasksEffect.NavigateUp)
            _effects.send(TasksEffect.ShowSnackbar("Saved locally — queued for sync"))
        }
```

### Verify Layer 2 ViewModel Turbine tests

```bash
./gradlew :app:testDebugUnitTest --tests "dev.alimansour.tasks.presentation.TasksViewModelTest"
```

All Turbine `StateFlow` and `TasksEffect` stream tests should pass.

---

## Optimistic Writes & Soft Deletes

Duration: 6:00

In an offline-first app, deleting a task must vanish from the UI in 0ms—even in Airplane Mode—without erasing the tombstone before the server knows the row was deleted.

If you hard-delete locally right away, the next pull sync from the server will resurrect the deleted task. Marking `isDeleted = true` and `syncStatus = SyncStatus.PENDING_UPDATE` hides the row from `observeTasks()` immediately while keeping it in `getPendingSync()` until the server confirms deletion.

### Complete `TODO [7]` in `OfflineFirstTaskRepository.kt`

Open `app/src/main/java/dev/alimansour/tasks/data/repository/OfflineFirstTaskRepository.kt`.

**Replace this:**

```kotlin
    override suspend fun deleteTask(id: String) {
        // TODO: [7] Soft-delete locally (isDeleted = true, syncStatus = PENDING_UPDATE) and enqueue sync
        taskDao.hardDelete(id)
    }
```

**With this:**

```kotlin
    override suspend fun deleteTask(id: String) {
        val existing = taskDao.getById(id) ?: return
        taskDao.upsert(
            existing.copy(
                isDeleted = true,
                syncStatus = SyncStatus.PENDING_UPDATE,
                updatedAt = clock(),
            ),
        )
        syncScheduler.enqueueSync()
    }
```

---

## Network-Gated WorkManager Sync

Duration: 5:00

WorkManager guarantees that queued offline mutations eventually reconcile when the device regains connectivity—even if the user closes the app or reboots the phone.

Three configuration choices keep background sync well-behaved:

* `NetworkType.CONNECTED`: The worker never wakes up in Airplane Mode.
* `BackoffPolicy.EXPONENTIAL` (15s initial delay): Recovers smoothly from 5xx spikes or timeouts.
* `enqueueUniqueWork("tasks_sync", ExistingWorkPolicy.APPEND_OR_REPLACE, request)`: Prevents overlapping duplicate sync jobs while still scheduling a follow-up run if new edits happen mid-sync.

### Complete `TODO [8]` in `WorkManagerSyncScheduler.kt`

Open `app/src/main/java/dev/alimansour/tasks/sync/WorkManagerSyncScheduler.kt`.

**Replace this:**

```kotlin
    override fun enqueueSync() {
        // TODO: [8] Build NetworkType.CONNECTED constraints, exponential 15s backoff OneTimeWorkRequest<SyncWorker>, and enqueueUniqueWork("tasks_sync", APPEND_OR_REPLACE)
    }
```

**With this:**

```kotlin
    override fun enqueueSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_DELAY_SECONDS, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniqueWork(
            SYNC_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }
```

---

## Error Triage, LWW Conflicts & Atomic `withTransaction`

Duration: 8:00

Reconciliation has two tricky edge cases:

1. **Conflicts**: What if another device edited the same task while this phone was offline? Comparing `updatedAt` timestamps (Last-Write-Wins) keeps local unsynced edits safe unless the remote copy is strictly newer.
2. **Error triage & atomicity**: Transient `5xx` or network errors should return `RetryableFailure` so `SyncWorker` returns `Result.retry()`. Permanent `4xx` rejections must mark the row `SyncStatus.FAILED` and report a state-backed error instead of retrying forever. All database reconciliation writes run inside `database.withTransaction` so Room emits one consistent snapshot.

### Complete `TODO [9]` in `ConflictResolver.kt`

Open `app/src/main/java/dev/alimansour/tasks/sync/ConflictResolver.kt`.

**Replace this:**

```kotlin
    fun resolve(local: TaskEntity?, remote: RemoteTaskDto): MergeDecision {
        // TODO: [9] Compare updatedAt timestamps (Last-Write-Wins), protect newer local pending edits, and handle remote soft deletes
        return if (remote.isDeleted) {
            MergeDecision.KeepLocal
        } else {
            MergeDecision.AcceptRemote(remote.toSyncedEntity())
        }
    }
```

**With this:**

```kotlin
    fun resolve(local: TaskEntity?, remote: RemoteTaskDto): MergeDecision {
        if (local == null) {
            return if (remote.isDeleted) {
                MergeDecision.KeepLocal
            } else {
                MergeDecision.AcceptRemote(remote.toSyncedEntity())
            }
        }

        val hasLocalUnsyncedEdit = local.syncStatus != SyncStatus.SYNCED
        val remoteIsNewer = remote.updatedAt > local.updatedAt

        if (hasLocalUnsyncedEdit && !remoteIsNewer) {
            return MergeDecision.KeepLocal
        }

        if (remote.isDeleted) {
            return if (remote.updatedAt >= local.updatedAt) {
                MergeDecision.HardDeleteLocal(local.id)
            } else {
                MergeDecision.KeepLocal
            }
        }

        return if (remote.updatedAt >= local.updatedAt) {
            MergeDecision.AcceptRemote(remote.toSyncedEntity())
        } else {
            MergeDecision.KeepLocal
        }
    }
```

### Complete `TODO [10]` in `OfflineFirstTaskRepository.kt`

Open `app/src/main/java/dev/alimansour/tasks/data/repository/OfflineFirstTaskRepository.kt`.

**Replace this:**

```kotlin
    override suspend fun reconcileWithRemote(): SyncOutcome {
        // TODO: [10] Push pending rows (triage 5xx -> RetryableFailure vs 4xx -> FAILED + SyncErrorStore) and pull/merge remote rows atomically inside database.withTransaction
        return SyncOutcome.Completed(pushedCount = 0, pulledCount = 0, failedCount = 0)
    }
```

**With this:**

```kotlin
    override suspend fun reconcileWithRemote(): SyncOutcome {
        val pendingItems = taskDao.getPendingSync()
            .filter { it.syncStatus != SyncStatus.FAILED }

        var pushedCount = 0
        var failedCount = 0
        var transientFailure: SyncError? = null

        for (pending in pendingItems) {
            val result = if (pending.isDeleted) {
                remoteDataSource.deleteTask(pending.id)
            } else {
                remoteDataSource.upsertTask(pending.toRemoteDto())
            }

            when (result) {
                is RemoteResult.Success -> {
                    database.withTransaction {
                        val latestLocal = taskDao.getById(pending.id)
                        if (latestLocal != null && latestLocal.updatedAt == pending.updatedAt) {
                            if (latestLocal.isDeleted) {
                                taskDao.hardDelete(latestLocal.id)
                            } else {
                                taskDao.upsert(latestLocal.copy(syncStatus = SyncStatus.SYNCED))
                            }
                        }
                    }
                    pushedCount++
                }
                is RemoteResult.Failure -> when (val error = result.error) {
                    is SyncError.Rejected -> {
                        database.withTransaction {
                            val latestLocal = taskDao.getById(pending.id)
                            if (latestLocal != null) {
                                taskDao.upsert(latestLocal.copy(syncStatus = SyncStatus.FAILED))
                            }
                        }
                        syncErrorStore.report(
                            taskId = pending.id,
                            message = error.reason,
                        )
                        failedCount++
                    }
                    is SyncError.NetworkUnavailable,
                    is SyncError.Timeout,
                    is SyncError.ServerError -> {
                        transientFailure = error
                    }
                }
            }
        }

        if (transientFailure != null) {
            return SyncOutcome.RetryableFailure(transientFailure)
        }

        var pulledCount = 0
        when (val remoteResult = remoteDataSource.fetchAllTasks()) {
            is RemoteResult.Failure -> return SyncOutcome.RetryableFailure(remoteResult.error)
            is RemoteResult.Success -> {
                database.withTransaction {
                    val toUpsert = mutableListOf<TaskEntity>()
                    val toDelete = mutableListOf<String>()

                    for (remoteDto in remoteResult.data) {
                        val local = taskDao.getById(remoteDto.id)
                        when (val decision = conflictResolver.resolve(local, remoteDto)) {
                            MergeDecision.KeepLocal -> Unit
                            is MergeDecision.AcceptRemote -> {
                                toUpsert += decision.entity
                                pulledCount++
                            }
                            is MergeDecision.HardDeleteLocal -> {
                                toDelete += decision.id
                                pulledCount++
                            }
                        }
                    }

                    if (toUpsert.isNotEmpty()) {
                        taskDao.upsertAll(toUpsert)
                    }
                    for (id in toDelete) {
                        taskDao.hardDelete(id)
                    }
                }
            }
        }

        return SyncOutcome.Completed(
            pushedCount = pushedCount,
            pulledCount = pulledCount,
            failedCount = failedCount,
        )
    }
```

---

## Verify All 3 Test Layers & Airplane Mode QA

Duration: 5:00

### 1. Run the entire 3-layer test suite

```bash
./gradlew :app:testDebugUnitTest
```

You should see green checks across all three verification layers:
* **Layer 1 (JUnit Jupiter)**: `TasksReducerTest` and `ConflictResolverTest`
* **Layer 2 (Turbine)**: `TasksViewModelTest`
* **Layer 3 (In-Memory Room)**: `TaskDaoTest` and `OfflineFirstTaskRepositoryTest`

### 2. Inspect Compose `< 16ms` performance details

Open `app/src/main/java/dev/alimansour/tasks/presentation/TasksScreen.kt` and notice:
* `TasksContent` takes a single `@Immutable TasksUiState` holding `ImmutableList<Task>`.
* `LazyColumn` assigns `key = { it.id }` (the client UUID) and `contentType = { "task_row" }` so Room emissions only recompose changed rows.

### 3. Run Airplane Mode QA with the Demo Server Simulator

Install and launch the app on an emulator or device:

```bash
./gradlew :app:installDebug
```

Try each scenario using the **Configure** banner at the top of the screen:

1. **Offline optimistic writes**: Turn on real Airplane Mode (or pick **Offline (No Network)**). Create, edit, and delete tasks. Every change renders immediately and increments the pending counter.
2. **Process-death / rotation safety**: Type a query into the search box and rotate the device. `SavedStateHandle` keeps the filter intact.
3. **5xx retry & backoff**: Select **Server 503 (Retry)** and tap Sync. Tasks remain pending while WorkManager schedules exponential backoff.
4. **4xx permanent failure triage**: Select **Client 422 (Failed)** and add a task. The row moves to `Sync failed` and a state-backed error banner appears and survives rotation until you tap **Retry** or **Dismiss**.
5. **Last-Write-Wins conflicts**: Switch back to **Online (200 OK)**, then trigger **Simulate remote conflict (Remote newer wins)** and **Simulate remote conflict (Local newer wins)** to see Room merge changes atomically.

---

## Congratulations!

Duration: 2:00

You have built and verified an offline-first Android app with Kotlin 2.x, Unidirectional MVI, Room, and WorkManager.

### Four Production Rules to Remember

1. **Room First**: UI reads exclusively from local storage.
2. **Client UUIDs**: Make every offline write safely idempotent.
3. **Pure Reducers**: Keep state transitions deterministic and testable.
4. **Airplane Mode QA**: Verify every PR offline before merging.

> *"Build for the elevator. Sync for the cloud."*

### Official Resources

- [Build an offline-first app](https://developer.android.com/topic/architecture/data-layer/offline-first)
- [Data layer architecture](https://developer.android.com/topic/architecture/data-layer)
- [UI events in Android architecture](https://developer.android.com/topic/architecture/ui-layer/events)
- [Save data in a local database using Room](https://developer.android.com/training/data-storage/room)
- [Write asynchronous DAO queries](https://developer.android.com/training/data-storage/room/async-queries)
- [Task scheduling with WorkManager](https://developer.android.com/develop/background-work/background-tasks/persistent)
- [Strong skipping mode in Jetpack Compose](https://developer.android.com/develop/ui/compose/performance/stability/strongskipping)
- [Test and debug your Room database](https://developer.android.com/training/data-storage/room/testing-db)
