package com.eta.aquilowidget.cloud

import android.util.Log
import com.eta.aquilowidget.data.CachedSession
import com.eta.aquilowidget.data.CleanMode
import com.eta.aquilowidget.data.CleanRecordItem
import com.eta.aquilowidget.data.CleaningConfig
import com.eta.aquilowidget.data.FirmwareUpdateInfo
import com.eta.aquilowidget.data.RobotDeviceInfo
import com.eta.aquilowidget.data.RobotSchedule
import com.eta.aquilowidget.data.SavedMapInfo
import com.eta.aquilowidget.data.VacuumRoom
import com.eta.aquilowidget.data.VoicePackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.TimeZone
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

enum class VacuumCommand {
    CLEAN,
    PAUSE,
    STOP,
    DOCK,
    CANCEL_DOCK,
    LOCATE,
    EMPTY_DUST,
    WASH_MOP,
    DRY_MOP,
    STOP_STATION,
    CALIBRATE,
    BUILD_MAP,
    RESET_MAP,
    FACTORY_RESET,
}

data class RoomPreferencesResult(
    val preferOn: Boolean,
    val rooms: List<VacuumRoom>,
)

data class TelemetrySnapshot(
    val status: Int? = null,
    val workMode: Int? = null,
    val fault: Int? = null,
    val quantity: Int? = null,
    val chargeState: Int? = null,
    val currentMapId: Long? = null,
    val mapNum: Int? = null,
    val cleaningAreaTenths: Int? = null,
    val cleaningTimeMinutes: Int? = null,
    val mode: Int? = null,
    val wind: Int? = null,
    val water: Int? = null,
    val repeatState: Int? = null,
    val customType: Int? = null,
    val tankState: Int? = null,
    val clothState: Int? = null,
    val mainBrushMinutes: Int? = null,
    val sideBrushMinutes: Int? = null,
    val filterMinutes: Int? = null,
    val mopLifeMinutes: Int? = null,
    val volume: Int? = null,
    val alarm: Int? = null,
    val voiceType: Int? = null,
    val language: Int? = null,
    val quietIsOpen: Boolean? = null,
    val quietBeginMinutes: Int? = null,
    val quietEndMinutes: Int? = null,
    val carpetTurbo: Boolean? = null,
    val carpetAvoid: Boolean? = null,
    val carpetShow: Boolean? = null,
    val aiRecognize: Boolean? = null,
    val autoUpgrade: Boolean? = null,
    val chargeStationType: Int? = null,
    val stationAct: Int? = null,
    val dustAction: Int? = null,
    val backToWash: Int? = null,
    val washBackFrequency: Int? = null,
    val dustAutoState: Boolean? = null,
    val emptyBinType: Int? = null,
    val airdryFrequencyHours: Int? = null,
    val cleanWaterTankState: Int? = null,
    val sewageTankState: Int? = null,
    val workTimeType: Int? = null,
    val workTimeTotalSec: Int? = null,
    val workTimeSurplusSec: Int? = null,
    val childLock: Boolean? = null,
    val brokenClean: Boolean? = null,
    val mopRoute: Int? = null,
    val orderTotal: Int? = null,
    val orderEnabled: Int? = null,
    val firmware: String? = null,
    val firmwareCode: Int? = null,
    val netRssi: String? = null,
    val netIp: String? = null,
    val netMac: String? = null,
    val receivedAny: Boolean = false,
)

class AquiloCloudException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Complete 3irobotix AIoT cloud REST + MQTTS client for ETA Aquilo PRO 7243 90000.
 */
class AquiloCloudClient {

    private val httpClient: OkHttpClient by lazy { buildPinnedHttpClient() }
    private val plainDownloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    suspend fun loginAndFetchDevice(email: String, password: String): CachedSession =
        withContext(Dispatchers.IO) {
            val trimmedEmail = email.trim()
            if (trimmedEmail.isEmpty() || password.isEmpty()) {
                throw AquiloCloudException("Email and password are required.")
            }

            val registerId = AquiloCrypto.randomAlphaNum(19)
            val loginBody = linkedMapOf<String, Any?>(
                "tenantId" to TENANT_ID,
                "lang" to "en",
                "token" to null,
                "userId" to null,
                "password" to AquiloCrypto.encrypt(TENANT_ID, password),
                "username" to AquiloCrypto.encrypt(TENANT_ID, trimmedEmail),
                "authcode" to null,
                "projectType" to PROJECT_TYPE,
                "versionCode" to 10004,
                "versionName" to "1.0.4",
                "phoneBrand" to AquiloCrypto.encrypt(TENANT_ID, "xiaomi_mi 9"),
                "phoneSys" to 1,
                "noticeSetting" to linkedMapOf(
                    "andIpad" to registerId,
                    "android" to registerId,
                ),
            )

            val loginReply = executeRequest(
                method = "POST",
                path = LOGIN_PATH,
                body = loginBody,
                auth = "",
                userId = "",
            )

            val loginCode = loginReply.optInt("code", -1)
            if (loginCode != 0) {
                val msg = loginReply.optString("msg", "Unknown error")
                throw AquiloCloudException("Login failed (code $loginCode): $msg")
            }

            val resultObj = loginReply.opt("result")
                ?: throw AquiloCloudException("Login response missing 'result'.")

            val userId = findRecursive(resultObj, "id", "userId", "user_id").orEmpty()
            val auth = findRecursive(resultObj, "AUTH", "auth", "token").orEmpty()
            val emqToken = findRecursive(resultObj, "EMQ_TOKEN", "emqToken").orEmpty()

            if (userId.isBlank() || auth.isBlank() || emqToken.isBlank()) {
                throw AquiloCloudException(
                    "Incomplete login tokens (userId=${userId.isNotBlank()}, " +
                        "auth=${auth.isNotBlank()}, emqToken=${emqToken.isNotBlank()})."
                )
            }

            val devicesPath = "$DEVICES_PATH_PREFIX$userId"
            val devicesReply = executeRequest(
                method = "GET",
                path = devicesPath,
                body = null,
                auth = auth,
                userId = userId,
            )

            val devicesCode = devicesReply.optInt("code", -1)
            if (devicesCode != 0) {
                val msg = devicesReply.optString("msg", "Unknown error")
                throw AquiloCloudException("Device lookup failed (code $devicesCode): $msg")
            }

            val devicesArray = devicesReply.optJSONArray("result")
                ?: throw AquiloCloudException("No devices list returned by cloud.")
            if (devicesArray.length() == 0) {
                throw AquiloCloudException("No robot vacuums found on this account.")
            }

            val parsedDevices = parseAllDevices(devicesArray)
            val chosenDevice = selectTargetDevice(devicesArray)
                ?: throw AquiloCloudException("Could not parse device entry from cloud response.")

            val deviceId = extractNonBlank(chosenDevice, "sn", "deviceSn", "deviceId", "device_id", "id")
                ?: throw AquiloCloudException("Device record is missing sn/deviceId.")
            val deviceName = extractNonBlank(chosenDevice, "nickname", "name", "deviceName", "model")
                ?: "ETA Aquilo PRO"
            val mac = extractNonBlank(chosenDevice, "mac", "deviceMac").orEmpty()
            val productId = extractNonBlank(chosenDevice, "productId", "product_id") ?: PRODUCT_ID
            val productModeCode = extractNonBlank(chosenDevice, "productModeCode", "product_mode_code")
                ?: DEFAULT_PRODUCT_MODE_CODE
            val deviceRecordId = extractNonBlank(chosenDevice, "deviceId", "device_id", "id") ?: deviceId
            val roomId = extractNonBlank(chosenDevice, "roomId", "room_id").orEmpty()
            val familyId = extractNonBlank(chosenDevice, "familyId", "family_id").orEmpty()

            CachedSession(
                auth = auth,
                userId = userId,
                emqToken = emqToken,
                deviceId = deviceId,
                email = trimmedEmail,
                deviceName = deviceName,
                mac = mac,
                productId = productId,
                productModeCode = productModeCode,
                deviceRecordId = deviceRecordId,
                roomId = roomId,
                familyId = familyId,
                devices = parsedDevices,
            )
        }

    /**
     * Opens a short-lived MQTTS connection, applies cleaning config (when [command] is CLEAN),
     * publishes the QoS 1 command, and disconnects immediately (or waits up to [listenReplyMs]).
     */
    suspend fun sendCommand(
        session: CachedSession,
        command: VacuumCommand,
        config: CleaningConfig = CleaningConfig(),
        listenReplyMs: Long = 0L,
    ): String? =
        withContext(Dispatchers.IO) {
            val epochMs = System.currentTimeMillis().toString()
            val pid = session.productId.ifBlank { PRODUCT_ID }
            val baseTopic = "/mqtt/$pid/${session.deviceId}"
            val (topic, payload) = buildCommandPacket(session.deviceId, command, epochMs, config, pid)
            val replyRef = AtomicReference<String?>(null)
            val replyLatch = CountDownLatch(1)

            val client = createMqttClient(session.userId)
            client.setCallback(object : MqttCallback {
                override fun connectionLost(cause: Throwable?) {
                    Log.w(TAG, "MQTT command connection lost: ${formatThrowable(cause)}", cause)
                }

                override fun messageArrived(msgTopic: String?, message: MqttMessage?) {
                    val raw = message?.payload?.toString(Charsets.UTF_8) ?: return
                    Log.i(TAG, "MQTT reply on $msgTopic: $raw")
                    if (msgTopic?.contains("service_invoke_reply") == true) {
                        replyRef.set("$msgTopic -> $raw")
                        replyLatch.countDown()
                    } else {
                        replyRef.compareAndSet(null, "$msgTopic -> $raw")
                    }
                }

                override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
            })
            try {
                client.connect(buildMqttConnectOptions(session))
                if (listenReplyMs > 0L) {
                    client.subscribe(
                        arrayOf(
                            "$baseTopic/thing/service/property/set_reply",
                            "$baseTopic/thing/service_invoke_reply/#",
                        ),
                        intArrayOf(1, 1),
                    )
                }

                if (command == VacuumCommand.CLEAN) {
                    val propSetPayload = buildCleanPropsPayload(config, (System.currentTimeMillis() - 1).toString())
                    publishQos1(client, "$baseTopic/thing/service/property/set", propSetPayload)
                    Thread.sleep(150L)
                }

                Log.i(TAG, "Publishing $command to $topic payload=$payload")
                publishQos1(client, topic, payload)
                if (listenReplyMs > 0L) {
                    replyLatch.await(listenReplyMs, TimeUnit.MILLISECONDS)
                }
                replyRef.get()
            } catch (e: Exception) {
                val detail = formatThrowable(e)
                Log.e(TAG, "MQTT command ($command) failed: $detail", e)
                throw AquiloCloudException("MQTT command ($command) failed: $detail", e)
            } finally {
                disconnectQuietly(client)
            }
        }

