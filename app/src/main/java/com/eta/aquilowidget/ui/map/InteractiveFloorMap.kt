package com.eta.aquilowidget.ui.map

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eta.aquilowidget.cloud.DecodedMapGrid
import com.eta.aquilowidget.cloud.MapPathPoint
import com.eta.aquilowidget.cloud.MapPoint
import com.eta.aquilowidget.cloud.MapPose
import com.eta.aquilowidget.cloud.MapRestrictedZone
import com.eta.aquilowidget.cloud.RobotMapSnapshot
import com.eta.aquilowidget.data.VacuumRoom
import com.eta.aquilowidget.ui.theme.HairlineStroke
import com.eta.aquilowidget.ui.theme.InkBlack
import com.eta.aquilowidget.ui.theme.PodSurface
import com.eta.aquilowidget.ui.theme.PureWhite
import com.eta.aquilowidget.ui.theme.SignalAmber
import com.eta.aquilowidget.ui.theme.SignalCyan
import com.eta.aquilowidget.ui.theme.SignalEmerald
import com.eta.aquilowidget.ui.theme.SignalRedBright
import com.eta.aquilowidget.ui.theme.TextMuted
import com.eta.aquilowidget.ui.theme.TextSecondary
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class MapToolMode {
    VIEW_AND_ROOMS,
    ZONE_CLEAN,
    SPOT_CLEAN,
    EDIT_NO_GO,
    EDIT_NO_MOP,
    EDIT_VIRTUAL_WALL,
    SPLIT_ROOM,
}

// Room palette matching Screenshot 1 (orange, blue, yellow, purple, teal, sky) tuned for dark obsidian
private val ROOM_PALETTE = listOf(
    Color(0xFFE88332), // Warm orange (Chodba)
    Color(0xFF4F9CF9), // Sky blue (Chodbička / Jídelna)
    Color(0xFFF2C94C), // Amber yellow (Koupelna)
    Color(0xFFA76BF7), // Vivid violet (Obývák)
    Color(0xFF4CC9D6), // Cyan teal (Kuchyň)
    Color(0xFF5FA8F5), // Cornflower blue
)

private val ROOM_PALETTE_DIM = listOf(
    Color(0xFF7A4820),
    Color(0xFF2B507E),
    Color(0xFF7B672A),
    Color(0xFF563A7E),
    Color(0xFF28666E),
    Color(0xFF31567E),
)

/**
 * Interactive Floor Map rendered directly from the 3irobotix Protobuf `RobotMapSnapshot` +
 * live `cur_path` updates. Supports:
 * - Pinch-to-zoom & drag-to-pan in VIEW_AND_ROOMS mode
 * - Tap room on floorplan to select/deselect for room cleaning (with sequence badge!)
 * - Drag rectangle for Area / Zone Clean (`ZONE_CLEAN`)
 * - Tap point for Spot / Point Go-to Clean (`SPOT_CLEAN`)
 * - Draw No-Go, No-Mop, Virtual Wall restrictions (`EDIT_NO_GO`, `EDIT_NO_MOP`, `EDIT_VIRTUAL_WALL`)
 * - Draw room split cut-line (`SPLIT_ROOM`)
 */
