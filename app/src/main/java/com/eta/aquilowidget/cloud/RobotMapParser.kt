package com.eta.aquilowidget.cloud

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Zero-dependency pure-Kotlin Protobuf wire parser for 3irobotix `MapData.RobotMap`.
 *
 * Matches the verified field schema from `python-karcher/proto/mapdata.proto` and
 * `MAP_DATA.md` §3. Safe against unknown/future fields (skips gracefully).
 */
object RobotMapParser {

    private const val WIRE_VARINT = 0
    private const val WIRE_FIXED64 = 1
    private const val WIRE_LENGTH_DELIMITED = 2
    private const val WIRE_FIXED32 = 5

    private const val FURNITURE_CARPET_TYPE_ID = 1550
    private const val MAX_GRID_DIM = 4000
    private const val MAX_GRID_CELLS = 1024 * 1024

    fun parse(bytes: ByteArray): RobotMapSnapshot? {
        if (bytes.isEmpty()) return null
        return runCatching { parseRobotMap(ProtoReader(bytes, 0, bytes.size)) }.getOrNull()
    }

    /**
     * Parses the live `cur_path` flat float array pushed on `thing/event/cur_path/post`:
     * `[startPoseId, x0, y0, phi0, flag0, ..., endTimestamp]`
     */
    fun parseCurPath(values: List<Float>): Pair<List<MapPathPoint>, MapPose?> {
        if (values.size < 6 || (values.size - 2) % 4 != 0) return emptyList<MapPathPoint>() to null
        val points = mutableListOf<MapPathPoint>()
        var lastPose: MapPose? = null
        var i = 1
        while (i + 3 < values.size - 1) {
            val x = values[i]
            val y = values[i + 1]
            val phi = values[i + 2]
            val flag = values[i + 3]
            points.add(MapPathPoint(x = x, y = y, isCleaning = flag != 0f))
            lastPose = MapPose(x = x, y = y, phi = phi)
            i += 4
        }
        return points to lastPose
    }

