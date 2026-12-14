package com.eta.aquilowidget.ui

import android.app.TimePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.eta.aquilowidget.cloud.AquiloCloudClient
import com.eta.aquilowidget.cloud.VacuumCommand
import com.eta.aquilowidget.data.CachedSession
import com.eta.aquilowidget.data.CachedTelemetry
import com.eta.aquilowidget.data.CleanMode
import com.eta.aquilowidget.data.CleaningConfig
import com.eta.aquilowidget.data.CredentialStore
import com.eta.aquilowidget.data.VacuumRoom
import com.eta.aquilowidget.update.GitHubUpdater
import com.eta.aquilowidget.widget.VacuumGlanceWidget
import com.eta.aquilowidget.widget.VacuumWidgetReceiver
import com.eta.aquilowidget.worker.ScheduledCleanWorker
import com.eta.aquilowidget.worker.TelemetryRefreshWorker
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Nothing OS × Tesla Industrial Monochrome Palette
private val ObsidianBg = Color(0xFF08080A)
private val CardSurface = Color(0xFF121215)
private val PodSurface = Color(0xFF19191E)
private val HairlineStroke = Color(0x22FFFFFF)
private val HairlineSubtle = Color(0x14FFFFFF)
private val PureWhite = Color(0xFFFFFFFF)
private val InkBlack = Color(0xFF0A0A0C)
private val TextSecondary = Color(0xFFA0A0A8)
private val TextMuted = Color(0xFF63636B)
private val SignalRed = Color(0xFFD71921)
private val SignalRedBright = Color(0xFFFF3B30)