@Composable
fun InteractiveFloorMap(
    mapSnapshot: RobotMapSnapshot?,
    rooms: List<VacuumRoom>,
    selectedRoomIds: List<Int>,
    livePath: List<MapPathPoint> = emptyList(),
    liveRobotPose: MapPose? = null,
    toolMode: MapToolMode = MapToolMode.VIEW_AND_ROOMS,
    zoneRectWorld: List<Float>? = null,
    spotPointWorld: MapPoint? = null,
    editableZones: List<MapRestrictedZone>? = null,
    selectedZoneId: Int? = null,
    splitLineWorld: List<Float>? = null,
    isLoading: Boolean = false,
    onRoomTap: (Int) -> Unit = {},
    onZoneRectChanged: (List<Float>) -> Unit = {},
    onSpotPointSelected: (MapPoint) -> Unit = {},
    onAddRestrictedZone: (MapRestrictedZone) -> Unit = {},
    onSelectRestrictedZone: (Int?) -> Unit = {},
    onSplitLineDrawn: (roomId: Int, splitPoints: List<Float>) -> Unit = { _, _ -> },
    onRequestLoadMap: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (mapSnapshot == null) {
        EmptyMapPlaceholder(
            rooms = rooms,
            isLoading = isLoading,
            onRequestLoadMap = onRequestLoadMap,
            modifier = modifier,
        )
        return
    }

    val decoded = remember(mapSnapshot) { mapSnapshot.decodeGrid() }
    val roomColorIndexMap = remember(mapSnapshot.rooms, rooms) {
        val map = mutableMapOf<Int, Int>()
        mapSnapshot.rooms.forEachIndexed { idx, r ->
            map[r.roomId] = (r.colorId - 1).coerceAtLeast(0).let { if (it < ROOM_PALETTE.size) it else idx % ROOM_PALETTE.size }
        }
        rooms.forEachIndexed { idx, r ->
            map.putIfAbsent(r.id, idx % ROOM_PALETTE.size)
        }
        map
    }

    // Precompute room label positions (use proto label if nonzero, else centroid of room cells)
    val roomLabelCenters = remember(decoded, mapSnapshot.rooms, rooms) {
        computeRoomLabelCenters(decoded, mapSnapshot, rooms)
    }

    val mapBitmap = remember(decoded, selectedRoomIds, roomColorIndexMap) {
        buildMapBitmap(decoded, selectedRoomIds.toSet(), roomColorIndexMap).asImageBitmap()
    }

    var zoom by remember(mapSnapshot.head) { mutableFloatStateOf(1f) }
    var panOffset by remember(mapSnapshot.head) { mutableStateOf(Offset.Zero) }

    // Active drag drawing points in screen coordinates
    var dragStartScreen by remember(toolMode) { mutableStateOf<Offset?>(null) }
    var dragEndScreen by remember(toolMode) { mutableStateOf<Offset?>(null) }

    var canvasSize by remember { mutableStateOf(Size.Zero) }

    fun screenToCrop(pt: Offset): Pair<Float, Float>? {
        if (canvasSize.width <= 0f || canvasSize.height <= 0f) return null
        val (baseScale, originX, originY) = computeFitTransform(
            canvasSize.width,
            canvasSize.height,
            decoded.cropW,
            decoded.cropH,
            zoom,
            panOffset,
        )
        val cx = (pt.x - originX) / baseScale
        val cy = (pt.y - originY) / baseScale
        return cx to cy
    }

    fun cropToScreen(cx: Float, cy: Float, width: Float, height: Float): Offset {
        val (baseScale, originX, originY) = computeFitTransform(
            width,
            height,
            decoded.cropW,
            decoded.cropH,
            zoom,
            panOffset,
        )
        return Offset(originX + cx * baseScale, originY + cy * baseScale)
    }

    val zonesToDraw = editableZones ?: mapSnapshot.restrictedZones
    val robotPose = liveRobotPose ?: mapSnapshot.robot
    val labelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.WHITE
            textSize = 30f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            setShadowLayer(6f, 0f, 1f, android.graphics.Color.argb(210, 0, 0, 0))
        }
    }
    val badgePaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.BLACK
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF0C0C10))
            .border(1.dp, HairlineStroke, RoundedCornerShape(22.dp)),
    ) {
        val gestureModifier = when (toolMode) {
            MapToolMode.VIEW_AND_ROOMS -> Modifier
                .pointerInput(decoded, zoom, panOffset) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(0.85f, 4.5f)
                        panOffset = Offset(
                            (panOffset.x + pan.x).coerceIn(-600f, 600f),
                            (panOffset.y + pan.y).coerceIn(-600f, 600f),
                        )
                    }
                }
                .pointerInput(decoded, zoom, panOffset, selectedRoomIds) {
                    detectTapGestures(
                        onTap = { pos ->
                            val crop = screenToCrop(pos) ?: return@detectTapGestures
                            val rid = decoded.roomIdAtCrop(crop.first, crop.second)
                            if (rid != null) {
                                onRoomTap(rid)
                            }
                        },
                        onDoubleTap = {
                            zoom = 1f
                            panOffset = Offset.Zero
                        },
                    )
                }

            MapToolMode.SPOT_CLEAN -> Modifier
                .pointerInput(decoded, zoom, panOffset) {
                    detectTapGestures { pos ->
                        val crop = screenToCrop(pos) ?: return@detectTapGestures
                        val world = decoded.cropToWorld(crop.first, crop.second)
                        onSpotPointSelected(world)
                    }
                }

            MapToolMode.ZONE_CLEAN,
            MapToolMode.EDIT_NO_GO,
            MapToolMode.EDIT_NO_MOP,
            MapToolMode.EDIT_VIRTUAL_WALL,
            MapToolMode.SPLIT_ROOM,
            -> Modifier
                .pointerInput(toolMode, decoded, zoom, panOffset, zonesToDraw) {
                    detectTapGestures { pos ->
                        if (toolMode == MapToolMode.EDIT_NO_GO ||
                            toolMode == MapToolMode.EDIT_NO_MOP ||
                            toolMode == MapToolMode.EDIT_VIRTUAL_WALL
                        ) {
                            val crop = screenToCrop(pos) ?: return@detectTapGestures
                            val world = decoded.cropToWorld(crop.first, crop.second)
                            val hit = findZoneNear(zonesToDraw, world)
                            onSelectRestrictedZone(hit?.id)
                        }
                    }
                }
                .pointerInput(toolMode, decoded, zoom, panOffset, zonesToDraw) {
                    detectDragGestures(
                        onDragStart = { start ->
                            dragStartScreen = start
                            dragEndScreen = start
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            dragEndScreen = change.position
                        },
                        onDragEnd = {
                            val s = dragStartScreen
                            val e = dragEndScreen
                            dragStartScreen = null
                            dragEndScreen = null
                            if (s != null && e != null && (e - s).getDistance() > 14f) {
                                val c1 = screenToCrop(s) ?: return@detectDragGestures
                                val c2 = screenToCrop(e) ?: return@detectDragGestures
                                val w1 = decoded.cropToWorld(c1.first, c1.second)
                                val w2 = decoded.cropToWorld(c2.first, c2.second)
                                when (toolMode) {
                                    MapToolMode.ZONE_CLEAN -> {
                                        val minX = min(w1.x, w2.x)
                                        val maxX = max(w1.x, w2.x)
                                        val minY = min(w1.y, w2.y)
                                        val maxY = max(w1.y, w2.y)
                                        onZoneRectChanged(
                                            listOf(minX, minY, maxX, minY, maxX, maxY, minX, maxY)
                                        )
                                    }
                                    MapToolMode.EDIT_NO_GO, MapToolMode.EDIT_NO_MOP -> {
                                        val type = if (toolMode == MapToolMode.EDIT_NO_MOP) {
                                            MapRestrictedZone.TYPE_NO_MOP
                                        } else {
                                            MapRestrictedZone.TYPE_NO_GO
                                        }
                                        val minX = min(w1.x, w2.x)
                                        val maxX = max(w1.x, w2.x)
                                        val minY = min(w1.y, w2.y)
                                        val maxY = max(w1.y, w2.y)
                                        val nextId = (zonesToDraw.maxOfOrNull { it.id } ?: 0) + 1
                                        onAddRestrictedZone(
                                            MapRestrictedZone(
                                                id = nextId,
                                                type = type,
                                                points = listOf(
                                                    MapPoint(minX, minY),
                                                    MapPoint(maxX, minY),
                                                    MapPoint(maxX, maxY),
                                                    MapPoint(minX, maxY),
                                                ),
                                            )
                                        )
                                    }
                                    MapToolMode.EDIT_VIRTUAL_WALL -> {
                                        val nextId = (zonesToDraw.maxOfOrNull { it.id } ?: 0) + 1
                                        onAddRestrictedZone(
                                            MapRestrictedZone(
                                                id = nextId,
                                                type = MapRestrictedZone.TYPE_VIRTUAL_WALL,
                                                points = listOf(w1, w1, w2, w2),
                                            )
                                        )
                                    }
                                    MapToolMode.SPLIT_ROOM -> {
                                        val midCropX = (c1.first + c2.first) / 2f
                                        val midCropY = (c1.second + c2.second) / 2f
                                        val rid = decoded.roomIdAtCrop(midCropX, midCropY)
                                            ?: decoded.roomIdAtCrop(c1.first, c1.second)
                                            ?: decoded.roomIdAtCrop(c2.first, c2.second)
                                        if (rid != null) {
                                            onSplitLineDrawn(rid, listOf(w1.x, w1.y, w2.x, w2.y))
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        },
                        onDragCancel = {
                            dragStartScreen = null
                            dragEndScreen = null
                        },
                    )
                }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier),
        ) {
            canvasSize = size
            val (baseScale, originX, originY) = computeFitTransform(
                size.width,
                size.height,
                decoded.cropW,
                decoded.cropH,
                zoom,
                panOffset,
            )

            // 1. Subtle architectural dot-grid background (Nothing OS signature)
            drawSubtleDotGrid()

            // 2. Floorplan bitmap (rooms + walls + carpets)
            val dstW = (decoded.cropW * baseScale).toInt().coerceAtLeast(1)
            val dstH = (decoded.cropH * baseScale).toInt().coerceAtLeast(1)
            drawImage(
                image = mapBitmap,
                dstOffset = IntOffset(originX.toInt(), originY.toInt()),
                dstSize = IntSize(dstW, dstH),
            )

            fun w2s(wx: Float, wy: Float): Offset {
                val (cx, cy) = decoded.worldToCrop(wx, wy)
                return Offset(originX + cx * baseScale, originY + cy * baseScale)
            }

            // 3. Furniture carpet quads
            for (carpet in mapSnapshot.carpets) {
                if (carpet.points.size >= 3) {
                    val p = Path().apply {
                        val first = w2s(carpet.points[0].x, carpet.points[0].y)
                        moveTo(first.x, first.y)
                        carpet.points.drop(1).forEach { pt ->
                            val o = w2s(pt.x, pt.y)
                            lineTo(o.x, o.y)
                        }
                        close()
                    }
                    drawPath(p, color = Color(0x44C89050))
                    drawPath(p, color = Color(0xAAC89050), style = Stroke(width = 2f))
                }
            }

            // 4. Historical cleaning path
            if (mapSnapshot.historyPath.size >= 2) {
                val path = Path()
                var started = false
                for (pt in mapSnapshot.historyPath) {
                    val o = w2s(pt.x, pt.y)
                    if (!started) {
                        path.moveTo(o.x, o.y)
                        started = true
                    } else {
                        path.lineTo(o.x, o.y)
                    }
                }
                drawPath(path, color = Color(0x99FFFFFF), style = Stroke(width = 2.5f))
            }

            // 5. Live MQTT cur_path trail (glowing amber/white)
            if (livePath.size >= 2) {
                val path = Path()
                var started = false
                for (pt in livePath) {
                    val o = w2s(pt.x, pt.y)
                    if (!started) {
                        path.moveTo(o.x, o.y)
                        started = true
                    } else {
                        path.lineTo(o.x, o.y)
                    }
                }
                drawPath(path, color = SignalAmber, style = Stroke(width = 4f))
            }

            // 6. Restricted zones (No-go red, Virtual wall red line, No-mop blue)
            for (zone in zonesToDraw) {
                val isSelected = selectedZoneId != null && zone.id == selectedZoneId
                val pts = zone.points.map { w2s(it.x, it.y) }
                if (zone.type == MapRestrictedZone.TYPE_VIRTUAL_WALL) {
                    if (pts.size >= 2) {
                        val a = pts.first()
                        val b = pts.last()
                        drawLine(
                            color = if (isSelected) PureWhite else SignalRedBright,
                            start = a,
                            end = b,
                            strokeWidth = if (isSelected) 7f else 5f,
                        )
                        drawCircle(SignalRedBright, radius = 6f, center = a)
                        drawCircle(SignalRedBright, radius = 6f, center = b)
                    }
                } else {
                    val polyPts = if (pts.size == 2) {
                        listOf(pts[0], Offset(pts[1].x, pts[0].y), pts[1], Offset(pts[0].x, pts[1].y))
                    } else {
                        pts
                    }
                    if (polyPts.size >= 3) {
                        val path = Path().apply {
                            moveTo(polyPts[0].x, polyPts[0].y)
                            polyPts.drop(1).forEach { lineTo(it.x, it.y) }
                            close()
                        }
                        val fill = if (zone.type == MapRestrictedZone.TYPE_NO_MOP) {
                            Color(0x4538BDF8)
                        } else {
                            Color(0x4AD71921)
                        }
                        val stroke = when {
                            isSelected -> PureWhite
                            zone.type == MapRestrictedZone.TYPE_NO_MOP -> SignalCyan
                            else -> SignalRedBright
                        }
                        drawPath(path, color = fill)
                        drawPath(path, color = stroke, style = Stroke(width = if (isSelected) 5f else 3f))
                    }
                }
            }

            // 7. Active zone clean rectangle
            if (zoneRectWorld != null && zoneRectWorld.size >= 8) {
                val p0 = w2s(zoneRectWorld[0], zoneRectWorld[1])
                val p1 = w2s(zoneRectWorld[2], zoneRectWorld[3])
                val p2 = w2s(zoneRectWorld[4], zoneRectWorld[5])
                val p3 = w2s(zoneRectWorld[6], zoneRectWorld[7])
                val zPath = Path().apply {
                    moveTo(p0.x, p0.y)
                    lineTo(p1.x, p1.y)
                    lineTo(p2.x, p2.y)
                    lineTo(p3.x, p3.y)
                    close()
                }
                drawPath(zPath, color = Color(0x33FFFFFF))
                drawPath(
                    zPath,
                    color = PureWhite,
                    style = Stroke(
                        width = 4f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f), 0f),
                    ),
                )
            }

            // 8. Active Spot / Point clean pin
            if (spotPointWorld != null) {
                val c = w2s(spotPointWorld.x, spotPointWorld.y)
                drawCircle(Color(0x38FF3B30), radius = 34f, center = c)
                drawCircle(SignalRedBright, radius = 12f, center = c)
                drawCircle(PureWhite, radius = 5f, center = c)
            }

            // 9. Active room split cut-line
            if (splitLineWorld != null && splitLineWorld.size >= 4) {
                val a = w2s(splitLineWorld[0], splitLineWorld[1])
                val b = w2s(splitLineWorld[2], splitLineWorld[3])
                drawLine(
                    color = SignalAmber,
                    start = a,
                    end = b,
                    strokeWidth = 5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                )
                drawCircle(SignalAmber, radius = 8f, center = a)
                drawCircle(SignalAmber, radius = 8f, center = b)
            }

            // 10. Live drag preview overlay
            val ds = dragStartScreen
            val de = dragEndScreen
            if (ds != null && de != null) {
                if (toolMode == MapToolMode.EDIT_VIRTUAL_WALL || toolMode == MapToolMode.SPLIT_ROOM) {
                    drawLine(
                        color = if (toolMode == MapToolMode.SPLIT_ROOM) SignalAmber else SignalRedBright,
                        start = ds,
                        end = de,
                        strokeWidth = 5f,
                    )
                } else {
                    val left = min(ds.x, de.x)
                    val top = min(ds.y, de.y)
                    val rectSize = Size(kotlin.math.abs(de.x - ds.x), kotlin.math.abs(de.y - ds.y))
                    val strokeColor = when (toolMode) {
                        MapToolMode.EDIT_NO_GO -> SignalRedBright
                        MapToolMode.EDIT_NO_MOP -> SignalCyan
                        else -> PureWhite
                    }
                    drawRect(strokeColor.copy(alpha = 0.2f), topLeft = Offset(left, top), size = rectSize)
                    drawRect(strokeColor, topLeft = Offset(left, top), size = rectSize, style = Stroke(width = 3.5f))
                }
            }

            // 11. Charging dock icon
            mapSnapshot.charger?.let { ch ->
                val c = w2s(ch.x, ch.y)
                drawCircle(Color(0xFF0A0A0C), radius = 14f, center = c)
                drawCircle(SignalEmerald, radius = 11f, center = c)
                drawCircle(PureWhite, radius = 4f, center = c)
            }

            // 12. Live robot disc + heading indicator
            robotPose?.let { rb ->
                val c = w2s(rb.x, rb.y)
                drawCircle(Color(0x44FFFFFF), radius = 20f, center = c)
                drawCircle(PureWhite, radius = 13f, center = c)
                drawCircle(InkBlack, radius = 10f, center = c)
                val hx = c.x + cos(rb.phi) * 14f
                val hy = c.y - sin(rb.phi) * 14f
                drawLine(SignalRedBright, start = c, end = Offset(hx, hy), strokeWidth = 4f)
                drawCircle(SignalRedBright, radius = 3.5f, center = c)
            }

            // 13. Room name labels + selection order badge
            for ((roomId, labelInfo) in roomLabelCenters) {
                val screenPos = cropToScreen(labelInfo.cropX, labelInfo.cropY, size.width, size.height)
                val orderIdx = selectedRoomIds.indexOf(roomId)
                if (orderIdx >= 0) {
                    val badgeCenter = Offset(screenPos.x, screenPos.y - 28f)
                    drawCircle(PureWhite, radius = 14f, center = badgeCenter)
                    drawContext.canvas.nativeCanvas.drawText(
                        "${orderIdx + 1}",
                        badgeCenter.x,
                        badgeCenter.y + 8f,
                        badgePaint,
                    )
                }
                drawContext.canvas.nativeCanvas.drawText(
                    labelInfo.name,
                    screenPos.x,
                    screenPos.y + 8f,
                    labelPaint,
                )
            }
        }

        // Top-left active tool hint chip
        if (toolMode != MapToolMode.VIEW_AND_ROOMS) {
            val hint = when (toolMode) {
                MapToolMode.ZONE_CLEAN -> "DRAG RECTANGLE TO CLEAN ZONE"
                MapToolMode.SPOT_CLEAN -> "TAP FLOOR TO SEND ROBOT TO SPOT"
                MapToolMode.EDIT_NO_GO -> "DRAG TO ADD NO-GO ZONE · TAP TO SELECT"
                MapToolMode.EDIT_NO_MOP -> "DRAG TO ADD NO-MOP ZONE · TAP TO SELECT"
                MapToolMode.EDIT_VIRTUAL_WALL -> "DRAG LINE TO ADD VIRTUAL WALL"
                MapToolMode.SPLIT_ROOM -> "DRAG CUT LINE ACROSS A ROOM"
                else -> ""
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xCC0A0A0C))
                    .border(1.dp, SignalRedBright, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = hint,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = PureWhite,
                )
            }
        }

        // Reset zoom button when zoomed/panned
        if (zoom != 1f || panOffset != Offset.Zero) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xCC16161B))
                    .border(1.dp, HairlineStroke, RoundedCornerShape(10.dp))
                    .pointerInput(Unit) {
                        detectTapGestures {
                            zoom = 1f
                            panOffset = Offset.Zero
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.CenterFocusStrong,
                    contentDescription = "Reset map view",
                    tint = PureWhite,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyMapPlaceholder(
    rooms: List<VacuumRoom>,
    isLoading: Boolean,
    onRequestLoadMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF0C0C10))
            .border(1.dp, HairlineStroke, RoundedCornerShape(22.dp))
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Map,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(34.dp),
            )
            Text(
                text = if (isLoading) "LOADING FLOOR MAP..." else "FLOOR MAP READY TO SYNC",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 1.sp,
                color = PureWhite,
            )
            Text(
                text = if (rooms.isNotEmpty()) {
                    "${rooms.size} mapped rooms cached · Download LiDAR map to tap rooms, draw zones & edit walls."
                } else {
                    "Sync from 3irobotix cloud to view rooms, live path, robot pose & restricted areas."
                },
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = TextMuted,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                enabled = !isLoading,
                onClick = onRequestLoadMap,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PureWhite,
                    contentColor = InkBlack,
                ),
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isLoading) "SYNCING..." else "LOAD FLOOR MAP",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