    private fun parseRobotMap(r: ProtoReader): RobotMapSnapshot? {
        var mapType = 0
        var taskBegin = 0
        var uploadDate = 0
        var head: MapHead? = null
        var rawGrid = ByteArray(0)
        val storedMaps = mutableListOf<MapAllInfo>()
        var historyPath = emptyList<MapPathPoint>()
        var charger: MapPose? = null
        var robot: MapPose? = null
        val restrictedZones = mutableListOf<MapRestrictedZone>()
        val rooms = mutableListOf<MapRoomInfo>()
        val objects = mutableListOf<MapAiObject>()
        val carpets = mutableListOf<MapCarpetQuad>()

        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNum) {
                1 -> if (wireType == WIRE_VARINT) mapType = r.readVarint32() else r.skip(wireType)
                2 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    val sub = r.readSubReader()
                    val (tb, ud) = parseMapExtInfo(sub)
                    taskBegin = tb
                    uploadDate = ud
                } else r.skip(wireType)
                3 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    head = parseMapHeadInfo(r.readSubReader())
                } else r.skip(wireType)
                4 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    rawGrid = parseMapDataInfo(r.readSubReader())
                } else r.skip(wireType)
                5 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    parseAllMapInfo(r.readSubReader())?.let { storedMaps.add(it) }
                } else r.skip(wireType)
                6 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    historyPath = parseHistoryPose(r.readSubReader())
                } else r.skip(wireType)
                7 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    charger = parsePoseData(r.readSubReader())
                } else r.skip(wireType)
                8 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    robot = parseCurrentPose(r.readSubReader())
                } else r.skip(wireType)
                9 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    parseAreaData(r.readSubReader())?.let { restrictedZones.add(it) }
                } else r.skip(wireType)
                12 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    parseRoomData(r.readSubReader())?.let { rooms.add(it) }
                } else r.skip(wireType)
                15 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    parseObjectData(r.readSubReader())?.let { objects.add(it) }
                } else r.skip(wireType)
                16 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    parseFurnitureCarpet(r.readSubReader())?.let { carpets.add(it) }
                } else r.skip(wireType)
                else -> r.skip(wireType)
            }
        }

        val validHead = head ?: return null
        if (validHead.width !in 1..MAX_GRID_DIM ||
            validHead.height !in 1..MAX_GRID_DIM ||
            validHead.width * validHead.height > MAX_GRID_CELLS ||
            rawGrid.isEmpty()
        ) {
            return null
        }

        return RobotMapSnapshot(
            mapType = mapType,
            taskBeginSec = taskBegin,
            uploadDateSec = uploadDate,
            head = validHead,
            rawGrid = rawGrid,
            rooms = rooms,
            historyPath = historyPath,
            charger = charger,
            robot = robot,
            restrictedZones = restrictedZones,
            carpets = carpets,
            aiObjects = objects,
            storedMaps = storedMaps,
        )
    }

    private fun parseMapExtInfo(r: ProtoReader): Pair<Int, Int> {
        var taskBegin = 0
        var uploadDate = 0
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNum) {
                1 -> if (wireType == WIRE_VARINT) taskBegin = r.readVarint32() else r.skip(wireType)
                2 -> if (wireType == WIRE_VARINT) uploadDate = r.readVarint32() else r.skip(wireType)
                else -> r.skip(wireType)
            }
        }
        return taskBegin to uploadDate
    }

    /**
     * Supports BOTH field layouts observed across 3irobotix firmware generations:
     * - Layout A (`python-karcher/proto/mapdata.proto`): 1=mapHeadId(int32), 2=sizeX, 3=sizeY, 4=minX, 5=minY, 6=maxX, 7=maxY, 8=resolution(float)
     * - Layout B (`MAP_DATA.md` summary): 1=resolution(float), 2=sizeX, 3=sizeY, 4=minX, 5=minY
     * Wire type distinguishes field 1 cleanly (WIRE_FIXED32 -> float resolution; WIRE_VARINT -> mapHeadId).
     */
    private fun parseMapHeadInfo(r: ProtoReader): MapHead {
        var sizeX = 120
        var sizeY = 120
        var minX = 0f
        var minY = 0f
        var maxX = 0f
        var maxY = 0f
        var resolution = 0.05f
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNum) {
                1 -> when (wireType) {
                    WIRE_FIXED32 -> resolution = r.readFloat()
                    WIRE_VARINT -> r.readVarint32() // mapHeadId
                    else -> r.skip(wireType)
                }
                2 -> if (wireType == WIRE_VARINT) sizeX = r.readVarint32() else r.skip(wireType)
                3 -> if (wireType == WIRE_VARINT) sizeY = r.readVarint32() else r.skip(wireType)
                4 -> if (wireType == WIRE_FIXED32) minX = r.readFloat() else r.skip(wireType)
                5 -> if (wireType == WIRE_FIXED32) minY = r.readFloat() else r.skip(wireType)
                6 -> if (wireType == WIRE_FIXED32) maxX = r.readFloat() else r.skip(wireType)
                7 -> if (wireType == WIRE_FIXED32) maxY = r.readFloat() else r.skip(wireType)
                8 -> if (wireType == WIRE_FIXED32) resolution = r.readFloat() else r.skip(wireType)
                else -> r.skip(wireType)
            }
        }
        return MapHead(
            resolution = if (resolution > 0f && resolution.isFinite()) resolution else 0.05f,
            width = sizeX,
            height = sizeY,
            minX = minX,
            minY = minY,
            maxX = maxX,
            maxY = maxY,
        )
    }

    private fun parseMapDataInfo(r: ProtoReader): ByteArray {
        var data = ByteArray(0)
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            if (fieldNum == 1 && wireType == WIRE_LENGTH_DELIMITED) {
                data = r.readBytes()
            } else {
                r.skip(wireType)
            }
        }
        return data
    }

    private fun parseAllMapInfo(r: ProtoReader): MapAllInfo? {
        var id = 0
        var name = ""
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNum) {
                1 -> if (wireType == WIRE_VARINT) id = r.readVarint32() else r.skip(wireType)
                2 -> if (wireType == WIRE_LENGTH_DELIMITED) name = r.readString() else r.skip(wireType)
                else -> r.skip(wireType)
            }
        }
        return if (id > 0) MapAllInfo(id, name) else null
    }

    private fun parseHistoryPose(r: ProtoReader): List<MapPathPoint> {
        val points = mutableListOf<MapPathPoint>()
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            if (fieldNum == 2 && wireType == WIRE_LENGTH_DELIMITED) {
                points.add(parseCoverPoint(r.readSubReader()))
            } else {
                r.skip(wireType)
            }
        }
        return points
    }

    private fun parseCoverPoint(r: ProtoReader): MapPathPoint {
        var update = 0
        var x = 0f
        var y = 0f
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNum) {
                1 -> if (wireType == WIRE_VARINT) update = r.readVarint32() else r.skip(wireType)
                2 -> if (wireType == WIRE_FIXED32) x = r.readFloat() else r.skip(wireType)
                3 -> if (wireType == WIRE_FIXED32) y = r.readFloat() else r.skip(wireType)
                else -> r.skip(wireType)
            }
        }
        return MapPathPoint(x = x, y = y, isCleaning = update != 0)
    }

    private fun parsePoseData(r: ProtoReader): MapPose {
        var x = 0f
        var y = 0f
        var phi = 0f
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNum) {
                1 -> if (wireType == WIRE_FIXED32) x = r.readFloat() else r.skip(wireType)
                2 -> if (wireType == WIRE_FIXED32) y = r.readFloat() else r.skip(wireType)
                3 -> if (wireType == WIRE_FIXED32) phi = r.readFloat() else r.skip(wireType)
                else -> r.skip(wireType)
            }
        }
        return MapPose(x = x, y = y, phi = phi)
    }

    private fun parseCurrentPose(r: ProtoReader): MapPose {
        var x = 0f
        var y = 0f
        var phi = 0f
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNum) {
                // Full schema: 1=poseId, 2=update, 3=x, 4=y, 5=phi
                3 -> if (wireType == WIRE_FIXED32) x = r.readFloat() else r.skip(wireType)
                4 -> if (wireType == WIRE_FIXED32) y = r.readFloat() else r.skip(wireType)
                5 -> if (wireType == WIRE_FIXED32) phi = r.readFloat() else r.skip(wireType)
                // Alternate compact schema: 1=x(float), 2=y(float)
                1 -> if (wireType == WIRE_FIXED32) x = r.readFloat() else r.skip(wireType)
                2 -> if (wireType == WIRE_FIXED32) y = r.readFloat() else r.skip(wireType)
                else -> r.skip(wireType)
            }
        }
        return MapPose(x = x, y = y, phi = phi)
    }

    private fun parsePoint(r: ProtoReader): MapPoint {
        var x = 0f
        var y = 0f
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNum) {
                1 -> if (wireType == WIRE_FIXED32) x = r.readFloat() else r.skip(wireType)
                2 -> if (wireType == WIRE_FIXED32) y = r.readFloat() else r.skip(wireType)
                else -> r.skip(wireType)
            }
        }
        return MapPoint(x, y)
    }

    private fun parseAreaData(r: ProtoReader): MapRestrictedZone? {
        var type = 1
        var areaIndex = 0
        val points = mutableListOf<MapPoint>()
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNum) {
                2 -> if (wireType == WIRE_VARINT) type = r.readVarint32() else r.skip(wireType)
                3 -> if (wireType == WIRE_VARINT) areaIndex = r.readVarint32() else r.skip(wireType)
                4 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    points.add(parsePoint(r.readSubReader()))
                } else r.skip(wireType)
                else -> r.skip(wireType)
            }
        }
        return if (points.isNotEmpty()) {
            MapRestrictedZone(id = areaIndex, type = type, points = points)
        } else {
            null
        }
    }

    private fun parseRoomData(r: ProtoReader): MapRoomInfo? {
        var roomId = -1
        var roomName = ""
        var roomTypeId = 0
        var materialId = 0
        var colorId = 1
        var labelX = 0f
        var labelY = 0f
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNum) {
                1 -> if (wireType == WIRE_VARINT) roomId = r.readVarint32() else r.skip(wireType)
                2 -> if (wireType == WIRE_LENGTH_DELIMITED) roomName = r.readString() else r.skip(wireType)
                3 -> if (wireType == WIRE_VARINT) roomTypeId = r.readVarint32() else r.skip(wireType)
                4 -> if (wireType == WIRE_VARINT) materialId = r.readVarint32() else r.skip(wireType)
                8 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    val pt = parsePoint(r.readSubReader())
                    labelX = pt.x
                    labelY = pt.y
                } else r.skip(wireType)
                10 -> if (wireType == WIRE_VARINT) colorId = r.readVarint32() else r.skip(wireType)
                else -> r.skip(wireType)
            }
        }
        return if (roomId >= 0) {
            MapRoomInfo(
                roomId = roomId,
                name = roomName.trim(),
                roomTypeId = roomTypeId,
                materialId = materialId,
                colorId = colorId.coerceAtLeast(1),
                labelX = labelX,
                labelY = labelY,
            )
        } else {
            null
        }
    }

    private fun parseObjectData(r: ProtoReader): MapAiObject? {
        var id = 0
        var typeId = 0
        var name = ""
        var x = 0f
        var y = 0f
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNum) {
                1 -> if (wireType == WIRE_VARINT) id = r.readVarint32() else r.skip(wireType)
                2 -> if (wireType == WIRE_VARINT) typeId = r.readVarint32() else r.skip(wireType)
                3 -> if (wireType == WIRE_LENGTH_DELIMITED) name = r.readString() else r.skip(wireType)
                5 -> if (wireType == WIRE_FIXED32) x = r.readFloat() else r.skip(wireType)
                6 -> if (wireType == WIRE_FIXED32) y = r.readFloat() else r.skip(wireType)
                else -> r.skip(wireType)
            }
        }
        return if (typeId > 0) MapAiObject(id, typeId, name, x, y) else null
    }

    private fun parseFurnitureCarpet(r: ProtoReader): MapCarpetQuad? {
        var id = 0
        var typeId = 0
        val points = mutableListOf<MapPoint>()
        while (r.hasMore()) {
            val tag = r.readVarint32()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (fieldNum) {
                1 -> if (wireType == WIRE_VARINT) id = r.readVarint32() else r.skip(wireType)
                2 -> if (wireType == WIRE_VARINT) typeId = r.readVarint32() else r.skip(wireType)
                3 -> if (wireType == WIRE_LENGTH_DELIMITED) points.add(parsePoint(r.readSubReader())) else r.skip(wireType)
                else -> r.skip(wireType)
            }
        }
        return if (typeId == FURNITURE_CARPET_TYPE_ID && points.size >= 3) {
            MapCarpetQuad(id, points.take(4))
        } else {
            null
        }
    }

    private class ProtoReader(
        private val buf: ByteArray,
        start: Int,
        private val end: Int,
    ) {
        private var pos = start

        fun hasMore(): Boolean = pos < end

        fun readVarint64(): Long {
            var result = 0L
            var shift = 0
            while (pos < end && shift < 64) {
                val b = buf[pos++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) return result
                shift += 7
            }
            return result
        }

        fun readVarint32(): Int = readVarint64().toInt()

        fun readFloat(): Float {
            if (pos + 4 > end) {
                pos = end
                return 0f
            }
            val bits = ByteBuffer.wrap(buf, pos, 4).order(ByteOrder.LITTLE_ENDIAN).int
            pos += 4
            return Float.fromBits(bits)
        }

        fun readBytes(): ByteArray {
            val len = readVarint32().coerceAtLeast(0)
            val safeLen = len.coerceAtMost(end - pos)
            val out = buf.copyOfRange(pos, pos + safeLen)
            pos += safeLen
            return out
        }

        fun readString(): String = String(readBytes(), Charsets.UTF_8)

        fun readSubReader(): ProtoReader {
            val len = readVarint32().coerceAtLeast(0)
            val safeLen = len.coerceAtMost(end - pos)
            val subStart = pos
            pos += safeLen
            return ProtoReader(buf, subStart, subStart + safeLen)
        }

        fun skip(wireType: Int) {
            when (wireType) {
                WIRE_VARINT -> readVarint64()
                WIRE_FIXED64 -> pos = (pos + 8).coerceAtMost(end)
                WIRE_LENGTH_DELIMITED -> {
                    val len = readVarint32().coerceAtLeast(0)
                    pos = (pos + len).coerceAtMost(end)
                }
                WIRE_FIXED32 -> pos = (pos + 4).coerceAtMost(end)
                else -> pos = end
            }
        }
    }
}
