package com.eta.aquilowidget.data

import com.eta.aquilowidget.cloud.FaultCatalog

data class RobotDeviceInfo(
    val deviceId: String,
    val deviceRecordId: String = "",
    val mac: String = "",
    val productId: String = "",
    val productModeCode: String = "",
    val nickname: String = "",
    val isOnline: Boolean = true,
)

data class CachedSession(
    val auth: String,
    val userId: String,
    val emqToken: String,
    val deviceId: String,
    val email: String = "",
    val deviceName: String = "",
    val mac: String = "",
    val productId: String = "",
    val productModeCode: String = "",
    val deviceRecordId: String = "",
    val roomId: String = "",
    val familyId: String = "",
    val devices: List<RobotDeviceInfo> = emptyList(),
)

/**
 * Represents a mapped room and its persisted 3irobotix per-room preference row
 * (12-element array in `service.get_preference` / `service.set_preference`).
 */
data class VacuumRoom(
    val id: Int,
    val name: String,
    val materialId: Int = 0,
    /** 0 = Vacuum, 1 = Vacuum & Mop, 2 = Mop */
    val mode: Int = 0,
    /** Suction level (1..4 on ETA Aquilo PRO, 0..3 on legacy) */
    val wind: Int = 3,
    /** Water level (1..3 or 0..2 depending on device; 0 when Vacuum-only) */
    val water: Int = 1,
    /** 0 = Clean once (x1), 1 = Secondary cleanup (x2) */
    val repeat: Int = 0,
    val carpet: Int = 0,
    /** 1 = custom per-room setting enabled (checkbox checked), 0 = use global defaults */
    val customEnabled: Boolean = false,
    val pad9: Int = 0,
    val pad10: Int = 0,
    val carpetAvoidance: Boolean = false,
    val colorId: Int = 1,
) {
    fun modeLabel(): String = when (mode) {
        1 -> "Vacuum & mop"
        2 -> "Mop"
        else -> "Vacuum"
    }

    fun suctionLabel(): String = when (wind) {
        0, 1 -> "Quiet"
        2 -> "Standard"
        3 -> "Medium"
        else -> "Turbo"
    }

    fun waterLabel(): String = when (water) {
        0 -> "Low"
        1 -> "Low"
        2 -> "Medium"
        else -> "High"
    }

    fun repeatBadge(): String = if (repeat >= 1) "Secondary cleanup" else "Clean once"

    fun subtitleSummary(): String = when (mode) {
        0 -> "${modeLabel()} | ${suctionLabel()}"
        2 -> "${modeLabel()} | ${waterLabel()}"
        else -> "${modeLabel()} | ${suctionLabel()} | ${waterLabel()}"
    }
}

enum class CleanMode(val label: String, val shortLabel: String) {
    VAC_ONLY("Vac Only", "VAC"),
    VAC_AND_MOP("Vac + Mop", "VAC+MOP"),
    MOP_ONLY("Mop Only", "MOP"),
    ROOM_PREFS("Customize", "CUSTOM"),
}

data class CleaningConfig(
    val selectedRoomIds: List<Int> = emptyList(), // empty = all rooms
    val mode: CleanMode = CleanMode.VAC_ONLY,
    val suctionLevel: Int = 3, // 1=Quiet, 2=Standard, 3=Medium, 4=Turbo
    val waterLevel: Int = 1,   // 1=Low, 2=Medium, 3=High
    val passes: Int = 1,       // 1 or 2 (maps to repeat_state 0 or 1)
    val mopBackToWashSqm: Int = 6, // 6, 8, 10, 12 m²
) {
    fun summaryBadge(rooms: List<VacuumRoom>): String {
        val roomPart = when {
            selectedRoomIds.isEmpty() -> "ALL"
            selectedRoomIds.size == 1 -> {
                val rName = rooms.firstOrNull { it.id == selectedRoomIds.first() }?.name
                rName?.trim()?.uppercase()?.take(8) ?: "1 ROOM"
            }
            else -> "${selectedRoomIds.size} ROOMS"
        }
        val passPart = if (passes >= 2 && mode != CleanMode.ROOM_PREFS) " · 2X" else ""
        return "$roomPart · ${mode.shortLabel}$passPart"
    }
}

/**
 * One-tap user or built-in cleaning routine preset (e.g., "Quick Kitchen Mop", "Quiet Night Vac").
 */
data class CleaningPreset(
    val id: String,
    val name: String,
    val config: CleaningConfig,
    val isBuiltIn: Boolean = false,
)

data class SavedMapInfo(
    val id: Long,
    val name: String,
    val isCurrent: Boolean = false,
)

