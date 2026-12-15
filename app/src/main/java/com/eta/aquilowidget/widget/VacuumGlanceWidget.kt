package com.eta.aquilowidget.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.eta.aquilowidget.R
import com.eta.aquilowidget.cloud.VacuumCommand
import com.eta.aquilowidget.data.CachedTelemetry
import com.eta.aquilowidget.data.CredentialStore
import com.eta.aquilowidget.service.VacuumCommandService
import com.eta.aquilowidget.ui.MainActivity
import com.eta.aquilowidget.worker.TelemetryRefreshWorker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val COMMAND_PARAM_KEY = ActionParameters.Key<String>("vacuum_command")
private val ROOM_ID_PARAM_KEY = ActionParameters.Key<Int>("room_id")

private val PREF_IS_SIGNED_IN = booleanPreferencesKey("is_signed_in")
private val PREF_STATUS = intPreferencesKey("status")
private val PREF_FAULT = intPreferencesKey("fault")
private val PREF_QUANTITY = intPreferencesKey("quantity")
private val PREF_CHARGE_STATE = intPreferencesKey("charge_state")
private val PREF_AREA_TENTHS = intPreferencesKey("area_tenths")
private val PREF_TIME_MIN = intPreferencesKey("time_min")
private val PREF_STATION_ACT = intPreferencesKey("station_act")
private val PREF_DUST_ACTION = intPreferencesKey("dust_action")
private val PREF_LOWEST_WEAR = intPreferencesKey("lowest_wear")
private val PREF_FEEDBACK = stringPreferencesKey("feedback")
private val PREF_IS_REFRESHING = booleanPreferencesKey("is_refreshing")
private val PREF_CONFIG_BADGE = stringPreferencesKey("config_badge")
private val PREF_MODE_SHORT = stringPreferencesKey("mode_short")
private val PREF_ROOMS_COMPACT = stringPreferencesKey("rooms_compact") // "id:name|id:name"
private val PREF_SCHEDULED_AT = longPreferencesKey("scheduled_at")
private val PREF_TICK = longPreferencesKey("update_tick")

// Nothing OS × Tesla industrial monochrome palette
private val NothingWhite = Color(0xFFFFFFFF)
private val NothingInk = Color(0xFF0E0E10)
private val NothingTextSecondary = Color(0xAAFFFFFF)
private val NothingTextMuted = Color(0x66FFFFFF)
private val NothingSignalRed = Color(0xFFD71921)
private val NothingRedGlow = Color(0xFFFF3B30)
private val NothingAmber = Color(0xFFFFB020)
private val NothingSegmentEmpty = Color(0x28FFFFFF)

private data class WidgetRoomChip(val id: Int, val name: String)

class VacuumGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = CredentialStore(context)
        val initialSignedIn = store.getSession() != null
        val initialTelemetry = store.getTelemetry()
        val initialRooms = store.getRooms()
        val initialCfg = store.getCleaningConfig()
        val initialBadge = initialCfg.summaryBadge(initialRooms)
        val initialRoomsCompact = encodeRoomsCompact(initialRooms)

        provideContent {
            val prefs = currentState<Preferences>()
            val isSignedIn = prefs[PREF_IS_SIGNED_IN] ?: initialSignedIn
            val scheduledAt = prefs[PREF_SCHEDULED_AT] ?: initialTelemetry.scheduledCleanAtMs
            val validScheduledAt = if (scheduledAt > System.currentTimeMillis()) scheduledAt else 0L
            val telemetry = CachedTelemetry(
                status = prefs[PREF_STATUS] ?: initialTelemetry.status,
                fault = prefs[PREF_FAULT] ?: initialTelemetry.fault,
                quantity = prefs[PREF_QUANTITY] ?: initialTelemetry.quantity,
                chargeState = prefs[PREF_CHARGE_STATE] ?: initialTelemetry.chargeState,
                cleaningAreaTenths = prefs[PREF_AREA_TENTHS] ?: initialTelemetry.cleaningAreaTenths,
                cleaningTimeMinutes = prefs[PREF_TIME_MIN] ?: initialTelemetry.cleaningTimeMinutes,
                stationAct = prefs[PREF_STATION_ACT] ?: initialTelemetry.stationAct,
                dustAction = prefs[PREF_DUST_ACTION] ?: initialTelemetry.dustAction,
                feedbackMessage = prefs[PREF_FEEDBACK] ?: initialTelemetry.feedbackMessage,
                isRefreshing = prefs[PREF_IS_REFRESHING] ?: initialTelemetry.isRefreshing,
                scheduledCleanAtMs = validScheduledAt,
            )
            val configBadge = prefs[PREF_CONFIG_BADGE] ?: initialBadge
            val modeShort = prefs[PREF_MODE_SHORT] ?: initialCfg.mode.shortLabel
            val lowestWear = prefs[PREF_LOWEST_WEAR] ?: (initialTelemetry.lowestConsumablePercent() ?: -1)
            val quickRooms = decodeRoomsCompact(prefs[PREF_ROOMS_COMPACT] ?: initialRoomsCompact)

            GlanceTheme {
                NothingAquiloWidget(
                    isSignedIn = isSignedIn,
                    telemetry = telemetry,
                    configBadge = configBadge,
                    modeShort = modeShort,
                    lowestWear = lowestWear,
                    quickRooms = quickRooms,
                )
            }
        }
    }

    companion object {
        private fun encodeRoomsCompact(rooms: List<com.eta.aquilowidget.data.VacuumRoom>): String =
            rooms.take(4).joinToString("|") { "${it.id}:${it.name.replace("|", "").replace(":", "").take(10)}" }

        private fun decodeRoomsCompact(raw: String): List<WidgetRoomChip> {
            if (raw.isBlank()) return emptyList()
            return raw.split("|").mapNotNull { entry ->
                val parts = entry.split(":")
                val rid = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                val name = parts.getOrNull(1)?.trim().orEmpty()
                if (name.isEmpty()) null else WidgetRoomChip(rid, name)
            }
        }

        suspend fun syncAndUpdateAll(context: Context) {
            val appContext = context.applicationContext
            val store = CredentialStore(appContext)
            val isSignedIn = store.getSession() != null
            val telemetry = store.getTelemetry()
            val rooms = store.getRooms()
            val cfg = store.getCleaningConfig()
            val configBadge = cfg.summaryBadge(rooms)
            val roomsCompact = encodeRoomsCompact(rooms)
            val lowestWear = telemetry.lowestConsumablePercent() ?: -1
            val now = System.currentTimeMillis()

            val widget = VacuumGlanceWidget()
            val manager = GlanceAppWidgetManager(appContext)
            val glanceIds = manager.getGlanceIds(VacuumGlanceWidget::class.java)
            for (glanceId in glanceIds) {
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[PREF_IS_SIGNED_IN] = isSignedIn
                        this[PREF_STATUS] = telemetry.status
                        this[PREF_FAULT] = telemetry.fault
                        this[PREF_QUANTITY] = telemetry.quantity
                        this[PREF_CHARGE_STATE] = telemetry.chargeState
                        this[PREF_AREA_TENTHS] = telemetry.cleaningAreaTenths
                        this[PREF_TIME_MIN] = telemetry.cleaningTimeMinutes
                        this[PREF_STATION_ACT] = telemetry.stationAct
                        this[PREF_DUST_ACTION] = telemetry.dustAction
                        this[PREF_LOWEST_WEAR] = lowestWear
                        this[PREF_FEEDBACK] = telemetry.feedbackMessage
                        this[PREF_IS_REFRESHING] = telemetry.isRefreshing
                        this[PREF_CONFIG_BADGE] = configBadge
                        this[PREF_MODE_SHORT] = cfg.mode.shortLabel
                        this[PREF_ROOMS_COMPACT] = roomsCompact
                        this[PREF_SCHEDULED_AT] = telemetry.scheduledCleanAtMs
                        this[PREF_TICK] = now
                    }
                }
                widget.update(appContext, glanceId)
            }
        }
    }
}

