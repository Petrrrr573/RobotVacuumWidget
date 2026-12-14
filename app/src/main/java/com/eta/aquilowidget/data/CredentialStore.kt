package com.eta.aquilowidget.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject

data class CachedSession(
    val auth: String,
    val userId: String,
    val emqToken: String,
    val deviceId: String,
    val email: String = "",
    val deviceName: String = "",
)

data class VacuumRoom(
    val id: Int,
    val name: String,
)

enum class CleanMode(val label: String, val shortLabel: String) {
    VAC_ONLY("Vac Only", "VAC"),
    VAC_AND_MOP("Vac + Mop", "VAC+MOP"),
    MOP_ONLY("Mop Only", "MOP"),
    ROOM_PREFS("Room Prefs", "AUTO"),
}

data class CleaningConfig(
    val selectedRoomIds: List<Int> = emptyList(), // empty = all rooms
    val mode: CleanMode = CleanMode.VAC_ONLY,
    val suctionLevel: Int = 3, // 1=Quiet, 2=Standard, 3=Strong, 4=Max
    val waterLevel: Int = 1,   // 1=Low, 2=Medium, 3=High
    val passes: Int = 1,       // 1 or 2 (maps to repeat_state 0 or 1)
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
        val passPart = if (passes >= 2) " · 2X" else ""
        return "$roomPart · ${mode.shortLabel}$passPart"
    }
}

data class CachedTelemetry(
    val status: Int = STATUS_UNKNOWN,
    val quantity: Int = -1,
    val chargeState: Int = 0,
    val currentMapId: Long = 0L,
    val cleaningAreaTenths: Int = 0,
    val cleaningTimeMinutes: Int = 0,
    val wind: Int = 3,
    val water: Int = 0,
    val tankState: Int = 0,
    val clothState: Int = 0,
    val lastUpdatedMs: Long = 0L,
    val feedbackMessage: String = "",
    val isRefreshing: Boolean = false,
    val lastErrorDetail: String = "",
    val scheduledCleanAtMs: Long = 0L,
) {
    val statusLabel: String
        get() = when (status) {
            STATUS_PAUSED -> "Paused"
            STATUS_RETURNING -> "Returning"
            STATUS_DOCKED -> "Docked"
            STATUS_CLEANING -> "Cleaning"
            else -> "Unknown"
        }

    val statusSubtitle: String
        get() = when (status) {
            STATUS_CLEANING -> "CLEANING IN PROGRESS"
            STATUS_PAUSED -> "CYCLE PAUSED"
            STATUS_RETURNING -> "RETURNING TO BASE"
            STATUS_DOCKED -> if (chargeState == 1) "READY · CHARGING" else "STANDBY ON DOCK"
            else -> "TAP REFRESH"
        }

    companion object {
        const val STATUS_UNKNOWN = -1
        const val STATUS_PAUSED = 2
        const val STATUS_RETURNING = 3
        const val STATUS_DOCKED = 4
        const val STATUS_CLEANING = 5
    }
}

class CredentialStore(context: Context) {
    private val appContext = context.applicationContext

    private val encryptedPrefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            ENCRYPTED_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    private val telemetryPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(TELEMETRY_PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun saveSession(session: CachedSession) {
        encryptedPrefs.edit()
            .putString(KEY_AUTH, session.auth)
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_EMQ_TOKEN, session.emqToken)
            .putString(KEY_DEVICE_ID, session.deviceId)
            .putString(KEY_EMAIL, session.email)
            .putString(KEY_DEVICE_NAME, session.deviceName)
            .apply()
    }

    fun getSession(): CachedSession? {
        val auth = encryptedPrefs.getString(KEY_AUTH, null).orEmpty()
        val userId = encryptedPrefs.getString(KEY_USER_ID, null).orEmpty()
        val emqToken = encryptedPrefs.getString(KEY_EMQ_TOKEN, null).orEmpty()
        val deviceId = encryptedPrefs.getString(KEY_DEVICE_ID, null).orEmpty()
        if (auth.isBlank() || userId.isBlank() || emqToken.isBlank() || deviceId.isBlank()) {
            return null
        }
        return CachedSession(
            auth = auth,
            userId = userId,
            emqToken = emqToken,
            deviceId = deviceId,
            email = encryptedPrefs.getString(KEY_EMAIL, null).orEmpty(),
            deviceName = encryptedPrefs.getString(KEY_DEVICE_NAME, null).orEmpty(),
        )
    }

