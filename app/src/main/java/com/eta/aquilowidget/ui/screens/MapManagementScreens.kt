package com.eta.aquilowidget.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eta.aquilowidget.cloud.MapRestrictedZone
import com.eta.aquilowidget.cloud.RobotMapSnapshot
import com.eta.aquilowidget.data.SavedMapInfo
import com.eta.aquilowidget.data.VacuumRoom
import com.eta.aquilowidget.ui.map.InteractiveFloorMap
import com.eta.aquilowidget.ui.map.MapToolMode
import com.eta.aquilowidget.ui.theme.CardSurface
import com.eta.aquilowidget.ui.theme.CircleGlassIconButton
import com.eta.aquilowidget.ui.theme.HairlineStroke
import com.eta.aquilowidget.ui.theme.HairlineSubtle
import com.eta.aquilowidget.ui.theme.InkBlack
import com.eta.aquilowidget.ui.theme.NothingChip
import com.eta.aquilowidget.ui.theme.NothingGlassCard
import com.eta.aquilowidget.ui.theme.NothingScreenTopBar
import com.eta.aquilowidget.ui.theme.NothingSegmentButton
import com.eta.aquilowidget.ui.theme.ObsidianBg
import com.eta.aquilowidget.ui.theme.PodSurface
import com.eta.aquilowidget.ui.theme.PureWhite
import com.eta.aquilowidget.ui.theme.SectionMiniLabel
import com.eta.aquilowidget.ui.theme.SignalCyan
import com.eta.aquilowidget.ui.theme.SignalEmerald
import com.eta.aquilowidget.ui.theme.SignalRed
import com.eta.aquilowidget.ui.theme.SignalRedBright
import com.eta.aquilowidget.ui.theme.TextMuted
import com.eta.aquilowidget.ui.theme.TextSecondary
import com.eta.aquilowidget.ui.theme.nothingTextFieldColors

