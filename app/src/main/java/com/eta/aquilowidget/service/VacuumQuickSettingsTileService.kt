package com.eta.aquilowidget.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.eta.aquilowidget.cloud.VacuumCommand
import com.eta.aquilowidget.data.CachedTelemetry
import com.eta.aquilowidget.data.CredentialStore

/**
 * Android Quick Settings Tile so users can toggle Start Clean / Pause directly from the
 * notification shade without unlocking or opening the app.
 */
class VacuumQuickSettingsTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val store = CredentialStore(applicationContext)
        if (store.getSession() == null) {
            syncTileState()
            return
        }
        val telemetry = store.getTelemetry()
        val isCleaning = telemetry.status == CachedTelemetry.STATUS_CLEANING
        val cmd = if (isCleaning) VacuumCommand.PAUSE else VacuumCommand.CLEAN
        VacuumCommandService.startCommand(applicationContext, cmd)

        // Optimistic tile update
        qsTile?.apply {
            state = if (isCleaning) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            label = "ETA Aquilo"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = if (isCleaning) "Pausing..." else "Starting..."
            }
            updateTile()
        }
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val store = CredentialStore(applicationContext)
        val session = store.getSession()
        if (session == null) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.label = "ETA Aquilo"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "Sign in"
            }
            tile.updateTile()
            return
        }

        val telemetry = store.getTelemetry()
        val isCleaning = telemetry.status == CachedTelemetry.STATUS_CLEANING
        tile.state = if (isCleaning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "ETA Aquilo"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val bat = if (telemetry.quantity in 0..100) " · ${telemetry.quantity}%" else ""
            tile.subtitle = "${telemetry.statusLabel}$bat"
        }
        tile.updateTile()
    }
}