data class RobotSchedule(
    val id: Int,
    val hour: Int,
    val minute: Int,
    /** Bitmask: bit 0=Mon, 1=Tue, 2=Wed, 3=Thu, 4=Fri, 5=Sat, 6=Sun; 0=once */
    val dayMask: Int,
    val enabled: Boolean,
    val mapId: Long = 0L,
    val isGlobal: Boolean = true,
    val preferType: Int = 0,
    val roomIds: List<Int> = emptyList(),
    val mode: CleanMode = CleanMode.VAC_ONLY,
    val suctionLevel: Int = 3,
    val waterLevel: Int = 1,
    val passes: Int = 1,
    val label: String = "",
) {
    fun formattedTime(): String = String.format(java.util.Locale.US, "%02d:%02d", hour, minute)

    fun daysLabel(): String {
        if (dayMask == 0) return "Once"
        if (dayMask == 0x7F) return "Every day"
        if (dayMask == 0x1F) return "Weekdays"
        if (dayMask == 0x60) return "Weekends"
        val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        return names.indices.filter { (dayMask and (1 shl it)) != 0 }.joinToString(" ") { names[it] }
    }
}

data class CleanRecordItem(
    val id: String,
    val timestampMs: Long,
    val areaSqm: Double,
    val durationMinutes: Int,
    val modeLabel: String = "Auto",
    val completed: Boolean = true,
)

data class VoicePackItem(
    val id: Int,
    val name: String,
    val language: String = "",
    val sizeText: String = "",
    val downloadUrl: String = "",
    val md5: String = "",
)

data class FirmwareUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val hasUpdate: Boolean,
    val releaseNotes: String = "",
)

