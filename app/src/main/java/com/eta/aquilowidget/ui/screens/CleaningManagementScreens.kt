package com.eta.aquilowidget.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eta.aquilowidget.data.CachedTelemetry
import com.eta.aquilowidget.data.CleanMode
import com.eta.aquilowidget.data.CleanRecordItem
import com.eta.aquilowidget.data.RobotSchedule
import com.eta.aquilowidget.data.VacuumRoom
import com.eta.aquilowidget.ui.theme.CardSurface
import com.eta.aquilowidget.ui.theme.CircleGlassIconButton
import com.eta.aquilowidget.ui.theme.HairlineStroke
import com.eta.aquilowidget.ui.theme.HairlineSubtle
import com.eta.aquilowidget.ui.theme.InkBlack
import com.eta.aquilowidget.ui.theme.MetricTile
import com.eta.aquilowidget.ui.theme.NothingChip
import com.eta.aquilowidget.ui.theme.NothingGlassCard
import com.eta.aquilowidget.ui.theme.NothingScreenTopBar
import com.eta.aquilowidget.ui.theme.NothingSegmentButton
import com.eta.aquilowidget.ui.theme.NothingToggleRow
import com.eta.aquilowidget.ui.theme.ObsidianBg
import com.eta.aquilowidget.ui.theme.PodSurface
import com.eta.aquilowidget.ui.theme.PureWhite
import com.eta.aquilowidget.ui.theme.SectionMiniLabel
import com.eta.aquilowidget.ui.theme.SignalEmerald
import com.eta.aquilowidget.ui.theme.SignalRedBright
import com.eta.aquilowidget.ui.theme.TextMuted
import com.eta.aquilowidget.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// === 1. CLEANING RECORDS & ANALYTICS ===
@Composable
fun RecordsScreen(
    records: List<CleanRecordItem>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onRefreshRecords: () -> Unit,
) {
    val totalArea = remember(records) { records.sumOf { it.areaSqm } }
    val totalMin = remember(records) { records.sumOf { it.durationMinutes } }
    val avgArea = remember(records) { if (records.isNotEmpty()) totalArea / records.size else 0.0 }
    val df = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()) }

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
            title = "Cleaning Records",
            subtitle = "${records.size} SESSIONS",
            onBack = onBack,
            actions = {
                CircleGlassIconButton(enabled = !isBusy, onClick = onRefreshRecords) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PureWhite, modifier = Modifier.size(17.dp))
                }
            },
        )

        NothingGlassCard {
            SectionMiniLabel("LIFETIME / SYNCED SUMMARY")
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                MetricTile("TOTAL AREA", String.format(Locale.US, "%.1f m²", totalArea), modifier = Modifier.weight(1f))
                MetricTile("TOTAL TIME", "${totalMin / 60}h ${totalMin % 60}m", modifier = Modifier.weight(1f))
                MetricTile("AVG CLEAN", String.format(Locale.US, "%.1f m²", avgArea), modifier = Modifier.weight(1f))
            }
        }

        if (records.isEmpty()) {
            NothingGlassCard {
                Text(
                    text = "No cleaning records loaded yet. Tap refresh to fetch cloud history, or complete a cleaning cycle.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = TextSecondary,
                )
            }
        } else {
            NothingGlassCard {
                SectionMiniLabel("RECENT SESSIONS")
                Spacer(modifier = Modifier.height(8.dp))
                records.forEachIndexed { idx, item ->
                    if (idx > 0) HorizontalDivider(color = HairlineSubtle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (item.timestampMs > 0L) df.format(Date(item.timestampMs)) else "Session #${idx + 1}",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = PureWhite,
                            )
                            Text(
                                text = "${item.modeLabel.uppercase()} · ${if (item.completed) "COMPLETED" else "PARTIAL"}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                color = if (item.completed) SignalEmerald else TextMuted,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = String.format(Locale.US, "%.1f m²", item.areaSqm),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = PureWhite,
                            )
                            Text(
                                text = "${item.durationMinutes} min",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = TextMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

// === 2. SCHEDULES & QUICK DELAY TIMER ===
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchedulesScreen(
    telemetry: CachedTelemetry,
    rooms: List<VacuumRoom>,
    schedules: List<RobotSchedule>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onRefreshSchedules: () -> Unit,
    onScheduleDelay: (delayMs: Long) -> Unit,
    onCancelDelayTimer: () -> Unit,
    onSaveRobotSchedule: (RobotSchedule) -> Unit,
    onDeleteRobotSchedule: (Int) -> Unit,
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }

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
            title = "Schedules & Timer",
            subtitle = "${schedules.count { it.enabled }} ACTIVE",
            onBack = onBack,
            actions = {
                CircleGlassIconButton(enabled = !isBusy, onClick = onRefreshSchedules) {
                    Icon(Icons.Default.Refresh, contentDescription = "Sync", tint = PureWhite, modifier = Modifier.size(17.dp))
                }
                CircleGlassIconButton(enabled = !isBusy, onClick = { showCreateDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Add schedule", tint = PureWhite, modifier = Modifier.size(18.dp))
                }
            },
        )

        // Quick One-Off Delay Timer (local WorkManager — works with current room/mode config!)
        NothingGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = if (telemetry.scheduledCleanAtMs > 0L) SignalRedBright else TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    SectionMiniLabel("QUICK ONE-OFF TIMER", PureWhite)
                }
                if (telemetry.scheduledCleanAtMs > 0L) {
                    val tStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(telemetry.scheduledCleanAtMs))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0x2AD71921))
                            .border(1.dp, SignalRedBright, RoundedCornerShape(999.dp))
                            .clickable(onClick = onCancelDelayTimer)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("AT $tStr", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = PureWhite)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.Close, contentDescription = "Cancel", tint = PureWhite, modifier = Modifier.size(12.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15 to "+15M", 30 to "+30M", 60 to "+1H", 120 to "+2H").forEach { (mins, lbl) ->
                    NothingSegmentButton(
                        label = lbl,
                        selected = false,
                        onClick = { onScheduleDelay(mins * 60_000L) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val now = Calendar.getInstance()
                    TimePickerDialog(
                        context,
                        { _, h, m ->
                            val target = Calendar.getInstance().apply {
                                set(Calendar.HOUR_OF_DAY, h)
                                set(Calendar.MINUTE, m)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                                if (timeInMillis <= System.currentTimeMillis() + 5_000L) {
                                    add(Calendar.DAY_OF_YEAR, 1)
                                }
                            }
                            onScheduleDelay(target.timeInMillis - System.currentTimeMillis())
                        },
                        now.get(Calendar.HOUR_OF_DAY),
                        now.get(Calendar.MINUTE),
                        true,
                    ).show()
                },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineStroke),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = PodSurface, contentColor = PureWhite),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("PICK EXACT TIME (HH:MM)", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
        }

        // On-Robot Recurring Schedules
        NothingGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionMiniLabel("ROBOT RECURRING SCHEDULES", PureWhite)
                TextButton(onClick = { showCreateDialog = true }) {
                    Text("+ NEW", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = PureWhite)
                }
            }

            if (schedules.isEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "No recurring schedules synced from robot. Tap + NEW to create a weekly schedule stored directly on the Aquilo PRO.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = TextMuted,
                )
            } else {
                schedules.forEachIndexed { idx, s ->
                    if (idx > 0) HorizontalDivider(color = HairlineSubtle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.formattedTime(),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = if (s.enabled) PureWhite else TextMuted,
                            )
                            Text(
                                text = "${s.daysLabel().uppercase()} · ${if (s.isGlobal) "ALL ROOMS" else "${s.roomIds.size} ROOMS"} · ${s.mode.shortLabel}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = TextSecondary,
                            )
                        }
                        Switch(
                            checked = s.enabled,
                            enabled = !isBusy,
                            onCheckedChange = { onSaveRobotSchedule(s.copy(enabled = it)) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = InkBlack,
                                checkedTrackColor = PureWhite,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = PodSurface,
                            ),
                        )
                        IconButton(enabled = !isBusy, onClick = { onDeleteRobotSchedule(s.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = SignalRedBright, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateScheduleDialog(
            nextId = (schedules.maxOfOrNull { it.id } ?: 0) + 1,
            mapId = telemetry.currentMapId,
            rooms = rooms,
            onDismiss = { showCreateDialog = false },
            onCreate = { sched ->
                showCreateDialog = false
                onSaveRobotSchedule(sched)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateScheduleDialog(
    nextId: Int,
    mapId: Long,
    rooms: List<VacuumRoom>,
    onDismiss: () -> Unit,
    onCreate: (RobotSchedule) -> Unit,
) {
    val context = LocalContext.current
    var hour by remember { mutableIntStateOf(9) }
    var minute by remember { mutableIntStateOf(0) }
    var dayMask by remember { mutableIntStateOf(0x1F) } // Mon-Fri
    var mode by remember { mutableStateOf(CleanMode.VAC_ONLY) }
    var selectedRooms by remember { mutableStateOf<List<Int>>(emptyList()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        title = {
            Text("NEW ROBOT SCHEDULE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PureWhite)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, true).show()
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HairlineStroke),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = String.format(Locale.US, "TIME: %02d:%02d", hour, minute),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = PureWhite,
                    )
                }

                SectionMiniLabel("REPEAT DAYS")
                val dayLabels = listOf("M", "T", "W", "T", "F", "S", "S")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    dayLabels.forEachIndexed { idx, lbl ->
                        val bit = 1 shl idx
                        val active = (dayMask and bit) != 0
                        NothingSegmentButton(
                            label = lbl,
                            selected = active,
                            onClick = { dayMask = if (active) dayMask and bit.inv() else dayMask or bit },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                SectionMiniLabel("MODE")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(CleanMode.VAC_ONLY to "VAC", CleanMode.VAC_AND_MOP to "V+M", CleanMode.ROOM_PREFS to "CUST").forEach { (m, l) ->
                        NothingSegmentButton(label = l, selected = mode == m, onClick = { mode = m }, modifier = Modifier.weight(1f))
                    }
                }

                if (rooms.isNotEmpty()) {
                    SectionMiniLabel("ROOMS (EMPTY = ALL)")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (room in rooms) {
                            val sel = room.id in selectedRooms
                            NothingChip(
                                label = room.name.uppercase(),
                                selected = sel,
                                onClick = {
                                    selectedRooms = if (sel) selectedRooms - room.id else selectedRooms + room.id
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(
                        RobotSchedule(
                            id = nextId,
                            hour = hour,
                            minute = minute,
                            dayMask = dayMask,
                            enabled = true,
                            mapId = mapId,
                            isGlobal = selectedRooms.isEmpty(),
                            preferType = if (mode == CleanMode.ROOM_PREFS) 1 else 0,
                            roomIds = selectedRooms,
                            mode = mode,
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
            ) {
                Text("SAVE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", fontFamily = FontFamily.Monospace, color = TextSecondary)
            }
        },
    )
}

// === 3. DO NOT DISTURB (DND) ===
@Composable
fun DndScreen(
    telemetry: CachedTelemetry,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSaveDnd: (enabled: Boolean, beginMinutes: Int, endMinutes: Int) -> Unit,
) {
    val context = LocalContext.current
    var enabled by remember(telemetry.quietIsOpen) { mutableStateOf(telemetry.quietIsOpen) }
    var beginMin by remember(telemetry.quietBeginMinutes) { mutableIntStateOf(telemetry.quietBeginMinutes) }
    var endMin by remember(telemetry.quietEndMinutes) { mutableIntStateOf(telemetry.quietEndMinutes) }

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
            title = "Do Not Disturb",
            subtitle = "QUIET HOURS",
            onBack = onBack,
        )

        NothingGlassCard {
            NothingToggleRow(
                title = "Enable DND mode",
                subtitle = "Suppress scheduled cleans, auto-empty dust collection and voice broadcasts during quiet hours.",
                checked = enabled,
                enabled = !isBusy,
                onCheckedChange = { enabled = it },
            )
            HorizontalDivider(color = HairlineSubtle)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PodSurface)
                        .border(1.dp, HairlineStroke, RoundedCornerShape(14.dp))
                        .clickable {
                            TimePickerDialog(
                                context,
                                { _, h, m -> beginMin = h * 60 + m },
                                beginMin / 60,
                                beginMin % 60,
                                true,
                            ).show()
                        }
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SectionMiniLabel("START TIME")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = CachedTelemetry.formatMinutesOfDay(beginMin),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = PureWhite,
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PodSurface)
                        .border(1.dp, HairlineStroke, RoundedCornerShape(14.dp))
                        .clickable {
                            TimePickerDialog(
                                context,
                                { _, h, m -> endMin = h * 60 + m },
                                endMin / 60,
                                endMin % 60,
                                true,
                            ).show()
                        }
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SectionMiniLabel(if (beginMin >= endMin) "END (NEXT DAY)" else "END TIME")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = CachedTelemetry.formatMinutesOfDay(endMin),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = PureWhite,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Button(
                enabled = !isBusy,
                onClick = { onSaveDnd(enabled, beginMin, endMin) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("SAVE DND SETTINGS", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

// === 4. CARPET CLEANING MODE ===
@Composable
fun CarpetSettingsScreen(
    telemetry: CachedTelemetry,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSetPrivacyFlag: (key: String, enabled: Boolean) -> Unit,
) {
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
            title = "Carpet Cleaning",
            subtitle = "ULTRASONIC CARPET BEHAVIOR",
            onBack = onBack,
        )

        NothingGlassCard {
            NothingToggleRow(
                title = "Carpet Boost",
                subtitle = "Automatically increase suction to Turbo when driving onto rugs or carpets.",
                checked = telemetry.carpetTurbo,
                enabled = !isBusy,
                onCheckedChange = { onSetPrivacyFlag("carpet_turbo", it) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingToggleRow(
                title = "Carpet Avoidance",
                subtitle = "Avoid carpets completely while mopping to keep rugs dry.",
                checked = telemetry.carpetAvoid,
                enabled = !isBusy,
                onCheckedChange = { onSetPrivacyFlag("carpet_avoid", it) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingToggleRow(
                title = "Display Carpets on Map",
                subtitle = "Highlight detected carpet areas on the floor map.",
                checked = telemetry.carpetShow,
                enabled = !isBusy,
                onCheckedChange = { onSetPrivacyFlag("carpet_show", it) },
            )
        }
    }
}
