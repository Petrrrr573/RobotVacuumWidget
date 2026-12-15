package com.eta.aquilowidget.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eta.aquilowidget.cloud.MqttLogEntry
import com.eta.aquilowidget.cloud.VacuumCommand
import com.eta.aquilowidget.data.CachedSession
import com.eta.aquilowidget.data.CachedTelemetry
import com.eta.aquilowidget.data.FirmwareUpdateInfo
import com.eta.aquilowidget.data.VoicePackItem
import com.eta.aquilowidget.ui.theme.CardSurface
import com.eta.aquilowidget.ui.theme.HairlineStroke
import com.eta.aquilowidget.ui.theme.HairlineSubtle
import com.eta.aquilowidget.ui.theme.InkBlack
import com.eta.aquilowidget.ui.theme.MetricTile
import com.eta.aquilowidget.ui.theme.NothingGlassCard
import com.eta.aquilowidget.ui.theme.NothingScreenTopBar
import com.eta.aquilowidget.ui.theme.NothingSegmentButton
import com.eta.aquilowidget.ui.theme.NothingToggleRow
import com.eta.aquilowidget.ui.theme.ObsidianBg
import com.eta.aquilowidget.ui.theme.PodSurface
import com.eta.aquilowidget.ui.theme.PureWhite
import com.eta.aquilowidget.ui.theme.SectionMiniLabel
import com.eta.aquilowidget.ui.theme.SignalAmber
import com.eta.aquilowidget.ui.theme.SignalCyan
import com.eta.aquilowidget.ui.theme.SignalEmerald
import com.eta.aquilowidget.ui.theme.SignalRed
import com.eta.aquilowidget.ui.theme.SignalRedBright
import com.eta.aquilowidget.ui.theme.TextMuted
import com.eta.aquilowidget.ui.theme.TextSecondary
import com.eta.aquilowidget.ui.theme.WearProgressBar
import com.eta.aquilowidget.ui.theme.nothingTextFieldColors
import com.eta.aquilowidget.widget.VacuumWidgetReceiver
import kotlinx.coroutines.delay

