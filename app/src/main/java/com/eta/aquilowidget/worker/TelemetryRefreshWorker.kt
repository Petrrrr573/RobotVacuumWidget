package com.eta.aquilowidget.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.eta.aquilowidget.cloud.AquiloCloudClient
import com.eta.aquilowidget.data.CredentialStore
import com.eta.aquilowidget.widget.VacuumGlanceWidget
import java.util.concurrent.TimeUnit

class TelemetryRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val store = CredentialStore(applicationContext)
        val session = store.getSession() ?: return Result.success()

        return try {
            val client = AquiloCloudClient()
            val snapshot = client.fetchTelemetry(
                session = session,
                timeoutMs = AquiloCloudClient.DEFAULT_TELEMETRY_TIMEOUT_MS,
            )
            store.updateTelemetry(
                status = snapshot.status,
                quantity = snapshot.quantity,
                chargeState = snapshot.chargeState,
                currentMapId = snapshot.currentMapId,
                cleaningAreaTenths = snapshot.cleaningAreaTenths,
                cleaningTimeMinutes = snapshot.cleaningTimeMinutes,
                wind = snapshot.wind,
                water = snapshot.water,
                tankState = snapshot.tankState,
                clothState = snapshot.clothState,
                feedbackMessage = "",
                isRefreshing = false,
                lastErrorDetail = "",
                touchTimestamp = snapshot.receivedAny,
            )
            VacuumGlanceWidget.syncAndUpdateAll(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Periodic telemetry refresh failed", e)
            store.updateTelemetry(
                isRefreshing = false,
                lastErrorDetail = e.message ?: e.javaClass.simpleName,
            )
            VacuumGlanceWidget.syncAndUpdateAll(applicationContext)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "TelemetryRefreshWorker"
        private const val PERIODIC_WORK_NAME = "aquilo_telemetry_periodic_refresh"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<TelemetryRefreshWorker>(
                15,
                TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(PERIODIC_WORK_NAME)
        }
    }
}
