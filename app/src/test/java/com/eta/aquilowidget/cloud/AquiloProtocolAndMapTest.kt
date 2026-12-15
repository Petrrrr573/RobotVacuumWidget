package com.eta.aquilowidget.cloud

import com.eta.aquilowidget.data.CachedTelemetry
import com.eta.aquilowidget.data.CleanMode
import com.eta.aquilowidget.data.RobotSchedule
import com.eta.aquilowidget.data.VacuumRoom
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.zip.Deflater
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

class AquiloProtocolAndMapTest {

    @Test
    fun faultCatalogDistinguishesStatusNoticesFromActionableFaults() {
        val chargeComplete = FaultCatalog.decode(2105)
        assertNotNull(chargeComplete)
        assertEquals("Charging completed", chargeComplete!!.title)
        assertTrue(chargeComplete.isStatusNotice)
        assertFalse(FaultCatalog.isActionableFault(2105))

        val dustFull = FaultCatalog.decode(523)
        assertNotNull(dustFull)
        assertFalse(dustFull!!.isStatusNotice)
        assertTrue(FaultCatalog.isActionableFault(523))

        assertEquals("Washing mop pads", FaultCatalog.stationActionLabel(stationAct = 1, dustAction = 0, backToWash = 0))
        assertEquals("Emptying dustbin", FaultCatalog.stationActionLabel(stationAct = 0, dustAction = 2, backToWash = 0))
        assertEquals("Returning to wash mops", FaultCatalog.stationActionLabel(stationAct = 0, dustAction = 0, backToWash = 1))
    }

    @Test
    fun mapAesDecryptRoundTripWithZlibWorks() {
        val sn = "4412508000680"
        val mac = "AA:BB:CC:DD:EE:FF"
        val pid = AquiloCloudClient.PRODUCT_ID
        val plainProto = byteArrayOf(0x08, 0x01, 0x10, 0x2A, 0x7F)

        // Compress with zlib -> hex -> AES-128-ECB(mapAesKey) -> Base64
        val deflater = Deflater()
        deflater.setInput(plainProto)
        deflater.finish()
        val buf = ByteArray(128)
        val n = deflater.deflate(buf)
        deflater.end()
        val compressed = buf.copyOf(n)
        val hexStr = compressed.joinToString("") { "%02x".format(it) }

        val mapKey = AquiloCrypto.mapAesKey(sn, mac, pid)
        assertEquals(16, mapKey.size)
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(mapKey, "AES"))
        val encryptedB64 = Base64.getEncoder().encodeToString(cipher.doFinal(hexStr.toByteArray(Charsets.UTF_8)))