    fun getSavedEmail(): String {
        return encryptedPrefs.getString(KEY_EMAIL, null).orEmpty()
    }

    fun clearSession() {
        encryptedPrefs.edit().clear().apply()
        telemetryPrefs.edit().clear().apply()
    }

    fun getTelemetry(): CachedTelemetry {
        val scheduledAt = telemetryPrefs.getLong(KEY_SCHEDULED_CLEAN_AT, 0L)
        val validScheduledAt = if (scheduledAt > System.currentTimeMillis()) scheduledAt else 0L
        return CachedTelemetry(
            status = telemetryPrefs.getInt(KEY_STATUS, CachedTelemetry.STATUS_UNKNOWN),
            quantity = telemetryPrefs.getInt(KEY_QUANTITY, -1),
            chargeState = telemetryPrefs.getInt(KEY_CHARGE_STATE, 0),
            currentMapId = telemetryPrefs.getLong(KEY_CURRENT_MAP_ID, 0L),
            cleaningAreaTenths = telemetryPrefs.getInt(KEY_CLEANING_AREA, 0),
            cleaningTimeMinutes = telemetryPrefs.getInt(KEY_CLEANING_TIME, 0),
            wind = telemetryPrefs.getInt(KEY_WIND, 3),
            water = telemetryPrefs.getInt(KEY_WATER, 0),
            tankState = telemetryPrefs.getInt(KEY_TANK_STATE, 0),
            clothState = telemetryPrefs.getInt(KEY_CLOTH_STATE, 0),
            lastUpdatedMs = telemetryPrefs.getLong(KEY_LAST_UPDATED_MS, 0L),
            feedbackMessage = telemetryPrefs.getString(KEY_FEEDBACK, null).orEmpty(),
            isRefreshing = telemetryPrefs.getBoolean(KEY_IS_REFRESHING, false),
            lastErrorDetail = telemetryPrefs.getString(KEY_LAST_ERROR_DETAIL, null).orEmpty(),
            scheduledCleanAtMs = validScheduledAt,
        )
    }

    fun updateTelemetry(
        status: Int? = null,
        quantity: Int? = null,
        chargeState: Int? = null,
        currentMapId: Long? = null,
        cleaningAreaTenths: Int? = null,
        cleaningTimeMinutes: Int? = null,
        wind: Int? = null,
        water: Int? = null,
        tankState: Int? = null,
        clothState: Int? = null,
        feedbackMessage: String? = null,
        isRefreshing: Boolean? = null,
        lastErrorDetail: String? = null,
        scheduledCleanAtMs: Long? = null,
        touchTimestamp: Boolean = false,
    ) {
        telemetryPrefs.edit().apply {
            if (status != null) putInt(KEY_STATUS, status)
            if (quantity != null) putInt(KEY_QUANTITY, quantity)
            if (chargeState != null) putInt(KEY_CHARGE_STATE, chargeState)
            if (currentMapId != null && currentMapId > 0L) putLong(KEY_CURRENT_MAP_ID, currentMapId)
            if (cleaningAreaTenths != null) putInt(KEY_CLEANING_AREA, cleaningAreaTenths)
            if (cleaningTimeMinutes != null) putInt(KEY_CLEANING_TIME, cleaningTimeMinutes)
            if (wind != null) putInt(KEY_WIND, wind)
            if (water != null) putInt(KEY_WATER, water)
            if (tankState != null) putInt(KEY_TANK_STATE, tankState)
            if (clothState != null) putInt(KEY_CLOTH_STATE, clothState)
            if (feedbackMessage != null) putString(KEY_FEEDBACK, feedbackMessage)
            if (isRefreshing != null) putBoolean(KEY_IS_REFRESHING, isRefreshing)
            if (lastErrorDetail != null) putString(KEY_LAST_ERROR_DETAIL, lastErrorDetail)
            if (scheduledCleanAtMs != null) putLong(KEY_SCHEDULED_CLEAN_AT, scheduledCleanAtMs)
            if (touchTimestamp) putLong(KEY_LAST_UPDATED_MS, System.currentTimeMillis())
        }.commit()
    }

