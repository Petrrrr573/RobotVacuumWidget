package com.eta.aquilowidget.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.eta.aquilowidget.cloud.AquiloCloudClient
import com.eta.aquilowidget.cloud.VacuumCommand
import com.eta.aquilowidget.data.CachedTelemetry
import com.eta.aquilowidget.data.CredentialStore
import com.eta.aquilowidget.widget.VacuumGlanceWidget
import java.util.concurrent.TimeUnit

/**
 * Fires a delayed / scheduled cleaning run using the user's currently configured rooms,
 * mode, intensity, water level, and passes.
 */
class ScheduledCleanWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val store = CredentialStore(applicationContext)
        val session = store.getSession() ?: return Result.success()
        val config = store.getCleaningConfig()

        return try {
            AquiloCloudClient().sendCommand(
                session = session,
                command = VacuumCommand.CLEAN,
                config = config,
            )
            store.updateTelemetry(
                status = CachedTelemetry.STATUS_CLEANING,
                feedbackMessage = "",
                lastErrorDetail = "",
                scheduledCleanAtMs = 0L,
                touchTimestamp = true,
            )
            VacuumGlanceWidget.syncAndUpdateAll(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Scheduled clean failed", e)
            store.updateTelemetry(
                feedbackMessage = "Sched failed",
                lastErrorDetail = e.message ?: e.javaClass.simpleName,
                scheduledCleanAtMs = 0L,
            )
            VacuumGlanceWidget.syncAndUpdateAll(applicationContext)
            Result.failure()
        }
    }

    companion object {
        private const val TAG = "ScheduledCleanWorker"
        private const val UNIQUE_WORK_NAME = "aquilo_scheduled_clean"

        suspend fun scheduleAfterDelay(context: Context, delayMs: Long): Long {
            val safeDelay = delayMs.coerceAtLeast(10_000L)
            val triggerAtMs = System.currentTimeMillis() + safeDelay

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<ScheduledCleanWorker>()
                .setInitialDelay(safeDelay, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)

            CredentialStore(context).updateTelemetry(scheduledCleanAtMs = triggerAtMs)
            VacuumGlanceWidget.syncAndUpdateAll(context)
            return triggerAtMs
        }

        suspend fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(UNIQUE_WORK_NAME)
            CredentialStore(context).updateTelemetry(scheduledCleanAtMs = 0L)
            VacuumGlanceWidget.syncAndUpdateAll(context)
        }
    }
}