    /**
     * Publishes a `prop.set` payload via short-lived MQTTS connection.
     */
    suspend fun setProperties(
        session: CachedSession,
        params: Map<String, Any?>,
        listenReplyMs: Long = 1200L,
    ): String? = withContext(Dispatchers.IO) {
        val pid = session.productId.ifBlank { PRODUCT_ID }
        val baseTopic = "/mqtt/$pid/${session.deviceId}"
        val epochMs = System.currentTimeMillis().toString()
        val payload = buildPropSetPayload(params, epochMs)
        publishAndAwaitReply(
            session = session,
            publishTopic = "$baseTopic/thing/service/property/set",
            payload = payload,
            replyTopic = "$baseTopic/thing/service/property/set_reply",
            timeoutMs = listenReplyMs,
        )
    }

    /**
     * Generic service invoke helper over short-lived MQTTS.
     */
    suspend fun invokeService(
        session: CachedSession,
        serviceName: String,
        params: Map<String, Any?> = emptyMap(),
        timeoutMs: Long = 3000L,
    ): String? = withContext(Dispatchers.IO) {
        val pid = session.productId.ifBlank { PRODUCT_ID }
        val baseTopic = "/mqtt/$pid/${session.deviceId}"
        val epochMs = System.currentTimeMillis().toString()
        val payload = buildServiceInvokePayload(serviceName, params, epochMs)
        publishAndAwaitReply(
            session = session,
            publishTopic = "$baseTopic/thing/service_invoke/$serviceName",
            payload = payload,
            replyTopic = "$baseTopic/thing/service_invoke_reply/$serviceName",
            timeoutMs = timeoutMs,
        )
    }

    /**
     * Fetches the robot's mapped rooms & full per-room preference rows via `service.get_preference`.
     */
    suspend fun fetchRoomsAndPreferences(
        session: CachedSession,
        mapId: Long,
        timeoutMs: Long = 5000L,
    ): RoomPreferencesResult = withContext(Dispatchers.IO) {
        if (mapId <= 0L) return@withContext RoomPreferencesResult(false, emptyList())
        val raw = invokeService(
            session = session,
            serviceName = "get_preference",
            params = linkedMapOf("map_id" to mapId),
            timeoutMs = timeoutMs,
        ) ?: return@withContext RoomPreferencesResult(false, emptyList())
        parsePreferenceReply(raw)
    }

    /**
     * Backward-compatible wrapper returning only the room list.
     */
    suspend fun fetchRooms(
        session: CachedSession,
        mapId: Long,
        timeoutMs: Long = 5000L,
    ): List<VacuumRoom> = fetchRoomsAndPreferences(session, mapId, timeoutMs).rooms

    /**
     * Persists ordered per-room cleaning preferences on the robot via `service.set_preference`.
     */
    suspend fun saveRoomPreferences(
        session: CachedSession,
        mapId: Long,
        rooms: List<VacuumRoom>,
    ): String? {
        val payload = buildSetPreferenceParams(mapId, rooms)
        return invokeService(session, "set_preference", payload, timeoutMs = 2500L)
    }

    /**
     * Switches between Standard/Normal (0) and Customize (1) cleaning mode on the robot.
     */
    suspend fun setPreferenceMode(
        session: CachedSession,
        customMode: Boolean,
    ): String? {
        val preferType = if (customMode) 1 else 0
        setProperties(session, linkedMapOf("custom_type" to preferType), listenReplyMs = 600L)
        return invokeService(
            session = session,
            serviceName = "set_preference_type",
            params = linkedMapOf("prefer_type" to preferType),
            timeoutMs = 2000L,
        )
    }

    /**
     * Resets custom preferences for specific room IDs (or all rooms if [roomIds] is empty).
     */
    suspend fun eraseRoomPreferences(
        session: CachedSession,
        mapId: Long,
        roomIds: List<Int> = emptyList(),
    ): String? {
        return invokeService(
            session = session,
            serviceName = "erase_preference",
            params = linkedMapOf(
                "map_id" to mapId,
                "prefer_type" to 1,
                "erase_ids" to roomIds,
            ),
            timeoutMs = 2000L,
        )
    }

    /**
     * Area / Zone clean: defines rectangle corners `[x1, y1, x2, y2, x3, y3, x4, y4]` in world metres,
     * then starts zone cleaning.
     */
    suspend fun startZoneClean(
        session: CachedSession,
        worldRectPoints: List<Float>,
        config: CleaningConfig,
    ): String? = withContext(Dispatchers.IO) {
        val pid = session.productId.ifBlank { PRODUCT_ID }
        val baseTopic = "/mqtt/$pid/${session.deviceId}"
        val client = createMqttClient(session.userId)
        try {
            client.connect(buildMqttConnectOptions(session))
            val t0 = System.currentTimeMillis()
            publishQos1(
                client,
                "$baseTopic/thing/service/property/set",
                buildCleanPropsPayload(config, t0.toString()),
            )
            Thread.sleep(120L)
            publishQos1(
                client,
                "$baseTopic/thing/service_invoke/set_zone_points",
                buildServiceInvokePayload(
                    "set_zone_points",
                    linkedMapOf("zone_points" to worldRectPoints),
                    (t0 + 1).toString(),
                ),
            )
            Thread.sleep(150L)
            publishQos1(
                client,
                "$baseTopic/thing/service_invoke/set_zone_clean",
                buildServiceInvokePayload(
                    "set_zone_clean",
                    linkedMapOf("ctrl_value" to 1),
                    (t0 + 2).toString(),
                ),
            )
            "Zone clean started"
        } catch (e: Exception) {
            throw AquiloCloudException("Zone clean failed: ${formatThrowable(e)}", e)
        } finally {
            disconnectQuietly(client)
        }
    }

    /**
     * Spot / Point clean at world coordinates (x, y) in metres.
     */
    suspend fun startPointClean(
        session: CachedSession,
        worldX: Float,
        worldY: Float,
    ): String? = withContext(Dispatchers.IO) {
        val pid = session.productId.ifBlank { PRODUCT_ID }
        val baseTopic = "/mqtt/$pid/${session.deviceId}"
        val client = createMqttClient(session.userId)
        try {
            client.connect(buildMqttConnectOptions(session))
            val t0 = System.currentTimeMillis()
            publishQos1(
                client,
                "$baseTopic/thing/service_invoke/set_point_clean",
                buildServiceInvokePayload(
                    "set_point_clean",
                    linkedMapOf("x" to worldX, "y" to worldY),
                    t0.toString(),
                ),
            )
            Thread.sleep(120L)
            publishQos1(
                client,
                "$baseTopic/thing/service_invoke/start_point_clean",
                buildServiceInvokePayload(
                    "start_point_clean",
                    linkedMapOf("ctrl_value" to 1, "x" to worldX, "y" to worldY),
                    (t0 + 1).toString(),
                ),
            )
            "Spot clean started"
        } catch (e: Exception) {
            throw AquiloCloudException("Point clean failed: ${formatThrowable(e)}", e)
        } finally {
            disconnectQuietly(client)
        }
    }

    /**
     * Replaces all restricted zones (no-go, virtual wall lines, no-mop) on the active map.
     */
    suspend fun saveVirtualWalls(
        session: CachedSession,
        zones: List<MapRestrictedZone>,
    ): String? {
        val params = buildVirtualWallParams(zones)
        return invokeService(session, "set_virtual_wall", params, timeoutMs = 2500L)
    }

    /**
     * Room management: rename, split along a cut line `[x1, y1, x2, y2]`, or merge 2 adjacent rooms.
     */
    suspend fun renameRoom(session: CachedSession, mapId: Long, roomId: Int, newName: String): String? =
        invokeService(
            session,
            "rename_room",
            linkedMapOf("map_id" to mapId, "room_id" to roomId, "room_name" to newName.trim()),
            timeoutMs = 2500L,
        )

    suspend fun splitRoom(
        session: CachedSession,
        mapId: Long,
        roomId: Int,
        splitPoints: List<Float>,
        language: Int = 2,
    ): String? = invokeService(
        session,
        "split_room",
        linkedMapOf(
            "map_id" to mapId,
            "room_id" to roomId,
            "split_points" to splitPoints,
            "lang" to language.coerceAtLeast(1),
        ),
        timeoutMs = 3000L,
    )

