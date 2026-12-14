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

private val PREF_IS_SIGNED_IN = booleanPreferencesKey("is_signed_in")
private val PREF_STATUS = intPreferencesKey("status")
private val PREF_QUANTITY = intPreferencesKey("quantity")
private val PREF_CHARGE_STATE = intPreferencesKey("charge_state")
private val PREF_FEEDBACK = stringPreferencesKey("feedback")
private val PREF_IS_REFRESHING = booleanPreferencesKey("is_refreshing")
private val PREF_CONFIG_BADGE = stringPreferencesKey("config_badge")
private val PREF_SCHEDULED_AT = longPreferencesKey("scheduled_at")
private val PREF_TICK = longPreferencesKey("update_tick")

// Nothing OS × Tesla industrial monochrome palette
private val NothingWhite = Color(0xFFFFFFFF)
private val NothingInk = Color(0xFF0E0E10)
private val NothingTextSecondary = Color(0xAAFFFFFF)
private val NothingTextMuted = Color(0x66FFFFFF)
private val NothingSignalRed = Color(0xFFD71921)
private val NothingRedGlow = Color(0xFFFF3B30)
private val NothingSegmentEmpty = Color(0x28FFFFFF)

class VacuumGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = CredentialStore(context)
        val initialSignedIn = store.getSession() != null
        val initialTelemetry = store.getTelemetry()
        val initialBadge = store.getCleaningConfig().summaryBadge(store.getRooms())

        provideContent {
            val prefs = currentState<Preferences>()
            val isSignedIn = prefs[PREF_IS_SIGNED_IN] ?: initialSignedIn
            val scheduledAt = prefs[PREF_SCHEDULED_AT] ?: initialTelemetry.scheduledCleanAtMs
            val validScheduledAt = if (scheduledAt > System.currentTimeMillis()) scheduledAt else 0L
            val telemetry = CachedTelemetry(
                status = prefs[PREF_STATUS] ?: initialTelemetry.status,
                quantity = prefs[PREF_QUANTITY] ?: initialTelemetry.quantity,
                chargeState = prefs[PREF_CHARGE_STATE] ?: initialTelemetry.chargeState,
                feedbackMessage = prefs[PREF_FEEDBACK] ?: initialTelemetry.feedbackMessage,
                isRefreshing = prefs[PREF_IS_REFRESHING] ?: initialTelemetry.isRefreshing,
                scheduledCleanAtMs = validScheduledAt,
            )
            val configBadge = prefs[PREF_CONFIG_BADGE] ?: initialBadge

            GlanceTheme {
                NothingAquiloWidget(
                    isSignedIn = isSignedIn,
                    telemetry = telemetry,
                    configBadge = configBadge,
                )
            }
        }
    }

    companion object {
        suspend fun syncAndUpdateAll(context: Context) {
            val appContext = context.applicationContext
            val store = CredentialStore(appContext)
            val isSignedIn = store.getSession() != null
            val telemetry = store.getTelemetry()
            val configBadge = store.getCleaningConfig().summaryBadge(store.getRooms())
            val now = System.currentTimeMillis()

            val widget = VacuumGlanceWidget()
            val manager = GlanceAppWidgetManager(appContext)
            val glanceIds = manager.getGlanceIds(VacuumGlanceWidget::class.java)
            for (glanceId in glanceIds) {
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[PREF_IS_SIGNED_IN] = isSignedIn
                        this[PREF_STATUS] = telemetry.status
                        this[PREF_QUANTITY] = telemetry.quantity
                        this[PREF_CHARGE_STATE] = telemetry.chargeState
                        this[PREF_FEEDBACK] = telemetry.feedbackMessage
                        this[PREF_IS_REFRESHING] = telemetry.isRefreshing
                        this[PREF_CONFIG_BADGE] = configBadge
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
) {
    val size = LocalSize.current
    val isExpanded = size.height >= 110.dp

    if (isExpanded) {
        ExpandedTeslaNothingCard(
            isSignedIn = isSignedIn,
            telemetry = telemetry,
            configBadge = configBadge,
            widgetWidth = size.width,
        )
    } else {
        CompactNothingBarCard(
            isSignedIn = isSignedIn,
            telemetry = telemetry,
            widgetWidth = size.width,
        )
    }
}

/**
 * Compact 4x1 Nothing OS / Tesla control bar:
 * Adaptive left primary button switches between CLEAN (when idle/paused) and PAUSE (while cleaning),
 * paired with DOCK on the right — clean, uncluttered, and fits 1 row without cramping.
 */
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
                        color = ColorProvider(NothingWhite),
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
                        SegmentedBatteryGauge(
                            quantity = telemetry.quantity,
                            segments = 5,
                            barWidth = 3.dp,
                            barHeight = 9.dp,
                        )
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

            Box(
                modifier = GlanceModifier
                    .size(24.dp)
                    .background(ImageProvider(R.drawable.widget_btn_circle_glass))
                    .cornerRadius(12.dp)
                    .clickable(actionRunCallback<RefreshTelemetryAction>()),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_refresh),
                    contentDescription = "Refresh status",
                    colorFilter = ColorFilter.tint(
                        ColorProvider(if (telemetry.isRefreshing) NothingRedGlow else NothingWhite)
                    ),
                    modifier = GlanceModifier.size(13.dp),
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        // 2-button bar: Primary CLEAN (or RESUME if paused; flips to PAUSE while cleaning) + DOCK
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
                    height = 30.dp,
                    modifier = GlanceModifier.defaultWeight(),
                )
            } else {
                val isPaused = telemetry.status == CachedTelemetry.STATUS_PAUSED
                NothingPillButton(
                    label = if (isPaused) "RESUME" else "CLEAN",
                    iconRes = R.drawable.ic_play,
                    bgDrawable = R.drawable.widget_btn_active,
                    contentColor = NothingInk,
                    showRedDot = false,
                    command = VacuumCommand.CLEAN,
                    height = 30.dp,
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
                height = 30.dp,
                modifier = GlanceModifier.defaultWeight(),
            )
        }
    }
}

