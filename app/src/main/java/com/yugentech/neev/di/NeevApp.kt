package com.yugentech.neev.di

import android.app.Application
import android.widget.Toast
import androidx.room.Room
import com.yugentech.neev.data.AppDatabase
import com.yugentech.neev.data.PhotoStore
import com.yugentech.neev.data.SiteRepository
import com.yugentech.neev.data.NEEV_DATABASE_NAME
import com.yugentech.neev.data.RestoreOutcome
import com.yugentech.neev.data.applyStagedRestore
import com.yugentech.neev.ui.backup.BackupManager
import com.yugentech.neev.ui.bills.BillsViewModel
import com.yugentech.neev.ui.parties.PartiesViewModel
import com.yugentech.neev.ui.project.ProjectViewModel
import com.yugentech.neev.ui.projects.ProjectsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

private val appModule = module {
    single { Room.databaseBuilder(androidContext(), AppDatabase::class.java, NEEV_DATABASE_NAME)
            // In development a schema change clears the data instead of migrating it.
            .fallbackToDestructiveMigration(dropAllTables = true)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build() }
    single { SiteRepository(dao = get<AppDatabase>().siteDao(), bills = get<AppDatabase>().billDao()) }
    // For work that must finish after its screen is closed.
    single { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single { PhotoStore(context = androidContext()) }
    viewModel { ProjectsViewModel(repository = get()) }
    viewModel { PartiesViewModel(repository = get()) }
    single { BackupManager(androidContext(), database = get(), appScope = get()) }
    viewModel { params -> BillsViewModel(projectId = params.get(), repository = get()) }
    viewModel { params -> ProjectViewModel(projectId = params.get(), repository = get(), photoStore = get(), appScope = get()) }
}

class NeevApp : Application() {
    override fun onCreate() {
        // Before anything can open the database.
        val restore = applyStagedRestore(this)
        super.onCreate()
        when (restore) {
            RestoreOutcome.NONE -> Unit
            RestoreOutcome.RESTORED -> Toast.makeText(this, "Restored from your backup", Toast.LENGTH_LONG).show()
            RestoreOutcome.FAILED -> Toast.makeText(this, "Couldn't restore. Your data is unchanged.", Toast.LENGTH_LONG).show()
        }
        startKoin {
            androidContext(this@NeevApp)
            modules(appModule)
        }
    }
}
