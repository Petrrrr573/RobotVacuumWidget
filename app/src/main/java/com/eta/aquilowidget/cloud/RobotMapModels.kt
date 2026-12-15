package com.eta.aquilowidget.cloud

/**
 * Pure Kotlin models representing the decoded 3irobotix Protobuf `MapData.RobotMap`.
 */
data class MapPoint(
    val x: Float,
    val y: Float,
)

data class MapPose(
    val x: Float,
    val y: Float,
    val phi: Float = 0f,
)

data class MapPathPoint(
    val x: Float,
    val y: Float,
    val isCleaning: Boolean = true,
)

data class MapHead(
    val resolution: Float = 0.05f,
    val width: Int = 120,
    val height: Int = 120,
    val minX: Float = 0f,
    val minY: Float = 0f,
    val maxX: Float = 0f,
    val maxY: Float = 0f,
)

data class MapRoomInfo(
    val roomId: Int,
    val name: String,
    val roomTypeId: Int = 0,
    val materialId: Int = 0,
    val colorId: Int = 1,
    val labelX: Float = 0f,
    val labelY: Float = 0f,
)

data class MapRestrictedZone(
    val id: Int,
    /** 1 = No-go zone, 2 = Line virtual wall, 6 = No-mop zone */
    val type: Int,
    val points: List<MapPoint>,
) {
    companion object {
        const val TYPE_NO_GO = 1
        const val TYPE_VIRTUAL_WALL = 2
        const val TYPE_NO_MOP = 6
    }
}

data class MapCarpetQuad(
    val id: Int,
    val points: List<MapPoint>,
)

data class MapAiObject(
    val id: Int,
    val typeId: Int,
    val name: String,
    val x: Float,
    val y: Float,
)

data class MapAllInfo(
    val mapId: Int,
    val name: String,
)

