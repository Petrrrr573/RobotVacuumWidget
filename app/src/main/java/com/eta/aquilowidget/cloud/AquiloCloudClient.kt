package com.eta.aquilowidget.cloud

import android.util.Log
import com.eta.aquilowidget.data.CachedSession
import com.eta.aquilowidget.data.CleanMode
import com.eta.aquilowidget.data.CleaningConfig
import com.eta.aquilowidget.data.VacuumRoom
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
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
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
    DOCK,
    LOCATE,
}

data class TelemetrySnapshot(
    val status: Int?,
    val quantity: Int?,
    val chargeState: Int?,
    val currentMapId: Long?,
    val cleaningAreaTenths: Int?,
    val cleaningTimeMinutes: Int?,
    val wind: Int?,
    val water: Int?,
    val tankState: Int?,
    val clothState: Int?,
    val receivedAny: Boolean,
)

class AquiloCloudException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * 3irobotix AIoT cloud REST + MQTTS client for ETA Aquilo PRO 7243 90000.
 */
class AquiloCloudClient {

    private val httpClient: OkHttpClient by lazy { buildPinnedHttpClient() }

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

            val chosenDevice = selectTargetDevice(devicesArray)
                ?: throw AquiloCloudException("Could not parse device entry from cloud response.")

            val deviceId = extractNonBlank(chosenDevice, "sn", "deviceSn", "deviceId", "device_id", "id")
                ?: throw AquiloCloudException("Device record is missing sn/deviceId.")

            val deviceName = extractNonBlank(chosenDevice, "name", "nickname", "deviceName", "model")
                ?: "ETA Aquilo PRO"