@Composable
private fun NothingAquiloWidget(
    isSignedIn: Boolean,
    telemetry: CachedTelemetry,
    configBadge: String,
    modeShort: String,
    lowestWear: Int,
    quickRooms: List<WidgetRoomChip>,
) {
    val size = LocalSize.current
    when {
        size.height >= 205.dp -> LargeCommandCenterWidget(
            isSignedIn = isSignedIn,
            telemetry = telemetry,
            configBadge = configBadge,
            modeShort = modeShort,
            lowestWear = lowestWear,
            quickRooms = quickRooms,
            widgetWidth = size.width,
        )
        size.height >= 110.dp -> ExpandedTeslaNothingCard(
            isSignedIn = isSignedIn,
            telemetry = telemetry,
            configBadge = configBadge,
            widgetWidth = size.width,
        )
        else -> CompactNothingBarCard(
            isSignedIn = isSignedIn,
            telemetry = telemetry,
            widgetWidth = size.width,
        )
    }
}

@Composable
private fun CompactNothingBarCard(
    isSignedIn: Boolean,
    telemetry: CachedTelemetry,
    widgetWidth: Dp,
) {
    val showSegments = widgetWidth >= 255.dp
    val isLowBattery = telemetry.quantity in 0..20
    val isCharging = telemetry.chargeState == 1 || telemetry.status == CachedTelemetry.STATUS_DOCKED
    val isCleaning = telemetry.status == CachedTelemetry.STATUS_CLEANING

    val statusDotColor = resolveStatusDotColor(isSignedIn, telemetry, isLowBattery)
    val statusHeadline = when {
        !isSignedIn -> "TAP TO SIGN IN"
        telemetry.isRefreshing -> "SYNCING..."
        telemetry.feedbackMessage.isNotBlank() -> telemetry.feedbackMessage.uppercase()
        telemetry.hasActionableFault -> telemetry.activeFaultInfo?.title?.uppercase() ?: "ALERT"
        else -> telemetry.statusLabel.uppercase()
    }
    val batteryText = if (telemetry.quantity in 0..100) "${telemetry.quantity}%" else "--%"

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_bg_nothing))
            .cornerRadius(24.dp)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity<MainActivity>()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_nothing_dots),
                    contentDescription = "ETA Aquilo PRO",
                    modifier = GlanceModifier.size(13.dp),
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Box(
                    modifier = GlanceModifier
                        .size(6.dp)
                        .cornerRadius(3.dp)
                        .background(ColorProvider(statusDotColor)),
                ) {}
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = statusHeadline,
                    style = TextStyle(
                        color = ColorProvider(if (telemetry.hasActionableFault) NothingRedGlow else NothingWhite),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                )
            }

            if (isSignedIn) {
                Row(
                    modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showSegments) {
                        SegmentedBatteryGauge(telemetry.quantity, 5, 3.dp, 9.dp)
                        Spacer(modifier = GlanceModifier.width(5.dp))
                    }
                    if (isCharging && telemetry.quantity in 0..100) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_bolt),
                            contentDescription = "Charging",
                            colorFilter = ColorFilter.tint(ColorProvider(NothingWhite)),
                            modifier = GlanceModifier.size(10.dp),
                        )
                        Spacer(modifier = GlanceModifier.width(2.dp))
                    }
                    Text(
                        text = batteryText,
                        style = TextStyle(
                            color = ColorProvider(if (isLowBattery) NothingRedGlow else NothingWhite),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        ),
                        maxLines = 1,
                    )
                }
                Spacer(modifier = GlanceModifier.width(7.dp))
            }

            RefreshIconButton(isRefreshing = telemetry.isRefreshing, size = 24.dp, iconSize = 13.dp)
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        PrimaryActionDeckRow(telemetry = telemetry, height = 30.dp)
    }
}

