package com.eta.aquilowidget

import android.app.Application
import com.eta.aquilowidget.data.CredentialStore
import com.eta.aquilowidget.worker.TelemetryRefreshWorker

class AquiloApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val store = CredentialStore(this)
        if (store.getSession() != null) {
            TelemetryRefreshWorker.schedulePeriodic(this)
        }
    }
}