// === 1. DUST COLLECTION SETTINGS ===
@Composable
fun DustCollectionScreen(
    telemetry: CachedTelemetry,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSetAutoDust: (Boolean) -> Unit,
    onSetEmptyFrequency: (Int) -> Unit,
    onEmptyDustNow: () -> Unit,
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
            title = "Dust Collection",
            subtitle = if (telemetry.dustAction > 0) "EMPTYING IN PROGRESS" else "BASE AUTO-EMPTY",
            onBack = onBack,
        )

        NothingGlassCard {
            NothingToggleRow(
                title = "Auto dust collection",
                subtitle = "Automatically empty the robot's dustbin into the base bag after cleaning.",
                checked = telemetry.dustAutoState,
                enabled = !isBusy,
                onCheckedChange = onSetAutoDust,
            )
            HorizontalDivider(color = HairlineSubtle)
            Spacer(modifier = Modifier.height(10.dp))
            SectionMiniLabel("EMPTYING FREQUENCY")
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1 to "EVERY CLEAN", 2 to "EVERY 2×", 3 to "EVERY 3×").forEach { (freq, lbl) ->
                    NothingSegmentButton(
                        label = lbl,
                        selected = telemetry.emptyBinType == freq,
                        enabled = !isBusy && telemetry.dustAutoState,
                        onClick = { onSetEmptyFrequency(freq) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                enabled = !isBusy,
                onClick = onEmptyDustNow,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("EMPTY DUSTBIN NOW", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

// === 2. VOICE & BROADCAST SETTINGS ===
@Composable
fun VoiceSettingsScreen(
    telemetry: CachedTelemetry,
    voicePacks: List<VoicePackItem>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSetVolume: (Int) -> Unit,
    onTestSound: () -> Unit,
    onRefreshVoicePacks: () -> Unit,
    onSelectVoicePack: (VoicePackItem) -> Unit,
) {
    var sliderVal by remember(telemetry.volume) { mutableFloatStateOf(telemetry.volume.coerceIn(0, 10).toFloat()) }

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
            title = "Voice & Volume",
            subtitle = "BROADCAST SETTINGS",
            onBack = onBack,
        )

        NothingGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (sliderVal.toInt() == 0) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = PureWhite,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    SectionMiniLabel("SPEAKER VOLUME", PureWhite)
                }
                Text(
                    text = if (sliderVal.toInt() == 0) "MUTED" else "${sliderVal.toInt()} / 10",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (sliderVal.toInt() == 0) SignalRedBright else PureWhite,
                )
            }

            Slider(
                value = sliderVal,
                onValueChange = { sliderVal = it },
                onValueChangeFinished = { onSetVolume(sliderVal.toInt()) },
                valueRange = 0f..10f,
                steps = 9,
                colors = SliderDefaults.colors(
                    thumbColor = PureWhite,
                    activeTrackColor = PureWhite,
                    inactiveTrackColor = PodSurface,
                ),
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = {
                        val next = if (sliderVal.toInt() == 0) 5 else 0
                        sliderVal = next.toFloat()
                        onSetVolume(next)
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HairlineStroke),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (sliderVal.toInt() == 0) "UNMUTE" else "MUTE", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = PureWhite)
                }
                Button(
                    enabled = !isBusy,
                    onClick = onTestSound,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                    modifier = Modifier.weight(1.3f),
                ) {
                    Text("TEST CHIME", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }

        NothingGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionMiniLabel("VOICE PACKS", PureWhite)
                TextButton(enabled = !isBusy, onClick = onRefreshVoicePacks) {
                    Text("LOAD LIST", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = TextSecondary)
                }
            }
            if (voicePacks.isEmpty()) {
                Text(
                    text = "Tap LOAD LIST to fetch available broadcast voice languages for your ETA Aquilo PRO.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = TextMuted,
                )
            } else {
                voicePacks.forEachIndexed { idx, vp ->
                    if (idx > 0) HorizontalDivider(color = HairlineSubtle)
                    val isCurrent = telemetry.voiceType == vp.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(vp.name, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = PureWhite)
                            val sub = listOf(vp.language, vp.sizeText).filter { it.isNotBlank() }.joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Text(sub, fontFamily = FontFamily.Monospace, fontSize = 9.sp, color = TextMuted)
                            }
                        }
                        if (isCurrent) {
                            Text("ACTIVE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = SignalEmerald)
                        } else {
                            TextButton(enabled = !isBusy, onClick = { onSelectVoicePack(vp) }) {
                                Text("APPLY", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = PureWhite)
                            }
                        }
                    }
                }
            }
        }
    }
}

