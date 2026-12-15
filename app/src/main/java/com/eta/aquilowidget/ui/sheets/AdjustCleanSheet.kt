package com.eta.aquilowidget.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.eta.aquilowidget.data.CleanMode
import com.eta.aquilowidget.data.CleaningConfig
import com.eta.aquilowidget.data.VacuumRoom
import com.eta.aquilowidget.ui.theme.CardSurface
import com.eta.aquilowidget.ui.theme.HairlineStroke
import com.eta.aquilowidget.ui.theme.HairlineSubtle
import com.eta.aquilowidget.ui.theme.InkBlack
import com.eta.aquilowidget.ui.theme.NothingSegmentButton
import com.eta.aquilowidget.ui.theme.NothingToggleRow
import com.eta.aquilowidget.ui.theme.PodSurface
import com.eta.aquilowidget.ui.theme.PureWhite
import com.eta.aquilowidget.ui.theme.SectionMiniLabel
import com.eta.aquilowidget.ui.theme.SignalRedBright
import com.eta.aquilowidget.ui.theme.TextMuted
import com.eta.aquilowidget.ui.theme.TextSecondary

/**
 * Full Adjust Cleaning Sheet replicating Screenshots 2, 3 & 4 of the official ETA Aquilo app
 * in Nothing OS industrial monochrome style:
 * - Normal tab: Mode (Vacuum / Vac+Mop / Mop), Cleaning times (×1 / ×2), Suction (4 levels),
 *   Water flow (3 levels), Mop back to wash (6 / 8 / 10 / 12 m²).
 * - Customize tab: Per-room list with checkboxes, pass badges, summary lines, room-sequence
 *   reordering, and tap-through Per-Room Settings editor (Screenshot 2).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdjustCleanSheet(
    config: CleaningConfig,
    rooms: List<VacuumRoom>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onUpdateConfig: (CleaningConfig) -> Unit,
    onApplyNormalToRobot: (CleaningConfig) -> Unit,
    onSwitchCustomizeMode: (Boolean) -> Unit,
    onSaveRoomsPreferences: (List<VacuumRoom>) -> Unit,
    onEraseRoomPreference: (Int) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isCustomizeTab by remember(config.mode) { mutableStateOf(config.mode == CleanMode.ROOM_PREFS) }
    var editingRoom by remember { mutableStateOf<VacuumRoom?>(null) }
    var isReorderMode by remember { mutableStateOf(false) }
    var workingRooms by remember(rooms) { mutableStateOf(rooms) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardSurface,
        contentColor = PureWhite,
    ) {
        val currentRoom = editingRoom
        if (currentRoom != null) {
            PerRoomEditorContent(
                room = currentRoom,
                isBusy = isBusy,
                onBack = { editingRoom = null },
                onSave = { updatedRoom ->
                    val nextList = workingRooms.map { if (it.id == updatedRoom.id) updatedRoom else it }
                    workingRooms = nextList
                    onSaveRoomsPreferences(nextList)
                    editingRoom = null
                },
                onResetRoom = {
                    onEraseRoomPreference(currentRoom.id)
                    val resetRoom = currentRoom.copy(
                        mode = 0,
                        wind = 3,
                        water = 1,
                        repeat = 0,
                        customEnabled = false,
                        carpetAvoidance = false,
                    )
                    workingRooms = workingRooms.map { if (it.id == resetRoom.id) resetRoom else it }
                    editingRoom = null
                },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header: Normal | Customize segmented toggle + Reorder icon (Customize tab)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(PodSurface)
                            .border(1.dp, HairlineStroke, RoundedCornerShape(14.dp))
                            .padding(3.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (!isCustomizeTab) PureWhite else Color.Transparent)
                                .clickable {
                                    isCustomizeTab = false
                                    isReorderMode = false
                                    if (config.mode == CleanMode.ROOM_PREFS) {
                                        onUpdateConfig(config.copy(mode = CleanMode.VAC_ONLY))
                                    }
                                    onSwitchCustomizeMode(false)
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "NORMAL",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = if (!isCustomizeTab) InkBlack else TextSecondary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (isCustomizeTab) PureWhite else Color.Transparent)
                                .clickable {
                                    isCustomizeTab = true
                                    onUpdateConfig(config.copy(mode = CleanMode.ROOM_PREFS))
                                    onSwitchCustomizeMode(true)
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "CUSTOMIZE",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = if (isCustomizeTab) InkBlack else TextSecondary,
                            )
                        }
                    }

                    if (isCustomizeTab && workingRooms.size >= 2) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isReorderMode) PureWhite else PodSurface)
                                .border(1.dp, HairlineStroke, RoundedCornerShape(12.dp))
                                .clickable {
                                    if (isReorderMode) {
                                        onSaveRoomsPreferences(workingRooms)
                                    }
                                    isReorderMode = !isReorderMode
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isReorderMode) Icons.Default.Check else Icons.Default.SwapVert,
                                    contentDescription = "Reorder rooms",
                                    tint = if (isReorderMode) InkBlack else PureWhite,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isReorderMode) "SAVE ORDER" else "ORDER",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = if (isReorderMode) InkBlack else PureWhite,
                                )
                            }
                        }
                    }
                }

                if (!isCustomizeTab) {
                    // === NORMAL TAB (Screenshot 3) ===
                    val effectiveMode = if (config.mode == CleanMode.ROOM_PREFS) CleanMode.VAC_ONLY else config.mode
                    val isMopActive = effectiveMode == CleanMode.VAC_AND_MOP || effectiveMode == CleanMode.MOP_ONLY
                    val isVacActive = effectiveMode == CleanMode.VAC_ONLY || effectiveMode == CleanMode.VAC_AND_MOP

                    SectionMiniLabel("MODE · ${effectiveMode.label.uppercase()}")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            CleanMode.VAC_ONLY to "VACUUM",
                            CleanMode.VAC_AND_MOP to "VAC & MOP",
                            CleanMode.MOP_ONLY to "MOP ONLY",
                        ).forEach { (mode, lbl) ->
                            NothingSegmentButton(
                                label = lbl,
                                selected = effectiveMode == mode,
                                onClick = { onUpdateConfig(config.copy(mode = mode)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    SectionMiniLabel(
                        "CLEANING TIMES · ${if (config.passes >= 2) "SECONDARY CLEANUP" else "CLEAN ONCE"}"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NothingSegmentButton(
                            label = "×1 CLEAN ONCE",
                            selected = config.passes == 1,
                            onClick = { onUpdateConfig(config.copy(passes = 1)) },
                            modifier = Modifier.weight(1f),
                        )
                        NothingSegmentButton(
                            label = "×2 SECONDARY",
                            selected = config.passes == 2,
                            onClick = { onUpdateConfig(config.copy(passes = 2)) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    val suctionLabel = when (config.suctionLevel) {
                        1 -> "QUIET"
                        2 -> "STANDARD"
                        3 -> "MEDIUM"
                        else -> "TURBO"
                    }
                    SectionMiniLabel("SUCTION · ${if (isVacActive) suctionLabel else "OFF (MOP ONLY)"}")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(1 to "QUIET", 2 to "STD", 3 to "MED", 4 to "TURBO").forEach { (lvl, lbl) ->
                            NothingSegmentButton(
                                label = lbl,
                                selected = isVacActive && config.suctionLevel == lvl,
                                enabled = isVacActive,
                                onClick = { onUpdateConfig(config.copy(suctionLevel = lvl)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    val waterLabel = when (config.waterLevel) {
                        1 -> "LOW"
                        2 -> "MEDIUM"
                        else -> "HIGH"
                    }
                    SectionMiniLabel("WATER FLOW · ${if (isMopActive) waterLabel else "OFF (VAC ONLY)"}")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(1 to "LOW", 2 to "MEDIUM", 3 to "HIGH").forEach { (lvl, lbl) ->
                            NothingSegmentButton(
                                label = lbl,
                                selected = isMopActive && config.waterLevel == lvl,
                                enabled = isMopActive,
                                onClick = { onUpdateConfig(config.copy(waterLevel = lvl)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    SectionMiniLabel("MOP BACK TO WASH · ${config.mopBackToWashSqm} m²")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(6, 8, 10, 12).forEach { sqm ->
                            NothingSegmentButton(
                                label = "${sqm}m²",
                                selected = config.mopBackToWashSqm == sqm,
                                enabled = isMopActive,
                                onClick = { onUpdateConfig(config.copy(mopBackToWashSqm = sqm)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            val toApply = config.copy(mode = effectiveMode)
                            onUpdateConfig(toApply)
                            onApplyNormalToRobot(toApply)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PureWhite,
                            contentColor = InkBlack,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text(
                            text = "APPLY TO ROBOT & WIDGET",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 1.sp,
                        )
                    }
                } else {
                    // === CUSTOMIZE TAB (Screenshot 4) ===
                    Text(
                        text = if (isReorderMode) {
                            "Use arrows to set the exact room cleaning sequence, then tap SAVE ORDER."
                        } else {
                            "Enable per-room overrides with the checkbox or tap a room to configure mode, suction, water & passes."
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = TextMuted,
                    )

                    if (workingRooms.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(PodSurface)
                                .padding(18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "No rooms loaded yet. Tap SYNC MAP on the home screen first.",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = TextSecondary,
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(PodSurface)
                                .border(1.dp, HairlineSubtle, RoundedCornerShape(18.dp)),
                        ) {
                            workingRooms.forEachIndexed { idx, room ->
                                if (idx > 0) HorizontalDivider(color = HairlineSubtle)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isReorderMode) { editingRoom = room }
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (isReorderMode) {
                                        Text(
                                            text = "${idx + 1}.",
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = SignalRedBright,
                                            modifier = Modifier.width(26.dp),
                                        )
                                    } else {
                                        Checkbox(
                                            checked = room.customEnabled,
                                            onCheckedChange = { checked ->
                                                val updated = workingRooms.map {
                                                    if (it.id == room.id) it.copy(customEnabled = checked) else it
                                                }
                                                workingRooms = updated
                                                onSaveRoomsPreferences(updated)
                                            },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = PureWhite,
                                                checkmarkColor = InkBlack,
                                                uncheckedColor = TextMuted,
                                            ),
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = room.name,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = PureWhite,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0x1FFFFFFF))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = room.repeatBadge(),
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 9.sp,
                                                    color = TextSecondary,
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = room.subtitleSummary(),
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            color = TextMuted,
                                        )
                                    }

                                    if (isReorderMode) {
                                        IconButton(
                                            enabled = idx > 0,
                                            onClick = {
                                                val mutable = workingRooms.toMutableList()
                                                val tmp = mutable[idx - 1]
                                                mutable[idx - 1] = mutable[idx]
                                                mutable[idx] = tmp
                                                workingRooms = mutable
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ArrowUpward,
                                                contentDescription = "Move up",
                                                tint = if (idx > 0) PureWhite else TextMuted,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        IconButton(
                                            enabled = idx < workingRooms.lastIndex,
                                            onClick = {
                                                val mutable = workingRooms.toMutableList()
                                                val tmp = mutable[idx + 1]
                                                mutable[idx + 1] = mutable[idx]
                                                mutable[idx] = tmp
                                                workingRooms = mutable
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ArrowDownward,
                                                contentDescription = "Move down",
                                                tint = if (idx < workingRooms.lastIndex) PureWhite else TextMuted,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "Edit room",
                                            tint = TextMuted,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Per-Room Settings Editor replicating Screenshot 2 (mode, cleaning times, suction, water, carpet avoidance).
 */