    fun saveRooms(rooms: List<VacuumRoom>) {
        val arr = JSONArray()
        for (room in rooms) {
            arr.put(JSONObject().put("id", room.id).put("name", room.name))
        }
        telemetryPrefs.edit().putString(KEY_ROOMS_JSON, arr.toString()).commit()
    }

    fun getRooms(): List<VacuumRoom> {
        val raw = telemetryPrefs.getString(KEY_ROOMS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optInt("id", -1)
                    val name = obj.optString("name", "").trim()
                    if (id >= 0 && name.isNotEmpty()) {
                        add(VacuumRoom(id = id, name = name))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveCleaningConfig(config: CleaningConfig) {
        val ids = config.selectedRoomIds.joinToString(",")
        telemetryPrefs.edit()
            .putString(KEY_SELECTED_ROOMS, ids)
            .putString(KEY_CLEAN_MODE, config.mode.name)
            .putInt(KEY_CFG_SUCTION, config.suctionLevel.coerceIn(1, 4))
            .putInt(KEY_CFG_WATER, config.waterLevel.coerceIn(1, 3))
            .putInt(KEY_CFG_PASSES, config.passes.coerceIn(1, 2))
            .commit()
    }

    fun getCleaningConfig(): CleaningConfig {
        val rawIds = telemetryPrefs.getString(KEY_SELECTED_ROOMS, "").orEmpty()
        val roomIds = rawIds.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .distinct()
        val modeName = telemetryPrefs.getString(KEY_CLEAN_MODE, CleanMode.VAC_ONLY.name).orEmpty()
        val mode = runCatching { CleanMode.valueOf(modeName) }.getOrDefault(CleanMode.VAC_ONLY)
        val suction = telemetryPrefs.getInt(KEY_CFG_SUCTION, 3).coerceIn(1, 4)
        val water = telemetryPrefs.getInt(KEY_CFG_WATER, 1).coerceIn(1, 3)
        val passes = telemetryPrefs.getInt(KEY_CFG_PASSES, 1).coerceIn(1, 2)
        return CleaningConfig(
            selectedRoomIds = roomIds,
            mode = mode,
            suctionLevel = suction,
            waterLevel = water,
            passes = passes,
        )
    }

    companion object {
        private const val ENCRYPTED_PREFS_NAME = "aquilo_secure_creds"
        private const val TELEMETRY_PREFS_NAME = "aquilo_telemetry_cache"

        private const val KEY_AUTH = "auth"
        private const val KEY_USER_ID = "userId"
        private const val KEY_EMQ_TOKEN = "EMQ_TOKEN"
        private const val KEY_DEVICE_ID = "deviceId"
        private const val KEY_EMAIL = "email"
        private const val KEY_DEVICE_NAME = "deviceName"

        private const val KEY_STATUS = "status"
        private const val KEY_QUANTITY = "quantity"
        private const val KEY_CHARGE_STATE = "chargeState"
        private const val KEY_CURRENT_MAP_ID = "currentMapId"
        private const val KEY_CLEANING_AREA = "cleaningAreaTenths"
        private const val KEY_CLEANING_TIME = "cleaningTimeMinutes"
        private const val KEY_WIND = "wind"
        private const val KEY_WATER = "water"
        private const val KEY_TANK_STATE = "tankState"
        private const val KEY_CLOTH_STATE = "clothState"
        private const val KEY_LAST_UPDATED_MS = "lastUpdatedMs"
        private const val KEY_FEEDBACK = "feedbackMessage"
        private const val KEY_IS_REFRESHING = "isRefreshing"
        private const val KEY_LAST_ERROR_DETAIL = "lastErrorDetail"
        private const val KEY_SCHEDULED_CLEAN_AT = "scheduledCleanAtMs"

        private const val KEY_ROOMS_JSON = "roomsJson"
        private const val KEY_SELECTED_ROOMS = "selectedRoomIds"
        private const val KEY_CLEAN_MODE = "cleanMode"
        private const val KEY_CFG_SUCTION = "cfgSuction"
        private const val KEY_CFG_WATER = "cfgWater"
        private const val KEY_CFG_PASSES = "cfgPasses"
    }
}