private data class RoomLabelCenter(
    val name: String,
    val cropX: Float,
    val cropY: Float,
)

private fun computeRoomLabelCenters(
    decoded: DecodedMapGrid,
    snapshot: RobotMapSnapshot,
    rooms: List<VacuumRoom>,
): Map<Int, RoomLabelCenter> {
    val nameById = mutableMapOf<Int, String>()
    snapshot.rooms.forEach { if (it.name.isNotBlank()) nameById[it.roomId] = it.name }
    rooms.forEach { if (it.name.isNotBlank()) nameById[it.id] = it.name }

    val sumX = mutableMapOf<Int, Long>()
    val sumY = mutableMapOf<Int, Long>()
    val count = mutableMapOf<Int, Int>()

    for (r in decoded.minRow until (decoded.minRow + decoded.cropH)) {
        val rowOff = r * decoded.width
        for (c in decoded.minCol until (decoded.minCol + decoded.cropW)) {
            val rid = decoded.roomIds[rowOff + c]
            if (rid > 0) {
                val cx = c - decoded.minCol
                val cy = (decoded.cropH - 1) - (r - decoded.minRow)
                sumX[rid] = (sumX[rid] ?: 0L) + cx
                sumY[rid] = (sumY[rid] ?: 0L) + cy
                count[rid] = (count[rid] ?: 0) + 1
            }
        }
    }

    val out = mutableMapOf<Int, RoomLabelCenter>()
    for ((rid, cnt) in count) {
        if (cnt < 8) continue
        val label = nameById[rid] ?: "Room $rid"
        val protoRoom = snapshot.rooms.firstOrNull { it.roomId == rid }
        val (lx, ly) = if (protoRoom != null && (protoRoom.labelX != 0f || protoRoom.labelY != 0f)) {
            decoded.worldToCrop(protoRoom.labelX, protoRoom.labelY)
        } else {
            (sumX[rid]!!.toFloat() / cnt) to (sumY[rid]!!.toFloat() / cnt)
        }
        out[rid] = RoomLabelCenter(label, lx, ly)
    }
    return out
}