@Composable
private fun PerRoomEditorContent(
    room: VacuumRoom,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSave: (VacuumRoom) -> Unit,
    onResetRoom: () -> Unit,
) {
    var mode by remember(room.id) { mutableStateOf(room.mode.coerceIn(0, 2)) }
    var repeat by remember(room.id) { mutableStateOf(room.repeat.coerceIn(0, 1)) }
    var wind by remember(room.id) { mutableStateOf(room.wind.coerceIn(1, 4)) }
    var water by remember(room.id) { mutableStateOf(room.water.coerceIn(1, 3)) }
    var carpetAvoid by remember(room.id) { mutableStateOf(room.carpetAvoidance) }

    val isVacActive = mode == 0 || mode == 1
    val isMopActive = mode == 1 || mode == 2

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = room.name.uppercase(),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = PureWhite,
                )
                Text(
                    text = "ROOM SETTINGS",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    color = TextMuted,
                )
            }
            IconButton(
                enabled = !isBusy,
                onClick = {
                    onSave(
                        room.copy(
                            mode = mode,
                            wind = if (isVacActive) wind else 0,
                            water = if (isMopActive) water else 0,
                            repeat = repeat,
                            customEnabled = true,
                            carpetAvoidance = carpetAvoid,
                        )
                    )
                },
            ) {
                Icon(Icons.Default.Check, contentDescription = "Save", tint = PureWhite)
            }
        }

        SectionMiniLabel("MODE · ${when (mode) { 1 -> "VACUUM & MOP"; 2 -> "MOP"; else -> "VACUUM" }}")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "VACUUM", 1 to "VAC & MOP", 2 to "MOP").forEach { (m, lbl) ->
                NothingSegmentButton(
                    label = lbl,
                    selected = mode == m,
                    onClick = { mode = m },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        SectionMiniLabel("CLEANING TIMES · ${if (repeat >= 1) "SECONDARY CLEANUP" else "CLEAN ONCE"}")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NothingSegmentButton(
                label = "×1 ONCE",
                selected = repeat == 0,
                onClick = { repeat = 0 },
                modifier = Modifier.weight(1f),
            )
            NothingSegmentButton(
                label = "×2 SECONDARY",
                selected = repeat == 1,
                onClick = { repeat = 1 },
                modifier = Modifier.weight(1f),
            )
        }

        if (isVacActive) {
            val sLabel = when (wind) { 1 -> "QUIET"; 2 -> "STANDARD"; 3 -> "MEDIUM"; else -> "TURBO" }
            SectionMiniLabel("SUCTION · $sLabel")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1 to "QUIET", 2 to "STD", 3 to "MED", 4 to "TURBO").forEach { (lvl, lbl) ->
                    NothingSegmentButton(
                        label = lbl,
                        selected = wind == lvl,
                        onClick = { wind = lvl },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (isMopActive) {
            val wLabel = when (water) { 1 -> "LOW"; 2 -> "MEDIUM"; else -> "HIGH" }
            SectionMiniLabel("WATER FLOW · $wLabel")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "LOW", 2 to "MEDIUM", 3 to "HIGH").forEach { (lvl, lbl) ->
                    NothingSegmentButton(
                        label = lbl,
                        selected = water == lvl,
                        onClick = { water = lvl },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        NothingToggleRow(
            title = "Carpet avoidance",
            subtitle = "Skip carpets inside ${room.name} while mopping",
            checked = carpetAvoid,
            onCheckedChange = { carpetAvoid = it },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                enabled = !isBusy,
                onClick = onResetRoom,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineStroke),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = PodSurface,
                    contentColor = SignalRedBright,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
            ) {
                Text(
                    text = "RESET",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                )
            }
            Button(
                enabled = !isBusy,
                onClick = {
                    onSave(
                        room.copy(
                            mode = mode,
                            wind = if (isVacActive) wind else 0,
                            water = if (isMopActive) water else 0,
                            repeat = repeat,
                            customEnabled = true,
                            carpetAvoidance = carpetAvoid,
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PureWhite,
                    contentColor = InkBlack,
                ),
                modifier = Modifier
                    .weight(1.5f)
                    .height(46.dp),
            ) {
                Text(
                    text = "SAVE ROOM",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                )
            }
        }
    }
}
