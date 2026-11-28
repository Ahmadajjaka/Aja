package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.AlMamoApp
import com.example.backup.BackupScheduler
import com.example.backup.DriveConsentRequiredException
import com.example.backup.DriveHttpException

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as AlMamoApp).container
        return if (container.authManager.currentUser != null) {
            val res = container.syncRepository.syncPendingQueueAndPull()
            if (res.isSuccess) Result.success() else Result.retry()
        } else {
            Result.success()
        }
    }
}

class DailyBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = executeDriveBackup(
        context = applicationContext,
        triggerSource = "SCHEDULED",
        attemptCount = runAttemptCount
    )
}

class DebouncedDriveBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = executeDriveBackup(
        context = applicationContext,
        triggerSource = "AUTO_CHANGE",
        attemptCount = runAttemptCount
    )
}

private suspend fun executeDriveBackup(
    context: Context,
    triggerSource: String,
    attemptCount: Int
): androidx.work.ListenableWorker.Result {
    val container = (context as AlMamoApp).container
    val backupRepo = container.driveBackupRepository
    val config = backupRepo.vault.currentConfig()

    // Workers or unconfigured stores skip silently without failing
    if (backupRepo.assertAdminAuthorized().isFailure) {
        return androidx.work.ListenableWorker.Result.success()
    }
    if (!config.autoBackupEnabled || config.backupAccountEmail.isBlank() || !config.hasRecoveryPassphrase) {
        return androidx.work.ListenableWorker.Result.success()
    }

    val result = backupRepo.performEncryptedCloudBackup(triggerSource = triggerSource)
    if (result.isSuccess) {
        return androidx.work.ListenableWorker.Result.success()
    }

    val err = result.exceptionOrNull()
    return when {
        err is DriveConsentRequiredException -> {
            BackupScheduler.notifyBackupFailure(
                context,
                "يرجى فتح شاشة Google Drive Backup لتجديد الموافقة لحساب ${err.email}"
            )
            androidx.work.ListenableWorker.Result.failure()
        }
        err is DriveHttpException && err.statusCode in listOf(401, 403) -> {
            BackupScheduler.notifyBackupFailure(
                context,
                err.localizedMessage ?: "انتهت صلاحية تفويض حساب النسخ الاحتياطي"
            )
            androidx.work.ListenableWorker.Result.failure()
        }
        attemptCount < 3 -> {
            androidx.work.ListenableWorker.Result.retry()
        }
        else -> {
            BackupScheduler.notifyBackupFailure(
                context,
                err?.localizedMessage ?: "فشلت المحاولات التلقائية للنسخ الاحتياطي السحابي"
            )
            androidx.work.ListenableWorker.Result.failure()
        }
    }
}