/**
 * Expanded 4x2+ Nothing OS × Tesla hardware dashboard card:
 * Top hardware bar (with active room/mode badge or schedule time),
 * middle LiDAR vacuum telemetry pod with segmented LED battery gauge,
 * and bottom control deck with PAUSE stacked directly beneath CLEAN, and DOCK beside them.
 */
@Composable
private fun ExpandedTeslaNothingCard(
    isSignedIn: Boolean,
    telemetry: CachedTelemetry,
    configBadge: String,
    widgetWidth: Dp,
) {
    val isLowBattery = telemetry.quantity in 0..20
    val isCharging = telemetry.chargeState == 1 || telemetry.status == CachedTelemetry.STATUS_DOCKED
    val isCleaning = telemetry.status == CachedTelemetry.STATUS_CLEANING
    val isPaused = telemetry.status == CachedTelemetry.STATUS_PAUSED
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
        telemetry.scheduledCleanAtMs > 0L -> {
            val t = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(telemetry.scheduledCleanAtMs))
            "TIMER $t · $configBadge"
        }
        else -> "$configBadge"
    }
    val batteryText = if (telemetry.quantity in 0..100) "${telemetry.quantity}%" else "--%"

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_bg_nothing))
            .cornerRadius(24.dp)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Header bar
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

            Box(
                modifier = GlanceModifier
                    .size(22.dp)
                    .background(ImageProvider(R.drawable.widget_btn_circle_glass))
                    .cornerRadius(11.dp)
                    .clickable(actionRunCallback<RefreshTelemetryAction>()),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_refresh),
                    contentDescription = "Refresh status",
                    colorFilter = ColorFilter.tint(
                        ColorProvider(if (telemetry.isRefreshing) NothingRedGlow else NothingWhite)
                    ),
                    modifier = GlanceModifier.size(12.dp),
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        // Central Tesla/Nothing Telemetry Pod (flexes smoothly to fit 4x2 or taller)
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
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
                            if (telemetry.scheduledCleanAtMs > 0L) NothingRedGlow else NothingTextMuted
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

        Spacer(modifier = GlanceModifier.height(8.dp))

        // Control Deck: Contextual CLEAN / PAUSE button + DOCK side by side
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
                    height = 40.dp,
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
                    height = 40.dp,
                    modifier = GlanceModifier.defaultWeight(),
                )
            }

            Spacer(modifier = GlanceModifier.width(8.dp))

            NothingPillButton(
                label = "DOCK",
                iconRes = R.drawable.ic_dock,
                bgDrawable = R.drawable.widget_btn_glass,
                contentColor = NothingWhite,
                showRedDot = false,
                command = VacuumCommand.DOCK,
                height = 40.dp,
                modifier = GlanceModifier.defaultWeight(),
            )
        }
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
            if (i > 0) {
                Spacer(modifier = GlanceModifier.width(2.dp))
            }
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
    isLowBattery -> NothingRedGlow
    telemetry.status == CachedTelemetry.STATUS_CLEANING -> NothingSignalRed
    telemetry.status == CachedTelemetry.STATUS_RETURNING -> NothingWhite
    telemetry.status == CachedTelemetry.STATUS_PAUSED -> Color(0xBBFFFFFF)
    telemetry.status == CachedTelemetry.STATUS_DOCKED -> NothingWhite
    else -> NothingTextMuted
}

class VacuumCommandAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val commandName = parameters[COMMAND_PARAM_KEY] ?: return
        val command = runCatching { VacuumCommand.valueOf(commandName) }.getOrNull() ?: return

        if (!VacuumCommandService.startCommand(context, command)) {
            VacuumCommandService.executeCommand(context, command)
        }
    }
}

class RefreshTelemetryAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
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
