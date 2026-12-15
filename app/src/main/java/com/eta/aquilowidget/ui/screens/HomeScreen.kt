package com.eta.aquilowidget.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eta.aquilowidget.R
import com.eta.aquilowidget.cloud.MapPathPoint
import com.eta.aquilowidget.cloud.MapPoint
import com.eta.aquilowidget.cloud.MapPose
import com.eta.aquilowidget.cloud.RobotMapSnapshot
import com.eta.aquilowidget.cloud.VacuumCommand
import com.eta.aquilowidget.data.CachedSession
import com.eta.aquilowidget.data.CachedTelemetry
import com.eta.aquilowidget.data.CleanMode
import com.eta.aquilowidget.data.CleaningConfig
import com.eta.aquilowidget.data.CleaningPreset
import com.eta.aquilowidget.data.VacuumRoom
import com.eta.aquilowidget.ui.map.InteractiveFloorMap
import com.eta.aquilowidget.ui.map.MapToolMode
import com.eta.aquilowidget.ui.theme.CardSurface
import com.eta.aquilowidget.ui.theme.CircleGlassIconButton
import com.eta.aquilowidget.ui.theme.ComposeBatterySegments
import com.eta.aquilowidget.ui.theme.HairlineStroke
import com.eta.aquilowidget.ui.theme.HairlineSubtle
import com.eta.aquilowidget.ui.theme.InkBlack
import com.eta.aquilowidget.ui.theme.MetricTile
import com.eta.aquilowidget.ui.theme.NothingChip
import com.eta.aquilowidget.ui.theme.NothingGlassCard
import com.eta.aquilowidget.ui.theme.ObsidianBg
import com.eta.aquilowidget.ui.theme.PodSurface
import com.eta.aquilowidget.ui.theme.PureWhite
import com.eta.aquilowidget.ui.theme.SectionMiniLabel
import com.eta.aquilowidget.ui.theme.SignalAmber
import com.eta.aquilowidget.ui.theme.SignalEmerald
import com.eta.aquilowidget.ui.theme.SignalRed
import com.eta.aquilowidget.ui.theme.SignalRedBright
import com.eta.aquilowidget.ui.theme.TextMuted
import com.eta.aquilowidget.ui.theme.TextSecondary
import com.eta.aquilowidget.ui.theme.nothingTextFieldColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    session: CachedSession?,
    telemetry: CachedTelemetry,
    rooms: List<VacuumRoom>,
    config: CleaningConfig,
    presets: List<CleaningPreset>,
    mapSnapshot: RobotMapSnapshot?,
    livePath: List<MapPathPoint>,
    liveRobotPose: MapPose?,
    isLiveMqttConnected: Boolean,
    isBusy: Boolean,
    isMapLoading: Boolean,
    statusMessage: String?,
    isError: Boolean,
    savedEmail: String,
    onLogin: (email: String, password: String) -> Unit,
    onRefreshAll: () -> Unit,
    onLoadMap: () -> Unit,
    onSendCommand: (VacuumCommand) -> Unit,
    onStartZoneClean: (List<Float>) -> Unit,
    onStartPointClean: (MapPoint) -> Unit,
    onUpdateConfig: (CleaningConfig) -> Unit,
    onSwitchCustomizeMode: (Boolean) -> Unit,
    onRunPreset: (CleaningPreset) -> Unit,
    onSaveCustomPreset: (name: String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onCancelTimer: () -> Unit,
    onOpenAdjustSheet: () -> Unit,
    onOpenStationSheet: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSchedules: () -> Unit,
    onOpenConsumables: () -> Unit,
    onSwitchDevice: (String) -> Unit,
) {
    var mapToolMode by remember { mutableStateOf(MapToolMode.VIEW_AND_ROOMS) }
    var zoneRectWorld by remember { mutableStateOf<List<Float>?>(null) }
    var spotPointWorld by remember { mutableStateOf<MapPoint?>(null) }
    var showNewPresetDialog by remember { mutableStateOf(false) }
    var newPresetName by remember { mutableStateOf("") }
    var showDevicePicker by remember { mutableStateOf(false) }

    if (session == null) {
        LoginWelcomeView(
            savedEmail = savedEmail,
            isBusy = isBusy,
            statusMessage = statusMessage,
            isError = isError,
            onLogin = onLogin,
        )
        return
    }

    val isLowBattery = telemetry.quantity in 0..20
    val isCharging = telemetry.chargeState == 1 || telemetry.status == CachedTelemetry.STATUS_DOCKED
    val isCleaning = telemetry.status == CachedTelemetry.STATUS_CLEANING
    val isPaused = telemetry.status == CachedTelemetry.STATUS_PAUSED
    val isReturning = telemetry.status == CachedTelemetry.STATUS_RETURNING
    val lowestWear = telemetry.lowestConsumablePercent()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding(),
    ) {
        // === TOP HEADER BAR (Screenshot 1 adapted to Nothing OS) ===
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = session.devices.size > 1) { showDevicePicker = true },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_nothing_dots),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = session.deviceName.ifBlank { "ETA AQUILO PRO" }.uppercase(),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 1.sp,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isLiveMqttConnected) SignalEmerald else TextMuted),
                        )
                    }
                    Text(
                        text = telemetry.statusSubtitle,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        letterSpacing = 0.7.sp,
                        color = if (telemetry.hasActionableFault || isCleaning) SignalRedBright else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Battery readout
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isCharging && telemetry.quantity in 0..100) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = "Charging",
                            tint = PureWhite,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        text = if (telemetry.quantity in 0..100) "${telemetry.quantity}%" else "--%",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = if (isLowBattery) SignalRedBright else PureWhite,
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                ComposeBatterySegments(quantity = telemetry.quantity, segments = 5)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CircleGlassIconButton(enabled = !isBusy, onClick = onRefreshAll) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = PureWhite,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = PureWhite,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                CircleGlassIconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = PureWhite,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }

        // === SCROLLABLE DASHBOARD BODY ===
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Toast / status feedback strip
            statusMessage?.let { msg ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isError) Color(0x26D71921) else PodSurface)
                        .border(
                            1.dp,
                            if (isError) Color(0x88FF3B30) else HairlineStroke,
                            RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isError) SignalRedBright else PureWhite)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = msg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = PureWhite,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Hardware / Station Fault Banner (if actionable fault active)
            val faultInfo = telemetry.activeFaultInfo
            if (faultInfo != null && !faultInfo.isStatusNotice) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x2ED71921))
                        .border(1.dp, SignalRedBright, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = SignalRedBright,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = faultInfo.title.uppercase(),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = PureWhite,
                        )
                        if (faultInfo.detail.isNotBlank()) {
                            Text(
                                text = faultInfo.detail,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }

            // Consumable low-life nudge
            if (lowestWear != null && lowestWear <= 15) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x22FFB020))
                        .border(1.dp, SignalAmber, RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenConsumables)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "MAINTENANCE: CONSUMABLE AT $lowestWear% — TAP TO INSPECT",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = SignalAmber,
                    )
                }
            }

            // 1. LIVE METRICS CARD (Screenshot 1 top pill: Area + Duration + Mop + Mode)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CardSurface)
                    .border(1.dp, HairlineStroke, RoundedCornerShape(18.dp))
                    .padding(vertical = 12.dp, horizontal = 8.dp),
            ) {
                val areaText = if (telemetry.cleaningAreaTenths > 0) {
                    String.format(Locale.US, "%.1f m²", telemetry.cleaningAreaTenths / 100.0)
                } else {
                    "0.0 m²"
                }
                val durText = if (telemetry.cleaningTimeMinutes > 0) {
                    "${telemetry.cleaningTimeMinutes}'"
                } else {
                    "0'"
                }
                val mopText = when {
                    telemetry.clothState == 1 -> "READY"
                    telemetry.tankState > 0 -> "NO PAD"
                    else -> "DRY"
                }
                MetricTile(label = "AREA", value = areaText, modifier = Modifier.weight(1f))
                MetricTile(label = "DURATION", value = durText, modifier = Modifier.weight(1f))
                MetricTile(label = "MOP", value = mopText, modifier = Modifier.weight(1f))
                MetricTile(
                    label = "PROFILE",
                    value = config.mode.shortLabel,
                    valueColor = if (config.mode == CleanMode.ROOM_PREFS) SignalAmber else PureWhite,
                    modifier = Modifier.weight(1f),
                )
            }

            // 2. INTERACTIVE FLOOR MAP HERO (Screenshot 1 center + right floating rail + Normal/Customize + [S])
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(330.dp),
            ) {
                InteractiveFloorMap(
                    mapSnapshot = mapSnapshot,
                    rooms = rooms,
                    selectedRoomIds = config.selectedRoomIds,
                    livePath = livePath,
                    liveRobotPose = liveRobotPose,
                    toolMode = mapToolMode,
                    zoneRectWorld = zoneRectWorld,
                    spotPointWorld = spotPointWorld,
                    isLoading = isMapLoading,
                    onRoomTap = { rid ->
                        val updated = if (rid in config.selectedRoomIds) {
                            config.selectedRoomIds - rid
                        } else {
                            config.selectedRoomIds + rid
                        }
                        onUpdateConfig(config.copy(selectedRoomIds = updated))
                    },
                    onZoneRectChanged = { zoneRectWorld = it },
                    onSpotPointSelected = { spotPointWorld = it },
                    onRequestLoadMap = onLoadMap,
                    modifier = Modifier.fillMaxSize(),
                )

                // Right-side floating tools rail (Zone Clean, Spot Clean, Locate, Reload Map)
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircleGlassIconButton(
                        accentActive = mapToolMode == MapToolMode.ZONE_CLEAN,
                        onClick = {
                            mapToolMode = if (mapToolMode == MapToolMode.ZONE_CLEAN) {
                                zoneRectWorld = null
                                MapToolMode.VIEW_AND_ROOMS
                            } else {
                                spotPointWorld = null
                                MapToolMode.ZONE_CLEAN
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Default.CropFree,
                            contentDescription = "Zone clean",
                            tint = PureWhite,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    CircleGlassIconButton(
                        accentActive = mapToolMode == MapToolMode.SPOT_CLEAN,
                        onClick = {
                            mapToolMode = if (mapToolMode == MapToolMode.SPOT_CLEAN) {
                                spotPointWorld = null
                                MapToolMode.VIEW_AND_ROOMS
                            } else {
                                zoneRectWorld = null
                                MapToolMode.SPOT_CLEAN
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = "Spot / Point clean",
                            tint = PureWhite,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    CircleGlassIconButton(
                        enabled = !isBusy,
                        onClick = { onSendCommand(VacuumCommand.LOCATE) },
                    ) {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = "Locate robot",
                            tint = PureWhite,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }

                // Bottom-left Normal | Customize toggle pill (Screenshot 1)
                val isCustomize = config.mode == CleanMode.ROOM_PREFS
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xDD141418))
                        .border(1.dp, HairlineStroke, RoundedCornerShape(12.dp))
                        .padding(3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (!isCustomize) PureWhite else Color.Transparent)
                            .clickable {
                                if (isCustomize) onUpdateConfig(config.copy(mode = CleanMode.VAC_ONLY))
                                onSwitchCustomizeMode(false)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "Normal",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (!isCustomize) InkBlack else TextSecondary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (isCustomize) PureWhite else Color.Transparent)
                            .clickable {
                                onUpdateConfig(config.copy(mode = CleanMode.ROOM_PREFS))
                                onSwitchCustomizeMode(true)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "Customize",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (isCustomize) InkBlack else TextSecondary,
                        )
                    }
                }

                // Bottom-right [S] Station quick button (Screenshot 1)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (telemetry.activeStationLabel != null) SignalRed else Color(0xDD18181D))
                        .border(
                            1.dp,
                            if (telemetry.activeStationLabel != null) SignalRedBright else HairlineStroke,
                            RoundedCornerShape(12.dp),
                        )
                        .clickable(onClick = onOpenStationSheet),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "S",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = PureWhite,
                    )
                }
            }

            // Contextual Zone / Spot confirmation bar when drawing on map
            if (mapToolMode == MapToolMode.ZONE_CLEAN && zoneRectWorld != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            zoneRectWorld = null
                            mapToolMode = MapToolMode.VIEW_AND_ROOMS
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HairlineStroke),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("CANCEL", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = PureWhite)
                    }
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            zoneRectWorld?.let { onStartZoneClean(it) }
                            zoneRectWorld = null
                            mapToolMode = MapToolMode.VIEW_AND_ROOMS
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SignalRed, contentColor = PureWhite),
                        modifier = Modifier.weight(1.6f),
                    ) {
                        Text("CLEAN DRAWN ZONE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            } else if (mapToolMode == MapToolMode.SPOT_CLEAN && spotPointWorld != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            spotPointWorld = null
                            mapToolMode = MapToolMode.VIEW_AND_ROOMS
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HairlineStroke),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("CANCEL", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = PureWhite)
                    }
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            spotPointWorld?.let { onStartPointClean(it) }
                            spotPointWorld = null
                            mapToolMode = MapToolMode.VIEW_AND_ROOMS
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SignalRed, contentColor = PureWhite),
                        modifier = Modifier.weight(1.6f),
                    ) {
                        Text("CLEAN SELECTED SPOT", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }

            // Active Timer Strip (if a delayed schedule is armed)
            if (telemetry.scheduledCleanAtMs > 0L) {
                val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(telemetry.scheduledCleanAtMs))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x26D71921))
                        .border(1.dp, SignalRedBright, RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenSchedules)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = SignalRedBright, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "DELAYED CLEAN AT $timeStr · ${config.summaryBadge(rooms)}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = PureWhite,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel timer",
                        tint = PureWhite,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(onClick = onCancelTimer),
                    )
                }
            }

            // 3. ONE-TAP QUICK ROUTINES / PRESETS (Power-user feature!)
            NothingGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        SectionMiniLabel("ONE-TAP ROUTINES", PureWhite)
                        Text(
                            text = "TAP TO START IMMEDIATELY",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            color = TextMuted,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(PodSurface)
                            .border(1.dp, HairlineStroke, RoundedCornerShape(10.dp))
                            .clickable { showNewPresetDialog = true }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = PureWhite, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "SAVE CURRENT",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = PureWhite,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (preset in presets) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(PodSurface)
                                .border(1.dp, HairlineStroke, RoundedCornerShape(14.dp))
                                .clickable(enabled = !isBusy) { onRunPreset(preset) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = preset.name.uppercase(),
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = PureWhite,
                                )
                                Text(
                                    text = preset.config.summaryBadge(rooms),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    color = TextMuted,
                                )
                            }
                            if (!preset.isBuiltIn) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Delete preset",
                                    tint = TextMuted,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onDeletePreset(preset.id) },
                                )
                            }
                        }
                    }
                }
            }

            // 4. QUICK ROOM CHIPS (Synced live with interactive floor map!)
            NothingGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        SectionMiniLabel("ROOMS", PureWhite)
                        Text(
                            text = if (config.selectedRoomIds.isEmpty()) {
                                "ALL ROOMS · TAP CHIPS OR FLOORPLAN"
                            } else {
                                "${config.selectedRoomIds.size} SELECTED IN ORDER"
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            color = TextMuted,
                        )
                    }
                    TextButton(enabled = !isBusy, onClick = onLoadMap) {
                        Text(
                            text = "SYNC MAP",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = TextSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NothingChip(
                        label = "ALL ROOMS",
                        selected = config.selectedRoomIds.isEmpty(),
                        onClick = { onUpdateConfig(config.copy(selectedRoomIds = emptyList())) },
                    )
                    for (room in rooms) {
                        val orderIdx = config.selectedRoomIds.indexOf(room.id)
                        val selected = orderIdx >= 0
                        val chipLabel = if (selected) "${orderIdx + 1}. ${room.name.uppercase()}" else room.name.uppercase()
                        NothingChip(
                            label = chipLabel,
                            selected = selected,
                            onClick = {
                                val updated = if (selected) {
                                    config.selectedRoomIds - room.id
                                } else {
                                    config.selectedRoomIds + room.id
                                }
                                onUpdateConfig(config.copy(selectedRoomIds = updated))
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        // === STICKY BOTTOM ACTION DECK (Screenshot 1: Charging/Dock | Start clean/Pause | Adjust) ===
        HorizontalDivider(color = HairlineSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardSurface)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: Dock / Cancel Return
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !isBusy) {
                        onSendCommand(if (isReturning) VacuumCommand.CANCEL_DOCK else VacuumCommand.DOCK)
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = "Dock",
                    tint = if (isReturning) SignalRedBright else PureWhite,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isReturning) "STOP" else "DOCK",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = if (isReturning) SignalRedBright else TextSecondary,
                )
            }

            // Center Primary: START CLEAN / PAUSE / RESUME
            Button(
                enabled = !isBusy,
                onClick = {
                    onSendCommand(if (isCleaning) VacuumCommand.PAUSE else VacuumCommand.CLEAN)
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isCleaning) Color(0x28D71921) else PureWhite,
                    contentColor = if (isCleaning) PureWhite else InkBlack,
                ),
                border = if (isCleaning) BorderStroke(1.dp, SignalRedBright) else null,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
            ) {
                if (isCleaning) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(SignalRedBright),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "PAUSE",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 1.sp,
                    )
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isPaused) "RESUME" else "START CLEAN",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 1.sp,
                    )
                }
            }

            // Optional Stop-to-Idle button when cleaning or paused
            if (isCleaning || isPaused) {
                CircleGlassIconButton(
                    enabled = !isBusy,
                    onClick = { onSendCommand(VacuumCommand.STOP) },
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Stop clean",
                        tint = SignalRedBright,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Right: Adjust (Normal + Customize sheet)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenAdjustSheet)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = "Adjust",
                    tint = PureWhite,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "ADJUST",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = TextSecondary,
                )
            }
        }
    }

    // Save custom routine dialog
    if (showNewPresetDialog) {
        AlertDialog(
            onDismissRequest = { showNewPresetDialog = false },
            containerColor = CardSurface,
            titleContentColor = PureWhite,
            textContentColor = TextSecondary,
            title = {
                Text("SAVE ROUTINE PRESET", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Saves current selection (${config.summaryBadge(rooms)}) as a 1-tap button.",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    )
                    OutlinedTextField(
                        value = newPresetName,
                        onValueChange = { newPresetName = it },
                        label = { Text("ROUTINE NAME", fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                        placeholder = { Text("e.g. Kitchen Mop") },
                        singleLine = true,
                        colors = nothingTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newPresetName.isNotBlank(),
                    onClick = {
                        onSaveCustomPreset(newPresetName.trim())
                        newPresetName = ""
                        showNewPresetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                ) {
                    Text("SAVE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewPresetDialog = false }) {
                    Text("CANCEL", fontFamily = FontFamily.Monospace, color = TextSecondary)
                }
            },
        )
    }

    // Multi-robot device switcher dialog
    if (showDevicePicker && session.devices.size > 1) {
        AlertDialog(
            onDismissRequest = { showDevicePicker = false },
            containerColor = CardSurface,
            title = {
                Text("SWITCH ROBOT", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PureWhite)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (dev in session.devices) {
                        val active = dev.deviceId == session.deviceId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) PureWhite else PodSurface)
                                .clickable {
                                    showDevicePicker = false
                                    if (!active) onSwitchDevice(dev.deviceId)
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = dev.nickname.ifBlank { dev.deviceId },
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (active) InkBlack else PureWhite,
                                )
                                Text(
                                    text = "SN ${dev.deviceId}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    color = if (active) Color(0xFF444444) else TextMuted,
                                )
                            }
                            Text(
                                text = if (active) "ACTIVE" else if (dev.isOnline) "ONLINE" else "OFFLINE",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                color = if (active) SignalRed else TextSecondary,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDevicePicker = false }) {
                    Text("CLOSE", fontFamily = FontFamily.Monospace, color = PureWhite)
                }
            },
        )
    }
}

@Composable
private fun LoginWelcomeView(
    savedEmail: String,
    isBusy: Boolean,
    statusMessage: String?,
    isError: Boolean,
    onLogin: (String, String) -> Unit,
) {
    var email by remember { mutableStateOf(savedEmail) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.ic_nothing_dots),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "ETA AQUILO PRO",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    letterSpacing = 1.5.sp,
                    color = PureWhite,
                )
                Text(
                    text = "3IROBOTIX CLOUD · FULL CONTROL SUITE",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = TextMuted,
                )
            }
        }

        statusMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isError) Color(0x28D71921) else PodSurface)
                    .border(1.dp, if (isError) SignalRedBright else HairlineStroke, RoundedCornerShape(14.dp))
                    .padding(12.dp),
            ) {
                Text(msg, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = PureWhite)
            }
        }

        NothingGlassCard {
            SectionMiniLabel("SIGN IN WITH ETA AQUILO ACCOUNT", PureWhite)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Credentials are encrypted on-device with Android Keystore AES-256-GCM.",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = TextMuted,
            )
            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("EMAIL", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                singleLine = true,
                enabled = !isBusy,
                colors = nothingTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("PASSWORD", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                singleLine = true,
                enabled = !isBusy,
                colors = nothingTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            tint = TextSecondary,
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                enabled = !isBusy && email.isNotBlank() && password.isNotBlank(),
                onClick = { onLogin(email, password) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = InkBlack)
                } else {
                    Text(
                        text = "CONNECT TO AQUILO PRO",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp,
                    )
                }
            }
        }
    }
}