    suspend fun mergeRooms(
        session: CachedSession,
        mapId: Long,
        roomIds: List<Int>,
        language: Int = 2,
    ): String? = invokeService(
        session,
        "arrange_room",
        linkedMapOf(
            "map_id" to mapId,
            "room_ids" to roomIds,
            "lang" to language.coerceAtLeast(1),
        ),
        timeoutMs = 3000L,
    )

    /**
     * Multi-map management: list, switch, rename, delete.
     */
    suspend fun fetchMapList(session: CachedSession, timeoutMs: Long = 4000L): List<SavedMapInfo> {
        val raw = invokeService(session, "get_map_list", emptyMap(), timeoutMs = timeoutMs)
            ?: return emptyList()
        return parseMapListReply(raw)
    }

    suspend fun switchMap(session: CachedSession, mapId: Long): String? =
        invokeService(session, "set_cur_map", linkedMapOf("map_id" to mapId), timeoutMs = 2500L)

    suspend fun renameMap(session: CachedSession, mapId: Long, newName: String): String? =
        invokeService(
            session,
            "rename_map",
            linkedMapOf("map_id" to mapId, "map_name" to newName.trim()),
            timeoutMs = 2500L,
        )

    suspend fun deleteMap(session: CachedSession, mapId: Long): String? =
        invokeService(session, "del_map", linkedMapOf("map_id" to mapId), timeoutMs = 2500L)

    /**
     * Do Not Disturb (Quiet Hours) — times in minutes since midnight (0..1439).
     */
    suspend fun setQuietTime(
        session: CachedSession,
        enabled: Boolean,
        beginMinutes: Int,
        endMinutes: Int,
    ): String? {
        val flag = if (enabled) 1 else 0
        val begin = ((beginMinutes % 1440) + 1440) % 1440
        val end = ((endMinutes % 1440) + 1440) % 1440
        return invokeService(
            session,
            "set_quiet_time",
            linkedMapOf(
                "quiet_is_open" to flag,
                "is_open" to flag,
                "quiet_begin_time" to begin,
                "quiet_end_time" to end,
            ),
            timeoutMs = 2500L,
        )
    }

    /**
     * Resets a consumable wear counter: 1=Main brush, 2=Side brush, 3=HEPA filter, 4=Mop pad.
     */
    suspend fun resetConsumable(session: CachedSession, consumableId: Int): String? {
        val reply = invokeService(
            session,
            "reset_consumable",
            linkedMapOf("consumable" to consumableId),
            timeoutMs = 2500L,
        )
        val propKey = when (consumableId) {
            1 -> "main_brush"
            2 -> "side_brush"
            3 -> "hypa"
            4 -> "mop_life"
            else -> null
        }
        if (propKey != null) {
            runCatching { setProperties(session, linkedMapOf(propKey to 0), listenReplyMs = 500L) }
        }
        return reply
    }

    /**
     * Sets speaker volume (0..10) and paired alarm mute flag (`0` when volume==0, `1` otherwise).
     */
    suspend fun setSpeakerVolume(session: CachedSession, volume: Int): String? {
        val clamped = volume.coerceIn(0, 10)
        val alarm = if (clamped == 0) 0 else 1
        return setProperties(
            session,
            linkedMapOf("alarm" to alarm, "volume" to clamped),
            listenReplyMs = 1500L,
        )
    }

    /**
     * Sets a single key inside the robot's `privacy` object
     * (`carpet_turbo`, `carpet_avoid`, `carpet_show`, `ai_recognize`, `auto_upgrade`, etc.).
     */
    suspend fun setPrivacyFlag(session: CachedSession, key: String, enabled: Boolean): String? {
        return setProperties(
            session,
            linkedMapOf("privacy" to linkedMapOf(key to if (enabled) 1 else 0)),
            listenReplyMs = 1500L,
        )
    }

    /**
     * Manual drive D-pad nudge: 1=Forward, 2=Left, 3=Right, 4=Backward. 0 stops manual drive.
     */
    suspend fun sendDirection(session: CachedSession, direction: Int): String? {
        return if (direction == 0) {
            sendCommand(session, VacuumCommand.STOP, listenReplyMs = 500L)
        } else {
            invokeService(
                session,
                "set_direction",
                linkedMapOf("direction" to direction),
                timeoutMs = 400L,
            )
        }
    }

    /**
     * Syncs robot timezone (used by on-robot schedules).
     */
    suspend fun syncTimeZone(session: CachedSession, timeZoneId: String = TimeZone.getDefault().id): String? =
        invokeService(
            session,
            "set_robot_time_zone",
            linkedMapOf("time_zone" to timeZoneId),
            timeoutMs = 2000L,
        )

    /**
     * On-robot recurring schedules (`service.get_order`, `service.add_order`, `service.del_order`).
     */
    suspend fun fetchRobotOrders(session: CachedSession, timeoutMs: Long = 3500L): List<RobotSchedule> {
        val raw = invokeService(session, "get_order", emptyMap(), timeoutMs = timeoutMs) ?: return emptyList()
        return parseOrdersReply(raw)
    }

    suspend fun saveRobotOrder(
        session: CachedSession,
        schedule: RobotSchedule,
        rooms: List<VacuumRoom>,
    ): String? {
        val params = buildAddOrderParams(schedule, rooms)
        return invokeService(session, "add_order", params, timeoutMs = 2500L)
    }

    suspend fun deleteRobotOrder(session: CachedSession, scheduleId: Int): String? =
        invokeService(session, "del_order", linkedMapOf("id" to scheduleId), timeoutMs = 2000L)

    /**
     * Downloads and parses the robot's full Protobuf floor map.
     * Primary path: AWS/OSS pre-signed URL via REST + AES decryption (`AquiloCrypto.decryptMap`).
     * Fallback path: MQTT `service.upload_by_mapid` binary reply + QuickLZ decompression.
     */
    suspend fun fetchRobotMap(
        session: CachedSession,
        mapId: Long,
        mapSlot: Int = 1,
    ): Pair<RobotMapSnapshot, ByteArray>? = withContext(Dispatchers.IO) {
        // 1. Try cloud object storage download if we have MAC and productModeCode
        if (session.mac.isNotBlank()) {
            val pid = session.productId.ifBlank { PRODUCT_ID }
            val modeCode = session.productModeCode.ifBlank { DEFAULT_PRODUCT_MODE_CODE }
            val mapDir = "$TENANT_ID/$modeCode/${session.deviceId}/01-01-2022/map/temp/0046690461_${session.deviceId}_$mapSlot"

            for (storagePath in listOf(AWS_ACCESS_URL_PATH, OSS_ACCESS_URL_PATH)) {
                val parsed = runCatching {
                    val reply = executeRequest(
                        method = "POST",
                        path = storagePath,
                        body = linkedMapOf(
                            "dir" to mapDir,
                            "countryCode" to "CZ",
                            "serviceType" to 2,
                            "tenantId" to TENANT_ID,
                        ),
                        auth = session.auth,
                        userId = session.userId,
                    )
                    if (reply.optInt("code", -1) != 0) return@runCatching null
                    val res = reply.optJSONObject("result") ?: return@runCatching null
                    val cdnDomain = res.optString("cdnDomain", "").trim()
                    val dir = res.optString("dir", "").trim()
                    val directUrl = res.optString("url", "").trim()
                    val downloadUrl = when {
                        cdnDomain.isNotEmpty() && dir.isNotEmpty() -> "https://$cdnDomain/$dir"
                        directUrl.isNotEmpty() -> directUrl
                        else -> return@runCatching null
                    }
                    val req = Request.Builder()
                        .url(downloadUrl)
                        .header("User-Agent", "Android_$TENANT_ID")
                        .get()
                        .build()
                    val rawBytes = plainDownloadClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@runCatching null
                        resp.body?.bytes()
                    } ?: return@runCatching null

                    val protoBytes = AquiloCrypto.decryptMap(session.deviceId, session.mac, pid, rawBytes)
                    val snapshot = RobotMapParser.parse(protoBytes) ?: return@runCatching null
                    snapshot to protoBytes
                }.getOrNull()
                if (parsed != null) return@withContext parsed
            }
        }

