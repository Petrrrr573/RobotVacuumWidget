package com.eta.aquilowidget.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.eta.aquilowidget.R
import com.eta.aquilowidget.cloud.AquiloCloudClient
import com.eta.aquilowidget.cloud.VacuumCommand
import com.eta.aquilowidget.data.CachedTelemetry
import com.eta.aquilowidget.data.CredentialStore
import com.eta.aquilowidget.widget.VacuumGlanceWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Short-lived Foreground Service (`shortService`) invoked from home-screen widget taps.
 *
 * On Android 15+ (and when Data Saver / Battery Saver are active), background BroadcastReceivers
 * have network & DNS blocked by ConnectivityManager (`UnknownHostException`). Running the
 * brief 1-5s MQTTS command/refresh inside a `shortService` grants foreground network access
 * for the duration of the user-initiated tap and immediately stops itself on completion.
 */
class VacuumCommandService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action.orEmpty()
        val label = when (action) {
            ACTION_REFRESH -> "Refreshing vacuum status..."
            ACTION_COMMAND -> {
                val cmd = intent?.getStringExtra(EXTRA_COMMAND) ?: "command"
                "Sending $cmd to ETA Aquilo PRO..."
            }
            else -> "Communicating with vacuum..."
        }

        promoteToForeground(label)

        serviceScope.launch {
            try {
                when (action) {
                    ACTION_COMMAND -> {
                        val cmdName = intent?.getStringExtra(EXTRA_COMMAND)
                        val command = cmdName?.let { runCatching { VacuumCommand.valueOf(it) }.getOrNull() }
                        if (command != null) {
                            executeCommand(applicationContext, command)
                        }
                    }
                    ACTION_REFRESH -> {
                        executeRefresh(applicationContext)
                    }
                }
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
            }
        }

        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "shortService timed out; stopping service")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground(text: String) {
        ensureNotificationChannel()
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dock)
            .setContentTitle("ETA Aquilo PRO")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Vacuum Commands",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Brief status while sending commands from the home-screen widget"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "VacuumCommandService"
        private const val CHANNEL_ID = "aquilo_widget_actions"
        private const val NOTIFICATION_ID = 4101

        const val ACTION_COMMAND = "com.eta.aquilowidget.action.SEND_COMMAND"
        const val ACTION_REFRESH = "com.eta.aquilowidget.action.REFRESH_TELEMETRY"
        const val EXTRA_COMMAND = "extra_command"

        fun startCommand(context: Context, command: VacuumCommand): Boolean {
            val intent = Intent(context, VacuumCommandService::class.java).apply {
                action = ACTION_COMMAND
                putExtra(EXTRA_COMMAND, command.name)
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: Exception) {
                Log.w(TAG, "Could not start foreground service for $command; falling back inline", e)
                false
            }
        }

        fun startRefresh(context: Context): Boolean {
            val intent = Intent(context, VacuumCommandService::class.java).apply {
                action = ACTION_REFRESH
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: Exception) {
                Log.w(TAG, "Could not start foreground service for refresh; falling back inline", e)
                false
            }
        }

        suspend fun executeCommand(context: Context, command: VacuumCommand) {
            val store = CredentialStore(context)
            val session = store.getSession()
            if (session == null) {
                store.updateTelemetry(feedbackMessage = "Sign in", lastErrorDetail = "No saved session")
                VacuumGlanceWidget.syncAndUpdateAll(context)
                return
            }

            store.updateTelemetry(feedbackMessage = "Sending...", lastErrorDetail = "")
            VacuumGlanceWidget.syncAndUpdateAll(context)

            try {
                val config = store.getCleaningConfig()
                AquiloCloudClient().sendCommand(session, command, config = config)
                val optimisticStatus = when (command) {
                    VacuumCommand.CLEAN -> CachedTelemetry.STATUS_CLEANING
                    VacuumCommand.PAUSE -> CachedTelemetry.STATUS_PAUSED
                    VacuumCommand.DOCK -> CachedTelemetry.STATUS_RETURNING
                    VacuumCommand.LOCATE -> null
                }
                store.updateTelemetry(
                    status = optimisticStatus,
                    feedbackMessage = if (command == VacuumCommand.LOCATE) "Pinged" else "",
                    lastErrorDetail = "",
                    touchTimestamp = true,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Command $command failed", e)
                store.updateTelemetry(
                    feedbackMessage = "Failed",
                    lastErrorDetail = e.message ?: e.javaClass.simpleName,
                )
            } finally {
                VacuumGlanceWidget.syncAndUpdateAll(context)
            }
        }

        suspend fun executeRefresh(context: Context) {
            val store = CredentialStore(context)
            val session = store.getSession()
            if (session == null) {
                store.updateTelemetry(feedbackMessage = "Sign in", isRefreshing = false)
                VacuumGlanceWidget.syncAndUpdateAll(context)
                return
            }

            store.updateTelemetry(isRefreshing = true, feedbackMessage = "", lastErrorDetail = "")
            VacuumGlanceWidget.syncAndUpdateAll(context)

            try {
                val snapshot = AquiloCloudClient().fetchTelemetry(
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
                    feedbackMessage = if (snapshot.receivedAny) "" else "No reply",
                    isRefreshing = false,
                    lastErrorDetail = "",
                    touchTimestamp = snapshot.receivedAny,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Telemetry refresh failed", e)
                store.updateTelemetry(
                    feedbackMessage = "Offline",
                    isRefreshing = false,
                    lastErrorDetail = e.message ?: e.javaClass.simpleName,
                )
            } finally {
                VacuumGlanceWidget.syncAndUpdateAll(context)
            }
        }
    }
}