data class CachedTelemetry(
    val status: Int = STATUS_UNKNOWN,
    val workMode: Int = 0,
    val fault: Int = 0,
    val quantity: Int = -1,
    val chargeState: Int = 0,
    val currentMapId: Long = 0L,
    val mapNum: Int = 0,
    val cleaningAreaTenths: Int = 0,
    val cleaningTimeMinutes: Int = 0,
    val mode: Int = 0,
    val wind: Int = 3,
    val water: Int = 0,
    val repeatState: Int = 0,
    val customType: Int = 0,
    val tankState: Int = 0,
    val clothState: Int = 0,
    // Consumables (usage in minutes; full life: main=21600, side=10800, hypa=10800, mop=10800)
    val mainBrushMinutes: Int = -1,
    val sideBrushMinutes: Int = -1,
    val filterMinutes: Int = -1,
    val mopLifeMinutes: Int = -1,
    // Audio & Voice
    val volume: Int = 5,
    val alarm: Int = 1,
    val voiceType: Int = 0,
    val language: Int = 2,
    // Do Not Disturb (minutes since midnight)
    val quietIsOpen: Boolean = false,
    val quietBeginMinutes: Int = 20 * 60 + 20, // 20:20
    val quietEndMinutes: Int = 4 * 60,         // 04:00
    // Carpet & Privacy / AI
    val carpetTurbo: Boolean = false,
    val carpetAvoid: Boolean = false,
    val carpetShow: Boolean = false,
    val aiRecognize: Boolean = false,
    val autoUpgrade: Boolean = false,
    // Base Station (wash + auto-empty)
    val chargeStationType: Int = 0,
    val stationAct: Int = 0,
    val dustAction: Int = 0,
    val backToWash: Int = 0,
    val washBackFrequency: Int = 6,
    val dustAutoState: Boolean = true,
    val emptyBinType: Int = 1,
    val airdryFrequencyHours: Int = 3,
    val cleanWaterTankState: Int = 0,
    val sewageTankState: Int = 0,
    val workTimeType: Int = 0,
    val workTimeTotalSec: Int = 0,
    val workTimeSurplusSec: Int = 0,
    // Extra robot settings
    val childLock: Boolean = false,
    val brokenClean: Boolean = true,
    val mopRoute: Int = 0,
    val orderTotal: Int = 0,
    val orderEnabled: Int = 0,
    // Firmware & Network
    val firmware: String = "",
    val firmwareCode: Int = 0,
    val netRssi: String = "",
    val netIp: String = "",
    val netMac: String = "",
    // App metadata
    val lastUpdatedMs: Long = 0L,
    val feedbackMessage: String = "",
    val isRefreshing: Boolean = false,
    val lastErrorDetail: String = "",
    val scheduledCleanAtMs: Long = 0L,
) {
    val activeFaultInfo
        get() = FaultCatalog.decode(fault)

    val hasActionableFault: Boolean
        get() = FaultCatalog.isActionableFault(fault)

    val activeStationLabel: String?
        get() = FaultCatalog.stationActionLabel(stationAct, dustAction, backToWash)

    val statusLabel: String
        get() {
            activeStationLabel?.let { return it }
            return when (status) {
                STATUS_PAUSED -> "Paused"
                STATUS_RETURNING -> "Returning"
                STATUS_DOCKED -> if (fault == 2105 || quantity >= 100) "Charged" else "Docked"
                STATUS_CLEANING -> "Cleaning"
                STATUS_WASHING -> "Washing"
                STATUS_DRYING -> "Drying"
                else -> when {
                    FaultCatalog.isWorkModeCleaning(workMode) -> "Cleaning"
                    FaultCatalog.isWorkModePaused(workMode) -> "Paused"
                    FaultCatalog.isWorkModeReturning(workMode) -> if (chargeState == 1) "Docked" else "Returning"
                    chargeState == 1 -> "Docked"
                    else -> "Unknown"
                }
            }
        }

    val statusSubtitle: String
        get() {
            val stationText = activeStationLabel
            if (stationText != null) {
                val rem = FaultCatalog.formatDurationMinutes(workTimeSurplusSec)
                return if (rem.isNotEmpty()) "${stationText.uppercase()} · $rem LEFT" else stationText.uppercase()
            }
            val faultInfo = activeFaultInfo
            if (faultInfo != null && faultInfo.isStatusNotice) {
                return faultInfo.title.uppercase()
            }
            if (faultInfo != null) {
                return "ALERT: ${faultInfo.title.uppercase()}"
            }
            return when (status) {
                STATUS_CLEANING -> "CLEANING IN PROGRESS"
                STATUS_PAUSED -> "CYCLE PAUSED"
                STATUS_RETURNING -> "RETURNING TO BASE"
                STATUS_DOCKED -> when {
                    fault == 2105 || quantity >= 100 -> "CHARGING COMPLETED"
                    chargeState == 1 -> "CHARGING ON BASE"
                    else -> "STANDBY ON DOCK"
                }
                STATUS_WASHING -> "WASHING MOP PADS"
                STATUS_DRYING -> {
                    val rem = FaultCatalog.formatDurationMinutes(workTimeSurplusSec)
                    if (rem.isNotEmpty()) "DRYING MOPS · $rem LEFT" else "AIR-DRYING MOPS"
                }
                else -> "TAP REFRESH"
            }
        }

    val isDustbinInstalled: Boolean
        get() = tankState == 0 || (tankState and 1) != 0

    val isWaterTankInstalled: Boolean
        get() = tankState == 1 || (tankState and 2) != 0

    val isMopReady: Boolean
        get() = (tankState == 3 || tankState == 1 || tankState == 2) && clothState == 1

    fun mainBrushRemainingPercent(): Int = remainingPercent(mainBrushMinutes, MAIN_BRUSH_LIFE_MIN)
    fun sideBrushRemainingPercent(): Int = remainingPercent(sideBrushMinutes, SIDE_BRUSH_LIFE_MIN)
    fun filterRemainingPercent(): Int = remainingPercent(filterMinutes, FILTER_LIFE_MIN)
    fun mopRemainingPercent(): Int = remainingPercent(mopLifeMinutes, MOP_LIFE_MIN)

    fun lowestConsumablePercent(): Int? {
        val values = listOf(
            mainBrushRemainingPercent(),
            sideBrushRemainingPercent(),
            filterRemainingPercent(),
            mopRemainingPercent(),
        ).filter { it >= 0 }
        return values.minOrNull()
    }

    fun dndSummary(): String {
        if (!quietIsOpen) return "Off"
        val start = formatMinutesOfDay(quietBeginMinutes)
        val end = formatMinutesOfDay(quietEndMinutes)
        val nextDay = if (quietBeginMinutes >= quietEndMinutes) "next day " else ""
        return "$start–$nextDay$end DND"
    }

    companion object {
        const val STATUS_UNKNOWN = -1
        const val STATUS_PAUSED = 2
        const val STATUS_RETURNING = 3
        const val STATUS_DOCKED = 4
        const val STATUS_CLEANING = 5
        const val STATUS_WASHING = 9
        const val STATUS_DRYING = 10

        const val MAIN_BRUSH_LIFE_MIN = 360 * 60 // 21,600 min
        const val SIDE_BRUSH_LIFE_MIN = 180 * 60 // 10,800 min
        const val FILTER_LIFE_MIN = 180 * 60     // 10,800 min
        const val MOP_LIFE_MIN = 180 * 60        // 10,800 min

        fun remainingPercent(usedMinutes: Int, maxMinutes: Int): Int {
            if (usedMinutes < 0) return -1
            // Some firmware variants report 0..100 directly as % used; detect if > maxMinutes
            val remaining = ((maxMinutes - usedMinutes).coerceIn(0, maxMinutes) * 100) / maxMinutes
            return remaining.coerceIn(0, 100)
        }

        fun remainingHours(usedMinutes: Int, maxMinutes: Int): Int {
            if (usedMinutes < 0) return -1
            return ((maxMinutes - usedMinutes).coerceIn(0, maxMinutes)) / 60
        }

        fun formatMinutesOfDay(minutes: Int): String {
            val safe = ((minutes % 1440) + 1440) % 1440
            return String.format(java.util.Locale.US, "%02d:%02d", safe / 60, safe % 60)
        }
    }
}
