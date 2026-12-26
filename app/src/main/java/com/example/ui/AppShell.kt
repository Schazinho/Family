package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.signOutUser
import com.example.data.AlertType
import com.example.data.FamilyLifeRepository
import com.example.data.FamilyMemberStatus
import com.example.data.FamilyRepository
import com.example.data.FirestoreProvider
import com.example.data.MonthlyGoal
import com.example.data.SafeZone
import com.example.data.UiState
import com.example.service.DeviceTelemetry
import com.example.service.FamilyTrackingService
import com.example.service.FamilyTrackingStateHolder
import com.example.service.NetworkMonitor
import com.example.service.NotificationHelper
import com.example.ui.components.CheckInDialog
import com.example.ui.components.ContributeGoalDialog
import com.example.ui.components.CreateGroupDialog
import com.example.ui.components.DeleteGroupConfirmDialog
import com.example.ui.components.FinanceEntryDialog
import com.example.ui.components.FormatUtils
import com.example.ui.components.JoinGroupDialog
import com.example.ui.components.MemberDetailDialog
import com.example.ui.components.MonthlyGoalDialog
import com.example.ui.components.RemoveMemberConfirmDialog
import com.example.ui.components.RenameGroupDialog
import com.example.ui.components.SafeZoneEditorDialog
import com.example.ui.components.SosConfirmDialog
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.FamilyScreen
import com.example.ui.screens.FinanceScreen
import com.example.ui.screens.MapScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.screens.ZonesScreen
import com.example.viewmodel.FamilyLifeViewModel
import com.example.viewmodel.FamilyViewModel
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.launch

private const val ROUTE_ZONES = "zones"

private enum class EloDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    MAP("map", "Mapa", Icons.Rounded.Map, Icons.Outlined.Map, "nav_map"),
    FAMILY("family", "Família", Icons.Rounded.Groups, Icons.Outlined.Groups, "nav_family"),
    TASKS("tasks", "Tarefas", Icons.Rounded.CheckBox, Icons.Outlined.CheckBox, "nav_tasks"),
    FINANCE("finance", "Finanças", Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_finance"),
    ALERTS("alerts", "Alertas", Icons.Rounded.Notifications, Icons.Outlined.Notifications, "nav_alerts")
}

