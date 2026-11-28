package com.example

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.backup.BackupScheduler
import com.example.di.AppContainer
import com.example.worker.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class AlMamoApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isWarmupComplete = MutableStateFlow(false)
    val isWarmupComplete: StateFlow<Boolean> = _isWarmupComplete.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            try {
                container.preferences.themePalette.first()
                container.database
                container.firestore
                container.authManager
                container.backupVault
                scheduleBackgroundTasks()
            } finally {
                _isWarmupComplete.value = true
            }
        }
    }

    private fun scheduleBackgroundTasks() {
        val workManager = WorkManager.getInstance(this)
        val syncConstraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val syncWork = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(syncConstraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            "almamo_periodic_sync",
            ExistingPeriodicWorkPolicy.KEEP,
            syncWork
        )

        BackupScheduler.scheduleDailyDriveBackup(
            context = this,
            config = container.backupVault.currentConfig(),
            replaceExisting = false
        )
    }
}