            CachedSession(
                auth = auth,
                userId = userId,
                emqToken = emqToken,
                deviceId = deviceId,
                email = trimmedEmail,
                deviceName = deviceName,
            )
        }

    /**
     * Opens a short-lived MQTTS connection, applies cleaning config (when [command] is CLEAN),
     * publishes the QoS 1 command, and disconnects immediately (or optionally waits up to
     * [listenReplyMs] for a diagnostic reply).
     */
    suspend fun sendCommand(
        session: CachedSession,
        command: VacuumCommand,
        config: CleaningConfig = CleaningConfig(),
        listenReplyMs: Long = 0L,
    ): String? =
        withContext(Dispatchers.IO) {
            val epochMs = System.currentTimeMillis().toString()
            val baseTopic = "/mqtt/$PRODUCT_ID/${session.deviceId}"
            val (topic, payload) = buildCommandPacket(session.deviceId, command, epochMs, config)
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

                // When starting a clean, apply mode/suction/water/passes first over the same session
                if (command == VacuumCommand.CLEAN) {
                    val propSetPayload = buildCleanPropsPayload(config, (System.currentTimeMillis() - 1).toString())
                    val propMsg = MqttMessage(propSetPayload.toByteArray(Charsets.UTF_8)).apply {
                        qos = 1
                        isRetained = false
                    }
                    Log.i(TAG, "Applying clean props: $propSetPayload")
                    client.publish("$baseTopic/thing/service/property/set", propMsg)
                    Thread.sleep(150L)
                }

                val message = MqttMessage(payload.toByteArray(Charsets.UTF_8)).apply {
                    qos = 1
                    isRetained = false
                }
                Log.i(TAG, "Publishing $command to $topic payload=$payload")
                client.publish(topic, message)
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
     * Fetches the robot's mapped rooms via `service.get_preference` for the given [mapId].
     */
    suspend fun fetchRooms(
        session: CachedSession,
        mapId: Long,
        timeoutMs: Long = 5000L,
    ): List<VacuumRoom> = withContext(Dispatchers.IO) {
        if (mapId <= 0L) return@withContext emptyList()
        val baseTopic = "/mqtt/$PRODUCT_ID/${session.deviceId}"
        val replyTopic = "$baseTopic/thing/service_invoke_reply/get_preference"
        val invokeTopic = "$baseTopic/thing/service_invoke/get_preference"

        val roomsRef = AtomicReference<List<VacuumRoom>?>(null)
        val latch = CountDownLatch(1)

        val client = createMqttClient(session.userId)
        client.setCallback(object : MqttCallback {
            override fun connectionLost(cause: Throwable?) = Unit
            override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
            override fun messageArrived(topic: String?, message: MqttMessage?) {
                val raw = message?.payload?.toString(Charsets.UTF_8) ?: return
                Log.d(TAG, "get_preference reply: $raw")
                try {
                    val json = JSONObject(raw)
                    val data = json.optJSONObject("data") ?: return
                    val roomArray = data.optJSONArray("room") ?: return
                    val parsed = buildList {
                        for (i in 0 until roomArray.length()) {
                            val entry = roomArray.optJSONArray(i) ?: continue
                            if (entry.length() >= 2) {
                                val id = entry.optInt(0, -1)
                                val name = entry.optString(1, "").trim()
                                if (id >= 0 && name.isNotEmpty()) {
                                    add(VacuumRoom(id = id, name = name))
                                }
                            }
                        }
                    }
                    roomsRef.set(parsed)
                    latch.countDown()
                } catch (e: Exception) {
                    Log.w(TAG, "Failed parsing room list", e)
                }
            }
        })

        try {
            client.connect(buildMqttConnectOptions(session))
            client.subscribe(replyTopic, 1)
            val epochMs = System.currentTimeMillis().toString()
            val req = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.get_preference","params":{"map_id":$mapId}}"""
            client.publish(invokeTopic, MqttMessage(req.toByteArray(Charsets.UTF_8)).apply {
                qos = 1
                isRetained = false
            })
            latch.await(timeoutMs, TimeUnit.MILLISECONDS)
            roomsRef.get().orEmpty()
        } catch (e: Exception) {
            throw AquiloCloudException("Room sync failed: ${formatThrowable(e)}", e)
        } finally {
            disconnectQuietly(client)
        }
    }

    /**
     * Connects to MQTTS for up to [timeoutMs] (default 5 seconds), subscribes to
     * `thing/service/property/get_reply` and `thing/event/property/post`, requests
     * status/battery/map/consumable telemetry, and disconnects cleanly.
     */
    suspend fun fetchTelemetry(
        session: CachedSession,
        timeoutMs: Long = DEFAULT_TELEMETRY_TIMEOUT_MS,
    ): TelemetrySnapshot = withContext(Dispatchers.IO) {
        val baseTopic = "/mqtt/$PRODUCT_ID/${session.deviceId}"
        val getReplyTopic = "$baseTopic/thing/service/property/get_reply"
        val postEventTopic = "$baseTopic/thing/event/property/post"
        val getRequestTopic = "$baseTopic/thing/service/property/get"

        val statusRef = AtomicReference<Int?>(null)
        val quantityRef = AtomicReference<Int?>(null)
        val chargeStateRef = AtomicReference<Int?>(null)
        val mapIdRef = AtomicReference<Long?>(null)
        val areaRef = AtomicReference<Int?>(null)
        val timeRef = AtomicReference<Int?>(null)
        val windRef = AtomicReference<Int?>(null)
        val waterRef = AtomicReference<Int?>(null)
        val tankRef = AtomicReference<Int?>(null)
        val clothRef = AtomicReference<Int?>(null)
        val anyReceived = AtomicReference(false)
        val doneLatch = CountDownLatch(1)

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
                    extractInt(params, "status")?.let { statusRef.set(it) }
                    extractInt(params, "quantity")?.let { quantityRef.set(it) }
                    extractInt(params, "charge_state")?.let { chargeStateRef.set(it) }
                    extractLong(params, "current_map_id")?.let { mapIdRef.set(it) }
                    extractInt(params, "cleaning_area")?.let { areaRef.set(it) }
                    extractInt(params, "cleaning_time")?.let { timeRef.set(it) }
                    extractInt(params, "wind")?.let { windRef.set(it) }
                    extractInt(params, "water")?.let { waterRef.set(it) }
                    extractInt(params, "tank_state")?.let { tankRef.set(it) }
                    extractInt(params, "cloth_state")?.let { clothRef.set(it) }
                    anyReceived.set(true)
                    if (statusRef.get() != null && quantityRef.get() != null) {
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

            val epochMs = System.currentTimeMillis().toString()
            val getPayload = AquiloCrypto.toCompactJson(
                linkedMapOf(
                    "msgId" to epochMs,
                    "method" to "prop.get",
                    "params" to linkedMapOf(
                        "property" to listOf(
                            "status",
                            "quantity",
                            "charge_state",
                            "current_map_id",
                            "cleaning_area",
                            "cleaning_time",
                            "wind",
                            "water",
                            "tank_state",
                            "cloth_state",
                        )
                    ),
                    "version" to "3.0",
                    "tenantId" to TENANT_ID,
                )
            )
            val reqMessage = MqttMessage(getPayload.toByteArray(Charsets.UTF_8)).apply {
                qos = 1
                isRetained = false
            }
            client.publish(getRequestTopic, reqMessage)

            doneLatch.await(timeoutMs, TimeUnit.MILLISECONDS)

            TelemetrySnapshot(
                status = statusRef.get(),
                quantity = quantityRef.get(),
                chargeState = chargeStateRef.get(),
                currentMapId = mapIdRef.get(),
                cleaningAreaTenths = areaRef.get(),
                cleaningTimeMinutes = timeRef.get(),
                wind = windRef.get(),
                water = waterRef.get(),
                tankState = tankRef.get(),
                clothState = clothRef.get(),
                receivedAny = anyReceived.get(),
            )
        } catch (e: Exception) {
            val detail = formatThrowable(e)
            Log.e(TAG, "MQTT telemetry refresh failed: $detail", e)
            throw AquiloCloudException("MQTT telemetry refresh failed: $detail", e)
        } finally {
            disconnectQuietly(client)
        }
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
    ): Pair<String, String> {
        val base = "/mqtt/$PRODUCT_ID/$deviceId"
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
            VacuumCommand.DOCK -> {
                val topic = "$base/thing/service_invoke/start_recharge"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.start_recharge","params":{}}"""
                topic to payload
            }
            VacuumCommand.LOCATE -> {
                val topic = "$base/thing/service_invoke/find_device"
                val payload = """{"msgId":"$epochMs","version":"3.0","tenantId":"$TENANT_ID","method":"service.find_device","params":{}}"""
                topic to payload
            }
        }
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
    ): JSONObject {
        val nonce = AquiloCrypto.randomAlphaNum(32)
        val ts = (System.currentTimeMillis() / 1000L).toString()
        val data = if (method == "GET") "" else AquiloCrypto.signData(body ?: emptyMap())
        val sign = AquiloCrypto.signHeader(auth, ts, nonce, data)

        val requestBuilder = Request.Builder()
            .url("$REST_HOST$path")
            .header("User-Agent", "Android_$TENANT_ID")
            .header("tenantId", TENANT_ID)
            .header("ts", ts)
            .header("nonce", nonce)
            .header("sign", sign)

        if (auth.isNotEmpty()) {
            requestBuilder.header("authorization", auth)
        }
        if (userId.isNotEmpty()) {
            requestBuilder.header("id", userId)
        }

        if (method == "POST") {
            val jsonPayload = AquiloCrypto.toCompactJson(body ?: emptyMap<String, Any?>())
            requestBuilder.post(jsonPayload.toRequestBody(JSON_MEDIA_TYPE))
        } else {
            requestBuilder.get()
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

    private fun createMqttClient(userId: String): MqttClient {
        val clientId = "${userId}_${AquiloCrypto.randomHex64()}"
        return MqttClient(MQTT_BROKER, clientId, MemoryPersistence())
    }

    private fun buildMqttConnectOptions(session: CachedSession): MqttConnectOptions {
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

    private fun disconnectQuietly(client: MqttClient) {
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
            if (firstDevice == null) {
                firstDevice = obj
            }
            val pid = extractNonBlank(obj, "productId", "product_id")
            if (pid == PRODUCT_ID) {
                return obj
            }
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

    private fun extractInt(obj: JSONObject, key: String): Int? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.opt(key) ?: return null
        return when (value) {
            is Number -> value.toInt()
            is String -> value.trim().toIntOrNull()
            else -> null
        }
    }

    private fun extractLong(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.opt(key) ?: return null
        return when (value) {
            is Number -> value.toLong()
            is String -> value.trim().toLongOrNull()
            else -> null
        }
    }

    private fun norm(key: String): String = key.lowercase().replace("_", "").replace("-", "")

    private fun findRecursive(obj: Any?, vararg names: String): String? {
        val wanted = names.map { norm(it) }.toSet()
        return findInternal(obj, wanted)
    }

    private fun findInternal(obj: Any?, wanted: Set<String>): String? {
        when (obj) {
            is JSONObject -> {
                val keys = obj.keys()
                val keyList = mutableListOf<String>()
                while (keys.hasNext()) {
                    keyList.add(keys.next())
                }
                for (key in keyList) {
                    if (norm(key) in wanted && !obj.isNull(key)) {
                        val v = obj.opt(key)
                        if (v != null && v.toString().isNotEmpty()) {
                            return v.toString()
                        }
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

        private const val PINNED_SHA256 =
            "68a368925db3de516a8064fd7038a34945d86edf113308662c8785a4c9f54a10"
        private const val LOGIN_PATH = "/user-center/auth/login"
        private const val DEVICES_PATH_PREFIX =
            "/smart-home-service/smartHome/user/getDeviceInfoByUserId/"
        const val DEFAULT_TELEMETRY_TIMEOUT_MS = 5000L
    }
}
