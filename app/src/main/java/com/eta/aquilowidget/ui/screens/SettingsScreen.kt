package com.eta.aquilowidget.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eta.aquilowidget.data.CachedSession
import com.eta.aquilowidget.data.CachedTelemetry
import com.eta.aquilowidget.ui.theme.CardSurface
import com.eta.aquilowidget.ui.theme.HairlineSubtle
import com.eta.aquilowidget.ui.theme.InkBlack
import com.eta.aquilowidget.ui.theme.NothingGlassCard
import com.eta.aquilowidget.ui.theme.NothingScreenTopBar
import com.eta.aquilowidget.ui.theme.NothingSettingRow
import com.eta.aquilowidget.ui.theme.ObsidianBg
import com.eta.aquilowidget.ui.theme.PureWhite
import com.eta.aquilowidget.ui.theme.SectionMiniLabel
import com.eta.aquilowidget.ui.theme.SignalAmber
import com.eta.aquilowidget.ui.theme.SignalCyan
import com.eta.aquilowidget.ui.theme.SignalRed
import com.eta.aquilowidget.ui.theme.SignalRedBright
import com.eta.aquilowidget.ui.theme.TextMuted
import com.eta.aquilowidget.ui.theme.TextSecondary
import com.eta.aquilowidget.ui.theme.nothingTextFieldColors

enum class AppScreen {
    HOME,
    SETTINGS,
    RECORDS,
    SCHEDULES,
    DND,
    CARPET,
    MAP_LIST,
    EDIT_AREA,
    VIRTUAL_WALLS,
    DUST_COLLECTION,
    VOICE,
    CONSUMABLES,
    CALIBRATION,
    REMOTE_CONTROL,
    FIRMWARE,
    PRIVACY_AI,
    MORE_SETTINGS,
}

/**
 * Full Settings Hub matching Screenshots 5 & 6 of the official ETA Aquilo app,
 * grouped into Cleaning management, Map management, Base management, Robot tools,
 * and General settings + Factory Reset.
 */
