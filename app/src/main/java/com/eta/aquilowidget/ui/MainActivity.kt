package com.eta.aquilowidget.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.eta.aquilowidget.cloud.AquiloCloudClient
import com.eta.aquilowidget.cloud.LiveMqttEvent
import com.eta.aquilowidget.cloud.LiveMqttManager
import com.eta.aquilowidget.cloud.MapPathPoint
import com.eta.aquilowidget.cloud.MapPose
import com.eta.aquilowidget.cloud.RobotMapParser
import com.eta.aquilowidget.cloud.RobotMapSnapshot
import com.eta.aquilowidget.cloud.VacuumCommand
import com.eta.aquilowidget.data.CachedSession
import com.eta.aquilowidget.data.CachedTelemetry
import com.eta.aquilowidget.data.CleanMode
import com.eta.aquilowidget.data.CleanRecordItem
import com.eta.aquilowidget.data.CleaningConfig
import com.eta.aquilowidget.data.CleaningPreset
import com.eta.aquilowidget.data.CredentialStore
import com.eta.aquilowidget.data.FirmwareUpdateInfo
import com.eta.aquilowidget.data.RobotSchedule
import com.eta.aquilowidget.data.SavedMapInfo
import com.eta.aquilowidget.data.TelemetrySyncHelper
import com.eta.aquilowidget.data.VacuumRoom
import com.eta.aquilowidget.data.VoicePackItem
import com.eta.aquilowidget.ui.screens.AppScreen
import com.eta.aquilowidget.ui.screens.CalibrationScreen
import com.eta.aquilowidget.ui.screens.CarpetSettingsScreen
import com.eta.aquilowidget.ui.screens.ConsumablesScreen
import com.eta.aquilowidget.ui.screens.DndScreen
import com.eta.aquilowidget.ui.screens.DustCollectionScreen
import com.eta.aquilowidget.ui.screens.EditAreaScreen
import com.eta.aquilowidget.ui.screens.FirmwareScreen
import com.eta.aquilowidget.ui.screens.HomeScreen
import com.eta.aquilowidget.ui.screens.MapListScreen
import com.eta.aquilowidget.ui.screens.MoreSettingsScreen
import com.eta.aquilowidget.ui.screens.PrivacyAiScreen
import com.eta.aquilowidget.ui.screens.RecordsScreen
import com.eta.aquilowidget.ui.screens.RemoteControlScreen
import com.eta.aquilowidget.ui.screens.SchedulesScreen
import com.eta.aquilowidget.ui.screens.SettingsScreen
import com.eta.aquilowidget.ui.screens.VirtualWallEditorScreen
import com.eta.aquilowidget.ui.screens.VoiceSettingsScreen
import com.eta.aquilowidget.ui.sheets.AdjustCleanSheet
import com.eta.aquilowidget.ui.sheets.StationQuickSheet
import com.eta.aquilowidget.ui.theme.NothingDarkScheme
import com.eta.aquilowidget.update.GitHubUpdater
import com.eta.aquilowidget.widget.VacuumGlanceWidget
import com.eta.aquilowidget.worker.ScheduledCleanWorker
import com.eta.aquilowidget.worker.TelemetryRefreshWorker
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            MaterialTheme(colorScheme = NothingDarkScheme) {
                AquiloControlApp()
            }
        }
    }
}

