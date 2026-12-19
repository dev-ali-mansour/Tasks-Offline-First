# Offline-First MVI: Building Resilient Apps with Kotlin 2.x and Room

Reference Android project for **DevFest GDG Cairo 2026** by Ali Mansour.

> "Build for the elevator. Sync for the cloud."

## Hands-On Codelab

Follow the step-by-step workshop guide on GitHub Pages or in [`codelab/codelab.md`](codelab/codelab.md):

- **Published Codelab**: https://dev-ali-mansour.github.io/Tasks-Offline-First/
- **`starter` branch**: Compiles out of the box with 10 numbered `TODO`s (`TODO [1]`–`TODO [10]`) for workshop attendees.
- **`main` branch**: Complete reference solution with all 3 test layers passing.

## Architecture Overview

```mermaid
flowchart LR
    UI["Compose UI\nTasksScreen + LazyColumn (UUID keys)"]
    VM["TasksViewModel\ncombine(Room, SavedStateHandle, SyncMonitor, Errors)"]
    RED["TasksReducer\nPure deterministic reducer"]
    REPO["OfflineFirstTaskRepository\nOptimistic writes + atomic sync"]
    ROOM[("Room DB (SSOT)\nTaskEntity + TaskDao")]
    WM["WorkManager\nSyncWorker (CONNECTED, EXPONENTIAL 15s)"]
    REMOTE["TaskRemoteDataSource\nDemoRemoteTaskDataSource"]

    UI -- "TasksIntent" --> VM
    VM -- "reduce()" --> RED
    RED -- "TasksUiState" --> VM
    VM -- "StateFlow + Channel/Queue" --> UI
    VM --> REPO
    REPO -- "@Upsert / Soft Delete" --> ROOM
    ROOM -- "Flow<List<TaskEntity>>" --> REPO
    REPO -- "Flow<List<Task>>" --> VM
    REPO -- "enqueueUniqueWork" --> WM
    WM --> REMOTE
    WM -- "withTransaction()" --> ROOM
```

## Slide-to-Code Map

| Slide | Topic | Code |
|---|---|---|
| Slides 4, 10 | True Offline-First & Room Single Source of Truth | `data/repository/OfflineFirstTaskRepository.kt`, `data/local/TasksDatabase.kt` |
| Slides 7, 13 | Unidirectional MVI (`TasksUiState`, `TasksIntent`, `TasksEffect`) & Pure Reducer | `presentation/TasksContract.kt`, `presentation/TasksReducer.kt` |
| Slide 8 | Kotlin 2.x (K2, exhaustive `when`, Strong Skipping, KSP 2 + Room) | `gradle/libs.versions.toml`, `app/build.gradle.kts` |
| Slide 11 | Sync-aware Room schema (Client UUID, `SyncStatus`, `updatedAt`, `isDeleted`) | `data/local/TaskEntity.kt`, `domain/model/SyncStatus.kt` |
| Slide 12 | Reactive DAOs with `Flow`, `@Upsert`, and pending sync queue | `data/local/TaskDao.kt` |
| Slide 14 | Merging Room `Flow`, `SavedStateHandle`, and `SyncMonitor` | `presentation/TasksViewModel.kt` |
| Slide 15 | Optimistic writes (0ms local upsert -> queued background sync) | `data/repository/OfflineFirstTaskRepository.kt` |
| Slide 16 | Safe one-time events (Buffered `Channel` + State-backed error queue) | `presentation/TasksViewModel.kt`, `presentation/ObserveAsEvents.kt`, `sync/InMemorySyncErrorStore.kt` |
| Slide 17 | `SyncWorker` (`NetworkType.CONNECTED`, exponential backoff 15s, `APPEND_OR_REPLACE`) | `sync/SyncWorker.kt`, `sync/WorkManagerSyncScheduler.kt`, `sync/WorkManagerSyncMonitor.kt` |
| Slide 18 | Error triage (5xx retry vs 4xx `FAILED`), LWW timestamp merge, `withTransaction` | `sync/ConflictResolver.kt`, `data/repository/OfflineFirstTaskRepository.kt` |
| Slide 19 | Compose `< 16ms`: `@Immutable` state, `ImmutableList`, Strong Skipping, UUID keys | `presentation/TasksScreen.kt`, `presentation/components/TaskRow.kt` |
| Slide 20 | 3-layer test suite (JUnit Jupiter, Turbine, Room in-memory testing) | `app/src/test/...`, `app/src/androidTest/...` |
| Slide 21 | Four production rules & Airplane Mode QA | `presentation/components/DemoServerSheet.kt` |

## Stack

- Gradle `9.9.4`, Android Gradle Plugin `9.5.3` (built-in Kotlin support), `compileSdk` / `targetSdk` `37`
- Kotlin `2.5.0` (K2 + Compose Compiler Strong Skipping), KSP 2 (`2.3.16`)
- Room `2.8.5`, WorkManager `2.12.0`, Jetpack Compose BOM `2026.12.00`, Lifecycle `2.11.1`
- Koin `4.2.2` (`koin-android`, `koin-androidx-compose`, `koin-androidx-workmanager`)
- Coroutines `1.11.0`, `kotlinx-collections-immutable` `0.5.2`
- JUnit BOM `6.1.3` (Jupiter), Turbine `1.2.1`, AssertK `0.28.1`, Robolectric `4.18.1`

## Build & Run Tests

Build the debug APK:
```bash
./gradlew assembleDebug
```

Run all three test layers on the JVM (Layer 1 Pure Reducer & ConflictResolver, Layer 2 ViewModel + Turbine, Layer 3 In-Memory Room DAO & Repository Sync):
```bash
./gradlew testDebugUnitTest
```

Run instrumented Room tests on a connected device or emulator:
```bash
./gradlew connectedDebugAndroidTest
```

## Live Demo & Airplane Mode QA

Tap the **Configure** banner (or the sliders icon in the top bar) to open the built-in **Demo Server Simulator** without setting up a backend:

1. **Optimistic offline writes (Slide 15)**: Turn on real Airplane Mode or switch the simulator to **Offline (No Network)**. Create, edit, and delete tasks. Every change appears in Room immediately with zero loading spinners, and the pending count badge updates.
2. **Process-death / rotation safety (Slides 14 & 16)**: Type a search filter and rotate the device. The query persists through `SavedStateHandle`.
3. **5xx exponential backoff (Slides 17 & 18)**: Switch to **Server 503 (Retry)** and tap Sync. Pending tasks stay queued and WorkManager retries with exponential backoff.
4. **4xx permanent failure triage (Slides 16 & 18)**: Switch to **Client 422 (Failed)** and create a task. The worker marks the row `FAILED` and writes an error to the state-backed queue, which stays visible across rotation until dismissed or retried.
5. **Last-Write-Wins conflicts (Slide 18)**: Switch back to **Online (200 OK)**, then use **Simulate remote conflict (Remote newer wins)** and **Simulate remote conflict (Local newer wins)** to watch Room reconcile inside `withTransaction`.