        val decrypted = AquiloCrypto.decryptMap(sn, mac, pid, encryptedB64.toByteArray(Charsets.UTF_8))
        assertArrayEquals(plainProto, decrypted)
    }

    @Test
    fun protobufRobotMapParserDecodesHeadGridRoomsPoseAndWalls() {
        // Build a valid minimal RobotMap protobuf binary:
        // MapHeadInfo (field 3): sizeX=4 (field 2), sizeY=4 (field 3), minX=-2.0 (field 4), minY=-1.0 (field 5), resolution=0.5 (field 8)
        val headBytes = protoMsg {
            writeVarintField(2, 4)
            writeVarintField(3, 4)
            writeFloatField(4, -2.0f)
            writeFloatField(5, -1.0f)
            writeFloatField(8, 0.5f)
        }
        // 4x4 full-res grid: room 11 in top-left, wall 0xFF at (0,0)
        val grid = ByteArray(16)
        grid[0] = 0xFF.toByte()
        grid[5] = 11.toByte()
        grid[6] = 61.toByte() // cleaned cell of room 11 (61 - 50 = 11)
        val mapDataBytes = protoMsg { writeBytesField(1, grid) }

        // RoomDataInfo (field 12): roomId=11, roomName="Kuchyň", colorId=5
        val roomBytes = protoMsg {
            writeVarintField(1, 11)
            writeStringField(2, "Kuchyň")
            writeVarintField(10, 5)
        }

        // ChargeStation (field 7): x=0.0, y=0.0, phi=1.57
        val chargerBytes = protoMsg {
            writeFloatField(1, 0.0f)
            writeFloatField(2, 0.0f)
            writeFloatField(3, 1.57f)
        }

        // CurrentPose (field 8): poseId=1, update=1, x=-1.0, y=0.0, phi=0.5
        val robotBytes = protoMsg {
            writeVarintField(1, 1)
            writeVarintField(2, 1)
            writeFloatField(3, -1.0f)
            writeFloatField(4, 0.0f)
            writeFloatField(5, 0.5f)
        }

        // VirtualWall (field 9): type=1 (no-go), areaIndex=3, 2 points
        val ptA = protoMsg { writeFloatField(1, -1.5f); writeFloatField(2, -0.5f) }
        val ptB = protoMsg { writeFloatField(1, -0.5f); writeFloatField(2, 0.5f) }
        val wallBytes = protoMsg {
            writeVarintField(2, 1)
            writeVarintField(3, 3)
            writeBytesField(4, ptA)
            writeBytesField(4, ptB)
        }

        val fullProto = protoMsg {
            writeVarintField(1, 1)
            writeBytesField(3, headBytes)
            writeBytesField(4, mapDataBytes)
            writeBytesField(7, chargerBytes)
            writeBytesField(8, robotBytes)
            writeBytesField(9, wallBytes)
            writeBytesField(12, roomBytes)
        }

        val parsed = RobotMapParser.parse(fullProto)
        assertNotNull(parsed)
        assertEquals(4, parsed!!.head.width)
        assertEquals(4, parsed.head.height)
        assertEquals(0.5f, parsed.head.resolution, 0.001f)
        assertEquals(1, parsed.rooms.size)
        assertEquals(11, parsed.rooms[0].roomId)
        assertEquals("Kuchyň", parsed.rooms[0].name)
        assertEquals(1, parsed.restrictedZones.size)
        assertEquals(3, parsed.restrictedZones[0].id)
        assertEquals(MapRestrictedZone.TYPE_NO_GO, parsed.restrictedZones[0].type)
        assertNotNull(parsed.robot)
        assertEquals(-1.0f, parsed.robot!!.x, 0.001f)

        val decoded = parsed.decodeGrid()
        assertEquals(RobotMapSnapshot.CELL_WALL, decoded.cellTypes[0])
        assertEquals(11, decoded.roomIds[5])
        assertEquals(11, decoded.roomIds[6])
        assertEquals(RobotMapSnapshot.CELL_ROOM_CLEANED, decoded.cellTypes[6])

        // Coordinate round-trip test
        val (cx, cy) = decoded.worldToCrop(-1.0f, 0.0f)
        val back = decoded.cropToWorld(cx, cy)
        assertEquals(-1.0f, back.x, 0.01f)
        assertEquals(0.0f, back.y, 0.01f)
    }

    @Test
    fun parseCurPathDecodesPosesAndCleaningFlags() {
        val raw = listOf(10f, 1.0f, 2.0f, 0.5f, 1f, 1.5f, 2.5f, 0.7f, 0f, 1743175200f)
        val (pts, pose) = RobotMapParser.parseCurPath(raw)
        assertEquals(2, pts.size)
        assertTrue(pts[0].isCleaning)
        assertFalse(pts[1].isCleaning)
        assertNotNull(pose)
        assertEquals(1.5f, pose!!.x, 0.001f)
        assertEquals(0.7f, pose.phi, 0.001f)
    }

    @Test
    fun roomPreferencesAndVirtualWallAndSchedulePayloadsMatchSpec() {
        val client = AquiloCloudClient()

        // Parse 12-element get_preference reply
        val replyJson = """{"code":0,"data":{"prefer_on":1,"room":[[11,"Chodbička",2,1,3,1,1,0,1,0,0,1],[12,"Chodba",3,0,4,0,0,0,0,0,0,0]]}}"""
        val parsed = client.parsePreferenceReply(replyJson)
        assertTrue(parsed.preferOn)
        assertEquals(2, parsed.rooms.size)
        assertEquals("Chodbička", parsed.rooms[0].name)
        assertEquals(1, parsed.rooms[0].mode) // Vacuum & mop
        assertEquals(1, parsed.rooms[0].repeat) // Secondary cleanup
        assertTrue(parsed.rooms[0].customEnabled)
        assertTrue(parsed.rooms[0].carpetAvoidance)
        assertFalse(parsed.rooms[1].customEnabled)

        // Build set_preference params preserves order and all 12 elements
        val prefParams = client.buildSetPreferenceParams(42L, parsed.rooms)
        val serializedPref = AquiloCrypto.toCompactJson(prefParams)
        assertTrue(serializedPref.contains("\"map_id\":42"))
        assertTrue(serializedPref.contains("[11,\"Chodbička\",2,1,3,1,1,0,1,0,0,1]"))

        // Virtual walls: line wall duplicates endpoints [A, A, B, B]
        val lineZone = MapRestrictedZone(
            id = 7,
            type = MapRestrictedZone.TYPE_VIRTUAL_WALL,
            points = listOf(MapPoint(-1f, 1f), MapPoint(1f, 1f)),
        )
        val wallParams = client.buildVirtualWallParams(listOf(lineZone))
        val wallJson = AquiloCrypto.toCompactJson(wallParams)
        assertEquals("""{"virwall":[1,[7,2,-1.0,1.0,-1.0,1.0,1.0,1.0,1.0,1.0]]}""", wallJson)

        // Station commands
        val (emptyTopic, emptyPayload) = client.buildCommandPacket("4412508000680", VacuumCommand.EMPTY_DUST, "1700000000000")
        assertTrue(emptyTopic.endsWith("/thing/service_invoke/start_station_act"))
        assertTrue(emptyPayload.contains("\"station_act\":3,\"ctrl_value\":1"))

        val (washTopic, washPayload) = client.buildCommandPacket("4412508000680", VacuumCommand.WASH_MOP, "1700000000000")
        assertTrue(washTopic.endsWith("/thing/service_invoke/start_station_act"))
        assertTrue(washPayload.contains("\"station_act\":1,\"ctrl_value\":1"))

        // Schedule payload
        val sched = RobotSchedule(id = 1, hour = 8, minute = 30, dayMask = 0x1F, enabled = true, mapId = 42L, isGlobal = false, roomIds = listOf(11), mode = CleanMode.VAC_AND_MOP)
        val orderParams = client.buildAddOrderParams(sched, parsed.rooms)
        val orderJson = AquiloCrypto.toCompactJson(orderParams)
        assertTrue(orderJson.contains("\"hour\":8,\"minute\":30,\"day\":31"))
    }

    @Test
    fun telemetryAccumulatorParsesConsumablesDndPrivacyAndStationFields() {
        val acc = TelemetryAccumulator()
        val json = JSONObject(
            """
            {
              "status": 4,
              "work_mode": 0,
              "fault": 2105,
              "quantity": 100,
              "charge_state": 1,
              "cleaning_area": 450,
              "cleaning_time": 6,
              "main_brush": 3600,
              "side_brush": 1800,
              "hypa": 5400,
              "mop_life": 9720,
              "quiet_is_open": 1,
              "quiet_begin_time": 1220,
              "quiet_end_time": 240,
              "volume": 7,
              "alarm": 1,
              "firmware": "C3.3.33",
              "privacy": {"carpet_turbo": 1, "carpet_avoid": 0, "carpet_show": 1, "ai_recognize": 1, "auto_upgrade": 0},
              "station_act": 2,
              "work_time": {"type": 3, "total": 10800, "surplus": 3600}
            }
            """.trimIndent()
        )
        acc.merge(json)
        val snap = acc.toSnapshot()
        assertEquals(4, snap.status)
        assertEquals(2105, snap.fault)
        assertEquals(100, snap.quantity)
        assertEquals("C3.3.33", snap.firmware)
        assertEquals(true, snap.quietIsOpen)
        assertEquals(1220, snap.quietBeginMinutes)
        assertEquals(240, snap.quietEndMinutes)
        assertEquals(true, snap.carpetTurbo)
        assertEquals(true, snap.aiRecognize)
        assertEquals(2, snap.stationAct)
        assertEquals(3600, snap.workTimeSurplusSec)

        // Verify consumable remaining percentages
        assertEquals(83, CachedTelemetry.remainingPercent(3600, CachedTelemetry.MAIN_BRUSH_LIFE_MIN))
        assertEquals(50, CachedTelemetry.remainingPercent(5400, CachedTelemetry.FILTER_LIFE_MIN))
        assertEquals(10, CachedTelemetry.remainingPercent(9720, CachedTelemetry.MOP_LIFE_MIN))
    }

    // Minimal Protobuf encoder helper for unit test fixtures
    private class ProtoBuilder {
        private val out = ByteArrayOutputStream()

        fun writeVarintField(fieldNum: Int, value: Int) {
            writeVarint((fieldNum shl 3) or 0)
            writeVarint(value)
        }

        fun writeFloatField(fieldNum: Int, value: Float) {
            writeVarint((fieldNum shl 3) or 5)
            val b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(value).array()
            out.write(b)
        }

        fun writeBytesField(fieldNum: Int, data: ByteArray) {
            writeVarint((fieldNum shl 3) or 2)
            writeVarint(data.size)
            out.write(data)
        }

        fun writeStringField(fieldNum: Int, text: String) {
            writeBytesField(fieldNum, text.toByteArray(Charsets.UTF_8))
        }

        private fun writeVarint(v: Int) {
            var x = v.toLong() and 0xFFFFFFFFL
            while (x >= 0x80L) {
                out.write(((x and 0x7FL) or 0x80L).toInt())
                x = x ushr 7
            }
            out.write(x.toInt())
        }

        fun toByteArray(): ByteArray = out.toByteArray()
    }

    private fun protoMsg(block: ProtoBuilder.() -> Unit): ByteArray {
        val b = ProtoBuilder()
        b.block()
        return b.toByteArray()
    }
}