@Composable
private fun AquiloControlApp() {
    val context = LocalContext.current
    val store = remember { CredentialStore(context) }
    val cloudClient = remember { AquiloCloudClient() }
    val liveMqtt = remember { LiveMqttManager(cloudClient) }
    val updater = remember { GitHubUpdater() }
    val scope = rememberCoroutineScope()

    var currentScreen by remember { mutableStateOf(AppScreen.HOME) }
    var showAdjustSheet by remember { mutableStateOf(false) }
    var showStationSheet by remember { mutableStateOf(false) }

    var session by remember { mutableStateOf(store.getSession()) }
    var telemetry by remember { mutableStateOf(store.getTelemetry()) }
    var rooms by remember { mutableStateOf(store.getRooms()) }
    var config by remember { mutableStateOf(store.getCleaningConfig()) }
    var presets by remember { mutableStateOf(store.getPresets()) }
    var schedules by remember { mutableStateOf(store.getSchedules()) }
    var records by remember { mutableStateOf(store.getCleanRecords()) }
    var savedMaps by remember { mutableStateOf<List<SavedMapInfo>>(emptyList()) }
    var voicePacks by remember { mutableStateOf<List<VoicePackItem>>(emptyList()) }
    var firmwareInfo by remember { mutableStateOf<FirmwareUpdateInfo?>(null) }

    var mapSnapshot by remember {
        mutableStateOf(store.getCachedMapBytes()?.let { RobotMapParser.parse(it) })
    }
    var livePath by remember { mutableStateOf<List<MapPathPoint>>(emptyList()) }
    var liveRobotPose by remember { mutableStateOf<MapPose?>(null) }

    val isLiveConnected by liveMqtt.isConnected.collectAsState()
    val mqttLogs by liveMqtt.logs.collectAsState()

    var isBusy by remember { mutableStateOf(false) }
    var isMapLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    fun setToast(msg: String, error: Boolean = false) {
        statusMessage = msg
        isError = error
    }

    fun updateConfig(newConfig: CleaningConfig) {
        config = newConfig
        store.saveCleaningConfig(newConfig)
        scope.launch { VacuumGlanceWidget.syncAndUpdateAll(context) }
    }

    suspend fun syncTelemetryAndRooms(activeSession: CachedSession, syncRooms: Boolean = true) {
        val snap = cloudClient.fetchTelemetry(activeSession, includeExtended = true)
        TelemetrySyncHelper.applySnapshot(
            store = store,
            snap = snap,
            feedbackMessage = "",
            isRefreshing = false,
            lastErrorDetail = "",
        )
        telemetry = store.getTelemetry()
        val mapId = snap.currentMapId ?: telemetry.currentMapId
        if (syncRooms && mapId > 0L) {
            val prefRes = runCatching { cloudClient.fetchRoomsAndPreferences(activeSession, mapId) }.getOrNull()
            if (prefRes != null && prefRes.rooms.isNotEmpty()) {
                store.saveRooms(prefRes.rooms)
                rooms = prefRes.rooms
            }
        }
        VacuumGlanceWidget.syncAndUpdateAll(context)
    }

    suspend fun loadFloorMap(activeSession: CachedSession) {
        isMapLoading = true
        try {
            val mapId = telemetry.currentMapId
            val fetched = cloudClient.fetchRobotMap(activeSession, mapId)
            if (fetched != null) {
                mapSnapshot = fetched.first
                store.saveCachedMapBytes(fetched.second)
                if (fetched.first.rooms.isNotEmpty() && rooms.isEmpty()) {
                    val mapped = fetched.first.rooms.map {
                        VacuumRoom(id = it.roomId, name = it.name.ifBlank { "Room ${it.roomId}" }, materialId = it.materialId, colorId = it.colorId)
                    }
                    store.saveRooms(mapped)
                    rooms = mapped
                }
                if (fetched.first.storedMaps.isNotEmpty()) {
                    savedMaps = fetched.first.storedMaps.map {
                        SavedMapInfo(id = it.mapId.toLong(), name = it.name.ifBlank { "Map ${it.mapId}" }, isCurrent = it.mapId.toLong() == mapId)
                    }
                }
            }
        } finally {
            isMapLoading = false
        }
    }

    // Persistent foreground live MQTT connection lifecycle
    DisposableEffect(session?.deviceId) {
        val active = session
        if (active != null) {
            liveMqtt.connect(active)
        } else {
            liveMqtt.disconnect()
        }
        onDispose { liveMqtt.disconnect() }
    }

    // Consume live MQTT telemetry deltas, live path, and binary map replies
    LaunchedEffect(Unit) {
        liveMqtt.events.collect { event ->
            when (event) {
                is LiveMqttEvent.TelemetryDelta -> {
                    TelemetrySyncHelper.applySnapshot(store, event.snapshot)
                    telemetry = store.getTelemetry()
                    VacuumGlanceWidget.syncAndUpdateAll(context)
                }
                is LiveMqttEvent.LivePathUpdate -> {
                    if (event.points.isNotEmpty()) {
                        livePath = (livePath + event.points).takeLast(3000)
                    }
                    if (event.robotPose != null) {
                        liveRobotPose = event.robotPose
                    }
                }
                is LiveMqttEvent.BinaryMapReceived -> {
                    mapSnapshot = event.snapshot
                    store.saveCachedMapBytes(event.rawProto)
                }
                is LiveMqttEvent.ServiceReply -> {
                    if (event.service == "get_preference") {
                        val parsed = cloudClient.parsePreferenceReply(event.payload)
                        if (parsed.rooms.isNotEmpty()) {
                            store.saveRooms(parsed.rooms)
                            rooms = parsed.rooms
                        }
                    } else if (event.service == "get_map_list") {
                        val maps = cloudClient.parseMapListReply(event.payload)
                        if (maps.isNotEmpty()) savedMaps = maps
                    } else if (event.service == "get_order") {
                        val orders = cloudClient.parseOrdersReply(event.payload)
                        if (orders.isNotEmpty()) {
                            schedules = orders
                            store.saveSchedules(orders)
                        }
                    }
                }
            }
        }
    }

    // Auto-sync telemetry, rooms & map once on startup
    LaunchedEffect(session?.deviceId) {
        val active = session ?: return@LaunchedEffect
        isBusy = true
        runCatching { syncTelemetryAndRooms(active, syncRooms = true) }
        runCatching { loadFloorMap(active) }
        isBusy = false
    }

    // System back button navigation
    BackHandler(enabled = currentScreen != AppScreen.HOME) {
        currentScreen = when (currentScreen) {
            AppScreen.SETTINGS -> AppScreen.HOME
            else -> AppScreen.SETTINGS
        }
    }

    fun runAsyncAction(progressLabel: String, successLabel: String? = null, block: suspend (CachedSession) -> Unit) {
        val active = session ?: return
        scope.launch {
            isBusy = true
            isError = false
            statusMessage = progressLabel
            try {
                block(active)
                if (successLabel != null) setToast(successLabel, false)
            } catch (e: Exception) {
                setToast(e.message ?: "Action failed.", true)
            } finally {
                isBusy = false
            }
        }
    }

    fun sendRobotCommand(cmd: VacuumCommand, customConfig: CleaningConfig = config) {
        runAsyncAction("Sending ${cmd.name.lowercase().replace('_', ' ')}...") { active ->
            cloudClient.sendCommand(active, cmd, config = customConfig, listenReplyMs = 1800L)
            val optStatus = when (cmd) {
                VacuumCommand.CLEAN -> CachedTelemetry.STATUS_CLEANING
                VacuumCommand.PAUSE, VacuumCommand.STOP, VacuumCommand.CANCEL_DOCK -> CachedTelemetry.STATUS_PAUSED
                VacuumCommand.DOCK -> CachedTelemetry.STATUS_RETURNING
                VacuumCommand.WASH_MOP -> CachedTelemetry.STATUS_WASHING
                VacuumCommand.DRY_MOP -> CachedTelemetry.STATUS_DRYING
                else -> null
            }
            store.updateTelemetry(
                status = optStatus,
                dustAction = if (cmd == VacuumCommand.EMPTY_DUST) 2 else null,
                stationAct = when (cmd) {
                    VacuumCommand.WASH_MOP -> 1
                    VacuumCommand.DRY_MOP -> 2
                    VacuumCommand.STOP_STATION -> 0
                    else -> null
                },
                feedbackMessage = "",
                lastErrorDetail = "",
                touchTimestamp = true,
            )
            telemetry = store.getTelemetry()
            VacuumGlanceWidget.syncAndUpdateAll(context)
            setToast(
                when (cmd) {
                    VacuumCommand.CLEAN -> "Cleaning started · ${customConfig.summaryBadge(rooms)}"
                    VacuumCommand.PAUSE -> "Vacuum paused."
                    VacuumCommand.STOP -> "Cleaning stopped."
                    VacuumCommand.DOCK -> "Returning to base station."
                    VacuumCommand.CANCEL_DOCK -> "Return to base canceled."
                    VacuumCommand.LOCATE -> "Locate chime sent to Aquilo PRO."
                    VacuumCommand.EMPTY_DUST -> "Base dust collection started."
                    VacuumCommand.WASH_MOP -> "Base mop pad washing started."
                    VacuumCommand.DRY_MOP -> "Base air-drying started."
                    VacuumCommand.STOP_STATION -> "Base station action stopped."
                    VacuumCommand.CALIBRATE -> "Leveling calibration started."
                    VacuumCommand.BUILD_MAP -> "Fast mapping exploration started."
                    VacuumCommand.RESET_MAP -> "Active floor map reset."
                    VacuumCommand.FACTORY_RESET -> "Factory reset command sent."
                }
            )
        }
    }

    val activeSession = session

    when (currentScreen) {
        AppScreen.HOME -> {
            HomeScreen(
                session = activeSession,
                telemetry = telemetry,
                rooms = rooms,
                config = config,
                presets = presets,
                mapSnapshot = mapSnapshot,
                livePath = livePath,
                liveRobotPose = liveRobotPose,
                isLiveMqttConnected = isLiveConnected,
                isBusy = isBusy,
                isMapLoading = isMapLoading,
                statusMessage = statusMessage,
                isError = isError,
                savedEmail = store.getSavedEmail(),
                onLogin = { email, password ->
                    scope.launch {
                        isBusy = true
                        isError = false
                        statusMessage = "Authenticating with 3irobotix EU cloud..."
                        try {
                            val loggedIn = cloudClient.loginAndFetchDevice(email, password)
                            store.saveSession(loggedIn)
                            session = loggedIn
                            TelemetryRefreshWorker.schedulePeriodic(context)
                            statusMessage = "Connected (${loggedIn.deviceId}). Syncing telemetry & map..."
                            runCatching { syncTelemetryAndRooms(loggedIn, syncRooms = true) }
                            runCatching { loadFloorMap(loggedIn) }
                            setToast("Ready · ${loggedIn.deviceName} (${telemetry.quantity}%)")
                        } catch (e: Exception) {
                            setToast(e.message ?: "Login failed.", true)
                        } finally {
                            isBusy = false
                        }
                    }
                },
                onRefreshAll = {
                    runAsyncAction("Syncing telemetry, rooms & map...") { active ->
                        syncTelemetryAndRooms(active, syncRooms = true)
                        runCatching { loadFloorMap(active) }
                        setToast("Synced · ${telemetry.statusLabel} (${telemetry.quantity}%)")
                    }
                },
                onLoadMap = {
                    runAsyncAction("Downloading floor map...") { active ->
                        syncTelemetryAndRooms(active, syncRooms = true)
                        loadFloorMap(active)
                        setToast(if (mapSnapshot != null) "Floor map synced (${rooms.size} rooms)." else "Synced ${rooms.size} rooms.")
                    }
                },
                onSendCommand = { cmd -> sendRobotCommand(cmd) },
                onStartZoneClean = { rect ->
                    runAsyncAction("Starting zone clean...", "Zone cleaning started.") { active ->
                        cloudClient.startZoneClean(active, rect, config)
                        store.updateTelemetry(status = CachedTelemetry.STATUS_CLEANING, touchTimestamp = true)
                        telemetry = store.getTelemetry()
                        VacuumGlanceWidget.syncAndUpdateAll(context)
                    }
                },
                onStartPointClean = { pt ->
                    runAsyncAction("Sending robot to selected spot...", "Spot cleaning started.") { active ->
                        cloudClient.startPointClean(active, pt.x, pt.y)
                        store.updateTelemetry(status = CachedTelemetry.STATUS_CLEANING, touchTimestamp = true)
                        telemetry = store.getTelemetry()
                        VacuumGlanceWidget.syncAndUpdateAll(context)
                    }
                },
                onUpdateConfig = { updateConfig(it) },
                onSwitchCustomizeMode = { custom ->
                    runAsyncAction(if (custom) "Switching to Customize mode..." else "Switching to Normal mode...") { active ->
                        cloudClient.setPreferenceMode(active, custom)
                        store.updateTelemetry(customType = if (custom) 1 else 0)
                        telemetry = store.getTelemetry()
                        setToast(if (custom) "Customize per-room mode active." else "Normal cleaning mode active.")
                    }
                },
                onRunPreset = { preset ->
                    updateConfig(preset.config)
                    sendRobotCommand(VacuumCommand.CLEAN, preset.config)
                },
                onSaveCustomPreset = { name ->
                    val newPreset = CleaningPreset(
                        id = "custom_${UUID.randomUUID().toString().take(8)}",
                        name = name,
                        config = config,
                        isBuiltIn = false,
                    )
                    val updated = listOf(newPreset) + presets
                    store.savePresets(updated)
                    presets = store.getPresets()
                    setToast("Saved routine '$name'.")
                },
                onDeletePreset = { id ->
                    val updated = presets.filterNot { it.id == id }
                    store.savePresets(updated)
                    presets = store.getPresets()
                    setToast("Deleted routine.")
                },
                onCancelTimer = {
                    scope.launch {
                        ScheduledCleanWorker.cancel(context)
                        telemetry = store.getTelemetry()
                        setToast("Delayed clean canceled.")
                    }
                },
                onOpenAdjustSheet = { showAdjustSheet = true },
                onOpenStationSheet = { showStationSheet = true },
                onOpenSettings = { currentScreen = AppScreen.SETTINGS },
                onOpenSchedules = { currentScreen = AppScreen.SCHEDULES },
                onOpenConsumables = { currentScreen = AppScreen.CONSUMABLES },
                onSwitchDevice = { targetDeviceId ->
                    val cur = session ?: return@HomeScreen
                    val target = cur.devices.firstOrNull { it.deviceId == targetDeviceId } ?: return@HomeScreen
                    val switched = cur.copy(
                        deviceId = target.deviceId,
                        deviceRecordId = target.deviceRecordId,
                        mac = target.mac,
                        productId = target.productId,
                        productModeCode = target.productModeCode,
                        deviceName = target.nickname.ifBlank { target.deviceId },
                    )
                    store.saveSession(switched)
                    session = switched
                    mapSnapshot = null
                    livePath = emptyList()
                    liveRobotPose = null
                    setToast("Switched to ${switched.deviceName}.")
                },
            )
        }

        AppScreen.SETTINGS -> activeSession?.let { active ->
            SettingsScreen(
                session = active,
                telemetry = telemetry,
                scheduleCount = schedules.size,
                onBack = { currentScreen = AppScreen.HOME },
                onNavigate = { target ->
                    currentScreen = target
                    when (target) {
                        AppScreen.RECORDS -> runAsyncAction("Fetching cleaning history...") { s ->
                            val fetched = runCatching { cloudClient.fetchCleanRecords(s) }.getOrDefault(emptyList())
                            if (fetched.isNotEmpty()) {
                                records = fetched
                                store.saveCleanRecords(fetched)
                                setToast("Loaded ${fetched.size} cleaning records.")
                            }
                        }
                        AppScreen.SCHEDULES -> runAsyncAction("Syncing schedules...") { s ->
                            val orders = runCatching { cloudClient.fetchRobotOrders(s) }.getOrDefault(emptyList())
                            if (orders.isNotEmpty()) {
                                schedules = orders
                                store.saveSchedules(orders)
                            }
                        }
                        AppScreen.MAP_LIST -> runAsyncAction("Loading map list...") { s ->
                            val list = runCatching { cloudClient.fetchMapList(s) }.getOrDefault(emptyList())
                            if (list.isNotEmpty()) savedMaps = list
                        }
                        else -> Unit
                    }
                },
                onOpenBaseStationSheet = { showStationSheet = true },
                onLocateRobot = { sendRobotCommand(VacuumCommand.LOCATE) },
                onCreateMap = { sendRobotCommand(VacuumCommand.BUILD_MAP) },
                onRenameRobot = { newName ->
                    runAsyncAction("Renaming robot...", "Robot renamed to $newName.") { s ->
                        cloudClient.renameDevice(s, newName)
                        val updated = s.copy(deviceName = newName)
                        store.saveSession(updated)
                        session = updated
                    }
                },
                onFactoryReset = { sendRobotCommand(VacuumCommand.FACTORY_RESET) },
            )
        }

        AppScreen.RECORDS -> RecordsScreen(
            records = records,
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onRefreshRecords = {
                runAsyncAction("Fetching cloud records...") { s ->
                    val fetched = cloudClient.fetchCleanRecords(s)
                    if (fetched.isNotEmpty()) {
                        records = fetched
                        store.saveCleanRecords(fetched)
                    }
                    setToast("Loaded ${records.size} cleaning records.")
                }
            },
        )

        AppScreen.SCHEDULES -> SchedulesScreen(
            telemetry = telemetry,
            rooms = rooms,
            schedules = schedules,
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onRefreshSchedules = {
                runAsyncAction("Syncing schedules...", "Schedules synced.") { s ->
                    val orders = cloudClient.fetchRobotOrders(s)
                    if (orders.isNotEmpty()) {
                        schedules = orders
                        store.saveSchedules(orders)
                    }
                }
            },
            onScheduleDelay = { delayMs ->
                scope.launch {
                    val atMs = ScheduledCleanWorker.scheduleAfterDelay(context, delayMs)
                    telemetry = store.getTelemetry()
                    val tStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(atMs))
                    setToast("Scheduled ${config.summaryBadge(rooms)} for $tStr.")
                }
            },
            onCancelDelayTimer = {
                scope.launch {
                    ScheduledCleanWorker.cancel(context)
                    telemetry = store.getTelemetry()
                    setToast("Delayed clean canceled.")
                }
            },
            onSaveRobotSchedule = { sched ->
                runAsyncAction("Saving schedule to robot...", "Schedule ${sched.formattedTime()} saved.") { s ->
                    cloudClient.saveRobotOrder(s, sched, rooms)
                    val next = schedules.filterNot { it.id == sched.id } + sched
                    schedules = next.sortedBy { it.hour * 60 + it.minute }
                    store.saveSchedules(schedules)
                }
            },
            onDeleteRobotSchedule = { id ->
                runAsyncAction("Deleting schedule...", "Schedule deleted.") { s ->
                    cloudClient.deleteRobotOrder(s, id)
                    schedules = schedules.filterNot { it.id == id }
                    store.saveSchedules(schedules)
                }
            },
        )

        AppScreen.DND -> DndScreen(
            telemetry = telemetry,
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onSaveDnd = { enabled, beginMin, endMin ->
                runAsyncAction("Saving DND hours...", "Do Not Disturb updated.") { s ->
                    cloudClient.setQuietTime(s, enabled, beginMin, endMin)
                    store.updateTelemetry(
                        quietIsOpen = enabled,
                        quietBeginMinutes = beginMin,
                        quietEndMinutes = endMin,
                    )
                    telemetry = store.getTelemetry()
                }
            },
        )

        AppScreen.CARPET -> CarpetSettingsScreen(
            telemetry = telemetry,
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onSetPrivacyFlag = { key, enabled ->
                runAsyncAction("Updating carpet mode...", "Carpet setting updated.") { s ->
                    cloudClient.setPrivacyFlag(s, key, enabled)
                    store.updateTelemetry(
                        carpetTurbo = if (key == "carpet_turbo") enabled else null,
                        carpetAvoid = if (key == "carpet_avoid") enabled else null,
                        carpetShow = if (key == "carpet_show") enabled else null,
                    )
                    telemetry = store.getTelemetry()
                }
            },
        )

        AppScreen.MAP_LIST -> MapListScreen(
            currentMapId = telemetry.currentMapId,
            maps = savedMaps,
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onRefreshMaps = {
                runAsyncAction("Fetching maps...", "Map list synced.") { s ->
                    val list = cloudClient.fetchMapList(s)
                    if (list.isNotEmpty()) savedMaps = list
                }
            },
            onSwitchMap = { mapId ->
                runAsyncAction("Switching active map...", "Switched to map #$mapId.") { s ->
                    cloudClient.switchMap(s, mapId)
                    store.updateTelemetry(currentMapId = mapId)
                    telemetry = store.getTelemetry()
                    savedMaps = savedMaps.map { it.copy(isCurrent = it.id == mapId) }
                    runCatching { syncTelemetryAndRooms(s, syncRooms = true) }
                    runCatching { loadFloorMap(s) }
                }
            },
            onRenameMap = { mapId, name ->
                runAsyncAction("Renaming map...", "Map renamed to $name.") { s ->
                    cloudClient.renameMap(s, mapId, name)
                    savedMaps = savedMaps.map { if (it.id == mapId) it.copy(name = name) else it }
                }
            },
            onDeleteMap = { mapId ->
                runAsyncAction("Deleting map...", "Map deleted.") { s ->
                    cloudClient.deleteMap(s, mapId)
                    savedMaps = savedMaps.filterNot { it.id == mapId }
                }
            },
            onCreateMap = { sendRobotCommand(VacuumCommand.BUILD_MAP) },
            onResetCurrentMap = { sendRobotCommand(VacuumCommand.RESET_MAP) },
        )

        AppScreen.EDIT_AREA -> EditAreaScreen(
            mapId = telemetry.currentMapId,
            mapSnapshot = mapSnapshot,
            rooms = rooms,
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onLoadMap = {
                runAsyncAction("Loading floor map...") { s -> loadFloorMap(s) }
            },
            onRenameRoom = { roomId, newName ->
                runAsyncAction("Renaming room...", "Room renamed to $newName.") { s ->
                    cloudClient.renameRoom(s, telemetry.currentMapId, roomId, newName)
                    val updated = rooms.map { if (it.id == roomId) it.copy(name = newName) else it }
                    rooms = updated
                    store.saveRooms(updated)
                    runCatching { loadFloorMap(s) }
                }
            },
            onMergeRooms = { roomIds ->
                runAsyncAction("Merging rooms...", "Merge command sent. Refresh map shortly.") { s ->
                    cloudClient.mergeRooms(s, telemetry.currentMapId, roomIds, telemetry.language)
                    runCatching { loadFloorMap(s) }
                }
            },
            onSplitRoom = { roomId, line ->
                runAsyncAction("Splitting room...", "Split command sent. Refresh map shortly.") { s ->
                    cloudClient.splitRoom(s, telemetry.currentMapId, roomId, line, telemetry.language)
                    runCatching { loadFloorMap(s) }
                }
            },
        )

        AppScreen.VIRTUAL_WALLS -> VirtualWallEditorScreen(
            mapSnapshot = mapSnapshot,
            rooms = rooms,
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onLoadMap = {
                runAsyncAction("Loading floor map...") { s -> loadFloorMap(s) }
            },
            onSaveVirtualWalls = { zones ->
                runAsyncAction("Saving restricted areas...", "Saved ${zones.size} restriction(s) to robot.") { s ->
                    cloudClient.saveVirtualWalls(s, zones)
                    mapSnapshot = mapSnapshot?.copy(restrictedZones = zones)
                }
            },
        )

        AppScreen.DUST_COLLECTION -> DustCollectionScreen(
            telemetry = telemetry,
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onSetAutoDust = { enabled ->
                runAsyncAction("Updating auto-empty...", "Auto dust collection updated.") { s ->
                    cloudClient.setProperties(s, linkedMapOf("dust_auto_state" to if (enabled) 1 else 0))
                    store.updateTelemetry(dustAutoState = enabled)
                    telemetry = store.getTelemetry()
                }
            },
            onSetEmptyFrequency = { freq ->
                runAsyncAction("Updating frequency...", "Dust empty frequency updated.") { s ->
                    cloudClient.setProperties(s, linkedMapOf("empty_bin_type" to freq))
                    store.updateTelemetry(emptyBinType = freq)
                    telemetry = store.getTelemetry()
                }
            },
            onEmptyDustNow = { sendRobotCommand(VacuumCommand.EMPTY_DUST) },
        )

        AppScreen.VOICE -> VoiceSettingsScreen(
            telemetry = telemetry,
            voicePacks = voicePacks,
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onSetVolume = { vol ->
                runAsyncAction("Updating volume...", if (vol == 0) "Robot muted." else "Volume set to $vol/10.") { s ->
                    cloudClient.setSpeakerVolume(s, vol)
                    store.updateTelemetry(volume = vol, alarm = if (vol == 0) 0 else 1)
                    telemetry = store.getTelemetry()
                }
            },
            onTestSound = { sendRobotCommand(VacuumCommand.LOCATE) },
            onRefreshVoicePacks = {
                runAsyncAction("Loading voice packs...") { s ->
                    val list = cloudClient.fetchVoicePacks(s)
                    voicePacks = list
                    setToast("Found ${list.size} voice pack(s).")
                }
            },
            onSelectVoicePack = { vp ->
                runAsyncAction("Applying voice pack ${vp.name}...", "Voice pack request sent.") { s ->
                    val params = linkedMapOf<String, Any?>(
                        "voice_type" to vp.id,
                        "url" to vp.downloadUrl,
                        "md5" to vp.md5,
                    )
                    cloudClient.invokeService(s, "download_voice_type", params)
                    store.updateTelemetry(voiceType = vp.id)
                    telemetry = store.getTelemetry()
                }
            },
        )

        AppScreen.CONSUMABLES -> ConsumablesScreen(
            telemetry = telemetry,
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onRefresh = {
                runAsyncAction("Syncing consumables...", "Consumables synced.") { s ->
                    syncTelemetryAndRooms(s, syncRooms = false)
                }
            },
            onResetConsumable = { id, name ->
                runAsyncAction("Resetting $name...", "$name reset to 100%.") { s ->
                    cloudClient.resetConsumable(s, id)
                    store.updateTelemetry(
                        mainBrushMinutes = if (id == 1) 0 else null,
                        sideBrushMinutes = if (id == 2) 0 else null,
                        filterMinutes = if (id == 3) 0 else null,
                        mopLifeMinutes = if (id == 4) 0 else null,
                    )
                    telemetry = store.getTelemetry()
                    VacuumGlanceWidget.syncAndUpdateAll(context)
                }
            },
        )

        AppScreen.CALIBRATION -> CalibrationScreen(
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onCalibrate = { sendRobotCommand(VacuumCommand.CALIBRATE) },
        )

        AppScreen.REMOTE_CONTROL -> RemoteControlScreen(
            telemetry = telemetry,
            isLiveConnected = isLiveConnected,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onSendDirection = { dir ->
                val active = session ?: return@RemoteControlScreen
                val epoch = System.currentTimeMillis().toString()
                val sentLive = if (dir == 0) {
                    val (_, payload) = cloudClient.buildCommandPacket(active.deviceId, VacuumCommand.STOP, epoch)
                    liveMqtt.publishLive("thing/service_invoke/set_room_clean", payload)
                } else {
                    val payload = cloudClient.buildServiceInvokePayload(
                        "set_direction",
                        linkedMapOf("direction" to dir),
                        epoch,
                    )
                    liveMqtt.publishLive("thing/service_invoke/set_direction", payload)
                }
                if (!sentLive) {
                    scope.launch { runCatching { cloudClient.sendDirection(active, dir) } }
                }
            },
            onSendCommand = { cmd -> sendRobotCommand(cmd) },
        )

        AppScreen.FIRMWARE -> FirmwareScreen(
            telemetry = telemetry,
            firmwareInfo = firmwareInfo,
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onCheckFirmware = {
                runAsyncAction("Checking firmware OTA...") { s ->
                    val info = cloudClient.checkFirmwareUpgrade(s, telemetry.firmware, telemetry.firmwareCode)
                    firmwareInfo = info
                    setToast(if (info.hasUpdate) "Firmware ${info.latestVersion} available." else "Firmware is up to date.")
                }
            },
            onSetAutoUpgrade = { enabled ->
                runAsyncAction("Updating auto-upgrade...", "Auto-upgrade updated.") { s ->
                    cloudClient.setPrivacyFlag(s, "auto_upgrade", enabled)
                    store.updateTelemetry(autoUpgrade = enabled)
                    telemetry = store.getTelemetry()
                }
            },
        )

        AppScreen.PRIVACY_AI -> PrivacyAiScreen(
            telemetry = telemetry,
            isBusy = isBusy,
            onBack = { currentScreen = AppScreen.SETTINGS },
            onSetPrivacyFlag = { key, enabled ->
                runAsyncAction("Updating AI recognition...", "AI setting updated.") { s ->
                    cloudClient.setPrivacyFlag(s, key, enabled)
                    store.updateTelemetry(aiRecognize = if (key == "ai_recognize") enabled else null)
                    telemetry = store.getTelemetry()
                }
            },
        )

        AppScreen.MORE_SETTINGS -> activeSession?.let { active ->
            MoreSettingsScreen(
                session = active,
                telemetry = telemetry,
                mqttLogs = mqttLogs,
                isLiveConnected = isLiveConnected,
                isBusy = isBusy,
                onBack = { currentScreen = AppScreen.SETTINGS },
                onSetProperty = { key, value ->
                    runAsyncAction("Updating $key...", "Setting saved.") { s ->
                        cloudClient.setProperties(s, linkedMapOf(key to value))
                        store.updateTelemetry(
                            childLock = if (key == "child_lock") value == 1 else null,
                            brokenClean = if (key == "broken_clean") value == 1 else null,
                            mopRoute = if (key == "mop_route") value as? Int else null,
                        )
                        telemetry = store.getTelemetry()
                    }
                },
                onSyncTimezone = {
                    runAsyncAction("Syncing timezone...", "Robot timezone synced.") { s ->
                        cloudClient.syncTimeZone(s)
                    }
                },
                onCheckAppUpdate = {
                    scope.launch {
                        isBusy = true
                        setToast("Checking GitHub for app updates...")
                        try {
                            val currentVer = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "2.0.0"
                            val release = updater.checkLatestRelease(currentVer)
                            if (!release.isNewer) {
                                setToast("App is up to date (v$currentVer).")
                            } else {
                                setToast("Downloading ${release.tagName}...")
                                val apkFile = updater.downloadApk(context, release)
                                if (!updater.hasMatchingSignature(context, apkFile)) {
                                    setToast(
                                        "Signing key differs from installed build. Uninstall once and install ${release.tagName} from GitHub — future updates will install in-place.",
                                        true,
                                    )
                                } else {
                                    setToast("Opening installer for ${release.tagName}...")
                                    updater.installApk(context, apkFile)
                                }
                            }
                        } catch (e: Exception) {
                            setToast(e.message ?: "App update check failed.", true)
                        } finally {
                            isBusy = false
                        }
                    }
                },
                onClearLogs = { liveMqtt.clearLogs() },
                onSendRawProbe = { method, paramsJson ->
                    val epoch = System.currentTimeMillis().toString()
                    val parsedParams = runCatching { JSONObject(paramsJson) }.getOrNull()
                    val fullJson = JSONObject()
                        .put("msgId", epoch)
                        .put("version", "3.0")
                        .put("tenantId", AquiloCloudClient.TENANT_ID)
                        .put("method", method)
                        .put("params", parsedParams ?: JSONObject())
                        .toString()
                    val suffix = when {
                        method == "prop.get" -> "thing/service/property/get"
                        method == "prop.set" -> "thing/service/property/set"
                        method.startsWith("service.") -> "thing/service_invoke/${method.removePrefix("service.")}"
                        else -> "thing/service_invoke/$method"
                    }
                    if (liveMqtt.publishLive(suffix, fullJson)) {
                        setToast("Probe sent over live MQTTS.")
                    } else {
                        setToast("Live MQTTS not connected yet.", true)
                    }
                },
                onSignOut = {
                    scope.launch {
                        liveMqtt.disconnect()
                        store.clearSession()
                        TelemetryRefreshWorker.cancelPeriodic(context)
                        ScheduledCleanWorker.cancel(context)
                        session = null
                        rooms = emptyList()
                        mapSnapshot = null
                        livePath = emptyList()
                        liveRobotPose = null
                        telemetry = store.getTelemetry()
                        currentScreen = AppScreen.HOME
                        setToast("Signed out and cleared encrypted credentials.")
                        VacuumGlanceWidget.syncAndUpdateAll(context)
                    }
                },
                onShowMessage = { msg, err -> setToast(msg, err) },
            )
        }
    }

    // === MODAL SHEETS ===
    if (showAdjustSheet && activeSession != null) {
        AdjustCleanSheet(
            config = config,
            rooms = rooms,
            isBusy = isBusy,
            onDismiss = { showAdjustSheet = false },
            onUpdateConfig = { updateConfig(it) },
            onApplyNormalToRobot = { cfg ->
                runAsyncAction("Applying cleaning profile...", "Cleaning profile applied to robot.") { s ->
                    val params = linkedMapOf<String, Any?>(
                        "custom_type" to 0,
                        "mode" to when (cfg.mode) {
                            CleanMode.VAC_AND_MOP -> 1
                            CleanMode.MOP_ONLY -> 2
                            else -> 0
                        },
                        "wind" to if (cfg.mode == CleanMode.MOP_ONLY) 0 else cfg.suctionLevel,
                        "water" to if (cfg.mode == CleanMode.VAC_ONLY) 0 else cfg.waterLevel,
                        "repeat_state" to if (cfg.passes >= 2) 1 else 0,
                        "wash_back_frequency" to cfg.mopBackToWashSqm,
                    )
                    cloudClient.setProperties(s, params)
                    store.updateTelemetry(
                        wind = params["wind"] as Int,
                        water = params["water"] as Int,
                        repeatState = params["repeat_state"] as Int,
                        washBackFrequency = cfg.mopBackToWashSqm,
                    )
                    telemetry = store.getTelemetry()
                }
            },
            onSwitchCustomizeMode = { custom ->
                runAsyncAction(if (custom) "Enabling Customize mode..." else "Enabling Normal mode...") { s ->
                    cloudClient.setPreferenceMode(s, custom)
                    store.updateTelemetry(customType = if (custom) 1 else 0)
                    telemetry = store.getTelemetry()
                    setToast(if (custom) "Customize mode active." else "Normal mode active.")
                }
            },
            onSaveRoomsPreferences = { updatedRooms ->
                runAsyncAction("Saving room preferences...", "Room preferences saved to robot.") { s ->
                    cloudClient.saveRoomPreferences(s, telemetry.currentMapId, updatedRooms)
                    rooms = updatedRooms
                    store.saveRooms(updatedRooms)
                }
            },
            onEraseRoomPreference = { roomId ->
                runAsyncAction("Resetting room settings...", "Room settings reset to defaults.") { s ->
                    cloudClient.eraseRoomPreferences(s, telemetry.currentMapId, listOf(roomId))
                    val updated = rooms.map {
                        if (it.id == roomId) it.copy(customEnabled = false, mode = 0, wind = 3, water = 1, repeat = 0) else it
                    }
                    rooms = updated
                    store.saveRooms(updated)
                }
            },
        )
    }

    if (showStationSheet && activeSession != null) {
        StationQuickSheet(
            telemetry = telemetry,
            isBusy = isBusy,
            onDismiss = { showStationSheet = false },
            onStationCommand = { cmd -> sendRobotCommand(cmd) },
            onSetWashBackFrequency = { sqm ->
                updateConfig(config.copy(mopBackToWashSqm = sqm))
                runAsyncAction("Setting wash interval...", "Mop wash interval set to ${sqm}m².") { s ->
                    cloudClient.setProperties(s, linkedMapOf("wash_back_frequency" to sqm))
                    store.updateTelemetry(washBackFrequency = sqm)
                    telemetry = store.getTelemetry()
                }
            },
            onSetAutoDust = { enabled ->
                runAsyncAction("Updating auto-empty...", "Auto dust collection updated.") { s ->
                    cloudClient.setProperties(s, linkedMapOf("dust_auto_state" to if (enabled) 1 else 0))
                    store.updateTelemetry(dustAutoState = enabled)
                    telemetry = store.getTelemetry()
                }
            },
            onSetAirDryHours = { hrs ->
                runAsyncAction("Setting air-dry time...", "Air-dry duration set to ${hrs}h.") { s ->
                    cloudClient.setProperties(s, linkedMapOf("airdry_frequency" to hrs))
                    store.updateTelemetry(airdryFrequencyHours = hrs)
                    telemetry = store.getTelemetry()
                }
            },
        )
    }
}
