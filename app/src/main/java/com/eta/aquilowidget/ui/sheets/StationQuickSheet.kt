package com.eta.aquilowidget.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eta.aquilowidget.cloud.FaultCatalog
import com.eta.aquilowidget.cloud.VacuumCommand
import com.eta.aquilowidget.data.CachedTelemetry
import com.eta.aquilowidget.ui.theme.CardSurface
import com.eta.aquilowidget.ui.theme.HairlineStroke
import com.eta.aquilowidget.ui.theme.HairlineSubtle
import com.eta.aquilowidget.ui.theme.InkBlack
import com.eta.aquilowidget.ui.theme.MetricTile
import com.eta.aquilowidget.ui.theme.NothingSegmentButton
import com.eta.aquilowidget.ui.theme.NothingToggleRow
import com.eta.aquilowidget.ui.theme.PodSurface
import com.eta.aquilowidget.ui.theme.PureWhite
import com.eta.aquilowidget.ui.theme.SectionMiniLabel
import com.eta.aquilowidget.ui.theme.SignalEmerald
import com.eta.aquilowidget.ui.theme.SignalRedBright
import com.eta.aquilowidget.ui.theme.TextMuted

/**
 * Base Station Quick Control Sheet (triggered by the [S] map button in Screenshot 1
 * and reused from Settings -> Base Management).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationQuickSheet(
    telemetry: CachedTelemetry,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onStationCommand: (VacuumCommand) -> Unit,
    onSetWashBackFrequency: (Int) -> Unit,
    onSetAutoDust: (Boolean) -> Unit,
    onSetAirDryHours: (Int) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeStation = telemetry.activeStationLabel
    val remTime = FaultCatalog.formatDurationMinutes(telemetry.workTimeSurplusSec)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardSurface,
        contentColor = PureWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "BASE STATION",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 1.2.sp,
                        color = PureWhite,
                    )
                    Text(
                        text = activeStation?.let {
                            if (remTime.isNotEmpty()) "${it.uppercase()} · $remTime LEFT" else it.uppercase()
                        } ?: "STANDBY · READY",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = if (activeStation != null) SignalRedBright else TextMuted,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (activeStation != null) SignalRedBright else SignalEmerald),
                )
            }

            // Tank Status Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(PodSurface)
                    .border(1.dp, HairlineSubtle, RoundedCornerShape(14.dp))
                    .padding(vertical = 10.dp, horizontal = 8.dp),
            ) {
                val cleanTankOk = telemetry.cleanWaterTankState == 0
                val sewageTankOk = telemetry.sewageTankState == 0
                MetricTile(
                    label = "CLEAN WATER",
                    value = if (cleanTankOk) "OK" else "LOW / CHECK",
                    valueColor = if (cleanTankOk) PureWhite else SignalRedBright,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "DIRTY TANK",
                    value = if (sewageTankOk) "OK" else "FULL / CHECK",
                    valueColor = if (sewageTankOk) PureWhite else SignalRedBright,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "MOP PAD",
                    value = if (telemetry.clothState == 1) "FITTED" else "OFF",
                    modifier = Modifier.weight(1f),
                )
            }

            SectionMiniLabel("INSTANT BASE ACTIONS")

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    enabled = !isBusy,
                    onClick = { onStationCommand(VacuumCommand.EMPTY_DUST) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = InkBlack),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "EMPTY DUST",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    )
                }

                OutlinedButton(
                    enabled = !isBusy,
                    onClick = { onStationCommand(VacuumCommand.WASH_MOP) },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineStroke),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = PodSurface, contentColor = PureWhite),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Icon(Icons.Default.WaterDrop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "WASH MOP",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = { onStationCommand(VacuumCommand.DRY_MOP) },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineStroke),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = PodSurface, contentColor = PureWhite),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                ) {
                    Icon(Icons.Default.Air, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "AIR-DRY MOPS",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    )
                }

                if (activeStation != null) {
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = { onStationCommand(VacuumCommand.STOP_STATION) },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SignalRedBright),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0x28D71921),
                            contentColor = PureWhite,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "STOP BASE",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                        )
                    }
                }
            }

            HorizontalDivider(color = HairlineSubtle)

            NothingToggleRow(
                title = "Auto dust collection",
                subtitle = "Automatically empty robot bin on return to dock",
                checked = telemetry.dustAutoState,
                enabled = !isBusy,
                onCheckedChange = onSetAutoDust,
            )

            SectionMiniLabel("MOP BACK-TO-WASH INTERVAL (${telemetry.washBackFrequency} m²)")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(6, 8, 10, 12).forEach { sqm ->
                    NothingSegmentButton(
                        label = "${sqm}m²",
                        selected = telemetry.washBackFrequency == sqm,
                        enabled = !isBusy,
                        onClick = { onSetWashBackFrequency(sqm) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            SectionMiniLabel("AIR-DRY DURATION (${telemetry.airdryFrequencyHours}H)")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(2, 3, 4, 6, 8).forEach { hrs ->
                    NothingSegmentButton(
                        label = "${hrs}H",
                        selected = telemetry.airdryFrequencyHours == hrs,
                        enabled = !isBusy,
                        onClick = { onSetAirDryHours(hrs) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
