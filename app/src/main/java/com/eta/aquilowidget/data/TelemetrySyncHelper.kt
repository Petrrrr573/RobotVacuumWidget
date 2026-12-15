package com.eta.aquilowidget.data

import com.eta.aquilowidget.cloud.TelemetrySnapshot

object TelemetrySyncHelper {
    fun applySnapshot(
        store: CredentialStore,
        snap: TelemetrySnapshot,
        feedbackMessage: String? = null,
        isRefreshing: Boolean? = null,
        lastErrorDetail: String? = null,
    ) {
        val prev = store.getTelemetry()
        val prevWasCleaning = prev.status == CachedTelemetry.STATUS_CLEANING
        val nowDockedOrFinished = snap.status == CachedTelemetry.STATUS_DOCKED ||
            snap.fault == 2008 || snap.fault == 2009
        if (prevWasCleaning && nowDockedOrFinished) {
            val area = (snap.cleaningAreaTenths ?: prev.cleaningAreaTenths) / 100.0
            val dur = snap.cleaningTimeMinutes ?: prev.cleaningTimeMinutes
            if (area > 0.1 || dur > 0) {
                store.appendLocalCleanRecord(area, dur, store.getCleaningConfig().mode.label)
            }
        }

        store.updateTelemetry(
            status = snap.status,
            workMode = snap.workMode,
            fault = snap.fault,
            quantity = snap.quantity,
            chargeState = snap.chargeState,
            currentMapId = snap.currentMapId,
            mapNum = snap.mapNum,
            cleaningAreaTenths = snap.cleaningAreaTenths,
            cleaningTimeMinutes = snap.cleaningTimeMinutes,
            mode = snap.mode,
            wind = snap.wind,
            water = snap.water,
            repeatState = snap.repeatState,
            customType = snap.customType,
            tankState = snap.tankState,
            clothState = snap.clothState,
            mainBrushMinutes = snap.mainBrushMinutes,
            sideBrushMinutes = snap.sideBrushMinutes,
            filterMinutes = snap.filterMinutes,
            mopLifeMinutes = snap.mopLifeMinutes,
            volume = snap.volume,
            alarm = snap.alarm,
            voiceType = snap.voiceType,
            language = snap.language,
            quietIsOpen = snap.quietIsOpen,
            quietBeginMinutes = snap.quietBeginMinutes,
            quietEndMinutes = snap.quietEndMinutes,
            carpetTurbo = snap.carpetTurbo,
            carpetAvoid = snap.carpetAvoid,
            carpetShow = snap.carpetShow,
            aiRecognize = snap.aiRecognize,
            autoUpgrade = snap.autoUpgrade,
            chargeStationType = snap.chargeStationType,
            stationAct = snap.stationAct,
            dustAction = snap.dustAction,
            backToWash = snap.backToWash,
            washBackFrequency = snap.washBackFrequency,
            dustAutoState = snap.dustAutoState,
            emptyBinType = snap.emptyBinType,
            airdryFrequencyHours = snap.airdryFrequencyHours,
            cleanWaterTankState = snap.cleanWaterTankState,
            sewageTankState = snap.sewageTankState,
            workTimeType = snap.workTimeType,
            workTimeTotalSec = snap.workTimeTotalSec,
            workTimeSurplusSec = snap.workTimeSurplusSec,
            childLock = snap.childLock,
            brokenClean = snap.brokenClean,
            mopRoute = snap.mopRoute,
            orderTotal = snap.orderTotal,
            orderEnabled = snap.orderEnabled,
            firmware = snap.firmware,
            firmwareCode = snap.firmwareCode,
            netRssi = snap.netRssi,
            netIp = snap.netIp,
            netMac = snap.netMac,
            feedbackMessage = feedbackMessage,
            isRefreshing = isRefreshing,
            lastErrorDetail = lastErrorDetail,
            touchTimestamp = snap.receivedAny,
        )
    }
}