private fun buildMapBitmap(
    decoded: DecodedMapGrid,
    selectedRooms: Set<Int>,
    colorIndexMap: Map<Int, Int>,
): Bitmap {
    val w = decoded.cropW
    val h = decoded.cropH
    val pixels = IntArray(w * h)
    val hasSelection = selectedRooms.isNotEmpty()

    val wallArgb = Color(0xFF424652).toArgb()
    val cleanedOutsideArgb = Color(0xFF28303B).toArgb()
    val carpetTintArgb = Color(0x35FFFFFF).toArgb()

    for (cy in 0 until h) {
        val gridRow = decoded.minRow + (h - 1 - cy)
        val gridRowOff = gridRow * decoded.width
        val outRowOff = cy * w
        for (cx in 0 until w) {
            val gridCol = decoded.minCol + cx
            val idx = gridRowOff + gridCol
            val cell = decoded.cellTypes[idx]
            val rid = decoded.roomIds[idx]

            pixels[outRowOff + cx] = when {
                cell == RobotMapSnapshot.CELL_WALL -> wallArgb
                rid > 0 -> {
                    val palIdx = colorIndexMap[rid] ?: (rid % ROOM_PALETTE.size)
                    val base = if (!hasSelection || rid in selectedRooms) {
                        ROOM_PALETTE[palIdx % ROOM_PALETTE.size]
                    } else {
                        ROOM_PALETTE_DIM[palIdx % ROOM_PALETTE_DIM.size]
                    }
                    if (cell == RobotMapSnapshot.CELL_CARPET && ((cx + cy) % 2 == 0)) {
                        blendColors(base.toArgb(), carpetTintArgb)
                    } else {
                        base.toArgb()
                    }
                }
                cell == RobotMapSnapshot.CELL_CLEANED_OUTSIDE || cell == RobotMapSnapshot.CELL_CARPET -> cleanedOutsideArgb
                else -> 0x00000000
            }
        }
    }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
}

