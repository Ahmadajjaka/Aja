package com.example.backup

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.MainActivity
import com.example.R
import com.example.worker.DailyBackupWorker
import com.example.worker.DebouncedDriveBackupWorker
import java.util.Calendar
import java.util.concurrent.TimeUnit

object BackupScheduler {
    const val DAILY_BACKUP_WORK_NAME = "almamo_daily_drive_backup"
    const val DEBOUNCED_BACKUP_WORK_NAME = "almamo_debounced_drive_backup"
    private const val CHANNEL_ID = "almamo_backup_alerts"
    private const val FAILURE_NOTIFICATION_ID = 7401

    fun computeInitialDelayMillis(targetHour: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nextCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, targetHour.coerceIn(0, 23))
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowCal.timeInMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return (nextCal.timeInMillis - nowMillis).coerceAtLeast(TimeUnit.MINUTES.toMillis(1))
    }

    fun buildBackupConstraints(wifiOnly: Boolean): Constraints {
        return Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
    }

    fun scheduleDailyDriveBackup(
        context: Context,
        config: BackupVaultConfig,
        replaceExisting: Boolean = false
    ) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!config.autoBackupEnabled || config.backupAccountEmail.isBlank() || !config.hasRecoveryPassphrase) {
            wm.cancelUniqueWork(DAILY_BACKUP_WORK_NAME)
            return
        }

        val request = PeriodicWorkRequestBuilder<DailyBackupWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(computeInitialDelayMillis(config.scheduleHour), TimeUnit.MILLISECONDS)
            .setConstraints(buildBackupConstraints(config.wifiOnly))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        wm.enqueueUniquePeriodicWork(
            DAILY_BACKUP_WORK_NAME,
            if (replaceExisting) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun scheduleDebouncedChangeBackup(context: Context, config: BackupVaultConfig) {
        if (!config.autoBackupEnabled || config.backupAccountEmail.isBlank() || !config.hasRecoveryPassphrase) {
            return
        }
        val wm = WorkManager.getInstance(context.applicationContext)
        val request = OneTimeWorkRequestBuilder<DebouncedDriveBackupWorker>()
            .setInitialDelay(15, TimeUnit.MINUTES)
            .setConstraints(buildBackupConstraints(config.wifiOnly))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        // ExistingWorkPolicy.KEEP coalesces rapid sales/invoices into a single upload window
        wm.enqueueUniqueWork(
            DEBOUNCED_BACKUP_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun notifyBackupFailure(context: Context, reason: String) {
        val appCtx = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appCtx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "تنبيهات النسخ الاحتياطي السحابي",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "تنبيهات فشل أو انتهاء تفويض Google Drive Backup"
            }
            manager?.createNotificationChannel(channel)
        }

        val launchIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appCtx,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appCtx, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("تعذّر النسخ الاحتياطي إلى Google Drive")
            .setContentText(reason.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(appCtx).notify(FAILURE_NOTIFICATION_ID, notification)
        }
    }
}
