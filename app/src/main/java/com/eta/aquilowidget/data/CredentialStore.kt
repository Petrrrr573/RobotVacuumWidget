package com.eta.aquilowidget.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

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
        val devicesArr = JSONArray()
        for (d in session.devices) {
            devicesArr.put(
                JSONObject()
                    .put("deviceId", d.deviceId)
                    .put("deviceRecordId", d.deviceRecordId)
                    .put("mac", d.mac)
                    .put("productId", d.productId)
                    .put("productModeCode", d.productModeCode)
                    .put("nickname", d.nickname)
                    .put("isOnline", d.isOnline)
            )
        }
        encryptedPrefs.edit()
            .putString(KEY_AUTH, session.auth)
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_EMQ_TOKEN, session.emqToken)
            .putString(KEY_DEVICE_ID, session.deviceId)
            .putString(KEY_EMAIL, session.email)
            .putString(KEY_DEVICE_NAME, session.deviceName)
            .putString(KEY_MAC, session.mac)
            .putString(KEY_PRODUCT_ID, session.productId)
            .putString(KEY_PRODUCT_MODE_CODE, session.productModeCode)
            .putString(KEY_DEVICE_RECORD_ID, session.deviceRecordId)
            .putString(KEY_ROOM_ID, session.roomId)
            .putString(KEY_FAMILY_ID, session.familyId)
            .putString(KEY_DEVICES_JSON, devicesArr.toString())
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
        val devices = parseDevicesJson(encryptedPrefs.getString(KEY_DEVICES_JSON, null))
        return CachedSession(
            auth = auth,
            userId = userId,
            emqToken = emqToken,
            deviceId = deviceId,
            email = encryptedPrefs.getString(KEY_EMAIL, null).orEmpty(),
            deviceName = encryptedPrefs.getString(KEY_DEVICE_NAME, null).orEmpty(),
            mac = encryptedPrefs.getString(KEY_MAC, null).orEmpty(),
            productId = encryptedPrefs.getString(KEY_PRODUCT_ID, null).orEmpty(),
            productModeCode = encryptedPrefs.getString(KEY_PRODUCT_MODE_CODE, null).orEmpty(),
            deviceRecordId = encryptedPrefs.getString(KEY_DEVICE_RECORD_ID, null).orEmpty(),
            roomId = encryptedPrefs.getString(KEY_ROOM_ID, null).orEmpty(),
            familyId = encryptedPrefs.getString(KEY_FAMILY_ID, null).orEmpty(),
            devices = devices,
        )
    }

    fun getSavedEmail(): String = encryptedPrefs.getString(KEY_EMAIL, null).orEmpty()

    fun clearSession() {
        encryptedPrefs.edit().clear().apply()
        telemetryPrefs.edit().clear().apply()
        getMapCacheFile().delete()
    }

    fun getTelemetry(): CachedTelemetry {
        val scheduledAt = telemetryPrefs.getLong(KEY_SCHEDULED_CLEAN_AT, 0L)
        val validScheduledAt = if (scheduledAt > System.currentTimeMillis()) scheduledAt else 0L
        return CachedTelemetry(
            status = telemetryPrefs.getInt(KEY_STATUS, CachedTelemetry.STATUS_UNKNOWN),
            workMode = telemetryPrefs.getInt(KEY_WORK_MODE, 0),
            fault = telemetryPrefs.getInt(KEY_FAULT, 0),
            quantity = telemetryPrefs.getInt(KEY_QUANTITY, -1),
            chargeState = telemetryPrefs.getInt(KEY_CHARGE_STATE, 0),
            currentMapId = telemetryPrefs.getLong(KEY_CURRENT_MAP_ID, 0L),
            mapNum = telemetryPrefs.getInt(KEY_MAP_NUM, 0),
            cleaningAreaTenths = telemetryPrefs.getInt(KEY_CLEANING_AREA, 0),
            cleaningTimeMinutes = telemetryPrefs.getInt(KEY_CLEANING_TIME, 0),
            mode = telemetryPrefs.getInt(KEY_MODE, 0),
            wind = telemetryPrefs.getInt(KEY_WIND, 3),
            water = telemetryPrefs.getInt(KEY_WATER, 0),
            repeatState = telemetryPrefs.getInt(KEY_REPEAT_STATE, 0),
            customType = telemetryPrefs.getInt(KEY_CUSTOM_TYPE, 0),
            tankState = telemetryPrefs.getInt(KEY_TANK_STATE, 0),
            clothState = telemetryPrefs.getInt(KEY_CLOTH_STATE, 0),
            mainBrushMinutes = telemetryPrefs.getInt(KEY_MAIN_BRUSH, -1),
            sideBrushMinutes = telemetryPrefs.getInt(KEY_SIDE_BRUSH, -1),
            filterMinutes = telemetryPrefs.getInt(KEY_FILTER, -1),
            mopLifeMinutes = telemetryPrefs.getInt(KEY_MOP_LIFE, -1),
            volume = telemetryPrefs.getInt(KEY_VOLUME, 5),
            alarm = telemetryPrefs.getInt(KEY_ALARM, 1),
            voiceType = telemetryPrefs.getInt(KEY_VOICE_TYPE, 0),
            language = telemetryPrefs.getInt(KEY_LANGUAGE, 2),
            quietIsOpen = telemetryPrefs.getBoolean(KEY_QUIET_OPEN, false),
            quietBeginMinutes = telemetryPrefs.getInt(KEY_QUIET_BEGIN, 20 * 60 + 20),
            quietEndMinutes = telemetryPrefs.getInt(KEY_QUIET_END, 4 * 60),
            carpetTurbo = telemetryPrefs.getBoolean(KEY_CARPET_TURBO, false),
            carpetAvoid = telemetryPrefs.getBoolean(KEY_CARPET_AVOID, false),
            carpetShow = telemetryPrefs.getBoolean(KEY_CARPET_SHOW, false),
            aiRecognize = telemetryPrefs.getBoolean(KEY_AI_RECOGNIZE, false),
            autoUpgrade = telemetryPrefs.getBoolean(KEY_AUTO_UPGRADE, false),
            chargeStationType = telemetryPrefs.getInt(KEY_STATION_TYPE, 0),
            stationAct = telemetryPrefs.getInt(KEY_STATION_ACT, 0),
            dustAction = telemetryPrefs.getInt(KEY_DUST_ACTION, 0),
            backToWash = telemetryPrefs.getInt(KEY_BACK_TO_WASH, 0),
            washBackFrequency = telemetryPrefs.getInt(KEY_WASH_BACK_FREQ, 6),
            dustAutoState = telemetryPrefs.getBoolean(KEY_DUST_AUTO, true),
            emptyBinType = telemetryPrefs.getInt(KEY_EMPTY_BIN_TYPE, 1),
            airdryFrequencyHours = telemetryPrefs.getInt(KEY_AIRDRY_FREQ, 3),
            cleanWaterTankState = telemetryPrefs.getInt(KEY_CLEAN_TANK_STATE, 0),
            sewageTankState = telemetryPrefs.getInt(KEY_SEWAGE_TANK_STATE, 0),
            workTimeType = telemetryPrefs.getInt(KEY_WORK_TIME_TYPE, 0),
            workTimeTotalSec = telemetryPrefs.getInt(KEY_WORK_TIME_TOTAL, 0),
            workTimeSurplusSec = telemetryPrefs.getInt(KEY_WORK_TIME_SURPLUS, 0),
            childLock = telemetryPrefs.getBoolean(KEY_CHILD_LOCK, false),
            brokenClean = telemetryPrefs.getBoolean(KEY_BROKEN_CLEAN, true),
            mopRoute = telemetryPrefs.getInt(KEY_MOP_ROUTE, 0),
            orderTotal = telemetryPrefs.getInt(KEY_ORDER_TOTAL, 0),
            orderEnabled = telemetryPrefs.getInt(KEY_ORDER_ENABLED, 0),
            firmware = telemetryPrefs.getString(KEY_FIRMWARE, null).orEmpty(),
            firmwareCode = telemetryPrefs.getInt(KEY_FIRMWARE_CODE, 0),
            netRssi = telemetryPrefs.getString(KEY_NET_RSSI, null).orEmpty(),
            netIp = telemetryPrefs.getString(KEY_NET_IP, null).orEmpty(),
            netMac = telemetryPrefs.getString(KEY_NET_MAC, null).orEmpty(),
            lastUpdatedMs = telemetryPrefs.getLong(KEY_LAST_UPDATED_MS, 0L),
            feedbackMessage = telemetryPrefs.getString(KEY_FEEDBACK, null).orEmpty(),
            isRefreshing = telemetryPrefs.getBoolean(KEY_IS_REFRESHING, false),
            lastErrorDetail = telemetryPrefs.getString(KEY_LAST_ERROR_DETAIL, null).orEmpty(),
            scheduledCleanAtMs = validScheduledAt,
        )
    }

    fun updateTelemetry(
        status: Int? = null,
        workMode: Int? = null,
        fault: Int? = null,
        quantity: Int? = null,
        chargeState: Int? = null,
        currentMapId: Long? = null,
        mapNum: Int? = null,
        cleaningAreaTenths: Int? = null,
        cleaningTimeMinutes: Int? = null,
        mode: Int? = null,
        wind: Int? = null,
        water: Int? = null,
        repeatState: Int? = null,
        customType: Int? = null,
        tankState: Int? = null,
        clothState: Int? = null,
        mainBrushMinutes: Int? = null,
        sideBrushMinutes: Int? = null,
        filterMinutes: Int? = null,
        mopLifeMinutes: Int? = null,
        volume: Int? = null,
        alarm: Int? = null,
        voiceType: Int? = null,
        language: Int? = null,
        quietIsOpen: Boolean? = null,
        quietBeginMinutes: Int? = null,
        quietEndMinutes: Int? = null,
        carpetTurbo: Boolean? = null,
        carpetAvoid: Boolean? = null,
        carpetShow: Boolean? = null,
        aiRecognize: Boolean? = null,
        autoUpgrade: Boolean? = null,
        chargeStationType: Int? = null,
        stationAct: Int? = null,
        dustAction: Int? = null,
        backToWash: Int? = null,
        washBackFrequency: Int? = null,
        dustAutoState: Boolean? = null,
        emptyBinType: Int? = null,
        airdryFrequencyHours: Int? = null,
        cleanWaterTankState: Int? = null,
        sewageTankState: Int? = null,
        workTimeType: Int? = null,
        workTimeTotalSec: Int? = null,
        workTimeSurplusSec: Int? = null,
        childLock: Boolean? = null,
        brokenClean: Boolean? = null,
        mopRoute: Int? = null,
        orderTotal: Int? = null,
        orderEnabled: Int? = null,
        firmware: String? = null,
        firmwareCode: Int? = null,
        netRssi: String? = null,
        netIp: String? = null,
        netMac: String? = null,
        feedbackMessage: String? = null,
        isRefreshing: Boolean? = null,
        lastErrorDetail: String? = null,
        scheduledCleanAtMs: Long? = null,
        touchTimestamp: Boolean = false,
    ) {
        telemetryPrefs.edit().apply {
            if (status != null) putInt(KEY_STATUS, status)
            if (workMode != null) putInt(KEY_WORK_MODE, workMode)
            if (fault != null) putInt(KEY_FAULT, fault)
            if (quantity != null) putInt(KEY_QUANTITY, quantity)
            if (chargeState != null) putInt(KEY_CHARGE_STATE, chargeState)
            if (currentMapId != null && currentMapId > 0L) putLong(KEY_CURRENT_MAP_ID, currentMapId)
            if (mapNum != null) putInt(KEY_MAP_NUM, mapNum)
            if (cleaningAreaTenths != null) putInt(KEY_CLEANING_AREA, cleaningAreaTenths)
            if (cleaningTimeMinutes != null) putInt(KEY_CLEANING_TIME, cleaningTimeMinutes)
            if (mode != null) putInt(KEY_MODE, mode)
            if (wind != null) putInt(KEY_WIND, wind)
            if (water != null) putInt(KEY_WATER, water)
            if (repeatState != null) putInt(KEY_REPEAT_STATE, repeatState)
            if (customType != null) putInt(KEY_CUSTOM_TYPE, customType)
            if (tankState != null) putInt(KEY_TANK_STATE, tankState)
            if (clothState != null) putInt(KEY_CLOTH_STATE, clothState)
            if (mainBrushMinutes != null) putInt(KEY_MAIN_BRUSH, mainBrushMinutes)
            if (sideBrushMinutes != null) putInt(KEY_SIDE_BRUSH, sideBrushMinutes)
            if (filterMinutes != null) putInt(KEY_FILTER, filterMinutes)
            if (mopLifeMinutes != null) putInt(KEY_MOP_LIFE, mopLifeMinutes)
            if (volume != null) putInt(KEY_VOLUME, volume)
            if (alarm != null) putInt(KEY_ALARM, alarm)
            if (voiceType != null) putInt(KEY_VOICE_TYPE, voiceType)
            if (language != null) putInt(KEY_LANGUAGE, language)
            if (quietIsOpen != null) putBoolean(KEY_QUIET_OPEN, quietIsOpen)
            if (quietBeginMinutes != null) putInt(KEY_QUIET_BEGIN, quietBeginMinutes)
            if (quietEndMinutes != null) putInt(KEY_QUIET_END, quietEndMinutes)
            if (carpetTurbo != null) putBoolean(KEY_CARPET_TURBO, carpetTurbo)
            if (carpetAvoid != null) putBoolean(KEY_CARPET_AVOID, carpetAvoid)
            if (carpetShow != null) putBoolean(KEY_CARPET_SHOW, carpetShow)
            if (aiRecognize != null) putBoolean(KEY_AI_RECOGNIZE, aiRecognize)
            if (autoUpgrade != null) putBoolean(KEY_AUTO_UPGRADE, autoUpgrade)
            if (chargeStationType != null) putInt(KEY_STATION_TYPE, chargeStationType)
            if (stationAct != null) putInt(KEY_STATION_ACT, stationAct)
            if (dustAction != null) putInt(KEY_DUST_ACTION, dustAction)
            if (backToWash != null) putInt(KEY_BACK_TO_WASH, backToWash)
            if (washBackFrequency != null) putInt(KEY_WASH_BACK_FREQ, washBackFrequency)
            if (dustAutoState != null) putBoolean(KEY_DUST_AUTO, dustAutoState)
            if (emptyBinType != null) putInt(KEY_EMPTY_BIN_TYPE, emptyBinType)
            if (airdryFrequencyHours != null) putInt(KEY_AIRDRY_FREQ, airdryFrequencyHours)
            if (cleanWaterTankState != null) putInt(KEY_CLEAN_TANK_STATE, cleanWaterTankState)
            if (sewageTankState != null) putInt(KEY_SEWAGE_TANK_STATE, sewageTankState)
            if (workTimeType != null) putInt(KEY_WORK_TIME_TYPE, workTimeType)
            if (workTimeTotalSec != null) putInt(KEY_WORK_TIME_TOTAL, workTimeTotalSec)
            if (workTimeSurplusSec != null) putInt(KEY_WORK_TIME_SURPLUS, workTimeSurplusSec)
            if (childLock != null) putBoolean(KEY_CHILD_LOCK, childLock)
            if (brokenClean != null) putBoolean(KEY_BROKEN_CLEAN, brokenClean)
            if (mopRoute != null) putInt(KEY_MOP_ROUTE, mopRoute)
            if (orderTotal != null) putInt(KEY_ORDER_TOTAL, orderTotal)
            if (orderEnabled != null) putInt(KEY_ORDER_ENABLED, orderEnabled)
            if (firmware != null) putString(KEY_FIRMWARE, firmware)
            if (firmwareCode != null) putInt(KEY_FIRMWARE_CODE, firmwareCode)
            if (netRssi != null) putString(KEY_NET_RSSI, netRssi)
            if (netIp != null) putString(KEY_NET_IP, netIp)
            if (netMac != null) putString(KEY_NET_MAC, netMac)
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
            arr.put(
                JSONObject()
                    .put("id", room.id)
                    .put("name", room.name)
                    .put("materialId", room.materialId)
                    .put("mode", room.mode)
                    .put("wind", room.wind)
                    .put("water", room.water)
                    .put("repeat", room.repeat)
                    .put("carpet", room.carpet)
                    .put("customEnabled", room.customEnabled)
                    .put("pad9", room.pad9)
                    .put("pad10", room.pad10)
                    .put("carpetAvoidance", room.carpetAvoidance)
                    .put("colorId", room.colorId)
            )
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
                        add(
                            VacuumRoom(
                                id = id,
                                name = name,
                                materialId = obj.optInt("materialId", 0),
                                mode = obj.optInt("mode", 0),
                                wind = obj.optInt("wind", 3),
                                water = obj.optInt("water", 1),
                                repeat = obj.optInt("repeat", 0),
                                carpet = obj.optInt("carpet", 0),
                                customEnabled = obj.optBoolean("customEnabled", false),
                                pad9 = obj.optInt("pad9", 0),
                                pad10 = obj.optInt("pad10", 0),
                                carpetAvoidance = obj.optBoolean("carpetAvoidance", false),
                                colorId = obj.optInt("colorId", (i % 5) + 1),
                            )
                        )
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
            .putInt(KEY_CFG_MOP_WASH_SQM, config.mopBackToWashSqm)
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
        val washSqm = telemetryPrefs.getInt(KEY_CFG_MOP_WASH_SQM, 6)
        return CleaningConfig(
            selectedRoomIds = roomIds,
            mode = mode,
            suctionLevel = suction,
            waterLevel = water,
            passes = passes,
            mopBackToWashSqm = washSqm,
        )
    }

    fun savePresets(presets: List<CleaningPreset>) {
        val arr = JSONArray()
        for (p in presets.filter { !it.isBuiltIn }) {
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("rooms", p.config.selectedRoomIds.joinToString(","))
                    .put("mode", p.config.mode.name)
                    .put("suction", p.config.suctionLevel)
                    .put("water", p.config.waterLevel)
                    .put("passes", p.config.passes)
                    .put("washSqm", p.config.mopBackToWashSqm)
            )
        }
        telemetryPrefs.edit().putString(KEY_PRESETS_JSON, arr.toString()).commit()
    }

    fun getPresets(): List<CleaningPreset> {
        val builtIns = listOf(
            CleaningPreset(
                id = "builtin_quick_vac",
                name = "Quick Vac",
                config = CleaningConfig(mode = CleanMode.VAC_ONLY, suctionLevel = 3, passes = 1),
                isBuiltIn = true,
            ),
            CleaningPreset(
                id = "builtin_deep_mop",
                name = "Deep Vac+Mop",
                config = CleaningConfig(mode = CleanMode.VAC_AND_MOP, suctionLevel = 4, waterLevel = 2, passes = 2),
                isBuiltIn = true,
            ),
            CleaningPreset(
                id = "builtin_quiet_night",
                name = "Quiet Night",
                config = CleaningConfig(mode = CleanMode.VAC_ONLY, suctionLevel = 1, passes = 1),
                isBuiltIn = true,
            ),
            CleaningPreset(
                id = "builtin_custom_map",
                name = "Room Prefs",
                config = CleaningConfig(mode = CleanMode.ROOM_PREFS),
                isBuiltIn = true,
            ),
        )
        val raw = telemetryPrefs.getString(KEY_PRESETS_JSON, null) ?: return builtIns
        val custom = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "")
                    val name = o.optString("name", "")
                    if (id.isBlank() || name.isBlank()) continue
                    val rIds = o.optString("rooms", "")
                        .split(",")
                        .mapNotNull { it.trim().toIntOrNull() }
                    val mode = runCatching { CleanMode.valueOf(o.optString("mode", "")) }
                        .getOrDefault(CleanMode.VAC_ONLY)
                    add(
                        CleaningPreset(
                            id = id,
                            name = name,
                            config = CleaningConfig(
                                selectedRoomIds = rIds,
                                mode = mode,
                                suctionLevel = o.optInt("suction", 3).coerceIn(1, 4),
                                waterLevel = o.optInt("water", 1).coerceIn(1, 3),
                                passes = o.optInt("passes", 1).coerceIn(1, 2),
                                mopBackToWashSqm = o.optInt("washSqm", 6),
                            ),
                            isBuiltIn = false,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
        return custom + builtIns
    }

    fun saveSchedules(schedules: List<RobotSchedule>) {
        val arr = JSONArray()
        for (s in schedules) {
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("hour", s.hour)
                    .put("minute", s.minute)
                    .put("dayMask", s.dayMask)
                    .put("enabled", s.enabled)
                    .put("mapId", s.mapId)
                    .put("isGlobal", s.isGlobal)
                    .put("preferType", s.preferType)
                    .put("rooms", s.roomIds.joinToString(","))
                    .put("mode", s.mode.name)
                    .put("suction", s.suctionLevel)
                    .put("water", s.waterLevel)
                    .put("passes", s.passes)
                    .put("label", s.label)
            )
        }
        telemetryPrefs.edit().putString(KEY_SCHEDULES_JSON, arr.toString()).commit()
    }

    fun getSchedules(): List<RobotSchedule> {
        val raw = telemetryPrefs.getString(KEY_SCHEDULES_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val mode = runCatching { CleanMode.valueOf(o.optString("mode", "")) }
                        .getOrDefault(CleanMode.VAC_ONLY)
                    val rIds = o.optString("rooms", "").split(",").mapNotNull { it.trim().toIntOrNull() }
                    add(
                        RobotSchedule(
                            id = o.optInt("id", i + 1),
                            hour = o.optInt("hour", 9).coerceIn(0, 23),
                            minute = o.optInt("minute", 0).coerceIn(0, 59),
                            dayMask = o.optInt("dayMask", 0x7F),
                            enabled = o.optBoolean("enabled", true),
                            mapId = o.optLong("mapId", 0L),
                            isGlobal = o.optBoolean("isGlobal", true),
                            preferType = o.optInt("preferType", 0),
                            roomIds = rIds,
                            mode = mode,
                            suctionLevel = o.optInt("suction", 3).coerceIn(1, 4),
                            waterLevel = o.optInt("water", 1).coerceIn(1, 3),
                            passes = o.optInt("passes", 1).coerceIn(1, 2),
                            label = o.optString("label", ""),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveCleanRecords(records: List<CleanRecordItem>) {
        val arr = JSONArray()
        for (r in records.take(100)) {
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("ts", r.timestampMs)
                    .put("area", r.areaSqm)
                    .put("dur", r.durationMinutes)
                    .put("mode", r.modeLabel)
                    .put("done", r.completed)
            )
        }
        telemetryPrefs.edit().putString(KEY_RECORDS_JSON, arr.toString()).commit()
    }

    fun getCleanRecords(): List<CleanRecordItem> {
        val raw = telemetryPrefs.getString(KEY_RECORDS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        CleanRecordItem(
                            id = o.optString("id", "$i"),
                            timestampMs = o.optLong("ts", 0L),
                            areaSqm = o.optDouble("area", 0.0),
                            durationMinutes = o.optInt("dur", 0),
                            modeLabel = o.optString("mode", "Auto"),
                            completed = o.optBoolean("done", true),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun appendLocalCleanRecord(areaSqm: Double, durationMinutes: Int, modeLabel: String) {
        if (areaSqm <= 0.0 && durationMinutes <= 0) return
        val existing = getCleanRecords().toMutableList()
        val id = "local_${System.currentTimeMillis()}"
        existing.add(
            0,
            CleanRecordItem(
                id = id,
                timestampMs = System.currentTimeMillis(),
                areaSqm = areaSqm,
                durationMinutes = durationMinutes,
                modeLabel = modeLabel,
                completed = true,
            )
        )
        saveCleanRecords(existing.take(100))
    }

    fun saveCachedMapBytes(bytes: ByteArray) {
        runCatching { getMapCacheFile().writeBytes(bytes) }
    }

    fun getCachedMapBytes(): ByteArray? {
        val f = getMapCacheFile()
        return if (f.exists() && f.length() > 0L) runCatching { f.readBytes() }.getOrNull() else null
    }

    private fun getMapCacheFile(): File = File(appContext.filesDir, "aquilo_cached_map.pb")

    private fun parseDevicesJson(raw: String?): List<RobotDeviceInfo> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val did = o.optString("deviceId", "")
                    if (did.isBlank()) continue
                    add(
                        RobotDeviceInfo(
                            deviceId = did,
                            deviceRecordId = o.optString("deviceRecordId", ""),
                            mac = o.optString("mac", ""),
                            productId = o.optString("productId", ""),
                            productModeCode = o.optString("productModeCode", ""),
                            nickname = o.optString("nickname", ""),
                            isOnline = o.optBoolean("isOnline", true),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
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
        private const val KEY_MAC = "mac"
        private const val KEY_PRODUCT_ID = "productId"
        private const val KEY_PRODUCT_MODE_CODE = "productModeCode"
        private const val KEY_DEVICE_RECORD_ID = "deviceRecordId"
        private const val KEY_ROOM_ID = "roomId"
        private const val KEY_FAMILY_ID = "familyId"
        private const val KEY_DEVICES_JSON = "devicesJson"

        private const val KEY_STATUS = "status"
        private const val KEY_WORK_MODE = "workMode"
        private const val KEY_FAULT = "fault"
        private const val KEY_QUANTITY = "quantity"
        private const val KEY_CHARGE_STATE = "chargeState"
        private const val KEY_CURRENT_MAP_ID = "currentMapId"
        private const val KEY_MAP_NUM = "mapNum"
        private const val KEY_CLEANING_AREA = "cleaningAreaTenths"
        private const val KEY_CLEANING_TIME = "cleaningTimeMinutes"
        private const val KEY_MODE = "mode"
        private const val KEY_WIND = "wind"
        private const val KEY_WATER = "water"
        private const val KEY_REPEAT_STATE = "repeatState"
        private const val KEY_CUSTOM_TYPE = "customType"
        private const val KEY_TANK_STATE = "tankState"
        private const val KEY_CLOTH_STATE = "clothState"
        private const val KEY_MAIN_BRUSH = "mainBrushMin"
        private const val KEY_SIDE_BRUSH = "sideBrushMin"
        private const val KEY_FILTER = "filterMin"
        private const val KEY_MOP_LIFE = "mopLifeMin"
        private const val KEY_VOLUME = "volume"
        private const val KEY_ALARM = "alarm"
        private const val KEY_VOICE_TYPE = "voiceType"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_QUIET_OPEN = "quietOpen"
        private const val KEY_QUIET_BEGIN = "quietBeginMin"
        private const val KEY_QUIET_END = "quietEndMin"
        private const val KEY_CARPET_TURBO = "carpetTurbo"
        private const val KEY_CARPET_AVOID = "carpetAvoid"
        private const val KEY_CARPET_SHOW = "carpetShow"
        private const val KEY_AI_RECOGNIZE = "aiRecognize"
        private const val KEY_AUTO_UPGRADE = "autoUpgrade"
        private const val KEY_STATION_TYPE = "stationType"
        private const val KEY_STATION_ACT = "stationAct"
        private const val KEY_DUST_ACTION = "dustAction"
        private const val KEY_BACK_TO_WASH = "backToWash"
        private const val KEY_WASH_BACK_FREQ = "washBackFreq"
        private const val KEY_DUST_AUTO = "dustAuto"
        private const val KEY_EMPTY_BIN_TYPE = "emptyBinType"
        private const val KEY_AIRDRY_FREQ = "airdryFreq"
        private const val KEY_CLEAN_TANK_STATE = "cleanTankState"
        private const val KEY_SEWAGE_TANK_STATE = "sewageTankState"
        private const val KEY_WORK_TIME_TYPE = "workTimeType"
        private const val KEY_WORK_TIME_TOTAL = "workTimeTotal"
        private const val KEY_WORK_TIME_SURPLUS = "workTimeSurplus"
        private const val KEY_CHILD_LOCK = "childLock"
        private const val KEY_BROKEN_CLEAN = "brokenClean"
        private const val KEY_MOP_ROUTE = "mopRoute"
        private const val KEY_ORDER_TOTAL = "orderTotal"
        private const val KEY_ORDER_ENABLED = "orderEnabled"
        private const val KEY_FIRMWARE = "firmware"
        private const val KEY_FIRMWARE_CODE = "firmwareCode"
        private const val KEY_NET_RSSI = "netRssi"
        private const val KEY_NET_IP = "netIp"
        private const val KEY_NET_MAC = "netMac"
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
        private const val KEY_CFG_MOP_WASH_SQM = "cfgMopWashSqm"
        private const val KEY_PRESETS_JSON = "presetsJson"
        private const val KEY_SCHEDULES_JSON = "schedulesJson"
        private const val KEY_RECORDS_JSON = "recordsJson"
    }
}