@Composable
private fun ExpandedTeslaNothingCard(
    isSignedIn: Boolean,
    telemetry: CachedTelemetry,
    configBadge: String,
    widgetWidth: Dp,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_bg_nothing))
            .cornerRadius(24.dp)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetHeaderRow(telemetry = telemetry)
        Spacer(modifier = GlanceModifier.height(6.dp))
        TelemetryPodBox(
            isSignedIn = isSignedIn,
            telemetry = telemetry,
            configBadge = configBadge,
            widgetWidth = widgetWidth,
            modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
        )
        Spacer(modifier = GlanceModifier.height(8.dp))
        PrimaryActionDeckRow(telemetry = telemetry, height = 40.dp)
    }
}

/**
 * Large 4x3 / 4x4 Nothing OS Command Center Widget:
 * Includes telemetry pod + live area/time, quick mode-cycle / Empty Dust / Wash Mop / Locate bar,
 * one-tap room chips directly on the home screen, fault/wear indicator, and Clean/Pause + Dock deck.
 */
@Composable
private fun LargeCommandCenterWidget(
    isSignedIn: Boolean,
    telemetry: CachedTelemetry,
    configBadge: String,
    modeShort: String,
    lowestWear: Int,
    quickRooms: List<WidgetRoomChip>,
    widgetWidth: Dp,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_bg_nothing))
            .cornerRadius(24.dp)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetHeaderRow(telemetry = telemetry)

        Spacer(modifier = GlanceModifier.height(7.dp))

        TelemetryPodBox(
            isSignedIn = isSignedIn,
            telemetry = telemetry,
            configBadge = configBadge,
            widgetWidth = widgetWidth,
            modifier = GlanceModifier.fillMaxWidth().height(58.dp),
        )

        Spacer(modifier = GlanceModifier.height(7.dp))

        // Quick Utility Strip: Mode Cycle | Empty Dust | Wash Mop | Locate
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniUtilityChip(
                label = modeShort,
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionRunCallback<CycleModeAction>()),
            )
            Spacer(modifier = GlanceModifier.width(5.dp))
            MiniUtilityChip(
                label = "EMPTY",
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(
                        actionRunCallback<VacuumCommandAction>(
                            actionParametersOf(COMMAND_PARAM_KEY to VacuumCommand.EMPTY_DUST.name)
                        )
                    ),
            )
            Spacer(modifier = GlanceModifier.width(5.dp))
            MiniUtilityChip(
                label = "WASH",
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(
                        actionRunCallback<VacuumCommandAction>(
                            actionParametersOf(COMMAND_PARAM_KEY to VacuumCommand.WASH_MOP.name)
                        )
                    ),
            )
            Spacer(modifier = GlanceModifier.width(5.dp))
            MiniUtilityChip(
                label = "FIND",
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(
                        actionRunCallback<VacuumCommandAction>(
                            actionParametersOf(COMMAND_PARAM_KEY to VacuumCommand.LOCATE.name)
                        )
                    ),
            )
        }

        // One-Tap Room Cleaning Chips (if rooms synced)
        if (isSignedIn && quickRooms.isNotEmpty()) {
            Spacer(modifier = GlanceModifier.height(7.dp))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                quickRooms.take(3).forEachIndexed { idx, room ->
                    if (idx > 0) Spacer(modifier = GlanceModifier.width(5.dp))
                    Box(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .height(28.dp)
                            .background(ImageProvider(R.drawable.widget_pod_glass))
                            .cornerRadius(10.dp)
                            .clickable(
                                actionRunCallback<CleanRoomAction>(
                                    actionParametersOf(ROOM_ID_PARAM_KEY to room.id)
                                )
                            )
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = room.name.uppercase(),
                            style = TextStyle(
                                color = ColorProvider(NothingWhite),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Alert or Wear Health Mini-Strip
        val footerText = when {
            telemetry.hasActionableFault -> "⚠ ${telemetry.activeFaultInfo?.title?.uppercase() ?: "CHECK ROBOT"}"
            lowestWear in 0..25 -> "MAINTENANCE · CONSUMABLE AT $lowestWear%"
            else -> null
        }
        if (footerText != null) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            Text(
                text = footerText,
                style = TextStyle(
                    color = ColorProvider(if (telemetry.hasActionableFault) NothingRedGlow else NothingAmber),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                ),
                maxLines = 1,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .clickable(actionStartActivity<MainActivity>()),
            )
        }

        Spacer(modifier = GlanceModifier.defaultWeight())
        Spacer(modifier = GlanceModifier.height(7.dp))

        PrimaryActionDeckRow(telemetry = telemetry, height = 40.dp)
    }
}

@Composable
private fun WidgetHeaderRow(telemetry: CachedTelemetry) {
    val areaDur = if (telemetry.cleaningAreaTenths > 0 || telemetry.cleaningTimeMinutes > 0) {
        String.format(Locale.US, "%.1fm² · %d'", telemetry.cleaningAreaTenths / 100.0, telemetry.cleaningTimeMinutes)
    } else {
        ""
    }
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_nothing_dots),
                contentDescription = null,
                modifier = GlanceModifier.size(13.dp),
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = "ETA AQUILO PRO",
                style = TextStyle(
                    color = ColorProvider(NothingTextSecondary),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                ),
                maxLines = 1,
            )
        }
        if (areaDur.isNotEmpty()) {
            Text(
                text = areaDur,
                style = TextStyle(
                    color = ColorProvider(NothingTextMuted),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.width(7.dp))
        }
        RefreshIconButton(isRefreshing = telemetry.isRefreshing, size = 22.dp, iconSize = 12.dp)
    }
}

