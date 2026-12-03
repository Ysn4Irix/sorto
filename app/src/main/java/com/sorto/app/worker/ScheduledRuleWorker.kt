package com.sorto.app.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sorto.app.R
import com.sorto.app.SortoApplication
import com.sorto.app.core.model.StorageAccessMode
import com.sorto.app.core.scanner.RuleEngine
import java.util.concurrent.TimeUnit

class ScheduledRuleWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SortoApplication ?: return Result.failure()
        val container = app.container
        val rules = container.settingsRepository.currentRules()
        if (!rules.enableBackgroundSchedule) return Result.success()

        if (container.storageCoordinator.availableMode() == StorageAccessMode.UNAVAILABLE) {
            return Result.success()
        }

        val snapshot = container.scanner.runScan(detectDuplicates = rules.flagDuplicates)
        val plan = RuleEngine.buildPlan(snapshot.entries, rules)
        if (plan.items.isEmpty()) return Result.success()

        val summary = container.executor.executePlan(
            plan = plan,
            config = rules,
            title = applicationContext.getString(R.string.batch_title_scheduled),
        )
        if (summary.succeededCount > 0) {
            postSummaryNotification(summary.succeededCount)
        }
        return Result.success()
    }

    private fun postSummaryNotification(movedCount: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            applicationContext.getString(R.string.worker_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_folder)
            .setContentTitle(
                applicationContext.resources.getQuantityString(
                    R.plurals.worker_notify_title,
                    movedCount,
                    movedCount,
                )
            )
            .setContentText(applicationContext.getString(R.string.worker_notify_body))
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val WORK_NAME = "sorto_weekly_rules"
        private const val CHANNEL_ID = "sorto_schedule"
        private const val NOTIFICATION_ID = 4201

        fun syncSchedule(context: Context, enabled: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<ScheduledRuleWorker>(7, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()
            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}