// === 3. CONSUMABLES STATISTICS & RESET ===
@Composable
fun ConsumablesScreen(
    telemetry: CachedTelemetry,
    isBusy: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onResetConsumable: (id: Int, name: String) -> Unit,
) {
    var confirmReset by remember { mutableStateOf<Pair<Int, String>?>(null) }

    val items = listOf(
        ConsumableUiRow(1, "Main Roller Brush", telemetry.mainBrushMinutes, CachedTelemetry.MAIN_BRUSH_LIFE_MIN, "Clean hair weekly; replace every 6–12 months."),
        ConsumableUiRow(2, "Side Brush", telemetry.sideBrushMinutes, CachedTelemetry.SIDE_BRUSH_LIFE_MIN, "Inspect bristles monthly; replace every 3–6 months."),
        ConsumableUiRow(3, "HEPA Filter", telemetry.filterMinutes, CachedTelemetry.FILTER_LIFE_MIN, "Tap dust off regularly; replace every 3–6 months."),
        ConsumableUiRow(4, "Mop Pad", telemetry.mopLifeMinutes, CachedTelemetry.MOP_LIFE_MIN, "Rinse & air-dry; replace when fibers flatten."),
    )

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
            title = "Consumables",
            subtitle = "WEAR & MAINTENANCE TRACKER",
            onBack = onBack,
            actions = {
                TextButton(enabled = !isBusy, onClick = onRefresh) {
                    Text("SYNC", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = PureWhite)
                }
            },
        )

        for (item in items) {
            val pct = CachedTelemetry.remainingPercent(item.usedMin, item.maxMin)
            val remHours = CachedTelemetry.remainingHours(item.usedMin, item.maxMin)
            NothingGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name.uppercase(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PureWhite)
                        Text(
                            text = if (remHours >= 0) "$remHours h remaining (max ${item.maxMin / 60}h)" else "Sync telemetry to read wear",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = TextMuted,
                        )
                    }
                    Text(
                        text = if (pct >= 0) "$pct%" else "--%",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = when {
                            pct < 0 -> TextMuted
                            pct <= 15 -> SignalRedBright
                            pct <= 35 -> SignalAmber
                            else -> PureWhite
                        },
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                WearProgressBar(percent = pct)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(item.tip, fontFamily = FontFamily.Monospace, fontSize = 9.sp, color = TextSecondary, modifier = Modifier.weight(1f))
                    TextButton(
                        enabled = !isBusy,
                        onClick = { confirmReset = item.id to item.name },
                    ) {
                        Text("RESET", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = SignalRedBright)
                    }
                }
            }
        }
    }

    confirmReset?.let { (id, name) ->
        AlertDialog(
            onDismissRequest = { confirmReset = null },
            containerColor = CardSurface,
            title = { Text("RESET $name?", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PureWhite) },
            text = {
                Text(
                    "Only reset after installing a new or cleaned $name. This resets the wear timer on the robot back to 100%.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmReset = null
                        onResetConsumable(id, name)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                ) { Text("CONFIRM RESET", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = null }) { Text("CANCEL", fontFamily = FontFamily.Monospace, color = TextSecondary) }
            },
        )
    }
}

private data class ConsumableUiRow(
    val id: Int,
    val name: String,
    val usedMin: Int,
    val maxMin: Int,
    val tip: String,
)