@Composable
private fun TelemetryPodBox(
    isSignedIn: Boolean,
    telemetry: CachedTelemetry,
    configBadge: String,
    widgetWidth: Dp,
    modifier: GlanceModifier,
) {
    val isLowBattery = telemetry.quantity in 0..20
    val isCharging = telemetry.chargeState == 1 || telemetry.status == CachedTelemetry.STATUS_DOCKED
    val statusDotColor = resolveStatusDotColor(isSignedIn, telemetry, isLowBattery)
    val statusTitle = when {
        !isSignedIn -> "OFFLINE"
        telemetry.isRefreshing -> "SYNCING"
        else -> telemetry.statusLabel.uppercase()
    }
    val subtitle = when {
        !isSignedIn -> "TAP TO SIGN IN"
        telemetry.isRefreshing -> "POLLING MQTTS..."
        telemetry.feedbackMessage.isNotBlank() -> telemetry.feedbackMessage.uppercase()
        telemetry.hasActionableFault -> telemetry.activeFaultInfo?.title?.uppercase() ?: "CHECK ROBOT"
        telemetry.scheduledCleanAtMs > 0L -> {
            val t = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(telemetry.scheduledCleanAtMs))
            "TIMER $t · $configBadge"
        }
        else -> configBadge
    }
    val batteryText = if (telemetry.quantity in 0..100) "${telemetry.quantity}%" else "--%"

    Row(
        modifier = modifier
            .background(ImageProvider(R.drawable.widget_pod_glass))
            .cornerRadius(14.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_aquilo_disc),
            contentDescription = "Robot Vacuum",
            modifier = GlanceModifier.size(34.dp),
        )
        Spacer(modifier = GlanceModifier.width(9.dp))
        Column(
            modifier = GlanceModifier.defaultWeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = GlanceModifier
                        .size(6.dp)
                        .cornerRadius(3.dp)
                        .background(ColorProvider(statusDotColor)),
                ) {}
                Spacer(modifier = GlanceModifier.width(5.dp))
                Text(
                    text = statusTitle,
                    style = TextStyle(
                        color = ColorProvider(NothingWhite),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                )
            }
            Spacer(modifier = GlanceModifier.height(1.dp))
            Text(
                text = subtitle,
                style = TextStyle(
                    color = ColorProvider(
                        if (telemetry.scheduledCleanAtMs > 0L || telemetry.hasActionableFault) NothingRedGlow else NothingTextMuted
                    ),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                ),
                maxLines = 1,
            )
        }
        if (isSignedIn) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isCharging && telemetry.quantity in 0..100) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_bolt),
                            contentDescription = "Charging",
                            colorFilter = ColorFilter.tint(ColorProvider(NothingWhite)),
                            modifier = GlanceModifier.size(11.dp),
                        )
                        Spacer(modifier = GlanceModifier.width(2.dp))
                    }
                    Text(
                        text = batteryText,
                        style = TextStyle(
                            color = ColorProvider(if (isLowBattery) NothingRedGlow else NothingWhite),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        ),
                        maxLines = 1,
                    )
                }
                Spacer(modifier = GlanceModifier.height(3.dp))
                SegmentedBatteryGauge(
                    quantity = telemetry.quantity,
                    segments = if (widgetWidth >= 260.dp) 8 else 5,
                    barWidth = 4.dp,
                    barHeight = 5.dp,
                )
            }
        }
    }
}

