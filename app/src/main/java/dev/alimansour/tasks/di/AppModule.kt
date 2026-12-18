package dev.alimansour.tasks.di

import androidx.room.Room
import androidx.work.WorkManager
import dev.alimansour.tasks.data.local.TasksDatabase
import dev.alimansour.tasks.data.remote.DemoRemoteTaskDataSource
import dev.alimansour.tasks.data.remote.TaskRemoteDataSource
import dev.alimansour.tasks.data.repository.OfflineFirstTaskRepository
import dev.alimansour.tasks.domain.repository.TaskRepository
import dev.alimansour.tasks.domain.sync.DemoServerController
import dev.alimansour.tasks.domain.sync.SyncErrorStore
import dev.alimansour.tasks.domain.sync.SyncMonitor
import dev.alimansour.tasks.domain.sync.SyncScheduler
import dev.alimansour.tasks.presentation.TasksReducer
import dev.alimansour.tasks.presentation.TasksViewModel
import dev.alimansour.tasks.sync.ConflictResolver
import dev.alimansour.tasks.sync.InMemorySyncErrorStore
import dev.alimansour.tasks.sync.SyncWorker
import dev.alimansour.tasks.sync.WorkManagerSyncMonitor
import dev.alimansour.tasks.sync.WorkManagerSyncScheduler
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.binds
import org.koin.dsl.module

val dataModule = module {
    single {
        Room.databaseBuilder(
            androidContext(),
            TasksDatabase::class.java,
            "tasks_offline_first.db",
        ).build()
    }
    single { get<TasksDatabase>().taskDao() }

    single { DemoRemoteTaskDataSource() } binds arrayOf(
        TaskRemoteDataSource::class,
        DemoServerController::class,
    )

    singleOf(::InMemorySyncErrorStore) { bind<SyncErrorStore>() }
    singleOf(::ConflictResolver)
    single<TaskRepository> {
        OfflineFirstTaskRepository(
            database = get(),
            taskDao = get(),
            remoteDataSource = get(),
            syncScheduler = get(),
            syncErrorStore = get(),
            conflictResolver = get(),
        )
    }
}

val syncModule = module {
    single { WorkManager.getInstance(androidContext()) }
    singleOf(::WorkManagerSyncScheduler) { bind<SyncScheduler>() }
    singleOf(::WorkManagerSyncMonitor) { bind<SyncMonitor>() }
    workerOf(::SyncWorker)
}

val presentationModule = module {
    singleOf(::TasksReducer)
    viewModelOf(::TasksViewModel)
}

val appModules = listOf(
    dataModule,
    syncModule,
    presentationModule,
)