// === 4. REMOTE CONTROL (MANUAL D-PAD DRIVE) ===
@Composable
fun RemoteControlScreen(
    telemetry: CachedTelemetry,
    isLiveConnected: Boolean,
    onBack: () -> Unit,
    onSendDirection: (Int) -> Unit,
    onSendCommand: (VacuumCommand) -> Unit,
) {
    // 0=none, 1=fwd, 2=left, 3=right, 4=back
    var heldDirection by remember { mutableIntStateOf(0) }

    // Continuous 300ms nudge loop while holding a direction button (matches RemoteControlView.LongTouchTask!)
    LaunchedEffect(heldDirection) {
        if (heldDirection in 1..4) {
            while (true) {
                onSendDirection(heldDirection)
                delay(320L)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        NothingScreenTopBar(
            title = "Remote Control",
            subtitle = if (isLiveConnected) "LIVE MQTTS · HOLD TO DRIVE" else "MANUAL D-PAD",
            onBack = {
                heldDirection = 0
                onSendDirection(0)
                onBack()
            },
        )

        NothingGlassCard {
            Row(modifier = Modifier.fillMaxWidth()) {
                MetricTile("STATUS", telemetry.statusLabel.uppercase(), modifier = Modifier.weight(1f))
                MetricTile("BATTERY", if (telemetry.quantity >= 0) "${telemetry.quantity}%" else "--%", modifier = Modifier.weight(1f))
                MetricTile(
                    "ACTIVE INPUT",
                    when (heldDirection) {
                        1 -> "FORWARD"
                        2 -> "TURN LEFT"
                        3 -> "TURN RIGHT"
                        4 -> "BACKWARD"
                        else -> "IDLE"
                    },
                    valueColor = if (heldDirection != 0) SignalRedBright else PureWhite,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Circular Industrial D-Pad
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DPadHoldButton(
                icon = Icons.Default.KeyboardArrowUp,
                label = "FWD",
                isHeld = heldDirection == 1,
                onPressChanged = { held -> heldDirection = if (held) 1 else 0 },
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DPadHoldButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    label = "LEFT",
                    isHeld = heldDirection == 2,
                    onPressChanged = { held -> heldDirection = if (held) 2 else 0 },
                )
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(Color(0x28D71921))
                        .border(1.5.dp, SignalRedBright, CircleShape)
                        .pointerInput(Unit) {
                            detectTapGestures {
                                heldDirection = 0
                                onSendDirection(0)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop", tint = PureWhite, modifier = Modifier.size(22.dp))
                        Text("STOP", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = PureWhite)
                    }
                }
                DPadHoldButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    label = "RIGHT",
                    isHeld = heldDirection == 3,
                    onPressChanged = { held -> heldDirection = if (held) 3 else 0 },
                )
            }
            DPadHoldButton(
                icon = Icons.Default.KeyboardArrowDown,
                label = "BACK",
                isHeld = heldDirection == 4,
                onPressChanged = { held -> heldDirection = if (held) 4 else 0 },
            )
        }

        // Bottom shortcuts: Locate + Dock
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { onSendCommand(VacuumCommand.LOCATE) },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineStroke),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = PodSurface, contentColor = PureWhite),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("LOCATE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            Button(
                onClick = {
                    heldDirection = 0
                    onSendCommand(VacuumCommand.DOCK)
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("RETURN DOCK", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun DPadHoldButton(
    icon: ImageVector,
    label: String,
    isHeld: Boolean,
    onPressChanged: (Boolean) -> Unit,
) {
    Box(
        modifier = Modifier
            .size(84.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (isHeld) PureWhite else PodSurface)
            .border(1.5.dp, if (isHeld) PureWhite else HairlineStroke, RoundedCornerShape(22.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onPressChanged(true)
                        try {
                            tryAwaitRelease()
                        } finally {
                            onPressChanged(false)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, tint = if (isHeld) InkBlack else PureWhite, modifier = Modifier.size(30.dp))
            Text(
                text = label,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = if (isHeld) InkBlack else TextSecondary,
            )
        }
    }
}

// === 5. DEVICE LEVELING CALIBRATION ===
@Composable
fun CalibrationScreen(
    isBusy: Boolean,
    onBack: () -> Unit,
    onCalibrate: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        NothingScreenTopBar(title = "Leveling Calibration", subtitle = "GYRO & SLOPE SENSOR", onBack = onBack)
        NothingGlassCard {
            Icon(Icons.Default.Straighten, contentDescription = null, tint = PureWhite, modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Place the vacuum-mop on a completely flat, level floor away from rugs or thresholds, then start calibration. Do not move the robot until it chimes.",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                enabled = !isBusy,
                onClick = onCalibrate,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text("START CALIBRATION", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

// === 6. FIRMWARE UPGRADE ===
@Composable
fun FirmwareScreen(
    telemetry: CachedTelemetry,
    firmwareInfo: FirmwareUpdateInfo?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onCheckFirmware: () -> Unit,
    onSetAutoUpgrade: (Boolean) -> Unit,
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
        NothingScreenTopBar(title = "Firmware Upgrade", subtitle = "ROBOT OTA", onBack = onBack)

        NothingGlassCard {
            SectionMiniLabel("INSTALLED FIRMWARE")
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = telemetry.firmware.ifBlank { "Sync telemetry to read version" },
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = PureWhite,
            )
            if (telemetry.firmwareCode > 0) {
                Text("BUILD CODE ${telemetry.firmwareCode}", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = TextMuted)
            }
            firmwareInfo?.let { info ->
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = HairlineSubtle)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (info.hasUpdate) "UPDATE AVAILABLE: ${info.latestVersion}" else "UP TO DATE (${info.latestVersion})",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = if (info.hasUpdate) SignalAmber else SignalEmerald,
                )
                if (info.releaseNotes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(info.releaseNotes, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = TextSecondary)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                enabled = !isBusy,
                onClick = onCheckFirmware,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text("CHECK FOR ROBOT UPDATE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }

        NothingGlassCard {
            NothingToggleRow(
                title = "Automatic firmware updates",
                subtitle = "Allow the robot to install updates overnight while docked.",
                checked = telemetry.autoUpgrade,
                enabled = !isBusy,
                onCheckedChange = onSetAutoUpgrade,
            )
        }
    }
}

// === 7. PRIVACY & AI SECURITY ===
@Composable
fun PrivacyAiScreen(
    telemetry: CachedTelemetry,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSetPrivacyFlag: (String, Boolean) -> Unit,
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
        NothingScreenTopBar(title = "Privacy & AI", subtitle = "RECOGNITION & SECURITY", onBack = onBack)

        NothingGlassCard {
            NothingToggleRow(
                title = "AI Obstacle Recognition",
                subtitle = "Detect & avoid cables, shoes, socks, scales and chair legs on the floor.",
                checked = telemetry.aiRecognize,
                enabled = !isBusy,
                onCheckedChange = { onSetPrivacyFlag("ai_recognize", it) },
            )
            HorizontalDivider(color = HairlineSubtle)
            Spacer(modifier = Modifier.height(10.dp))
            SectionMiniLabel("LOCAL CREDENTIAL SECURITY")
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Your 3irobotix tokens and account email are stored strictly on-device inside Android Keystore AES-256-GCM EncryptedSharedPreferences with pinned TLS certificates.",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = TextMuted,
            )
        }
    }
}

// === 8. MORE SETTINGS + LIVE MQTT DIAGNOSTICS CONSOLE ===
@Composable
fun MoreSettingsScreen(
    session: CachedSession,
    telemetry: CachedTelemetry,
    mqttLogs: List<MqttLogEntry>,
    isLiveConnected: Boolean,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSetProperty: (String, Any) -> Unit,
    onSyncTimezone: () -> Unit,
    onCheckAppUpdate: () -> Unit,
    onClearLogs: () -> Unit,
    onSendRawProbe: (method: String, paramsJson: String) -> Unit,
    onSignOut: () -> Unit,
    onShowMessage: (String, Boolean) -> Unit,
) {
    val context = LocalContext.current
    var rawService by remember { mutableStateOf("prop.get") }
    var rawParams by remember { mutableStateOf("""{"property":["status","quantity","fault","work_mode"]}""") }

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
        NothingScreenTopBar(title = "More Settings", subtitle = "ADVANCED & DIAGNOSTICS", onBack = onBack)

        // Robot behavior toggles
        NothingGlassCard {
            SectionMiniLabel("ROBOT BEHAVIOR", SignalCyan)
            Spacer(modifier = Modifier.height(6.dp))
            NothingToggleRow(
                title = "Child lock",
                subtitle = "Disable physical buttons on top of the vacuum-mop.",
                checked = telemetry.childLock,
                enabled = !isBusy,
                onCheckedChange = { onSetProperty("child_lock", if (it) 1 else 0) },
            )
            HorizontalDivider(color = HairlineSubtle)
            NothingToggleRow(
                title = "Resume after charging",
                subtitle = "Automatically resume unfinished cleaning once recharged.",
                checked = telemetry.brokenClean,
                enabled = !isBusy,
                onCheckedChange = { onSetProperty("broken_clean", if (it) 1 else 0) },
            )
            HorizontalDivider(color = HairlineSubtle)
            Spacer(modifier = Modifier.height(10.dp))
            SectionMiniLabel("MOPPING ROUTE PATTERN")
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NothingSegmentButton(
                    label = "STANDARD",
                    selected = telemetry.mopRoute == 0,
                    enabled = !isBusy,
                    onClick = { onSetProperty("mop_route", 0) },
                    modifier = Modifier.weight(1f),
                )
                NothingSegmentButton(
                    label = "Y-MOP DEEP",
                    selected = telemetry.mopRoute == 1,
                    enabled = !isBusy,
                    onClick = { onSetProperty("mop_route", 1) },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                enabled = !isBusy,
                onClick = onSyncTimezone,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineStroke),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("SYNC ROBOT TIMEZONE", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = PureWhite)
            }
        }

        // Widget & App OTA Updates
        NothingGlassCard {
            SectionMiniLabel("WIDGET & APP", SignalCyan)
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val awm = AppWidgetManager.getInstance(context)
                        val provider = ComponentName(context, VacuumWidgetReceiver::class.java)
                        if (awm.isRequestPinAppWidgetSupported) {
                            val ok = awm.requestPinAppWidget(provider, null, null)
                            onShowMessage(if (ok) "Pin widget prompt sent." else "Launcher declined pin.", !ok)
                        } else {
                            onShowMessage("Add 'ETA Aquilo PRO' from your home-screen widgets picker.", false)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HairlineStroke),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = PodSurface, contentColor = PureWhite),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("PIN WIDGET", fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                }
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = onCheckAppUpdate,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HairlineStroke),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = PodSurface, contentColor = PureWhite),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("UPDATE APP", fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                }
            }
        }

        // Hardware Network Info & Live MQTT Inspector
        NothingGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionMiniLabel("NETWORK & MQTT INSPECTOR", SignalCyan)
                Text(
                    text = if (isLiveConnected) "● LIVE" else "○ IDLE",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = if (isLiveConnected) SignalEmerald else TextMuted,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "SN: ${session.deviceId}\nMAC: ${telemetry.netMac.ifBlank { session.mac.ifBlank { "--" } }}\nIP: ${telemetry.netIp.ifBlank { "--" }} · RSSI: ${telemetry.netRssi.ifBlank { "--" }}\nMAP ID: ${telemetry.currentMapId} · FAULT: ${telemetry.fault} · WORK_MODE: ${telemetry.workMode}",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = TextSecondary,
            )

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = rawService,
                onValueChange = { rawService = it },
                label = { Text("METHOD (prop.get / prop.set / service.xxx)", fontFamily = FontFamily.Monospace, fontSize = 9.sp) },
                singleLine = true,
                colors = nothingTextFieldColors(),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = rawParams,
                onValueChange = { rawParams = it },
                label = { Text("PARAMS JSON", fontFamily = FontFamily.Monospace, fontSize = 9.sp) },
                maxLines = 3,
                colors = nothingTextFieldColors(),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !isBusy && rawService.isNotBlank(),
                    onClick = { onSendRawProbe(rawService.trim(), rawParams.trim()) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("SEND PROBE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                }
                OutlinedButton(
                    onClick = onClearLogs,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HairlineStroke),
                ) {
                    Text("CLEAR LOG", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = TextSecondary)
                }
            }

            if (mqttLogs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A0A0D))
                        .border(1.dp, HairlineSubtle, RoundedCornerShape(12.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    mqttLogs.take(15).forEach { log ->
                        Text(
                            text = "[${log.timestamp}] ${log.direction} ${log.topic}: ${log.payload.take(140)}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            color = if (log.direction == "TX") SignalCyan else TextSecondary,
                        )
                    }
                }
            }
        }

        // Account & Sign out
        NothingGlassCard {
            SectionMiniLabel("ACCOUNT", SignalCyan)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = session.email.ifBlank { "Signed in (${session.userId})" },
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = PureWhite,
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0x66FF3B30)),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0x18D71921), contentColor = SignalRedBright),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("SIGN OUT & CLEAR CREDENTIALS", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