@Composable
fun SettingsScreen(
    session: CachedSession,
    telemetry: CachedTelemetry,
    scheduleCount: Int,
    onBack: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onOpenBaseStationSheet: () -> Unit,
    onLocateRobot: () -> Unit,
    onCreateMap: () -> Unit,
    onRenameRobot: (String) -> Unit,
    onFactoryReset: () -> Unit,
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    var newNameText by remember(session.deviceName) { mutableStateOf(session.deviceName) }
    var showCreateMapConfirm by remember { mutableStateOf(false) }
    var showFactoryResetConfirm by remember { mutableStateOf(false) }
    var factoryResetPhrase by remember { mutableStateOf("") }

    val lowestWear = telemetry.lowestConsumablePercent()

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
            title = "Settings",
            subtitle = session.deviceName.ifBlank { session.deviceId },
            onBack = onBack,
        )

        // 1. CLEANING MANAGEMENT (Screenshot 5)
        NothingGlassCard {
            SectionMiniLabel("Cleaning management", SignalCyan)
            Spacer(modifier = Modifier.height(6.dp))
            NothingSettingRow(
                title = "Records",
                subtitle = "Cleaning history & lifetime statistics",
                icon = Icons.Default.History,
                onClick = { onNavigate(AppScreen.RECORDS) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "Schedule",
                subtitle = if (scheduleCount > 0) "$scheduleCount schedule(s) configured" else "No schedule · tap to add or set timer",
                icon = Icons.Default.Schedule,
                accentDot = if (telemetry.scheduledCleanAtMs > 0L) SignalRedBright else null,
                onClick = { onNavigate(AppScreen.SCHEDULES) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "DND",
                subtitle = telemetry.dndSummary(),
                icon = Icons.Default.DoNotDisturbOn,
                onClick = { onNavigate(AppScreen.DND) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "Carpet cleaning mode",
                subtitle = buildString {
                    if (telemetry.carpetTurbo) append("Boost ON") else append("Boost OFF")
                    append(" · ")
                    if (telemetry.carpetAvoid) append("Avoid ON") else append("Avoid OFF")
                },
                icon = Icons.Default.Layers,
                onClick = { onNavigate(AppScreen.CARPET) },
            )
        }

        // 2. MAP MANAGEMENT (Screenshot 5)
        NothingGlassCard {
            SectionMiniLabel("Map management", SignalCyan)
            Spacer(modifier = Modifier.height(6.dp))
            NothingSettingRow(
                title = "Map list",
                subtitle = if (telemetry.mapNum > 0) "${telemetry.mapNum} map(s) stored" else "Switch, rename or delete floor maps",
                icon = Icons.Default.Map,
                onClick = { onNavigate(AppScreen.MAP_LIST) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "Edit area",
                subtitle = "Rename, split or merge rooms",
                icon = Icons.Default.GridView,
                onClick = { onNavigate(AppScreen.EDIT_AREA) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "Virtual wall / restricted area",
                subtitle = "Draw no-go zones, no-mop zones & wall lines",
                icon = Icons.Default.Block,
                onClick = { onNavigate(AppScreen.VIRTUAL_WALLS) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "Create map",
                subtitle = "Run fast LiDAR mapping exploration",
                icon = Icons.Default.AddLocationAlt,
                onClick = { showCreateMapConfirm = true },
            )
        }

        // 3. BASE MANAGEMENT (Screenshot 5)
        NothingGlassCard {
            SectionMiniLabel("Base management", SignalCyan)
            Spacer(modifier = Modifier.height(6.dp))
            NothingSettingRow(
                title = "Clean",
                subtitle = "Wash mops, air-dry, tanks & back-to-wash (${telemetry.washBackFrequency}m²)",
                icon = Icons.Default.WaterDrop,
                onClick = onOpenBaseStationSheet,
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "Dust collection settings",
                subtitle = if (telemetry.dustAutoState) "Auto-empty enabled" else "Manual empty only",
                icon = Icons.Default.DeleteSweep,
                onClick = { onNavigate(AppScreen.DUST_COLLECTION) },
            )
        }

        // 4. ROBOT TOOLS (Screenshot 6 top)
        NothingGlassCard {
            SectionMiniLabel("Device tools", SignalCyan)
            Spacer(modifier = Modifier.height(6.dp))
            NothingSettingRow(
                title = "Voice (broadcast) settings",
                subtitle = if (telemetry.volume == 0) "Muted" else "Volume ${telemetry.volume}/10",
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                onClick = { onNavigate(AppScreen.VOICE) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "Consumables statistics",
                subtitle = lowestWear?.let { "Lowest part at $it% remaining" } ?: "Brushes, HEPA filter & mop life",
                icon = Icons.Default.CleaningServices,
                accentDot = when {
                    lowestWear != null && lowestWear <= 15 -> SignalRedBright
                    lowestWear != null && lowestWear <= 35 -> SignalAmber
                    else -> null
                },
                onClick = { onNavigate(AppScreen.CONSUMABLES) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "Look for the vacuum-mop",
                subtitle = "Play audible chime to locate the robot",
                icon = Icons.Default.MyLocation,
                onClick = onLocateRobot,
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "Device leveling calibration",
                subtitle = "Calibrate gyroscope/slope sensor on flat floor",
                icon = Icons.Default.Straighten,
                onClick = { onNavigate(AppScreen.CALIBRATION) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "Remote control",
                subtitle = "Manual directional D-pad driving",
                icon = Icons.Default.Gamepad,
                onClick = { onNavigate(AppScreen.REMOTE_CONTROL) },
            )
        }

        // 5. GENERAL SETTINGS (Screenshot 6 bottom)
        NothingGlassCard {
            SectionMiniLabel("General settings", SignalCyan)
            Spacer(modifier = Modifier.height(6.dp))
            NothingSettingRow(
                title = "Robot name",
                subtitle = session.deviceName.ifBlank { session.deviceId },
                icon = Icons.Default.Edit,
                onClick = {
                    newNameText = session.deviceName.ifBlank { session.deviceId }
                    showRenameDialog = true
                },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "Firmware Upgrade",
                trailingText = telemetry.firmware.ifBlank { "Check" },
                icon = Icons.Default.SystemUpdate,
                onClick = { onNavigate(AppScreen.FIRMWARE) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "Privacy & AI Security",
                subtitle = if (telemetry.aiRecognize) "AI obstacle recognition ON" else "Privacy, AI recognition & encryption",
                icon = Icons.Default.Security,
                onClick = { onNavigate(AppScreen.PRIVACY_AI) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingSettingRow(
                title = "More settings",
                subtitle = "Child lock, resume, Y-mop, widget, app updates, MQTT console & account",
                icon = Icons.Default.Tune,
                onClick = { onNavigate(AppScreen.MORE_SETTINGS) },
            )
        }

        // FACTORY RESET BUTTON (Screenshot 6 footer)
        OutlinedButton(
            onClick = {
                factoryResetPhrase = ""
                showFactoryResetConfirm = true
            },
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0x66FF3B30)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color(0x18D71921),
                contentColor = SignalRedBright,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
        ) {
            Text(
                text = "FACTORY RESET",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 1.2.sp,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = CardSurface,
            title = {
                Text("RENAME ROBOT", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PureWhite)
            },
            text = {
                OutlinedTextField(
                    value = newNameText,
                    onValueChange = { newNameText = it },
                    label = { Text("ROBOT NAME", fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                    singleLine = true,
                    colors = nothingTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                )
            },
            confirmButton = {
                Button(
                    enabled = newNameText.isNotBlank(),
                    onClick = {
                        onRenameRobot(newNameText.trim())
                        showRenameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                ) {
                    Text("SAVE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("CANCEL", fontFamily = FontFamily.Monospace, color = TextSecondary)
                }
            },
        )
    }

    if (showCreateMapConfirm) {
        AlertDialog(
            onDismissRequest = { showCreateMapConfirm = false },
            containerColor = CardSurface,
            title = {
                Text("CREATE NEW MAP?", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PureWhite)
            },
            text = {
                Text(
                    "The robot will leave its base station to perform a quick LiDAR exploration run and build a new map. Keep interior doors open.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreateMapConfirm = false
                        onCreateMap()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                ) {
                    Text("START MAPPING", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateMapConfirm = false }) {
                    Text("CANCEL", fontFamily = FontFamily.Monospace, color = TextSecondary)
                }
            },
        )
    }

    if (showFactoryResetConfirm) {
        AlertDialog(
            onDismissRequest = { showFactoryResetConfirm = false },
            containerColor = CardSurface,
            title = {
                Text("FACTORY RESET ROBOT", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = SignalRedBright)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "WARNING: This erases maps, Wi-Fi settings, schedules and preferences on the robot itself. Type RESET to confirm.",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = TextSecondary,
                    )
                    OutlinedTextField(
                        value = factoryResetPhrase,
                        onValueChange = { factoryResetPhrase = it },
                        label = { Text("TYPE RESET", fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                        singleLine = true,
                        colors = nothingTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = factoryResetPhrase.equals("RESET", ignoreCase = true),
                    onClick = {
                        showFactoryResetConfirm = false
                        onFactoryReset()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalRed, contentColor = PureWhite),
                ) {
                    Text("FACTORY RESET", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFactoryResetConfirm = false }) {
                    Text("CANCEL", fontFamily = FontFamily.Monospace, color = TextSecondary)
                }
            },
        )
    }
}