        // 2. Fallback: request binary map directly over MQTT `upload_by_mapid`
        if (mapId > 0L) {
            return@withContext fetchMapOverMqtt(session, mapId)
        }
        null
    }

    private fun fetchMapOverMqtt(
        session: CachedSession,
        mapId: Long,
        timeoutMs: Long = 6000L,
    ): Pair<RobotMapSnapshot, ByteArray>? {
        val pid = session.productId.ifBlank { PRODUCT_ID }
        val baseTopic = "/mqtt/$pid/${session.deviceId}"
        val replyTopic = "$baseTopic/thing/service_invoke_reply/upload_by_mapid"
        val invokeTopic = "$baseTopic/thing/service_invoke/upload_by_mapid"

        val resultRef = AtomicReference<Pair<RobotMapSnapshot, ByteArray>?>(null)
        val latch = CountDownLatch(1)
        val client = createMqttClient(session.userId)
        client.setCallback(object : MqttCallback {
            override fun connectionLost(cause: Throwable?) = Unit
            override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
            override fun messageArrived(topic: String?, message: MqttMessage?) {
                val bytes = message?.payload ?: return
                if (bytes.size < 16) return
                // Ignore small JSON acks; parse binary protobuf/QuickLZ frames
                val first = bytes[0].toInt() and 0xFF
                if (first == '{'.code) return
                val decompressed = AquiloCrypto.decompressQuickLz(bytes)
                val snap = RobotMapParser.parse(decompressed) ?: RobotMapParser.parse(bytes)
                if (snap != null) {
                    resultRef.set(snap to decompressed)
                    latch.countDown()
                }
            }
        })
        return try {
            client.connect(buildMqttConnectOptions(session))
            client.subscribe(replyTopic, 1)
            val req = buildServiceInvokePayload(
                "upload_by_mapid",
                linkedMapOf("mapId" to mapId),
                System.currentTimeMillis().toString(),
            )
            publishQos1(client, invokeTopic, req)
            latch.await(timeoutMs, TimeUnit.MILLISECONDS)
            resultRef.get()
        } catch (e: Exception) {
            Log.w(TAG, "MQTT map fetch failed: ${formatThrowable(e)}")
            null
        } finally {
            disconnectQuietly(client)
        }
    }

    /**
     * Fetches paginated cleaning history records from the 3irobotix cloud REST API.
     */
    suspend fun fetchCleanRecords(
        session: CachedSession,
        page: Int = 1,
        pageSize: Int = 25,
    ): List<CleanRecordItem> = withContext(Dispatchers.IO) {
        val query = linkedMapOf(
            "sn" to session.deviceId,
            "identifier" to session.deviceId,
            "page" to page.toString(),
            "pageSize" to pageSize.toString(),
        )
        val reply = executeRequest(
            method = "GET",
            path = CLEAN_RECORDS_PATH,
            body = null,
            queryParams = query,
            auth = session.auth,
            userId = session.userId,
        )
        if (reply.optInt("code", -1) != 0) {
            throw AquiloCloudException(reply.optString("msg", "Could not fetch cleaning records"))
        }
        parseCleanRecordsResponse(reply)
    }

    /**
     * Renames the robot in the 3irobotix cloud.
     */
    suspend fun renameDevice(session: CachedSession, newName: String): Boolean = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) throw AquiloCloudException("Robot name cannot be empty.")
        val body = linkedMapOf<String, Any?>(
            "deviceId" to session.deviceRecordId.ifBlank { session.deviceId },
            "roomId" to session.roomId,
            "familyId" to session.familyId,
            "nickname" to trimmed,
        )
        val reply = executeRequest(
            method = "PUT",
            path = MODIFY_DEVICE_NAME_PATH,
            body = body,
            auth = session.auth,
            userId = session.userId,
        )
        if (reply.optInt("code", -1) == 0) return@withContext true

        val fallback = executeRequest(
            method = "POST",
            path = MODIFY_ROOM_DEVICE_NAME_PATH,
            body = body,
            auth = session.auth,
            userId = session.userId,
        )
        if (fallback.optInt("code", -1) == 0) return@withContext true
        throw AquiloCloudException(reply.optString("msg", "Failed to rename device"))
    }

    /**
     * Fetches available voice packs for the product from the cloud.
     */
    suspend fun fetchVoicePacks(session: CachedSession): List<VoicePackItem> = withContext(Dispatchers.IO) {
        val pid = session.productId.ifBlank { PRODUCT_ID }
        val reply = executeRequest(
            method = "GET",
            path = VOICE_PACKETS_PATH,
            body = null,
            queryParams = linkedMapOf("productId" to pid),
            auth = session.auth,
            userId = session.userId,
        )
        if (reply.optInt("code", -1) != 0) return@withContext emptyList()
        val arr = reply.optJSONArray("result")
            ?: reply.optJSONObject("result")?.optJSONArray("list")
            ?: return@withContext emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optInt("voiceId", obj.optInt("id", i + 1))
                val name = extractNonBlank(obj, "voiceName", "name", "title", "language") ?: "Voice #$id"
                val lang = extractNonBlank(obj, "language", "lang", "langCode").orEmpty()
                val url = extractNonBlank(obj, "url", "downloadUrl", "voiceUrl").orEmpty()
                val md5 = extractNonBlank(obj, "md5", "fileMd5").orEmpty()
                val sizeKb = obj.optLong("size", 0L)
                val sizeText = if (sizeKb > 0) String.format("%.1f MB", sizeKb / 1024.0 / 1024.0) else ""
                add(VoicePackItem(id = id, name = name, language = lang, sizeText = sizeText, downloadUrl = url, md5 = md5))
            }
        }
    }

    /**
     * Checks for robot firmware OTA upgrades via `/upgrade-service/firmware/tryUpgrade`.
     */
    suspend fun checkFirmwareUpgrade(
        session: CachedSession,
        currentVersion: String,
        currentVersionCode: Int,
    ): FirmwareUpdateInfo = withContext(Dispatchers.IO) {
        val pid = session.productId.ifBlank { PRODUCT_ID }
        val modeCode = session.productModeCode.ifBlank { DEFAULT_PRODUCT_MODE_CODE }
        val reply = executeRequest(
            method = "POST",
            path = FIRMWARE_OTA_PATH,
            body = linkedMapOf(
                "productId" to pid,
                "productModelCode" to modeCode,
                "curVersionCode" to currentVersionCode.toString(),
                "packageType" to "host_fw",
                "username" to session.deviceId,
                "phoneBrand" to "android",
            ),
            auth = session.auth,
            userId = session.userId,
        )
        if (reply.optInt("code", -1) != 0) {
            return@withContext FirmwareUpdateInfo(
                currentVersion = currentVersion.ifBlank { "Unknown" },
                latestVersion = currentVersion.ifBlank { "Up to date" },
                hasUpdate = false,
                releaseNotes = reply.optString("msg", "No updates available"),
            )
        }
        val res = reply.optJSONObject("result")
        val latest = res?.let { extractNonBlank(it, "versionName", "version", "newVersion") }
            ?: currentVersion.ifBlank { "Up to date" }
        val latestCode = res?.optInt("versionCode", 0) ?: 0
        val notes = res?.let { extractNonBlank(it, "remark", "description", "upgradeDesc", "content") }.orEmpty()
        val hasUpdate = (latestCode > currentVersionCode && currentVersionCode > 0) ||
            (latest.isNotBlank() && currentVersion.isNotBlank() && latest != currentVersion)
        FirmwareUpdateInfo(
            currentVersion = currentVersion.ifBlank { "Unknown" },
            latestVersion = latest,
            hasUpdate = hasUpdate,
            releaseNotes = notes,
        )
    }

    /**
     * Connects to MQTTS for up to [timeoutMs] (default 5 seconds), requests core + extended +
     * station properties in safe batches, parses all returned telemetry, and disconnects cleanly.
     */
    suspend fun fetchTelemetry(
        session: CachedSession,
        timeoutMs: Long = DEFAULT_TELEMETRY_TIMEOUT_MS,
        includeExtended: Boolean = true,
    ): TelemetrySnapshot = withContext(Dispatchers.IO) {
        val pid = session.productId.ifBlank { PRODUCT_ID }
        val baseTopic = "/mqtt/$pid/${session.deviceId}"
        val getReplyTopic = "$baseTopic/thing/service/property/get_reply"
        val postEventTopic = "$baseTopic/thing/event/property/post"
        val getRequestTopic = "$baseTopic/thing/service/property/get"

        val accumulator = TelemetryAccumulator()
        val expectedReplies = if (includeExtended) 2 else 1
        val doneLatch = CountDownLatch(expectedReplies)

        val client = createMqttClient(session.userId)
        client.setCallback(object : MqttCallback {
            override fun connectionLost(cause: Throwable?) {
                Log.w(TAG, "MQTT telemetry connection lost", cause)
            }

            override fun messageArrived(topic: String?, message: MqttMessage?) {
                val raw = message?.payload?.toString(Charsets.UTF_8) ?: return
                Log.d(TAG, "MQTT message on $topic: $raw")
                try {
                    val json = JSONObject(raw)
                    val params = json.optJSONObject("params")
                        ?: json.optJSONObject("data")
                        ?: json
                    accumulator.merge(params)
                    if (topic?.contains("property/get_reply") == true) {
                        doneLatch.countDown()
                    } else if (!includeExtended && accumulator.hasCoreStatus()) {
                        doneLatch.countDown()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Ignoring non-JSON MQTT payload on $topic", e)
                }
            }

            override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
        })

        try {
            client.connect(buildMqttConnectOptions(session))
            client.subscribe(arrayOf(getReplyTopic, postEventTopic), intArrayOf(1, 1))

            val t0 = System.currentTimeMillis()
            publishQos1(client, getRequestTopic, buildPropGetPayload(CORE_PROPERTIES, t0.toString()))

            if (includeExtended) {
                Thread.sleep(100L)
                publishQos1(client, getRequestTopic, buildPropGetPayload(EXTENDED_PROPERTIES, (t0 + 1).toString()))
                Thread.sleep(100L)
                publishQos1(client, getRequestTopic, buildPropGetPayload(STATION_PROPERTIES, (t0 + 2).toString()))
            }

            doneLatch.await(timeoutMs, TimeUnit.MILLISECONDS)
            // Brief extra window for optional station reply to land if extended was requested
            if (includeExtended && accumulator.receivedAny) {
                Thread.sleep(250L)
            }

            accumulator.toSnapshot()
        } catch (e: Exception) {
            val detail = formatThrowable(e)
            Log.e(TAG, "MQTT telemetry refresh failed: $detail", e)
            throw AquiloCloudException("MQTT telemetry refresh failed: $detail", e)
        } finally {
            disconnectQuietly(client)
        }
    }

    internal fun buildPropGetPayload(properties: List<String>, epochMs: String): String {
        return AquiloCrypto.toCompactJson(
            linkedMapOf(
                "msgId" to epochMs,
                "method" to "prop.get",
                "params" to linkedMapOf("property" to properties),
                "version" to "3.0",
                "tenantId" to TENANT_ID,
            )
        )
    }

    internal fun buildPropSetPayload(params: Map<String, Any?>, epochMs: String): String {
        return AquiloCrypto.toCompactJson(
            linkedMapOf(
                "msgId" to epochMs,
                "version" to "3.0",
                "tenantId" to TENANT_ID,
                "method" to "prop.set",
                "params" to params,
            )
        )
    }

    internal fun buildServiceInvokePayload(
        serviceName: String,
        params: Map<String, Any?>,
        epochMs: String,
    ): String {
        return AquiloCrypto.toCompactJson(
            linkedMapOf(
                "msgId" to epochMs,
                "version" to "3.0",
                "tenantId" to TENANT_ID,
                "method" to "service.$serviceName",
                "params" to params,
            )
        )
    }

    internal fun buildCleanPropsPayload(config: CleaningConfig, epochMs: String): String {
        val params = linkedMapOf<String, Any?>()
        if (config.mode == CleanMode.ROOM_PREFS) {
            params["custom_type"] = 1
        } else {
            params["custom_type"] = 0
            params["wind"] = when (config.mode) {
                CleanMode.MOP_ONLY -> 0
                else -> config.suctionLevel.coerceIn(1, 4)
            }
            params["water"] = when (config.mode) {
                CleanMode.VAC_ONLY -> 0
                else -> config.waterLevel.coerceIn(1, 3)
            }
            params["repeat_state"] = if (config.passes >= 2) 1 else 0
        }
        return AquiloCrypto.toCompactJson(
            linkedMapOf(
                "msgId" to epochMs,
                "version" to "3.0",
                "tenantId" to TENANT_ID,
                "method" to "prop.set",
                "params" to params,
            )
        )
    }

    internal fun buildCommandPacket(
        deviceId: String,
        command: VacuumCommand,
        epochMs: String,
        config: CleaningConfig = CleaningConfig(),
        productId: String = PRODUCT_ID,
    ): Pair<String, String> {
        val base = "/mqtt/$productId/$deviceId"
        return when (command) {
            VacuumCommand.CLEAN -> {
                val roomListJson = config.selectedRoomIds.joinToString(separator = ",", prefix = "[", postfix = "]")
                val topic = "$base/thing/service_invoke/set_room_clean"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.set_room_clean","params":{"ctrl_value":1,"room_ids":$roomListJson,"clean_type":0}}"""
                topic to payload
            }
            VacuumCommand.PAUSE -> {
                val topic = "$base/thing/service_invoke/set_room_clean"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.set_room_clean","params":{"ctrl_value":2,"room_ids":[],"clean_type":0}}"""
                topic to payload
            }
            VacuumCommand.STOP -> {
                val topic = "$base/thing/service_invoke/set_room_clean"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.set_room_clean","params":{"ctrl_value":0,"room_ids":[],"clean_type":0}}"""
                topic to payload
            }
            VacuumCommand.DOCK -> {
                val topic = "$base/thing/service_invoke/start_recharge"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.start_recharge","params":{}}"""
                topic to payload
            }
            VacuumCommand.CANCEL_DOCK -> {
                val topic = "$base/thing/service_invoke/stop_recharge"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.stop_recharge","params":{}}"""
                topic to payload
            }
            VacuumCommand.LOCATE -> {
                val topic = "$base/thing/service_invoke/find_device"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.find_device","params":{}}"""
                topic to payload
            }
            VacuumCommand.WASH_MOP -> {
                val topic = "$base/thing/service_invoke/start_station_act"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.start_station_act","params":{"station_act":1,"ctrl_value":1}}"""
                topic to payload
            }
            VacuumCommand.DRY_MOP -> {
                val topic = "$base/thing/service_invoke/start_station_act"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.start_station_act","params":{"station_act":2,"ctrl_value":1}}"""
                topic to payload
            }
            VacuumCommand.EMPTY_DUST -> {
                val topic = "$base/thing/service_invoke/start_station_act"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.start_station_act","params":{"station_act":3,"ctrl_value":1}}"""
                topic to payload
            }
            VacuumCommand.STOP_STATION -> {
                val topic = "$base/thing/service_invoke/start_station_act"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.start_station_act","params":{"station_act":0,"ctrl_value":0}}"""
                topic to payload
            }
            VacuumCommand.CALIBRATE -> {
                val topic = "$base/thing/service_invoke/set_calibration"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.set_calibration","params":{}}"""
                topic to payload
            }
            VacuumCommand.BUILD_MAP -> {
                val topic = "$base/thing/service_invoke/build_map"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.build_map","params":{"ctrl_value":1}}"""
                topic to payload
            }
            VacuumCommand.RESET_MAP -> {
                val topic = "$base/thing/service_invoke/reset_map"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.reset_map","params":{}}"""
                topic to payload
            }
            VacuumCommand.FACTORY_RESET -> {
                val topic = "$base/thing/service_invoke/reset_factory"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.reset_factory","params":{}}"""
                topic to payload
            }
        }
    }

    internal fun buildSetPreferenceParams(mapId: Long, rooms: List<VacuumRoom>): Map<String, Any?> {
        val rows = rooms.map { r ->
            listOf<Any>(
                r.id,
                r.name,
                r.materialId,
                r.mode,
                r.wind,
                r.water,
                r.repeat,
                r.carpet,
                if (r.customEnabled) 1 else 0,
                r.pad9,
                r.pad10,
                if (r.carpetAvoidance) 1 else 0,
            )
        }
        return linkedMapOf(
            "map_id" to mapId,
            "prefer_type" to 1,
            "room_preference" to rows,
        )
    }

    internal fun buildVirtualWallParams(zones: List<MapRestrictedZone>): Map<String, Any?> {
        val virwall = mutableListOf<Any>()
        virwall.add(zones.size)
        for ((idx, z) in zones.withIndex()) {
            val id = if (z.id > 0) z.id else idx + 1
            val pts = when {
                z.type == MapRestrictedZone.TYPE_VIRTUAL_WALL && z.points.size >= 2 -> {
                    val a = z.points.first()
                    val b = z.points.last()
                    listOf(a, a, b, b)
                }
                z.points.size == 2 -> {
                    val a = z.points[0]
                    val b = z.points[1]
                    listOf(
                        MapPoint(a.x, a.y),
                        MapPoint(b.x, a.y),
                        MapPoint(b.x, b.y),
                        MapPoint(a.x, b.y),
                    )
                }
                z.points.size >= 4 -> z.points.take(4)
                else -> continue
            }
            virwall.add(
                listOf<Any>(
                    id,
                    z.type,
                    pts[0].x, pts[0].y,
                    pts[1].x, pts[1].y,
                    pts[2].x, pts[2].y,
                    pts[3].x, pts[3].y,
                )
            )
        }
        return linkedMapOf("virwall" to virwall)
    }

    internal fun buildAddOrderParams(schedule: RobotSchedule, rooms: List<VacuumRoom>): Map<String, Any?> {
        val tzOffsetSec = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000
        val prefRows = rooms.map { r ->
            val selected = schedule.isGlobal || r.id in schedule.roomIds
            val modeCode = when (schedule.mode) {
                CleanMode.VAC_ONLY -> 0
                CleanMode.VAC_AND_MOP -> 1
                CleanMode.MOP_ONLY -> 2
                CleanMode.ROOM_PREFS -> r.mode
            }
            val wind = if (schedule.mode == CleanMode.ROOM_PREFS) r.wind else if (schedule.mode == CleanMode.MOP_ONLY) 0 else schedule.suctionLevel
            val water = if (schedule.mode == CleanMode.ROOM_PREFS) r.water else if (schedule.mode == CleanMode.VAC_ONLY) 0 else schedule.waterLevel
            val repeat = if (schedule.mode == CleanMode.ROOM_PREFS) r.repeat else if (schedule.passes >= 2) 1 else 0
            listOf<Any>(
                r.id,
                r.name,
                r.materialId,
                modeCode,
                wind,
                water,
                repeat,
                r.carpet,
                if (selected) 1 else 0,
                r.pad9,
                r.pad10,
                if (r.carpetAvoidance) 1 else 0,
            )
        }
        return linkedMapOf(
            "id" to schedule.id,
            "enable" to if (schedule.enabled) 1 else 0,
            "hour" to schedule.hour,
            "minute" to schedule.minute,
            "day" to schedule.dayMask,
            "repeat" to if (schedule.dayMask != 0) 1 else 0,
            "is_global" to if (schedule.isGlobal) 1 else 0,
            "map_id" to schedule.mapId,
            "prefer_type" to if (schedule.mode == CleanMode.ROOM_PREFS) 1 else 0,
            "room_count" to rooms.size,
            "room_preference" to prefRows,
            "areas" to emptyList<Any>(),
            "time_zone" to tzOffsetSec,
        )
    }

    internal fun parsePreferenceReply(raw: String): RoomPreferencesResult {
        return runCatching {
            val json = JSONObject(raw)
            val data = json.optJSONObject("data") ?: json.optJSONObject("params") ?: json
            val preferOn = data.optInt("prefer_on", 0) == 1
            val roomArray = data.optJSONArray("room") ?: return@runCatching RoomPreferencesResult(preferOn, emptyList())
            val parsed = buildList {
                for (i in 0 until roomArray.length()) {
                    val entry = roomArray.optJSONArray(i) ?: continue
                    if (entry.length() >= 2) {
                        val id = entry.optInt(0, -1)
                        val name = entry.optString(1, "").trim()
                        if (id >= 0 && name.isNotEmpty()) {
                            add(
                                VacuumRoom(
                                    id = id,
                                    name = name,
                                    materialId = entry.optInt(2, 0),
                                    mode = entry.optInt(3, 0),
                                    wind = entry.optInt(4, 3),
                                    water = entry.optInt(5, 1),
                                    repeat = entry.optInt(6, 0),
                                    carpet = entry.optInt(7, 0),
                                    customEnabled = entry.optInt(8, 0) == 1,
                                    pad9 = entry.optInt(9, 0),
                                    pad10 = entry.optInt(10, 0),
                                    carpetAvoidance = entry.optInt(11, 0) == 1,
                                    colorId = (i % 5) + 1,
                                )
                            )
                        }
                    }
                }
            }
            RoomPreferencesResult(preferOn = preferOn, rooms = parsed)
        }.getOrDefault(RoomPreferencesResult(false, emptyList()))
    }

    internal fun parseMapListReply(raw: String): List<SavedMapInfo> {
        return runCatching {
            val json = JSONObject(raw)
            val data = json.optJSONObject("data") ?: json
            val arr = data.optJSONArray("map_list")
                ?: data.optJSONArray("maps")
                ?: data.optJSONArray("list")
                ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optLong("id", o.optLong("map_id", o.optLong("mapHeadId", -1L)))
                    val name = extractNonBlank(o, "name", "map_name", "mapName") ?: "Map #${i + 1}"
                    val cur = o.optBoolean("cur", o.optInt("cur", o.optInt("is_cur", 0)) == 1)
                    if (id > 0L) add(SavedMapInfo(id = id, name = name, isCurrent = cur))
                }
            }
        }.getOrDefault(emptyList())
    }

    internal fun parseOrdersReply(raw: String): List<RobotSchedule> {
        return runCatching {
            val json = JSONObject(raw)
            val data = json.optJSONObject("data") ?: json
            val arr = data.optJSONArray("orders")
                ?: data.optJSONArray("order_list")
                ?: data.optJSONArray("list")
                ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optInt("id", i + 1)
                    val hour = o.optInt("hour", 9).coerceIn(0, 23)
                    val minute = o.optInt("minute", 0).coerceIn(0, 59)
                    val day = o.optInt("day", 0)
                    val enable = o.optInt("enable", 1) == 1
                    val mapId = o.optLong("map_id", 0L)
                    val isGlobal = o.optInt("is_global", 1) == 1
                    val preferType = o.optInt("prefer_type", 0)
                    val roomIds = mutableListOf<Int>()
                    val prefs = o.optJSONArray("room_preference")
                    if (prefs != null) {
                        for (j in 0 until prefs.length()) {
                            val row = prefs.optJSONArray(j) ?: continue
                            if (row.optInt(8, 0) == 1) {
                                roomIds.add(row.optInt(0, -1))
                            }
                        }
                    }
                    add(
                        RobotSchedule(
                            id = id,
                            hour = hour,
                            minute = minute,
                            dayMask = day,
                            enabled = enable,
                            mapId = mapId,
                            isGlobal = isGlobal,
                            preferType = preferType,
                            roomIds = roomIds.filter { it >= 0 },
                            mode = if (preferType == 1) CleanMode.ROOM_PREFS else CleanMode.VAC_ONLY,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseCleanRecordsResponse(reply: JSONObject): List<CleanRecordItem> {
        val result = reply.opt("result") ?: return emptyList()
        val recordsArr = when (result) {
            is JSONArray -> result
            is JSONObject -> result.optJSONArray("records")
                ?: result.optJSONArray("list")
                ?: result.optJSONArray("rows")
                ?: result.optJSONArray("data")
            else -> null
        } ?: return emptyList()

        return buildList {
            for (i in 0 until recordsArr.length()) {
                val o = recordsArr.optJSONObject(i) ?: continue
                val id = extractNonBlank(o, "id", "cleanId", "recordId") ?: "rec_$i"
                val rawTs = o.optLong("startTime", o.optLong("beginTime", o.optLong("createTime", 0L)))
                val tsMs = if (rawTs in 1L..9_999_999_999L) rawTs * 1000L else rawTs
                val rawArea = o.optDouble("cleanArea", o.optDouble("cleaning_area", o.optDouble("area", 0.0)))
                val areaSqm = if (rawArea > 500.0) rawArea / 100.0 else rawArea
                val rawDur = o.optInt("cleanTime", o.optInt("cleaning_time", o.optInt("duration", 0)))
                val durMin = if (rawDur > 600) rawDur / 60 else rawDur
                val cleanModeCode = o.optInt("cleanMode", o.optInt("mode", -1))
                val modeLabel = when (cleanModeCode) {
                    0 -> "Vacuum"
                    1 -> "Vacuum & Mop"
                    2 -> "Mop"
                    else -> extractNonBlank(o, "cleanTypeName", "modeName") ?: "Auto Clean"
                }
                val completed = o.optInt("cleanFinish", o.optInt("status", 1)) != 0
                add(
                    CleanRecordItem(
                        id = id,
                        timestampMs = tsMs,
                        areaSqm = areaSqm,
                        durationMinutes = durMin,
                        modeLabel = modeLabel,
                        completed = completed,
                    )
                )
            }
        }
    }

    private fun parseAllDevices(devices: JSONArray): List<RobotDeviceInfo> {
        return buildList {
            for (i in 0 until devices.length()) {
                val obj = devices.optJSONObject(i) ?: continue
                val sn = extractNonBlank(obj, "sn", "deviceSn", "deviceId", "device_id", "id") ?: continue
                add(
                    RobotDeviceInfo(
                        deviceId = sn,
                        deviceRecordId = extractNonBlank(obj, "deviceId", "device_id", "id") ?: sn,
                        mac = extractNonBlank(obj, "mac", "deviceMac").orEmpty(),
                        productId = extractNonBlank(obj, "productId", "product_id") ?: PRODUCT_ID,
                        productModeCode = extractNonBlank(obj, "productModeCode", "product_mode_code")
                            ?: DEFAULT_PRODUCT_MODE_CODE,
                        nickname = extractNonBlank(obj, "nickname", "name", "deviceName") ?: sn,
                        isOnline = obj.optInt("status", 1) == 1,
                    )
                )
            }
        }
    }

    private fun publishAndAwaitReply(
        session: CachedSession,
        publishTopic: String,
        payload: String,
        replyTopic: String,
        timeoutMs: Long,
    ): String? {
        val replyRef = AtomicReference<String?>(null)
        val latch = CountDownLatch(1)
        val client = createMqttClient(session.userId)
        client.setCallback(object : MqttCallback {
            override fun connectionLost(cause: Throwable?) = Unit
            override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
            override fun messageArrived(topic: String?, message: MqttMessage?) {
                val raw = message?.payload?.toString(Charsets.UTF_8) ?: return
                Log.d(TAG, "MQTT reply on $topic: $raw")
                replyRef.set(raw)
                latch.countDown()
            }
        })
        return try {
            client.connect(buildMqttConnectOptions(session))
            if (timeoutMs > 0L) {
                client.subscribe(replyTopic, 1)
            }
            publishQos1(client, publishTopic, payload)
            if (timeoutMs > 0L) {
                latch.await(timeoutMs, TimeUnit.MILLISECONDS)
            }
            replyRef.get()
        } catch (e: Exception) {
            throw AquiloCloudException("MQTT call failed: ${formatThrowable(e)}", e)
        } finally {
            disconnectQuietly(client)
        }
    }

    private fun publishQos1(client: MqttClient, topic: String, payload: String) {
        val msg = MqttMessage(payload.toByteArray(Charsets.UTF_8)).apply {
            qos = 1
            isRetained = false
        }
        client.publish(topic, msg)
    }

    private fun formatThrowable(t: Throwable?): String {
        if (t == null) return "unknown"
        val sb = StringBuilder()
        if (t is MqttException) {
            sb.append("MqttException(rc=${t.reasonCode}): ${t.message}")
        } else {
            sb.append("${t.javaClass.simpleName}: ${t.message}")
        }
        val cause = t.cause
        if (cause != null && cause !== t) {
            sb.append(" | cause=${cause.javaClass.simpleName}: ${cause.message}")
        }
        return sb.toString()
    }

    private fun executeRequest(
        method: String,
        path: String,
        body: Map<String, Any?>?,
        auth: String,
        userId: String,
        queryParams: Map<String, String> = emptyMap(),
    ): JSONObject {
        val nonce = AquiloCrypto.randomAlphaNum(32)
        val ts = (System.currentTimeMillis() / 1000L).toString()

        val encodedQuery = if (queryParams.isNotEmpty()) {
            queryParams.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }
        } else {
            ""
        }

        val data = if (method == "GET") encodedQuery else AquiloCrypto.signData(body ?: emptyMap())
        val sign = AquiloCrypto.signHeader(auth, ts, nonce, data)

        val fullUrl = if (encodedQuery.isNotEmpty()) "$REST_HOST$path?$encodedQuery" else "$REST_HOST$path"
        val requestBuilder = Request.Builder()
            .url(fullUrl)
            .header("User-Agent", "Android_$TENANT_ID")
            .header("tenantId", TENANT_ID)
            .header("ts", ts)
            .header("nonce", nonce)
            .header("sign", sign)

        if (auth.isNotEmpty()) requestBuilder.header("authorization", auth)
        if (userId.isNotEmpty()) requestBuilder.header("id", userId)

        when (method) {
            "POST" -> {
                val jsonPayload = AquiloCrypto.toCompactJson(body ?: emptyMap<String, Any?>())
                requestBuilder.post(jsonPayload.toRequestBody(JSON_MEDIA_TYPE))
            }
            "PUT" -> {
                val jsonPayload = AquiloCrypto.toCompactJson(body ?: emptyMap<String, Any?>())
                requestBuilder.put(jsonPayload.toRequestBody(JSON_MEDIA_TYPE))
            }
            else -> requestBuilder.get()
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (rawBody.isBlank()) {
                throw AquiloCloudException("Empty HTTP ${response.code} response from $path")
            }
            return try {
                JSONObject(rawBody)
            } catch (e: Exception) {
                throw AquiloCloudException(
                    "Non-JSON HTTP ${response.code} response: ${rawBody.take(200)}",
                    e,
                )
            }
        }
    }

    internal fun createMqttClient(userId: String): MqttClient {
        val clientId = "${userId}_${AquiloCrypto.randomHex64()}"
        return MqttClient(MQTT_BROKER, clientId, MemoryPersistence())
    }

    internal fun buildMqttConnectOptions(session: CachedSession): MqttConnectOptions {
        return MqttConnectOptions().apply {
            isCleanSession = true
            mqttVersion = MqttConnectOptions.MQTT_VERSION_3_1_1
            userName = session.userId
            password = session.emqToken.toCharArray()
            connectionTimeout = 10
            keepAliveInterval = 60
            socketFactory = buildMqttSslSocketFactory()
            isHttpsHostnameVerificationEnabled = false
        }
    }

    internal fun disconnectQuietly(client: MqttClient) {
        try {
            if (client.isConnected) {
                client.disconnect(2000L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error during MQTT disconnect", e)
            try {
                client.disconnectForcibly(500L, 500L)
            } catch (_: Exception) {
                // Ignore
            }
        } finally {
            try {
                client.close()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    private fun selectTargetDevice(devices: JSONArray): JSONObject? {
        var firstDevice: JSONObject? = null
        for (i in 0 until devices.length()) {
            val obj = devices.optJSONObject(i) ?: continue
            if (firstDevice == null) firstDevice = obj
            val pid = extractNonBlank(obj, "productId", "product_id")
            if (pid == PRODUCT_ID) return obj
        }
        return firstDevice
    }

    private fun extractNonBlank(obj: JSONObject, vararg keys: String): String? {
        for (key in keys) {
            if (obj.has(key) && !obj.isNull(key)) {
                val value = obj.opt(key)?.toString()?.trim().orEmpty()
                if (value.isNotEmpty()) return value
            }
        }
        return null
    }

    private fun norm(key: String): String = key.lowercase().replace("_", "").replace("-", "")

    private fun findRecursive(obj: Any?, vararg names: String): String? {
        val wanted = names.map { norm(it) }.toSet()
        return findInternal(obj, wanted)
    }

    private fun findInternal(obj: Any?, wanted: Set<String>): String? {
        when (obj) {
            is JSONObject -> {
                val keyList = mutableListOf<String>()
                val keys = obj.keys()
                while (keys.hasNext()) keyList.add(keys.next())
                for (key in keyList) {
                    if (norm(key) in wanted && !obj.isNull(key)) {
                        val v = obj.opt(key)
                        if (v != null && v.toString().isNotEmpty()) return v.toString()
                    }
                }
                for (key in keyList) {
                    if (!obj.isNull(key)) {
                        val found = findInternal(obj.opt(key), wanted)
                        if (!found.isNullOrEmpty()) return found
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until obj.length()) {
                    if (!obj.isNull(i)) {
                        val found = findInternal(obj.opt(i), wanted)
                        if (!found.isNullOrEmpty()) return found
                    }
                }
            }
        }
        return null
    }

    private fun buildPinnedHttpClient(): OkHttpClient {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(null as KeyStore?)
        }
        val systemTrustManager = tmf.trustManagers
            .filterIsInstance<X509TrustManager>()
            .first()

        val pinnedTrustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                systemTrustManager.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull()
                    ?: throw CertificateException("Empty server certificate chain")
                val sha256 = AquiloCrypto.sha256Hex(leaf.encoded)
                if (sha256.equals(PINNED_SHA256, ignoreCase = true)) {
                    return
                }
                systemTrustManager.checkServerTrusted(chain, authType)
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> =
                systemTrustManager.acceptedIssuers
        }

        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(pinnedTrustManager), SecureRandom())
        }

        val defaultVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
        val hostnameVerifier = HostnameVerifier { hostname, session ->
            val peerCert = try {
                session.peerCertificates.firstOrNull() as? X509Certificate
            } catch (_: Exception) {
                null
            }
            if (peerCert != null &&
                AquiloCrypto.sha256Hex(peerCert.encoded).equals(PINNED_SHA256, ignoreCase = true) &&
                hostname.endsWith(".3irobotix.net", ignoreCase = true)
            ) {
                true
            } else {
                defaultVerifier.verify(hostname, session)
            }
        }

        return OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, pinnedTrustManager)
            .hostnameVerifier(hostnameVerifier)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private fun buildMqttSslSocketFactory() = SSLContext.getInstance("TLS").apply {
        val trustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
    }.socketFactory

    companion object {
        private const val TAG = "AquiloCloudClient"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        const val REST_HOST = "https://eu-appaiot.3irobotix.net"
        const val MQTT_BROKER = "ssl://eu-mqttaiot.3irobotix.net:8883"
        const val TENANT_ID = "1683377117091946496"
        const val PROJECT_TYPE = "Androidft_1683377117091946496"
        const val PRODUCT_ID = "1683391201315745792"
        const val DEFAULT_PRODUCT_MODE_CODE = "ETA.ETA724390000"

        private const val PINNED_SHA256 =
            "68a368925db3de516a8064fd7038a34945d86edf113308662c8785a4c9f54a10"
        private const val LOGIN_PATH = "/user-center/auth/login"
        private const val DEVICES_PATH_PREFIX =
            "/smart-home-service/smartHome/user/getDeviceInfoByUserId/"
        private const val AWS_ACCESS_URL_PATH = "/storage-management/storage/aws/getAccessUrl"
        private const val OSS_ACCESS_URL_PATH = "/storage-management/storage/oss/getAccessUrl"
        private const val CLEAN_RECORDS_PATH = "/data-statistics-service/app/data/flow/eventStatistics/page"
        private const val MODIFY_DEVICE_NAME_PATH = "/device-service/app/modify/nickname"
        private const val MODIFY_ROOM_DEVICE_NAME_PATH = "/smart-home-service/smartHome/roomDevice/modifyNickname"
        private const val VOICE_PACKETS_PATH = "/product-service/outer/app/productInfo/getProductVoicePacketByProductId"
        private const val FIRMWARE_OTA_PATH = "/upgrade-service/firmware/tryUpgrade"

        const val DEFAULT_TELEMETRY_TIMEOUT_MS = 5000L

        val CORE_PROPERTIES = listOf(
            "status",
            "work_mode",
            "fault",
            "quantity",
            "charge_state",
            "current_map_id",
            "cleaning_area",
            "cleaning_time",
            "mode",
            "wind",
            "water",
            "repeat_state",
            "custom_type",
            "tank_state",
            "cloth_state",
        )

        val EXTENDED_PROPERTIES = listOf(
            "main_brush",
            "side_brush",
            "hypa",
            "mop_life",
            "volume",
            "alarm",
            "voice_type",
            "language",
            "quiet_is_open",
            "quiet_begin_time",
            "quiet_end_time",
            "quiet_status",
            "privacy",
            "firmware",
            "firmware_code",
            "net_status",
            "map_num",
            "broken_clean",
            "mop_route",
            "order_total",
            "charge_station_type",
        )

        val STATION_PROPERTIES = listOf(
            "station_act",
            "dust_action",
            "back_to_wash",
            "wash_back_frequency",
            "dust_auto_state",
            "empty_bin_type",
            "airdry_frequency",
            "clean_water_tank_state",
            "sewage_tank_state",
            "work_time",
            "child_lock",
        )
    }
}

/**
 * Thread-safe incremental parser for 3irobotix MQTT `property/get_reply` & `property/post` JSON objects.
 */
class TelemetryAccumulator {
    @Volatile var status: Int? = null
    @Volatile var workMode: Int? = null
    @Volatile var fault: Int? = null
    @Volatile var quantity: Int? = null
    @Volatile var chargeState: Int? = null
    @Volatile var currentMapId: Long? = null
    @Volatile var mapNum: Int? = null
    @Volatile var cleaningAreaTenths: Int? = null
    @Volatile var cleaningTimeMinutes: Int? = null
    @Volatile var mode: Int? = null
    @Volatile var wind: Int? = null
    @Volatile var water: Int? = null
    @Volatile var repeatState: Int? = null
    @Volatile var customType: Int? = null
    @Volatile var tankState: Int? = null
    @Volatile var clothState: Int? = null
    @Volatile var mainBrushMinutes: Int? = null
    @Volatile var sideBrushMinutes: Int? = null
    @Volatile var filterMinutes: Int? = null
    @Volatile var mopLifeMinutes: Int? = null
    @Volatile var volume: Int? = null
    @Volatile var alarm: Int? = null
    @Volatile var voiceType: Int? = null
    @Volatile var language: Int? = null
    @Volatile var quietIsOpen: Boolean? = null
    @Volatile var quietBeginMinutes: Int? = null
    @Volatile var quietEndMinutes: Int? = null
    @Volatile var carpetTurbo: Boolean? = null
    @Volatile var carpetAvoid: Boolean? = null
    @Volatile var carpetShow: Boolean? = null
    @Volatile var aiRecognize: Boolean? = null
    @Volatile var autoUpgrade: Boolean? = null
    @Volatile var chargeStationType: Int? = null
    @Volatile var stationAct: Int? = null
    @Volatile var dustAction: Int? = null
    @Volatile var backToWash: Int? = null
    @Volatile var washBackFrequency: Int? = null
    @Volatile var dustAutoState: Boolean? = null
    @Volatile var emptyBinType: Int? = null
    @Volatile var airdryFrequencyHours: Int? = null
    @Volatile var cleanWaterTankState: Int? = null
    @Volatile var sewageTankState: Int? = null
    @Volatile var workTimeType: Int? = null
    @Volatile var workTimeTotalSec: Int? = null
    @Volatile var workTimeSurplusSec: Int? = null
    @Volatile var childLock: Boolean? = null
    @Volatile var brokenClean: Boolean? = null
    @Volatile var mopRoute: Int? = null
    @Volatile var orderTotal: Int? = null
    @Volatile var orderEnabled: Int? = null
    @Volatile var firmware: String? = null
    @Volatile var firmwareCode: Int? = null
    @Volatile var netRssi: String? = null
    @Volatile var netIp: String? = null
    @Volatile var netMac: String? = null
    @Volatile var receivedAny: Boolean = false

    fun hasCoreStatus(): Boolean = status != null && quantity != null

    fun merge(params: JSONObject) {
        extractInt(params, "status")?.let { status = it }
        extractInt(params, "work_mode")?.let { workMode = it }
        extractInt(params, "fault")?.let { fault = it }
        extractInt(params, "quantity")?.let { quantity = it }
        extractInt(params, "charge_state")?.let { chargeState = it }
        extractLong(params, "current_map_id")?.let { if (it > 0L) currentMapId = it }
        extractInt(params, "map_num")?.let { mapNum = it }
        extractInt(params, "cleaning_area")?.let { cleaningAreaTenths = it }
        extractInt(params, "cleaning_time")?.let { cleaningTimeMinutes = it }
        extractInt(params, "mode")?.let { mode = it }
        extractInt(params, "wind")?.let { wind = it }
        extractInt(params, "water")?.let { water = it }
        extractInt(params, "repeat_state")?.let { repeatState = it }
        extractInt(params, "custom_type")?.let { customType = it }
        extractInt(params, "tank_state")?.let { tankState = it }
        extractInt(params, "cloth_state")?.let { clothState = it }
        extractInt(params, "main_brush")?.let { if (it >= 0) mainBrushMinutes = it }
        extractInt(params, "side_brush")?.let { if (it >= 0) sideBrushMinutes = it }
        extractInt(params, "hypa")?.let { if (it >= 0) filterMinutes = it }
        extractInt(params, "mop_life")?.let { if (it >= 0) mopLifeMinutes = it }
        extractInt(params, "volume")?.let { volume = it }
        extractInt(params, "alarm")?.let { alarm = it }
        extractInt(params, "voice_type")?.let { voiceType = it }
        extractInt(params, "language")?.let { language = it }
        extractInt(params, "quiet_is_open")?.let { quietIsOpen = it != 0 }
        extractInt(params, "quiet_begin_time")?.let { quietBeginMinutes = it }
        extractInt(params, "quiet_end_time")?.let { quietEndMinutes = it }
        params.optJSONObject("quiet_status")?.let { qs ->
            extractInt(qs, "begin_time")?.let { quietBeginMinutes = it }
            extractInt(qs, "end_time")?.let { quietEndMinutes = it }
            extractInt(qs, "quiting")?.let { if (quietIsOpen == null && it != 0) quietIsOpen = true }
        }
        params.optJSONObject("privacy")?.let { p ->
            extractInt(p, "carpet_turbo")?.let { carpetTurbo = it != 0 }
            extractInt(p, "carpet_avoid")?.let { carpetAvoid = it != 0 }
            extractInt(p, "carpet_show")?.let { carpetShow = it != 0 }
            extractInt(p, "ai_recognize")?.let { aiRecognize = it != 0 }
            extractInt(p, "auto_upgrade")?.let { autoUpgrade = it != 0 }
        }
        extractInt(params, "charge_station_type")?.let { chargeStationType = it }
        extractInt(params, "station_act")?.let { stationAct = it }
        extractInt(params, "dust_action")?.let { dustAction = it }
        extractInt(params, "back_to_wash")?.let { backToWash = it }
        extractInt(params, "wash_back_frequency")?.let { if (it > 0) washBackFrequency = it }
        extractInt(params, "dust_auto_state")?.let { dustAutoState = it != 0 }
        extractInt(params, "empty_bin_type")?.let { emptyBinType = it }
        extractInt(params, "airdry_frequency")?.let { if (it > 0) airdryFrequencyHours = it }
        extractInt(params, "clean_water_tank_state")?.let { cleanWaterTankState = it }
        extractInt(params, "sewage_tank_state")?.let { sewageTankState = it }
        params.optJSONObject("work_time")?.let { wt ->
            extractInt(wt, "type")?.let { workTimeType = it }
            extractInt(wt, "total")?.let { workTimeTotalSec = it }
            extractInt(wt, "surplus")?.let { workTimeSurplusSec = it }
        }
        extractInt(params, "child_lock")?.let { childLock = it != 0 }
        extractInt(params, "broken_clean")?.let { brokenClean = it != 0 }
        extractInt(params, "mop_route")?.let { mopRoute = it }
        params.optJSONObject("order_total")?.let { ot ->
            extractInt(ot, "total")?.let { orderTotal = it }
            extractInt(ot, "enable")?.let { orderEnabled = it }
        }
        extractString(params, "firmware")?.let { firmware = it }
        extractInt(params, "firmware_code")?.let { firmwareCode = it }
        (params.optJSONObject("net_status") ?: params.optJSONObject("net_stauts"))?.let { ns ->
            extractString(ns, "rssi")?.let { netRssi = it }
            extractString(ns, "ip")?.let { netIp = it }
            extractString(ns, "mac")?.let { netMac = it }
        }
        receivedAny = true
    }

    fun toSnapshot(): TelemetrySnapshot = TelemetrySnapshot(
        status = status,
        workMode = workMode,
        fault = fault,
        quantity = quantity,
        chargeState = chargeState,
        currentMapId = currentMapId,
        mapNum = mapNum,
        cleaningAreaTenths = cleaningAreaTenths,
        cleaningTimeMinutes = cleaningTimeMinutes,
        mode = mode,
        wind = wind,
        water = water,
        repeatState = repeatState,
        customType = customType,
        tankState = tankState,
        clothState = clothState,
        mainBrushMinutes = mainBrushMinutes,
        sideBrushMinutes = sideBrushMinutes,
        filterMinutes = filterMinutes,
        mopLifeMinutes = mopLifeMinutes,
        volume = volume,
        alarm = alarm,
        voiceType = voiceType,
        language = language,
        quietIsOpen = quietIsOpen,
        quietBeginMinutes = quietBeginMinutes,
        quietEndMinutes = quietEndMinutes,
        carpetTurbo = carpetTurbo,
        carpetAvoid = carpetAvoid,
        carpetShow = carpetShow,
        aiRecognize = aiRecognize,
        autoUpgrade = autoUpgrade,
        chargeStationType = chargeStationType,
        stationAct = stationAct,
        dustAction = dustAction,
        backToWash = backToWash,
        washBackFrequency = washBackFrequency,
        dustAutoState = dustAutoState,
        emptyBinType = emptyBinType,
        airdryFrequencyHours = airdryFrequencyHours,
        cleanWaterTankState = cleanWaterTankState,
        sewageTankState = sewageTankState,
        workTimeType = workTimeType,
        workTimeTotalSec = workTimeTotalSec,
        workTimeSurplusSec = workTimeSurplusSec,
        childLock = childLock,
        brokenClean = brokenClean,
        mopRoute = mopRoute,
        orderTotal = orderTotal,
        orderEnabled = orderEnabled,
        firmware = firmware,
        firmwareCode = firmwareCode,
        netRssi = netRssi,
        netIp = netIp,
        netMac = netMac,
        receivedAny = receivedAny,
    )

    companion object {
        fun extractInt(obj: JSONObject, key: String): Int? {
            if (!obj.has(key) || obj.isNull(key)) return null
            val value = obj.opt(key) ?: return null
            return when (value) {
                is Number -> value.toInt()
                is Boolean -> if (value) 1 else 0
                is String -> value.trim().toIntOrNull()
                else -> null
            }
        }

        fun extractLong(obj: JSONObject, key: String): Long? {
            if (!obj.has(key) || obj.isNull(key)) return null
            val value = obj.opt(key) ?: return null
            return when (value) {
                is Number -> value.toLong()
                is String -> value.trim().toLongOrNull()
                else -> null
            }
        }

        fun extractString(obj: JSONObject, key: String): String? {
            if (!obj.has(key) || obj.isNull(key)) return null
            val s = obj.opt(key)?.toString()?.trim().orEmpty()
            return s.ifEmpty { null }
        }
    }
}