data class RobotMapSnapshot(
    val mapType: Int = 0,
    val taskBeginSec: Int = 0,
    val uploadDateSec: Int = 0,
    val head: MapHead,
    val rawGrid: ByteArray,
    val rooms: List<MapRoomInfo> = emptyList(),
    val historyPath: List<MapPathPoint> = emptyList(),
    val charger: MapPose? = null,
    val robot: MapPose? = null,
    val restrictedZones: List<MapRestrictedZone> = emptyList(),
    val carpets: List<MapCarpetQuad> = emptyList(),
    val aiObjects: List<MapAiObject> = emptyList(),
    val storedMaps: List<MapAllInfo> = emptyList(),
) {
    /**
     * Decoded room-id grid (row-major `height * width`, row 0 = minY bottom) and cell-type grid.
     * Supports both full-res 1-byte/cell and packed 2-bit/cell layouts.
     */
    fun decodeGrid(): DecodedMapGrid {
        val w = head.width.coerceAtLeast(1)
        val h = head.height.coerceAtLeast(1)
        val total = w * h
        val roomIds = IntArray(total)
        val cellTypes = ByteArray(total) // 0=empty, 1=cleaned, 2=wall, 3=carpet/double

        val gridBytes = stripGridHeaderIfPresent(rawGrid, w, h)
        if (gridBytes.size >= total) {
            // Full-res 1 byte per cell
            for (i in 0 until total) {
                val b = gridBytes[i].toInt() and 0xFF
                when {
                    b == 0xFF -> cellTypes[i] = CELL_WALL
                    b in 10..59 -> {
                        roomIds[i] = b
                        cellTypes[i] = CELL_ROOM
                    }
                    b in 60..127 -> {
                        roomIds[i] = b - 50
                        cellTypes[i] = CELL_ROOM_CLEANED
                    }
                    b in 147..196 -> {
                        roomIds[i] = 206 - b
                        cellTypes[i] = CELL_CARPET
                    }
                    b == 253 -> {
                        cellTypes[i] = CELL_CARPET
                    }
                    b < 10 -> {
                        val low = b and 0x03
                        cellTypes[i] = when (low) {
                            3 -> CELL_WALL
                            1, 2 -> CELL_CLEANED_OUTSIDE
                            else -> CELL_EMPTY
                        }
                    }
                    else -> {
                        if ((b and 0x03) == 3) cellTypes[i] = CELL_WALL
                    }
                }
            }
        } else {
            // Packed 2-bit per cell (row/2 * (w/2) + col/2)
            val halfW = (w + 1) / 2
            val shifts = intArrayOf(6, 4, 2, 0)
            for (row in 0 until h) {
                for (col in 0 until w) {
                    val byteIdx = (row / 2) * halfW + (col / 2)
                    if (byteIdx >= gridBytes.size) continue
                    val raw = gridBytes[byteIdx].toInt() and 0xFF
                    val slot = (row % 2) + (col % 2) * 2
                    val cellVal = (raw ushr shifts[slot]) and 0x03
                    val outIdx = row * w + col
                    cellTypes[outIdx] = when (cellVal) {
                        1 -> CELL_WALL
                        3 -> CELL_CLEANED_OUTSIDE
                        2 -> CELL_WALL
                        else -> CELL_EMPTY
                    }
                }
            }
        }

        // Compute content bounding box with 6-cell margin
        var minRow = h
        var maxRow = -1
        var minCol = w
        var maxCol = -1
        for (r in 0 until h) {
            val rowOffset = r * w
            for (c in 0 until w) {
                if (cellTypes[rowOffset + c] != CELL_EMPTY || roomIds[rowOffset + c] > 0) {
                    if (r < minRow) minRow = r
                    if (r > maxRow) maxRow = r
                    if (c < minCol) minCol = c
                    if (c > maxCol) maxCol = c
                }
            }
        }
        if (maxRow < minRow || maxCol < minCol) {
            minRow = 0; maxRow = h - 1; minCol = 0; maxCol = w - 1
        } else {
            val margin = 6
            minRow = (minRow - margin).coerceAtLeast(0)
            maxRow = (maxRow + margin).coerceAtMost(h - 1)
            minCol = (minCol - margin).coerceAtLeast(0)
            maxCol = (maxCol + margin).coerceAtMost(w - 1)
        }

        return DecodedMapGrid(
            width = w,
            height = h,
            minCol = minCol,
            minRow = minRow,
            cropW = (maxCol - minCol + 1).coerceAtLeast(1),
            cropH = (maxRow - minRow + 1).coerceAtLeast(1),
            roomIds = roomIds,
            cellTypes = cellTypes,
            head = head,
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RobotMapSnapshot) return false
        return mapType == other.mapType &&
            taskBeginSec == other.taskBeginSec &&
            uploadDateSec == other.uploadDateSec &&
            head == other.head &&
            rawGrid.contentEquals(other.rawGrid) &&
            rooms == other.rooms &&
            historyPath == other.historyPath &&
            charger == other.charger &&
            robot == other.robot &&
            restrictedZones == other.restrictedZones &&
            carpets == other.carpets &&
            aiObjects == other.aiObjects &&
            storedMaps == other.storedMaps
    }

    override fun hashCode(): Int {
        var result = mapType
        result = 31 * result + uploadDateSec
        result = 31 * result + head.hashCode()
        result = 31 * result + rawGrid.contentHashCode()
        result = 31 * result + rooms.hashCode()
        return result
    }

    companion object {
        const val CELL_EMPTY: Byte = 0
        const val CELL_CLEANED_OUTSIDE: Byte = 1
        const val CELL_WALL: Byte = 2
        const val CELL_ROOM: Byte = 3
        const val CELL_ROOM_CLEANED: Byte = 4
        const val CELL_CARPET: Byte = 5

        /**
         * Some firmware builds prepend a 6-byte + timestamp + packageId header before grid bytes
         * inside `MapDataInfo.mapData`, whereas cloud snapshots strip it. Detect cleanly.
         */
        internal fun stripGridHeaderIfPresent(data: ByteArray, width: Int, height: Int): ByteArray {
            val fullRes = width * height
            val packed = ((width + 1) / 2) * ((height + 1) / 2)
            if (data.size == fullRes || data.size == packed) return data
            if (data.size > fullRes) {
                // Check if skipping the 3irobotix header yields exact grid size
                if (data.size >= 8) {
                    val tsLen = (data[4].toInt() and 0xFF) or ((data[5].toInt() and 0xFF) shl 8)
                    val pkgLenPos = 6 + tsLen
                    if (tsLen in 0..64 && pkgLenPos + 2 <= data.size) {
                        val pkgLen = (data[pkgLenPos].toInt() and 0xFF) or
                            ((data[pkgLenPos + 1].toInt() and 0xFF) shl 8)
                        val start = pkgLenPos + 2 + pkgLen
                        if (pkgLen in 0..64 && start < data.size) {
                            val rem = data.size - start
                            if (rem == fullRes || rem == packed) {
                                return data.copyOfRange(start, data.size)
                            }
                        }
                    }
                }
                // Fallback: tail of exact fullRes size if larger
                return data.copyOfRange(data.size - fullRes, data.size)
            }
            return data
        }
    }
}

data class DecodedMapGrid(
    val width: Int,
    val height: Int,
    val minCol: Int,
    val minRow: Int,
    val cropW: Int,
    val cropH: Int,
    val roomIds: IntArray,
    val cellTypes: ByteArray,
    val head: MapHead,
) {
    /** Converts world metres (wx, wy) to normalized cropped grid coordinates [0..cropW, 0..cropH] with Y flipped (top=0). */
    fun worldToCrop(wx: Float, wy: Float): Pair<Float, Float> {
        val res = if (head.resolution > 0f) head.resolution else 0.05f
        val col = (wx - head.minX) / res
        val row = (wy - head.minY) / res
        val cx = col - minCol
        val cy = (cropH - 1) - (row - minRow)
        return cx to cy
    }

    /** Converts cropped grid coordinates (Y flipped, top=0) back to world metres (wx, wy). */
    fun cropToWorld(cx: Float, cy: Float): MapPoint {
        val res = if (head.resolution > 0f) head.resolution else 0.05f
        val col = cx + minCol
        val row = (cropH - 1 - cy) + minRow
        return MapPoint(
            x = head.minX + col * res,
            y = head.minY + row * res,
        )
    }

    /** Returns the roomId at cropped coordinate (cx, cy), or null if outside rooms. */
    fun roomIdAtCrop(cx: Float, cy: Float): Int? {
        val col = (cx + minCol).toInt()
        val row = ((cropH - 1) - cy + minRow).toInt()
        if (col !in 0 until width || row !in 0 until height) return null
        val rid = roomIds[row * width + col]
        return if (rid > 0) rid else null
    }
}