@Composable
private fun PrimaryActionDeckRow(telemetry: CachedTelemetry, height: Dp) {
    val isCleaning = telemetry.status == CachedTelemetry.STATUS_CLEANING
    val isPaused = telemetry.status == CachedTelemetry.STATUS_PAUSED
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isCleaning) {
            NothingPillButton(
                label = "PAUSE",
                iconRes = R.drawable.ic_pause,
                bgDrawable = R.drawable.widget_btn_signal,
                contentColor = NothingWhite,
                showRedDot = true,
                command = VacuumCommand.PAUSE,
                height = height,
                modifier = GlanceModifier.defaultWeight(),
            )
        } else {
            NothingPillButton(
                label = if (isPaused) "RESUME" else "CLEAN",
                iconRes = R.drawable.ic_play,
                bgDrawable = R.drawable.widget_btn_active,
                contentColor = NothingInk,
                showRedDot = false,
                command = VacuumCommand.CLEAN,
                height = height,
                modifier = GlanceModifier.defaultWeight(),
            )
        }
        Spacer(modifier = GlanceModifier.width(8.dp))
        NothingPillButton(
            label = "DOCK",
            iconRes = R.drawable.ic_dock,
            bgDrawable = R.drawable.widget_btn_glass,
            contentColor = Color(0xEBFFFFFF),
            showRedDot = false,
            command = VacuumCommand.DOCK,
            height = height,
            modifier = GlanceModifier.defaultWeight(),
        )
    }
}

@Composable
private fun MiniUtilityChip(label: String, modifier: GlanceModifier) {
    Box(
        modifier = modifier
            .height(28.dp)
            .background(ImageProvider(R.drawable.widget_btn_glass))
            .cornerRadius(10.dp)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = ColorProvider(NothingWhite),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun RefreshIconButton(isRefreshing: Boolean, size: Dp, iconSize: Dp) {
    Box(
        modifier = GlanceModifier
            .size(size)
            .background(ImageProvider(R.drawable.widget_btn_circle_glass))
            .cornerRadius(size / 2)
            .clickable(actionRunCallback<RefreshTelemetryAction>()),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_refresh),
            contentDescription = "Refresh status",
            colorFilter = ColorFilter.tint(
                ColorProvider(if (isRefreshing) NothingRedGlow else NothingWhite)
            ),
            modifier = GlanceModifier.size(iconSize),
        )
    }
}