private val NothingDarkScheme = darkColorScheme(
    primary = PureWhite,
    onPrimary = InkBlack,
    secondary = SignalRed,
    onSecondary = PureWhite,
    background = ObsidianBg,
    onBackground = PureWhite,
    surface = CardSurface,
    onSurface = PureWhite,
    surfaceVariant = PodSurface,
    onSurfaceVariant = TextSecondary,
    outline = HairlineStroke,
    error = SignalRedBright,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            MaterialTheme(colorScheme = NothingDarkScheme) {
                NothingAquiloAppScreen()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NothingAquiloAppScreen() {
    val context = LocalContext.current
    val store = remember { CredentialStore(context) }
    val cloudClient = remember { AquiloCloudClient() }
    val updater = remember { GitHubUpdater() }
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf(store.getSavedEmail()) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var session by remember { mutableStateOf<CachedSession?>(store.getSession()) }
    var telemetry by remember { mutableStateOf<CachedTelemetry>(store.getTelemetry()) }
    var rooms by remember { mutableStateOf<List<VacuumRoom>>(store.getRooms()) }
    var config by remember { mutableStateOf<CleaningConfig>(store.getCleaningConfig()) }

    var showAccountSection by remember { mutableStateOf(session == null) }
    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    fun updateConfig(newConfig: CleaningConfig) {
        config = newConfig
        store.saveCleaningConfig(newConfig)
        scope.launch { VacuumGlanceWidget.syncAndUpdateAll(context) }
    }

    suspend fun syncTelemetryAndRooms(activeSession: CachedSession, syncRooms: Boolean = true) {
        val snap = cloudClient.fetchTelemetry(activeSession)
        store.updateTelemetry(
            status = snap.status,
            quantity = snap.quantity,
            chargeState = snap.chargeState,
            currentMapId = snap.currentMapId,
            cleaningAreaTenths = snap.cleaningAreaTenths,
            cleaningTimeMinutes = snap.cleaningTimeMinutes,
            wind = snap.wind,
            water = snap.water,
            tankState = snap.tankState,
            clothState = snap.clothState,
            feedbackMessage = "",
            isRefreshing = false,
            lastErrorDetail = "",
            touchTimestamp = snap.receivedAny,
        )
        telemetry = store.getTelemetry()
        val mapId = snap.currentMapId ?: telemetry.currentMapId
        if (syncRooms && mapId > 0L) {
            val fetchedRooms = runCatching { cloudClient.fetchRooms(activeSession, mapId) }
                .getOrDefault(emptyList())
            if (fetchedRooms.isNotEmpty()) {
                store.saveRooms(fetchedRooms)
                rooms = fetchedRooms
            }
        }
        VacuumGlanceWidget.syncAndUpdateAll(context)
    }

    // Auto-sync rooms once on launch if logged in and rooms aren't cached yet
    LaunchedEffect(session?.deviceId) {
        val active = session ?: return@LaunchedEffect
        if (rooms.isEmpty()) {
            isBusy = true
            runCatching { syncTelemetryAndRooms(active, syncRooms = true) }
            isBusy = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ObsidianBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top Nothing OS Hardware Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_nothing_dots),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "ETA AQUILO PRO",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            letterSpacing = 1.5.sp,
                            color = PureWhite,
                        )
                        Text(
                            text = session?.let { "ID ${it.deviceId} · DIRECT MQTTS" }
                                ?: "3IROBOTIX CLOUD SETUP",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp,
                            color = TextMuted,
                        )
                    }
                }

                if (session != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Locate robot (find_device)
                        CircleGlassIconButton(
                            enabled = !isBusy,
                            onClick = {
                                val active = session ?: return@CircleGlassIconButton
                                scope.launch {
                                    isBusy = true
                                    isError = false
                                    statusMessage = "Pinging robot..."
                                    try {
                                        cloudClient.sendCommand(active, VacuumCommand.LOCATE, listenReplyMs = 2000L)
                                        statusMessage = "Locate chime sent to Aquilo PRO."
                                    } catch (e: Exception) {
                                        isError = true
                                        statusMessage = e.message ?: "Locate failed."
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = "Locate robot",
                                tint = PureWhite,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        // Refresh telemetry + rooms
                        CircleGlassIconButton(
                            enabled = !isBusy,
                            onClick = {
                                val active = session ?: return@CircleGlassIconButton
                                scope.launch {
                                    isBusy = true
                                    isError = false
                                    statusMessage = "Syncing telemetry & rooms..."
                                    try {
                                        syncTelemetryAndRooms(active, syncRooms = true)
                                        statusMessage = "Synced · ${telemetry.statusLabel} (${telemetry.quantity}%)"
                                    } catch (e: Exception) {
                                        isError = true
                                        statusMessage = e.message ?: "Sync failed."
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = PureWhite,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh",
                                    tint = PureWhite,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Live status / error toast strip
            statusMessage?.let { msg ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isError) Color(0x26D71921) else PodSurface)
                        .border(
                            1.dp,
                            if (isError) Color(0x88FF3B30) else HairlineStroke,
                            RoundedCornerShape(14.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isError) SignalRedBright else PureWhite)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = msg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = PureWhite,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            session?.let { activeSession ->
                // 1. HERO TESLA × NOTHING HARDWARE CARD
                NothingGlassCard {
                    val isLowBattery = telemetry.quantity in 0..20
                    val isCharging = telemetry.chargeState == 1 || telemetry.status == CachedTelemetry.STATUS_DOCKED
                    val isCleaning = telemetry.status == CachedTelemetry.STATUS_CLEANING
                    val isPaused = telemetry.status == CachedTelemetry.STATUS_PAUSED

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_aquilo_disc),
                            contentDescription = "ETA Aquilo PRO",
                            modifier = Modifier.size(56.dp),
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isLowBattery || isCleaning -> SignalRedBright
                                                else -> PureWhite
                                            }
                                        )
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Text(
                                    text = telemetry.statusLabel.uppercase(),
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 19.sp,
                                    letterSpacing = 1.sp,
                                    color = PureWhite,
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = telemetry.statusSubtitle,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp,
                                color = TextMuted,
                            )
                        }

                        // Tesla-style battery readout + 8-segment LED gauge
                        Column(horizontalAlignment = Alignment.End) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isCharging && telemetry.quantity in 0..100) {
                                    Icon(
                                        imageVector = Icons.Default.Bolt,
                                        contentDescription = "Charging",
                                        tint = PureWhite,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = if (telemetry.quantity in 0..100) "${telemetry.quantity}%" else "--%",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 24.sp,
                                    color = if (isLowBattery) SignalRedBright else PureWhite,
                                )
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            ComposeBatterySegments(quantity = telemetry.quantity, segments = 8)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = HairlineSubtle)
                    Spacer(modifier = Modifier.height(12.dp))

                    // Telemetry micro-metrics row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val areaText = if (telemetry.cleaningAreaTenths > 0) {
                            String.format(Locale.US, "%.1f m²", telemetry.cleaningAreaTenths / 100.0)
                        } else {
                            "-- m²"
                        }
                        val timeText = if (telemetry.cleaningTimeMinutes > 0) {
                            "${telemetry.cleaningTimeMinutes} MIN"
                        } else {
                            "-- MIN"
                        }
                        val mopText = if (telemetry.tankState == 1 && telemetry.clothState == 1) {
                            "READY"
                        } else if (telemetry.tankState == 1) {
                            "NO PAD"
                        } else {
                            "DRY"
                        }
                        MetricTile(label = "LAST AREA", value = areaText, modifier = Modifier.weight(1f))
                        MetricTile(label = "DURATION", value = timeText, modifier = Modifier.weight(1f))
                        MetricTile(label = "MOP UNIT", value = mopText, modifier = Modifier.weight(1f))
                    }

                    if (telemetry.lastErrorDetail.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "LAST ERROR: ${telemetry.lastErrorDetail}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = SignalRedBright,
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Primary Action Deck: Contextual CLEAN / PAUSE button + DOCK side by side
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Left primary button: shows CLEAN (or RESUME when paused), switches to PAUSE while cleaning
                        Button(
                            enabled = !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    isError = false
                                    if (isCleaning) {
                                        statusMessage = "Sending Pause..."
                                        try {
                                            cloudClient.sendCommand(
                                                session = activeSession,
                                                command = VacuumCommand.PAUSE,
                                                listenReplyMs = 2000L,
                                            )
                                            store.updateTelemetry(
                                                status = CachedTelemetry.STATUS_PAUSED,
                                                feedbackMessage = "",
                                                lastErrorDetail = "",
                                                touchTimestamp = true,
                                            )
                                            telemetry = store.getTelemetry()
                                            VacuumGlanceWidget.syncAndUpdateAll(context)
                                            statusMessage = "Vacuum paused."
                                        } catch (e: Exception) {
                                            isError = true
                                            statusMessage = e.message ?: "Pause failed."
                                        } finally {
                                            isBusy = false
                                        }
                                    } else {
                                        statusMessage = "Starting clean (${config.summaryBadge(rooms)})..."
                                        try {
                                            cloudClient.sendCommand(
                                                session = activeSession,
                                                command = VacuumCommand.CLEAN,
                                                config = config,
                                                listenReplyMs = 2000L,
                                            )
                                            store.updateTelemetry(
                                                status = CachedTelemetry.STATUS_CLEANING,
                                                feedbackMessage = "",
                                                lastErrorDetail = "",
                                                touchTimestamp = true,
                                            )
                                            telemetry = store.getTelemetry()
                                            VacuumGlanceWidget.syncAndUpdateAll(context)
                                            statusMessage = "Cleaning started · ${config.summaryBadge(rooms)}"
                                        } catch (e: Exception) {
                                            isError = true
                                            statusMessage = e.message ?: "Clean command failed."
                                        } finally {
                                            isBusy = false
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isCleaning) Color(0x28D71921) else PureWhite,
                                contentColor = if (isCleaning) PureWhite else InkBlack,
                            ),
                            border = if (isCleaning) BorderStroke(1.dp, SignalRedBright) else null,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1.35f)
                                .height(52.dp),
                        ) {
                            if (isCleaning) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(SignalRedBright)
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Icon(
                                    imageVector = Icons.Default.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "PAUSE",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    letterSpacing = 1.sp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isPaused) "RESUME" else "CLEAN",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    letterSpacing = 1.sp,
                                )
                            }
                        }

                        // DOCK button
                        val isDockedOrReturning = telemetry.status == CachedTelemetry.STATUS_DOCKED ||
                            telemetry.status == CachedTelemetry.STATUS_RETURNING
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    isError = false
                                    statusMessage = "Sending Dock..."
                                    try {
                                        cloudClient.sendCommand(
                                            session = activeSession,
                                            command = VacuumCommand.DOCK,
                                            listenReplyMs = 2000L,
                                        )
                                        store.updateTelemetry(
                                            status = CachedTelemetry.STATUS_RETURNING,
                                            feedbackMessage = "",
                                            lastErrorDetail = "",
                                            touchTimestamp = true,
                                        )
                                        telemetry = store.getTelemetry()
                                        VacuumGlanceWidget.syncAndUpdateAll(context)
                                        statusMessage = "Returning to dock."
                                    } catch (e: Exception) {
                                        isError = true
                                        statusMessage = e.message ?: "Dock failed."
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isDockedOrReturning) Color(0x55FFFFFF) else HairlineStroke,
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = PodSurface,
                                contentColor = PureWhite,
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(0.95f)
                                .height(52.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Home,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "DOCK",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 1.sp,
                            )
                        }
                    }
                }

                // 2. ROOM SELECTION CARD
                NothingGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "ROOMS",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 1.2.sp,
                                color = PureWhite,
                            )
                            Text(
                                text = if (config.selectedRoomIds.isEmpty()) {
                                    "FULL HOME AUTO CLEAN"
                                } else {
                                    "${config.selectedRoomIds.size} ROOM(S) SELECTED"
                                },
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = TextMuted,
                            )
                        }

                        TextButton(
                            enabled = !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    isError = false
                                    statusMessage = "Fetching rooms from map..."
                                    try {
                                        syncTelemetryAndRooms(activeSession, syncRooms = true)
                                        statusMessage = "Loaded ${rooms.size} rooms from robot."
                                    } catch (e: Exception) {
                                        isError = true
                                        statusMessage = e.message ?: "Could not load rooms."
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                        ) {
                            Text(
                                text = "SYNC MAP",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp,
                                color = TextSecondary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NothingChip(
                            label = "ALL ROOMS",
                            selected = config.selectedRoomIds.isEmpty(),
                            onClick = { updateConfig(config.copy(selectedRoomIds = emptyList())) },
                        )
                        for (room in rooms) {
                            val selected = room.id in config.selectedRoomIds
                            NothingChip(
                                label = room.name.uppercase(),
                                selected = selected,
                                onClick = {
                                    val updated = if (selected) {
                                        config.selectedRoomIds - room.id
                                    } else {
                                        config.selectedRoomIds + room.id
                                    }
                                    updateConfig(config.copy(selectedRoomIds = updated))
                                },
                            )
                        }
                    }

                    if (rooms.isEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap SYNC MAP to load your named rooms from the robot.",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = TextMuted,
                        )
                    }
                }

                // 3. CLEANING MODE, INTENSITY & PASSES CARD
                NothingGlassCard {
                    Text(
                        text = "CLEANING PROFILE",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 1.2.sp,
                        color = PureWhite,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "APPLIED TO BOTH IN-APP & WIDGET CLEAN",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        letterSpacing = 0.6.sp,
                        color = TextMuted,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Mode selector
                    SectionMiniLabel("MODE")
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CleanMode.entries.forEach { mode ->
                            NothingSegmentButton(
                                label = mode.shortLabel,
                                selected = config.mode == mode,
                                onClick = { updateConfig(config.copy(mode = mode)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    if (config.mode == CleanMode.ROOM_PREFS) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Uses per-room suction & water settings saved in the official ETA app's Customize map.",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = TextSecondary,
                        )
                    }

                    // Suction intensity (when vacuuming)
                    if (config.mode == CleanMode.VAC_ONLY || config.mode == CleanMode.VAC_AND_MOP) {
                        Spacer(modifier = Modifier.height(12.dp))
                        SectionMiniLabel("SUCTION POWER")
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(1 to "QUIET", 2 to "STANDARD", 3 to "STRONG", 4 to "MAX").forEach { (lvl, lbl) ->
                                NothingSegmentButton(
                                    label = lbl,
                                    selected = config.suctionLevel == lvl,
                                    onClick = { updateConfig(config.copy(suctionLevel = lvl)) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // Water level (when mopping)
                    if (config.mode == CleanMode.VAC_AND_MOP || config.mode == CleanMode.MOP_ONLY) {
                        Spacer(modifier = Modifier.height(12.dp))
                        SectionMiniLabel("WATER FLOW")
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(1 to "LOW", 2 to "MEDIUM", 3 to "HIGH").forEach { (lvl, lbl) ->
                                NothingSegmentButton(
                                    label = lbl,
                                    selected = config.waterLevel == lvl,
                                    onClick = { updateConfig(config.copy(waterLevel = lvl)) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // Passes (1x / 2x)
                    if (config.mode != CleanMode.ROOM_PREFS) {
                        Spacer(modifier = Modifier.height(12.dp))
                        SectionMiniLabel("PASSES")
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            NothingSegmentButton(
                                label = "1× SINGLE",
                                selected = config.passes == 1,
                                onClick = { updateConfig(config.copy(passes = 1)) },
                                modifier = Modifier.weight(1f),
                            )
                            NothingSegmentButton(
                                label = "2× DEEP",
                                selected = config.passes == 2,
                                onClick = { updateConfig(config.copy(passes = 2)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 4. TIMER / DELAYED SCHEDULE CARD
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
                            Text(
                                text = "TIMER / SCHEDULE",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 1.2.sp,
                                color = PureWhite,
                            )
                        }

                        if (telemetry.scheduledCleanAtMs > 0L) {
                            val timeStr = remember(telemetry.scheduledCleanAtMs) {
                                SimpleDateFormat("HH:mm", Locale.getDefault())
                                    .format(Date(telemetry.scheduledCleanAtMs))
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(0x2AD71921))
                                    .border(1.dp, SignalRedBright, RoundedCornerShape(999.dp))
                                    .clickable {
                                        scope.launch {
                                            ScheduledCleanWorker.cancel(context)
                                            telemetry = store.getTelemetry()
                                            statusMessage = "Scheduled clean canceled."
                                            isError = false
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "AT $timeStr",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = PureWhite,
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cancel timer",
                                    tint = PureWhite,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            15 to "+15M",
                            30 to "+30M",
                            60 to "+1H",
                            120 to "+2H",
                        ).forEach { (mins, lbl) ->
                            NothingSegmentButton(
                                label = lbl,
                                selected = false,
                                onClick = {
                                    scope.launch {
                                        val atMs = ScheduledCleanWorker.scheduleAfterDelay(
                                            context,
                                            mins * 60_000L,
                                        )
                                        telemetry = store.getTelemetry()
                                        val formatted = SimpleDateFormat("HH:mm", Locale.getDefault())
                                            .format(Date(atMs))
                                        statusMessage = "Scheduled ${config.summaryBadge(rooms)} for $formatted."
                                        isError = false
                                    }
                                },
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
                                { _, hourOfDay, minute ->
                                    val target = Calendar.getInstance().apply {
                                        set(Calendar.HOUR_OF_DAY, hourOfDay)
                                        set(Calendar.MINUTE, minute)
                                        set(Calendar.SECOND, 0)
                                        set(Calendar.MILLISECOND, 0)
                                        if (timeInMillis <= System.currentTimeMillis() + 5_000L) {
                                            add(Calendar.DAY_OF_YEAR, 1)
                                        }
                                    }
                                    val delayMs = target.timeInMillis - System.currentTimeMillis()
                                    scope.launch {
                                        val atMs = ScheduledCleanWorker.scheduleAfterDelay(context, delayMs)
                                        telemetry = store.getTelemetry()
                                        val formatted = SimpleDateFormat("HH:mm", Locale.getDefault())
                                            .format(Date(atMs))
                                        statusMessage = "Scheduled ${config.summaryBadge(rooms)} for $formatted."
                                        isError = false
                                    }
                                },
                                now.get(Calendar.HOUR_OF_DAY),
                                now.get(Calendar.MINUTE),
                                true,
                            ).show()
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineStroke),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = PodSurface,
                            contentColor = PureWhite,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "PICK EXACT TIME (HH:MM)",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            letterSpacing = 0.8.sp,
                        )
                    }
                }
            }

            // 5. PIN WIDGET + APP UPDATES + ACCOUNT CARD
            NothingGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val appWidgetManager = AppWidgetManager.getInstance(context)
                            val provider = ComponentName(context, VacuumWidgetReceiver::class.java)
                            if (appWidgetManager.isRequestPinAppWidgetSupported) {
                                val requested = appWidgetManager.requestPinAppWidget(provider, null, null)
                                isError = !requested
                                statusMessage = if (requested) {
                                    "Pin widget prompt sent to your launcher."
                                } else {
                                    "Launcher declined the pin request."
                                }
                            } else {
                                isError = true
                                statusMessage = "Add 'ETA Aquilo PRO' from your home-screen widgets picker."
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineStroke),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = PodSurface,
                            contentColor = PureWhite,
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "PIN WIDGET",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.6.sp,
                        )
                    }

                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                isError = false
                                statusMessage = "Checking GitHub for updates..."
                                try {
                                    val currentVer = context.packageManager
                                        .getPackageInfo(context.packageName, 0)
                                        .versionName ?: "1.0.0"
                                    val release = updater.checkLatestRelease(currentVer)
                                    if (!release.isNewer) {
                                        statusMessage = "Up to date (v$currentVer)."
                                    } else {
                                        statusMessage = "Downloading ${release.tagName}..."
                                        val apkFile = updater.downloadApk(context, release)
                                        statusMessage = "Opening installer for ${release.tagName}..."
                                        updater.installApk(context, apkFile)
                                    }
                                } catch (e: Exception) {
                                    isError = true
                                    statusMessage = e.message ?: "Update check failed."
                                } finally {
                                    isBusy = false
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineStroke),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = PodSurface,
                            contentColor = PureWhite,
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "UPDATE APP",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.6.sp,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = HairlineSubtle)
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAccountSection = !showAccountSection }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "ACCOUNT CREDENTIALS",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = PureWhite,
                        )
                        if (session != null) {
                            Text(
                                text = session?.email.orEmpty(),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = TextMuted,
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showAccountSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = TextSecondary,
                    )
                }

                AnimatedVisibility(visible = showAccountSection) {
                    Column(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PureWhite,
                            unfocusedBorderColor = HairlineStroke,
                            focusedTextColor = PureWhite,
                            unfocusedTextColor = PureWhite,
                            focusedLabelColor = PureWhite,
                            unfocusedLabelColor = TextMuted,
                            cursorColor = PureWhite,
                            focusedContainerColor = PodSurface,
                            unfocusedContainerColor = PodSurface,
                        )

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("EMAIL", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                            singleLine = true,
                            enabled = !isBusy,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("PASSWORD", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                            singleLine = true,
                            enabled = !isBusy,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            visualTransformation = if (showPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) {
                                            Icons.Default.VisibilityOff
                                        } else {
                                            Icons.Default.Visibility
                                        },
                                        contentDescription = null,
                                        tint = TextSecondary,
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Button(
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    isError = false
                                    statusMessage = "Authenticating with 3irobotix EU cloud..."
                                    try {
                                        val loggedIn = cloudClient.loginAndFetchDevice(email, password)
                                        store.saveSession(loggedIn)
                                        session = loggedIn
                                        TelemetryRefreshWorker.schedulePeriodic(context)

                                        statusMessage = "Connected (${loggedIn.deviceId}). Syncing telemetry & rooms..."
                                        runCatching { syncTelemetryAndRooms(loggedIn, syncRooms = true) }
                                        showAccountSection = false
                                        password = ""
                                        statusMessage = "Ready · Device ${loggedIn.deviceId} (${telemetry.statusLabel}, ${telemetry.quantity}%)"
                                    } catch (e: Exception) {
                                        isError = true
                                        statusMessage = e.message ?: "Connection failed."
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                            enabled = !isBusy && email.isNotBlank() && password.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PureWhite,
                                contentColor = InkBlack,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                        ) {
                            Text(
                                text = "TEST CONNECTION",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 1.sp,
                            )
                        }

                        if (session != null) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        store.clearSession()
                                        TelemetryRefreshWorker.cancelPeriodic(context)
                                        ScheduledCleanWorker.cancel(context)
                                        session = null
                                        rooms = emptyList()
                                        telemetry = store.getTelemetry()
                                        password = ""
                                        showAccountSection = true
                                        statusMessage = "Signed out and cleared encrypted credentials."
                                        isError = false
                                        VacuumGlanceWidget.syncAndUpdateAll(context)
                                    }
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) {
                                Text(
                                    text = "CLEAR SAVED CREDENTIALS",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = SignalRedBright,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun NothingGlassCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF16161A), Color(0xFF101013))
                )
            )
            .border(1.dp, HairlineStroke, RoundedCornerShape(24.dp))
            .padding(16.dp),
    ) {
        content()
    }
}

@Composable
private fun CircleGlassIconButton(
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(PodSurface)
            .border(1.dp, HairlineStroke, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            letterSpacing = 0.8.sp,
            color = TextMuted,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = PureWhite,
        )
    }
}

@Composable
private fun SectionMiniLabel(text: String) {
    Text(
        text = text,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        letterSpacing = 0.8.sp,
        color = TextMuted,
    )
}

@Composable
private fun NothingChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) PureWhite else PodSurface)
            .border(
                1.dp,
                if (selected) PureWhite else HairlineStroke,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 11.sp,
            color = if (selected) InkBlack else PureWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NothingSegmentButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) PureWhite else PodSurface)
            .border(
                1.dp,
                if (selected) PureWhite else HairlineStroke,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 10.sp,
            color = if (selected) InkBlack else PureWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ComposeBatterySegments(quantity: Int, segments: Int) {
    val clamped = quantity.coerceIn(0, 100)
    val filled = if (quantity < 0) 0 else ((clamped * segments + 50) / 100).coerceIn(
        if (clamped > 0) 1 else 0,
        segments,
    )
    val litColor = if (quantity in 0..20) SignalRedBright else PureWhite
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until segments) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(8.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i < filled) litColor else Color(0x28FFFFFF))
            )
        }
    }
}
