package com.eta.aquilowidget.cloud

import android.util.Log
import com.eta.aquilowidget.data.CachedSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MqttLogEntry(
    val timestamp: String,
    val direction: String, // "RX" or "TX"
    val topic: String,
    val payload: String,
)

sealed class LiveMqttEvent {
    data class TelemetryDelta(val snapshot: TelemetrySnapshot) : LiveMqttEvent()
    data class LivePathUpdate(val points: List<MapPathPoint>, val robotPose: MapPose?) : LiveMqttEvent()
    data class BinaryMapReceived(val snapshot: RobotMapSnapshot, val rawProto: ByteArray) : LiveMqttEvent()
    data class ServiceReply(val service: String, val payload: String) : LiveMqttEvent()
}

/**
 * Persistent foreground MQTTS connection manager.
 *
 * Keeps a single TLS session open while the user is actively using the app so live robot pose,
 * cleaning path (`cur_path`), battery, area, station countdowns, and command acks arrive
 * instantaneously instead of re-handshaking TLS on every action.
 */
class LiveMqttManager(private val cloudClient: AquiloCloudClient) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var client: MqttClient? = null
    private var activeSession: CachedSession? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _events = MutableSharedFlow<LiveMqttEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<LiveMqttEvent> = _events.asSharedFlow()

    private val _logs = MutableStateFlow<List<MqttLogEntry>>(emptyList())
    val logs: StateFlow<List<MqttLogEntry>> = _logs.asStateFlow()

    fun connect(session: CachedSession) {
        if (activeSession?.deviceId == session.deviceId && client?.isConnected == true) return
        disconnect()
        activeSession = session

        scope.launch {
            try {
                val pid = session.productId.ifBlank { AquiloCloudClient.PRODUCT_ID }
                val baseTopic = "/mqtt/$pid/${session.deviceId}"
                val mqtt = cloudClient.createMqttClient(session.userId)
                mqtt.setCallback(object : MqttCallback {
                    override fun connectionLost(cause: Throwable?) {
                        _isConnected.value = false
                        appendLog("RX", "connection/lost", cause?.message ?: "Disconnected")
                    }

                    override fun messageArrived(topic: String?, message: MqttMessage?) {
                        val t = topic.orEmpty()
                        val bytes = message?.payload ?: return
                        handleIncomingMessage(t, bytes)
                    }

                    override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
                })
                mqtt.connect(cloudClient.buildMqttConnectOptions(session))
                mqtt.subscribe(
                    arrayOf(
                        "$baseTopic/thing/event/property/post",
                        "$baseTopic/thing/event/cur_path/post",
                        "$baseTopic/thing/service/property/get_reply",
                        "$baseTopic/thing/service/property/set_reply",
                        "$baseTopic/thing/service_invoke_reply/#",
                    ),
                    intArrayOf(1, 0, 1, 1, 1),
                )
                client = mqtt
                _isConnected.value = true
                appendLog("RX", "connection/open", "Subscribed to $baseTopic/#")
            } catch (e: Exception) {
                _isConnected.value = false
                Log.w(TAG, "Live MQTT connect failed: ${e.message}")
                appendLog("RX", "connection/error", e.message ?: "Connect failed")
            }
        }
    }

    fun disconnect() {
        val existing = client
        client = null
        activeSession = null
        _isConnected.value = false
        if (existing != null) {
            scope.launch { cloudClient.disconnectQuietly(existing) }
        }
    }

    /**
     * Publishes directly over the persistent foreground connection when connected (fast path for
     * manual D-pad drive, diagnostic probes, etc.). Returns true if published live.
     */
    fun publishLive(topicSuffix: String, payload: String): Boolean {
        val session = activeSession ?: return false
        val mqtt = client ?: return false
        if (!mqtt.isConnected) return false
        val pid = session.productId.ifBlank { AquiloCloudClient.PRODUCT_ID }
        val fullTopic = "/mqtt/$pid/${session.deviceId}/$topicSuffix"
        return try {
            mqtt.publish(
                fullTopic,
                MqttMessage(payload.toByteArray(Charsets.UTF_8)).apply {
                    qos = 1
                    isRetained = false
                },
            )
            appendLog("TX", topicSuffix, payload)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Live publish failed: ${e.message}")
            false
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    private fun handleIncomingMessage(topic: String, bytes: ByteArray) {
        if (topic.endsWith("upload_by_mapid") && bytes.size > 32 && (bytes[0].toInt() and 0xFF) != '{'.code) {
            val decompressed = AquiloCrypto.decompressQuickLz(bytes)
            val snap = RobotMapParser.parse(decompressed) ?: RobotMapParser.parse(bytes)
            if (snap != null) {
                appendLog("RX", shortTopic(topic), "<Binary RobotMap ${bytes.size}B -> ${snap.head.width}x${snap.head.height}>")
                _events.tryEmit(LiveMqttEvent.BinaryMapReceived(snap, decompressed))
            }
            return
        }

        val raw = bytes.toString(Charsets.UTF_8)
        appendLog("RX", shortTopic(topic), raw.take(500))

        runCatching {
            val json = JSONObject(raw)
            when {
                topic.contains("cur_path/post") -> {
                    val params = json.optJSONObject("params") ?: json.optJSONObject("data") ?: json
                    val arr = params.optJSONArray("cur_path") ?: return
                    val floats = buildList {
                        for (i in 0 until arr.length()) add(arr.optDouble(i, 0.0).toFloat())
                    }
                    val (pts, pose) = RobotMapParser.parseCurPath(floats)
                    if (pts.isNotEmpty() || pose != null) {
                        _events.tryEmit(LiveMqttEvent.LivePathUpdate(pts, pose))
                    }
                }
                topic.contains("property/post") || topic.contains("property/get_reply") -> {
                    val params = json.optJSONObject("params") ?: json.optJSONObject("data") ?: json
                    val acc = TelemetryAccumulator()
                    acc.merge(params)
                    _events.tryEmit(LiveMqttEvent.TelemetryDelta(acc.toSnapshot()))
                }
                topic.contains("service_invoke_reply/") -> {
                    val svc = topic.substringAfterLast("service_invoke_reply/")
                    _events.tryEmit(LiveMqttEvent.ServiceReply(svc, raw))
                }
            }
        }
    }

    private fun shortTopic(topic: String): String {
        val idx = topic.indexOf("/thing/")
        return if (idx >= 0) topic.substring(idx + 7) else topic
    }

    private fun appendLog(dir: String, topic: String, payload: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val entry = MqttLogEntry(ts, dir, topic, payload)
        val current = _logs.value
        _logs.value = (listOf(entry) + current).take(80)
    }

    companion object {
        private const val TAG = "LiveMqttManager"
    }
}