@Composable
private fun NothingPillButton(
    label: String,
    iconRes: Int,
    bgDrawable: Int,
    contentColor: Color,
    showRedDot: Boolean,
    command: VacuumCommand,
    height: Dp,
    modifier: GlanceModifier = GlanceModifier,
) {
    Row(
        modifier = modifier
            .height(height)
            .background(ImageProvider(bgDrawable))
            .cornerRadius(14.dp)
            .clickable(
                actionRunCallback<VacuumCommandAction>(
                    actionParametersOf(COMMAND_PARAM_KEY to command.name)
                )
            )
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showRedDot) {
            Box(
                modifier = GlanceModifier
                    .size(5.dp)
                    .cornerRadius(2.5.dp)
                    .background(ColorProvider(NothingRedGlow)),
            ) {}
            Spacer(modifier = GlanceModifier.width(5.dp))
        } else {
            Image(
                provider = ImageProvider(iconRes),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(contentColor)),
                modifier = GlanceModifier.size(12.dp),
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
        }
        Text(
            text = label,
            style = TextStyle(
                color = ColorProvider(contentColor),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun SegmentedBatteryGauge(
    quantity: Int,
    segments: Int,
    barWidth: Dp,
    barHeight: Dp,
) {
    val clamped = quantity.coerceIn(0, 100)
    val filledCount = if (quantity < 0) 0 else ((clamped * segments + 50) / 100).coerceIn(
        if (clamped > 0) 1 else 0,
        segments,
    )
    val activeColor = if (quantity in 0..20) NothingRedGlow else NothingWhite

    Row(verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until segments) {
            if (i > 0) Spacer(modifier = GlanceModifier.width(2.dp))
            Box(
                modifier = GlanceModifier
                    .width(barWidth)
                    .height(barHeight)
                    .cornerRadius(1.5.dp)
                    .background(ColorProvider(if (i < filledCount) activeColor else NothingSegmentEmpty)),
            ) {}
        }
    }
}

private fun resolveStatusDotColor(
    isSignedIn: Boolean,
    telemetry: CachedTelemetry,
    isLowBattery: Boolean,
): Color = when {
    !isSignedIn -> NothingTextMuted
    telemetry.hasActionableFault || isLowBattery -> NothingRedGlow
    telemetry.status == CachedTelemetry.STATUS_CLEANING -> NothingSignalRed
    telemetry.activeStationLabel != null -> NothingAmber
    telemetry.status == CachedTelemetry.STATUS_RETURNING -> NothingWhite
    telemetry.status == CachedTelemetry.STATUS_PAUSED -> Color(0xBBFFFFFF)
    telemetry.status == CachedTelemetry.STATUS_DOCKED -> NothingWhite
    else -> NothingTextMuted
}

class VacuumCommandAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val commandName = parameters[COMMAND_PARAM_KEY] ?: return
        val command = runCatching { VacuumCommand.valueOf(commandName) }.getOrNull() ?: return
        if (!VacuumCommandService.startCommand(context, command)) {
            VacuumCommandService.executeCommand(context, command)
        }
    }
}

class CleanRoomAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val roomId = parameters[ROOM_ID_PARAM_KEY] ?: return
        if (!VacuumCommandService.startCleanRoom(context, roomId)) {
            VacuumCommandService.executeCleanRoom(context, roomId)
        }
    }
}

class CycleModeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        if (!VacuumCommandService.startCycleMode(context)) {
            VacuumCommandService.executeCycleMode(context)
        }
    }
}

class RefreshTelemetryAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        if (!VacuumCommandService.startRefresh(context)) {
            VacuumCommandService.executeRefresh(context)
        }
    }
}

class VacuumWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = VacuumGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        if (CredentialStore(context).getSession() != null) {
            TelemetryRefreshWorker.schedulePeriodic(context)
        }
    }
}