@Composable
fun AppShell(
    currentUserId: String,
    currentUserName: String,
    currentUserEmail: String?,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: FamilyViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                val db = FirestoreProvider.get(app)
                FamilyViewModel(
                    repository = FamilyRepository(db),
                    currentUserId = currentUserId,
                    currentUserName = currentUserName,
                    currentUserEmail = currentUserEmail
                )
            }
        }
    )

    val lifeViewModel: FamilyLifeViewModel = viewModel(
        key = "${currentUserId}_life",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                val db = FirestoreProvider.get(app)
                FamilyLifeViewModel(
                    repository = FamilyLifeRepository(db),
                    currentUserId = currentUserId,
                    currentUserName = currentUserName
                )
            }
        }
    )

    val networkMonitor = remember(context) { NetworkMonitor(context) }
    DisposableEffect(networkMonitor) {
        networkMonitor.start()
        onDispose { networkMonitor.stop() }
    }

    val isOnline by networkMonitor.isOnline.collectAsStateWithLifecycle()
    val latestLocation by FamilyTrackingStateHolder.latestLocation.collectAsStateWithLifecycle()
    val trackingServiceRunning by FamilyTrackingStateHolder.serviceRunning.collectAsStateWithLifecycle()

    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val groupsState by viewModel.groupsState.collectAsStateWithLifecycle()
    val activeGroup by viewModel.activeGroup.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val zonesState by viewModel.zonesState.collectAsStateWithLifecycle()
    val alertsState by viewModel.alertsState.collectAsStateWithLifecycle()
    val tasksState by lifeViewModel.tasksState.collectAsStateWithLifecycle()
    val goalsState by lifeViewModel.goalsState.collectAsStateWithLifecycle()
    val entriesState by lifeViewModel.entriesState.collectAsStateWithLifecycle()

    LaunchedEffect(activeGroup) {
        lifeViewModel.updateActiveGroup(activeGroup)
    }

    val groups = (groupsState as? UiState.Success)?.data.orEmpty()
    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val zones = (zonesState as? UiState.Success)?.data.orEmpty()
    val alerts = (alertsState as? UiState.Success)?.data.orEmpty()
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val goals = (goalsState as? UiState.Success)?.data.orEmpty()
    val financeEntries = (entriesState as? UiState.Success)?.data.orEmpty()

    val snackbarHostState = remember { SnackbarHostState() }

    // Permissions state
    fun checkLocationGranted(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    var hasLocationPermission by remember { mutableStateOf(checkLocationGranted()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val locGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = locGranted || checkLocationGranted()
        if (hasLocationPermission && activeGroup != null) {
            FamilyTrackingService.start(
                context = context,
                groupId = activeGroup!!.id,
                userName = currentUserName,
                offlineAlertsEnabled = userProfile?.offlineAlertsEnabled ?: true,
                memberUids = activeGroup!!.memberUids
            )
        }
    }

    fun requestPermissions() {
        val perms = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    // Request permissions nicely once on entry if missing
    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            requestPermissions()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context)
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    // Keep foreground tracking service aligned with active group and user setting
    val trackingEnabled = userProfile?.trackingEnabled ?: true
    val offlineAlertsEnabled = userProfile?.offlineAlertsEnabled ?: true
    LaunchedEffect(activeGroup?.id, hasLocationPermission, trackingEnabled, offlineAlertsEnabled) {
        val group = activeGroup
        if (group != null && hasLocationPermission && trackingEnabled) {
            FamilyTrackingService.start(
                context = context,
                groupId = group.id,
                userName = currentUserName,
                offlineAlertsEnabled = offlineAlertsEnabled,
                memberUids = group.memberUids
            )
        } else {
            FamilyTrackingService.stop(context)
        }
    }

    // Collect ViewModel feedback messages
    LaunchedEffect(viewModel) {
        viewModel.feedbackMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(lifeViewModel) {
        lifeViewModel.feedbackMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Show real Android notification when another family member posts an alert (live or synced from offline!)
    LaunchedEffect(viewModel) {
        viewModel.incomingFamilyAlert.collect { event ->
            val isSos = event.parsedType == AlertType.SOS
            NotificationHelper.postAlertNotification(
                context = context,
                title = if (isSos) "ALERTA SOS • ${event.userName}" else "${event.parsedType.labelPt} • ${event.userName}",
                body = event.message,
                isSos = isSos,
                offlineTag = event.offlineOrigin
            )
        }
    }

    // Dialog states
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showJoinGroupDialog by remember { mutableStateOf(false) }
    var showRenameGroupDialog by remember { mutableStateOf(false) }
    var showDeleteGroupDialog by remember { mutableStateOf(false) }
    var memberPendingRemoval by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showCheckInDialog by remember { mutableStateOf(false) }
    var showSosDialog by remember { mutableStateOf(false) }
    var showZoneEditor by remember { mutableStateOf(false) }
    var editingZone by remember { mutableStateOf<SafeZone?>(null) }
    var inspectedMember by remember { mutableStateOf<FamilyMemberStatus?>(null) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var contributingGoal by remember { mutableStateOf<MonthlyGoal?>(null) }
    var showFinanceEntryDialog by remember { mutableStateOf(false) }
    var selectedFinanceMonth by remember { mutableStateOf(FormatUtils.currentMonthKey()) }
    var selectedFinanceMemberUid by remember { mutableStateOf<String?>(null) }

    fun currentCoords(): Triple<Double, Double, Double> {
        val loc = latestLocation
        return if (loc != null) {
            Triple(loc.latitude, loc.longitude, loc.accuracy.toDouble())
        } else {
            val selfMember = members.firstOrNull { it.userId == currentUserId }
            Triple(
                selfMember?.latitude ?: -23.5505,
                selfMember?.longitude ?: -46.6333,
                selfMember?.accuracyMeters ?: 50.0
            )
        }
    }

    fun triggerImmediateLocationRefresh() {
        if (!hasLocationPermission) {
            requestPermissions()
            return
        }
        try {
            val fused = LocationServices.getFusedLocationProviderClient(context)
            fused.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    FamilyTrackingStateHolder.updateLocation(loc)
                    val bat = DeviceTelemetry.readBattery(context)
                    viewModel.publishCurrentLocation(
                        lat = loc.latitude,
                        lng = loc.longitude,
                        accuracyMeters = loc.accuracy.toDouble(),
                        batteryPercent = bat.percent,
                        charging = bat.charging,
                        isOnline = isOnline
                    )
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (isOnline) "Localização atualizada!" else "Posição salva offline."
                        )
                    }
                } else {
                    scope.launch {
                        snackbarHostState.showSnackbar("Buscando sinal GPS...")
                    }
                }
            }
        } catch (_: SecurityException) {
            requestPermissions()
        }
    }

    val navController = rememberNavController()
    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route ?: EloDestination.MAP.route

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (currentRoute == ROUTE_ZONES && activeGroup != null) {
                    FloatingActionButton(
                        onClick = {
                            editingZone = null
                            showZoneEditor = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("zones_fab")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Nova zona segura")
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        EloDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route ||
                                (dest == EloDestination.MAP && currentRoute == ROUTE_ZONES)
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(EloDestination.MAP.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        EloDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route ||
                                (dest == EloDestination.MAP && currentRoute == ROUTE_ZONES)
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(EloDestination.MAP.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = EloDestination.MAP.route
                    ) {
                        composable(EloDestination.MAP.route) {
                            MapScreen(
                                currentUserId = currentUserId,
                                activeGroup = activeGroup,
                                members = members,
                                safeZones = zones,
                                latestLocation = latestLocation,
                                isOnline = isOnline,
                                hasLocationPermission = hasLocationPermission,
                                trackingActive = trackingServiceRunning,
                                onRequestLocationPermission = { requestPermissions() },
                                onCreateGroupClick = { showCreateGroupDialog = true },
                                onJoinGroupClick = { showJoinGroupDialog = true },
                                onOpenCheckInDialog = { showCheckInDialog = true },
                                onOpenSosDialog = { showSosDialog = true },
                                onMemberSelected = { inspectedMember = it },
                                onRefreshLocation = { triggerImmediateLocationRefresh() },
                                onOpenZonesClick = {
                                    navController.navigate(ROUTE_ZONES) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(EloDestination.FAMILY.route) {
                            FamilyScreen(
                                currentUserId = currentUserId,
                                groups = groups,
                                activeGroup = activeGroup,
                                members = members,
                                latestLocation = latestLocation,
                                isOnline = isOnline,
                                onSelectGroup = { viewModel.selectGroup(it) },
                                onCreateGroupClick = { showCreateGroupDialog = true },
                                onJoinGroupClick = { showJoinGroupDialog = true },
                                onRenameGroupClick = { showRenameGroupDialog = true },
                                onDeleteGroupClick = { showDeleteGroupDialog = true },
                                onLeaveGroupClick = { viewModel.leaveActiveGroup() },
                                onRemoveMember = { uid, name -> memberPendingRemoval = uid to name },
                                onMemberClick = { inspectedMember = it },
                                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }

                        composable(EloDestination.TASKS.route) {
                            TasksScreen(
                                currentUserId = currentUserId,
                                currentUserName = currentUserName,
                                activeGroup = activeGroup,
                                members = members,
                                tasks = tasks,
                                isOnline = isOnline,
                                onCreateGroupClick = { showCreateGroupDialog = true },
                                onJoinGroupClick = { showJoinGroupDialog = true },
                                onAddTask = { title, assigneeUid, assigneeName, dateKey, category ->
                                    lifeViewModel.addDailyTask(
                                        title = title,
                                        assignedToUid = assigneeUid,
                                        assignedToName = assigneeName,
                                        dateKey = dateKey,
                                        category = category,
                                        isOnline = isOnline
                                    )
                                },
                                onToggleTask = { lifeViewModel.toggleDailyTask(it) },
                                onDeleteTask = { lifeViewModel.deleteDailyTask(it) }
                            )
                        }

                        composable(EloDestination.FINANCE.route) {
                            FinanceScreen(
                                currentUserId = currentUserId,
                                activeGroup = activeGroup,
                                members = members,
                                goals = goals,
                                entries = financeEntries,
                                selectedMonthKey = selectedFinanceMonth,
                                selectedMemberUid = selectedFinanceMemberUid,
                                isOnline = isOnline,
                                onChangeMonth = { selectedFinanceMonth = it },
                                onSelectMember = { selectedFinanceMemberUid = it },
                                onCreateGroupClick = { showCreateGroupDialog = true },
                                onJoinGroupClick = { showJoinGroupDialog = true },
                                onAddGoalClick = { showGoalDialog = true },
                                onContributeGoalClick = { contributingGoal = it },
                                onDeleteGoalClick = { lifeViewModel.deleteMonthlyGoal(it) },
                                onAddEntryClick = { showFinanceEntryDialog = true },
                                onDeleteEntryClick = { lifeViewModel.deleteFinanceEntry(it) }
                            )
                        }

                        composable(ROUTE_ZONES) {
                            BackHandler {
                                navController.popBackStack()
                            }
                            ZonesScreen(
                                activeGroup = activeGroup,
                                zones = zones,
                                latestLocation = latestLocation,
                                isOnline = isOnline,
                                onAddZoneClick = {
                                    editingZone = null
                                    showZoneEditor = true
                                },
                                onEditZoneClick = { zone ->
                                    editingZone = zone
                                    showZoneEditor = true
                                },
                                onToggleEnter = { zone, enabled ->
                                    viewModel.saveSafeZone(
                                        existingZoneId = zone.id,
                                        name = zone.name,
                                        category = zone.parsedCategory,
                                        latitude = zone.latitude,
                                        longitude = zone.longitude,
                                        radiusMeters = zone.radiusMeters,
                                        notifyEnter = enabled,
                                        notifyExit = zone.notifyExit,
                                        isOnline = isOnline
                                    )
                                },
                                onToggleExit = { zone, enabled ->
                                    viewModel.saveSafeZone(
                                        existingZoneId = zone.id,
                                        name = zone.name,
                                        category = zone.parsedCategory,
                                        latitude = zone.latitude,
                                        longitude = zone.longitude,
                                        radiusMeters = zone.radiusMeters,
                                        notifyEnter = zone.notifyEnter,
                                        notifyExit = enabled,
                                        isOnline = isOnline
                                    )
                                },
                                onDeleteZone = { viewModel.deleteSafeZone(it) },
                                onBackClick = { navController.popBackStack() }
                            )
                        }

                        composable(EloDestination.ALERTS.route) {
                            AlertsScreen(
                                userName = currentUserName,
                                userEmail = currentUserEmail,
                                userProfile = userProfile,
                                alerts = alerts,
                                isOnline = isOnline,
                                onToggleTracking = { viewModel.updateTrackingEnabled(it) },
                                onToggleOfflineAlerts = { viewModel.updateOfflineAlertsEnabled(it) },
                                onTestOfflineNotification = {
                                    NotificationHelper.postAlertNotification(
                                        context = context,
                                        title = "Edu&Kelly Family • Teste local",
                                        body = if (isOnline) {
                                            "Notificações funcionando! Alertas de zonas também disparam mesmo sem internet."
                                        } else {
                                            "Você está offline e este alerta foi disparado localmente com sucesso!"
                                        },
                                        isSos = false,
                                        offlineTag = !isOnline
                                    )
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Notificação local disparada!")
                                    }
                                },
                                onSignOutClick = {
                                    FamilyTrackingService.stop(context)
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onSignOutComplete = onSignedOut
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // --- DIALOGS ---
    if (showCreateGroupDialog) {
        CreateGroupDialog(
            onDismiss = { showCreateGroupDialog = false },
            onConfirm = { name ->
                showCreateGroupDialog = false
                val (lat, lng, acc) = currentCoords()
                val bat = DeviceTelemetry.readBattery(context)
                viewModel.createGroup(name, lat, lng, acc, bat.percent, bat.charging)
            }
        )
    }

    if (showJoinGroupDialog) {
        JoinGroupDialog(
            onDismiss = { showJoinGroupDialog = false },
            onConfirm = { code ->
                showJoinGroupDialog = false
                val (lat, lng, acc) = currentCoords()
                val bat = DeviceTelemetry.readBattery(context)
                viewModel.joinGroup(code, lat, lng, acc, bat.percent, bat.charging, isOnline)
            }
        )
    }

    if (showRenameGroupDialog && activeGroup != null) {
        RenameGroupDialog(
            currentName = activeGroup!!.name,
            onDismiss = { showRenameGroupDialog = false },
            onConfirm = { newName ->
                showRenameGroupDialog = false
                viewModel.renameActiveGroup(newName)
            }
        )
    }

    if (showDeleteGroupDialog && activeGroup != null) {
        DeleteGroupConfirmDialog(
            groupName = activeGroup!!.name,
            onDismiss = { showDeleteGroupDialog = false },
            onConfirm = {
                showDeleteGroupDialog = false
                viewModel.deleteActiveGroup()
            }
        )
    }

    memberPendingRemoval?.let { (uid, name) ->
        RemoveMemberConfirmDialog(
            memberName = name,
            onDismiss = { memberPendingRemoval = null },
            onConfirm = {
                memberPendingRemoval = null
                viewModel.removeMember(uid, name)
            }
        )
    }

    if (showCheckInDialog) {
        CheckInDialog(
            isOnline = isOnline,
            onDismiss = { showCheckInDialog = false },
            onConfirm = { note ->
                showCheckInDialog = false
                val (lat, lng, acc) = currentCoords()
                val bat = DeviceTelemetry.readBattery(context)
                viewModel.sendCheckIn(note, lat, lng, acc, bat.percent, bat.charging, isOnline)
                NotificationHelper.postAlertNotification(
                    context = context,
                    title = "Check-in seguro registrado",
                    body = note.ifBlank { "Estou bem!" },
                    offlineTag = !isOnline
                )
            }
        )
    }

    if (showSosDialog) {
        SosConfirmDialog(
            isOnline = isOnline,
            onDismiss = { showSosDialog = false },
            onConfirm = {
                showSosDialog = false
                val (lat, lng, acc) = currentCoords()
                val bat = DeviceTelemetry.readBattery(context)
                viewModel.sendSos(lat, lng, acc, bat.percent, bat.charging, isOnline)
                NotificationHelper.postAlertNotification(
                    context = context,
                    title = "ALERTA SOS ATIVADO",
                    body = "Sua família foi alertada com sua localização atual.",
                    isSos = true,
                    offlineTag = !isOnline
                )
            }
        )
    }

    if (showZoneEditor) {
        val (lat, lng, _) = currentCoords()
        SafeZoneEditorDialog(
            existingZone = editingZone,
            defaultLat = lat,
            defaultLng = lng,
            onDismiss = { showZoneEditor = false },
            onSave = { id, name, category, zLat, zLng, radius, enter, exit ->
                showZoneEditor = false
                viewModel.saveSafeZone(id, name, category, zLat, zLng, radius, enter, exit, isOnline)
            }
        )
    }

    inspectedMember?.let { member ->
        MemberDetailDialog(
            member = member,
            isSelf = member.userId == currentUserId,
            onDismiss = { inspectedMember = null }
        )
    }

    if (showGoalDialog) {
        MonthlyGoalDialog(
            monthKey = selectedFinanceMonth,
            onDismiss = { showGoalDialog = false },
            onSave = { title, pillar, targetCents, savedCents ->
                showGoalDialog = false
                lifeViewModel.saveMonthlyGoal(
                    title = title,
                    pillar = pillar,
                    monthKey = selectedFinanceMonth,
                    targetAmountCents = targetCents,
                    savedAmountCents = savedCents,
                    isOnline = isOnline
                )
            }
        )
    }

    contributingGoal?.let { goal ->
        ContributeGoalDialog(
            goal = goal,
            onDismiss = { contributingGoal = null },
            onConfirm = { amountCents ->
                contributingGoal = null
                lifeViewModel.contributeToGoal(goal, amountCents, isOnline)
            }
        )
    }

    if (showFinanceEntryDialog) {
        FinanceEntryDialog(
            monthKey = selectedFinanceMonth,
            onDismiss = { showFinanceEntryDialog = false },
            onSave = { title, type, pillar, amountCents ->
                showFinanceEntryDialog = false
                lifeViewModel.addFinanceEntry(
                    title = title,
                    entryType = type,
                    pillar = pillar,
                    amountCents = amountCents,
                    monthKey = selectedFinanceMonth,
                    isOnline = isOnline
                )
            }
        )
    }
}