private fun blendColors(dst: Int, src: Int): Int {
    val a = (src ushr 24) and 0xFF
    val inv = 255 - a
    val r = (((src ushr 16) and 0xFF) * a + ((dst ushr 16) and 0xFF) * inv) / 255
    val g = (((src ushr 8) and 0xFF) * a + ((dst ushr 8) and 0xFF) * inv) / 255
    val b = ((src and 0xFF) * a + (dst and 0xFF) * inv) / 255
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

private fun computeFitTransform(
    canvasW: Float,
    canvasH: Float,
    cropW: Int,
    cropH: Int,
    zoom: Float,
    pan: Offset,
): Triple<Float, Float, Float> {
    val pad = 16f
    val availW = (canvasW - pad * 2f).coerceAtLeast(1f)
    val availH = (canvasH - pad * 2f).coerceAtLeast(1f)
    val fitScale = min(availW / cropW.toFloat(), availH / cropH.toFloat()) * zoom
    val contentW = cropW * fitScale
    val contentH = cropH * fitScale
    val ox = (canvasW - contentW) / 2f + pan.x
    val oy = (canvasH - contentH) / 2f + pan.y
    return Triple(fitScale, ox, oy)
}

private fun DrawScope.drawSubtleDotGrid() {
    val spacing = 26f
    val dotColor = Color(0x14FFFFFF)
    var y = spacing
    while (y < size.height) {
        var x = spacing
        while (x < size.width) {
            drawCircle(dotColor, radius = 1.2f, center = Offset(x, y))
            x += spacing
        }
        y += spacing
    }
}

private fun findZoneNear(zones: List<MapRestrictedZone>, world: MapPoint): MapRestrictedZone? {
    for (z in zones.reversed()) {
        val xs = z.points.map { it.x }
        val ys = z.points.map { it.y }
        if (xs.isEmpty() || ys.isEmpty()) continue
        val pad = 0.25f
        if (world.x in (xs.min() - pad)..(xs.max() + pad) &&
            world.y in (ys.min() - pad)..(ys.max() + pad)
        ) {
            return z
        }
    }
    return null
}