// === 1. MAP LIST (Multi-floor map management) ===
@Composable
fun MapListScreen(
    currentMapId: Long,
    maps: List<SavedMapInfo>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onRefreshMaps: () -> Unit,
    onSwitchMap: (Long) -> Unit,
    onRenameMap: (Long, String) -> Unit,
    onDeleteMap: (Long) -> Unit,
    onCreateMap: () -> Unit,
    onResetCurrentMap: () -> Unit,
) {
    var renamingMap by remember { mutableStateOf<SavedMapInfo?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }

    val displayMaps = if (maps.isNotEmpty()) {
        maps
    } else if (currentMapId > 0L) {
        listOf(SavedMapInfo(id = currentMapId, name = "Active Floor Map", isCurrent = true))
    } else {
        emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        NothingScreenTopBar(
            title = "Map List",
            subtitle = "MULTI-FLOOR MAPS",
            onBack = onBack,
            actions = {
                CircleGlassIconButton(enabled = !isBusy, onClick = onRefreshMaps) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PureWhite, modifier = Modifier.size(17.dp))
                }
            },
        )

        NothingGlassCard {
            SectionMiniLabel("STORED MAPS")
            Spacer(modifier = Modifier.height(8.dp))
            if (displayMaps.isEmpty()) {
                Text(
                    text = "No stored maps found. Tap CREATE NEW MAP to scan your floor.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = TextSecondary,
                )
            } else {
                displayMaps.forEachIndexed { idx, m ->
                    if (idx > 0) HorizontalDivider(color = HairlineSubtle)
                    val isActive = m.isCurrent || m.id == currentMapId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = m.name,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = PureWhite,
                                )
                                if (isActive) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0x2834C759))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text("ACTIVE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = SignalEmerald)
                                    }
                                }
                            }
                            Text(
                                text = "MAP ID ${m.id}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                color = TextMuted,
                            )
                        }

                        if (!isActive) {
                            TextButton(enabled = !isBusy, onClick = { onSwitchMap(m.id) }) {
                                Text("USE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = PureWhite)
                            }
                        }
                        IconButton(
                            enabled = !isBusy,
                            onClick = {
                                renamingMap = m
                                renameText = m.name
                            },
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename", tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                        if (!isActive) {
                            IconButton(enabled = !isBusy, onClick = { onDeleteMap(m.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = SignalRedBright, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                enabled = !isBusy,
                onClick = onCreateMap,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                modifier = Modifier
                    .weight(1.3f)
                    .height(48.dp),
            ) {
                Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("CREATE MAP", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            OutlinedButton(
                enabled = !isBusy,
                onClick = { showResetConfirm = true },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0x66FF3B30)),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0x18D71921), contentColor = SignalRedBright),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                Text("RESET MAP", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }
    }

    renamingMap?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingMap = null },
            containerColor = CardSurface,
            title = { Text("RENAME MAP", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PureWhite) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("MAP NAME", fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                    singleLine = true,
                    colors = nothingTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                )
            },
            confirmButton = {
                Button(
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        onRenameMap(target.id, renameText.trim())
                        renamingMap = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                ) { Text("SAVE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { renamingMap = null }) { Text("CANCEL", fontFamily = FontFamily.Monospace, color = TextSecondary) }
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = CardSurface,
            title = { Text("RESET ACTIVE MAP?", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = SignalRedBright) },
            text = {
                Text(
                    "This clears the current floor map and rooms so the robot can map from scratch.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetCurrentMap()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalRed, contentColor = PureWhite),
                ) { Text("RESET", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("CANCEL", fontFamily = FontFamily.Monospace, color = TextSecondary) }
            },
        )
    }
}

// === 2. EDIT AREA (Rename / Merge / Split Rooms) ===
@Composable
fun EditAreaScreen(
    mapId: Long,
    mapSnapshot: RobotMapSnapshot?,
    rooms: List<VacuumRoom>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onLoadMap: () -> Unit,
    onRenameRoom: (roomId: Int, newName: String) -> Unit,
    onMergeRooms: (roomIds: List<Int>) -> Unit,
    onSplitRoom: (roomId: Int, splitLine: List<Float>) -> Unit,
) {
    var mode by remember { mutableStateOf("RENAME") } // RENAME | MERGE | SPLIT
    var mergeSelection by remember { mutableStateOf<List<Int>>(emptyList()) }
    var renamingRoom by remember { mutableStateOf<VacuumRoom?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var pendingSplit by remember { mutableStateOf<Pair<Int, List<Float>>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NothingScreenTopBar(
            title = "Edit Area",
            subtitle = "RENAME · MERGE · SPLIT",
            onBack = onBack,
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NothingSegmentButton(
                label = "RENAME",
                selected = mode == "RENAME",
                onClick = { mode = "RENAME"; pendingSplit = null },
                modifier = Modifier.weight(1f),
            )
            NothingSegmentButton(
                label = "MERGE",
                selected = mode == "MERGE",
                onClick = { mode = "MERGE"; pendingSplit = null },
                modifier = Modifier.weight(1f),
            )
            NothingSegmentButton(
                label = "SPLIT",
                selected = mode == "SPLIT",
                onClick = { mode = "SPLIT"; mergeSelection = emptyList() },
                modifier = Modifier.weight(1f),
            )
        }

        Box(modifier = Modifier.fillMaxWidth().height(290.dp)) {
            InteractiveFloorMap(
                mapSnapshot = mapSnapshot,
                rooms = rooms,
                selectedRoomIds = mergeSelection,
                toolMode = if (mode == "SPLIT") MapToolMode.SPLIT_ROOM else MapToolMode.VIEW_AND_ROOMS,
                splitLineWorld = pendingSplit?.second,
                onRoomTap = { rid ->
                    val room = rooms.firstOrNull { it.id == rid }
                    when (mode) {
                        "RENAME" -> if (room != null) {
                            renamingRoom = room
                            renameInput = room.name
                        }
                        "MERGE" -> {
                            mergeSelection = when {
                                rid in mergeSelection -> mergeSelection - rid
                                mergeSelection.size >= 2 -> listOf(mergeSelection.last(), rid)
                                else -> mergeSelection + rid
                            }
                        }
                    }
                },
                onSplitLineDrawn = { rid, line -> pendingSplit = rid to line },
                onRequestLoadMap = onLoadMap,
                modifier = Modifier.fillMaxSize(),
            )
        }

        when (mode) {
            "RENAME" -> {
                NothingGlassCard {
                    SectionMiniLabel("TAP ANY ROOM TO RENAME")
                    Spacer(modifier = Modifier.height(8.dp))
                    rooms.forEachIndexed { idx, room ->
                        if (idx > 0) HorizontalDivider(color = HairlineSubtle)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    renamingRoom = room
                                    renameInput = room.name
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(room.name, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PureWhite)
                            Icon(Icons.Default.Edit, contentDescription = "Rename", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            "MERGE" -> {
                NothingGlassCard {
                    SectionMiniLabel("SELECT 2 ADJACENT ROOMS TO MERGE")
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        rooms.forEach { room ->
                            val sel = room.id in mergeSelection
                            NothingChip(
                                label = if (sel) "✓ ${room.name.uppercase()}" else room.name.uppercase(),
                                selected = sel,
                                onClick = {
                                    mergeSelection = when {
                                        sel -> mergeSelection - room.id
                                        mergeSelection.size >= 2 -> listOf(mergeSelection.last(), room.id)
                                        else -> mergeSelection + room.id
                                    }
                                },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        enabled = !isBusy && mergeSelection.size == 2,
                        onClick = {
                            onMergeRooms(mergeSelection)
                            mergeSelection = emptyList()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.CallMerge, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("MERGE 2 ROOMS", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
            "SPLIT" -> {
                NothingGlassCard {
                    SectionMiniLabel("SPLIT ROOM ALONG REAL WALLS")
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Drag a straight cut line across a room between two outer walls on the map above.",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val split = pendingSplit
                    if (split != null) {
                        val rName = rooms.firstOrNull { it.id == split.first }?.name ?: "Room #${split.first}"
                        Text("Cut line ready for: $rName", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = PureWhite)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { pendingSplit = null },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, HairlineStroke),
                                modifier = Modifier.weight(1f),
                            ) { Text("CLEAR", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = PureWhite) }
                            Button(
                                enabled = !isBusy,
                                onClick = {
                                    onSplitRoom(split.first, split.second)
                                    pendingSplit = null
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                                modifier = Modifier.weight(1.5f),
                            ) {
                                Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("APPLY SPLIT", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    renamingRoom?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingRoom = null },
            containerColor = CardSurface,
            title = { Text("RENAME ROOM", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PureWhite) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("ROOM NAME", fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                    singleLine = true,
                    colors = nothingTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                )
            },
            confirmButton = {
                Button(
                    enabled = renameInput.isNotBlank() && mapId > 0L,
                    onClick = {
                        onRenameRoom(target.id, renameInput.trim())
                        renamingRoom = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                ) { Text("SAVE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { renamingRoom = null }) { Text("CANCEL", fontFamily = FontFamily.Monospace, color = TextSecondary) }
            },
        )
    }
}

// === 3. VIRTUAL WALLS / RESTRICTED AREAS EDITOR ===
@Composable
fun VirtualWallEditorScreen(
    mapSnapshot: RobotMapSnapshot?,
    rooms: List<VacuumRoom>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onLoadMap: () -> Unit,
    onSaveVirtualWalls: (List<MapRestrictedZone>) -> Unit,
) {
    var zones by remember(mapSnapshot?.restrictedZones) {
        mutableStateOf(mapSnapshot?.restrictedZones.orEmpty())
    }
    var selectedZoneId by remember { mutableStateOf<Int?>(null) }
    var drawTool by remember { mutableStateOf(MapToolMode.EDIT_NO_GO) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NothingScreenTopBar(
            title = "Restricted Areas",
            subtitle = "${zones.size} / 10 ZONES & WALLS",
            onBack = onBack,
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NothingSegmentButton(
                label = "NO-GO BOX",
                selected = drawTool == MapToolMode.EDIT_NO_GO,
                onClick = { drawTool = MapToolMode.EDIT_NO_GO },
                modifier = Modifier.weight(1f),
            )
            NothingSegmentButton(
                label = "NO-MOP BOX",
                selected = drawTool == MapToolMode.EDIT_NO_MOP,
                onClick = { drawTool = MapToolMode.EDIT_NO_MOP },
                modifier = Modifier.weight(1f),
            )
            NothingSegmentButton(
                label = "WALL LINE",
                selected = drawTool == MapToolMode.EDIT_VIRTUAL_WALL,
                onClick = { drawTool = MapToolMode.EDIT_VIRTUAL_WALL },
                modifier = Modifier.weight(1f),
            )
        }

        Box(modifier = Modifier.fillMaxWidth().height(340.dp)) {
            InteractiveFloorMap(
                mapSnapshot = mapSnapshot,
                rooms = rooms,
                selectedRoomIds = emptyList(),
                toolMode = drawTool,
                editableZones = zones,
                selectedZoneId = selectedZoneId,
                onAddRestrictedZone = { newZone ->
                    if (zones.size < 10) {
                        zones = zones + newZone
                        selectedZoneId = newZone.id
                    }
                },
                onSelectRestrictedZone = { selectedZoneId = it },
                onRequestLoadMap = onLoadMap,
                modifier = Modifier.fillMaxSize(),
            )
        }

        NothingGlassCard {
            SectionMiniLabel("CONFIGURED RESTRICTIONS (${zones.size}/10)")
            Spacer(modifier = Modifier.height(6.dp))
            if (zones.isEmpty()) {
                Text(
                    text = "Drag on the map above to draw red No-Go boxes, blue No-Mop boxes, or red Virtual Wall lines.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = TextMuted,
                )
            } else {
                zones.forEachIndexed { idx, z ->
                    if (idx > 0) HorizontalDivider(color = HairlineSubtle)
                    val kind = when (z.type) {
                        MapRestrictedZone.TYPE_VIRTUAL_WALL -> "VIRTUAL WALL"
                        MapRestrictedZone.TYPE_NO_MOP -> "NO-MOP ZONE"
                        else -> "NO-GO ZONE"
                    }
                    val dotColor = if (z.type == MapRestrictedZone.TYPE_NO_MOP) SignalCyan else SignalRedBright
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedZoneId = z.id }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(dotColor),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$kind #${idx + 1}",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (selectedZoneId == z.id) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp,
                            color = PureWhite,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                zones = zones.filterNot { it.id == z.id }
                                if (selectedZoneId == z.id) selectedZoneId = null
                            },
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = SignalRedBright, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                enabled = zones.isNotEmpty(),
                onClick = { zones = emptyList(); selectedZoneId = null },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineStroke),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = PodSurface, contentColor = SignalRedBright),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text("CLEAR ALL", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            Button(
                enabled = !isBusy,
                onClick = { onSaveVirtualWalls(zones) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                modifier = Modifier.weight(1.6f).height(48.dp),
            ) {
                Text("SAVE TO ROBOT", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }
    }
}
