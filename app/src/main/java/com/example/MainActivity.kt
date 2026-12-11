package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.SiagaOpsRepository
import com.example.data.UiState
import com.example.data.WorkspaceMode
import com.example.data.signOutSafely
import com.example.ui.ActiveIntercomOverlayDialog
import com.example.ui.AlertsTabScreen
import com.example.ui.AuthScreen
import com.example.ui.CallingCardTakeoverDialog
import com.example.ui.IntercomTabScreen
import com.example.ui.MessagingTabScreen
import com.example.ui.MonitorTabScreen
import com.example.ui.TeamOnboardingScreen
import com.example.ui.TeamSettingsSheet
import com.example.ui.theme.CommandCard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.SiagaOpsTheme
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TacticalSlate
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.theme.VoidObsidian
import com.example.viewmodel.SiagaOpsViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SiagaOpsTheme {
                SiagaOpsRoot()
            }
        }
    }
}

private enum class CommandTab(val label: String, val icon: ImageVector) {
    MONITOR("Pantau", Icons.Filled.Radar),
    ALERTS("Peringatan", Icons.Filled.NotificationsActive),
    INTERCOM("Intercom", Icons.Filled.GraphicEq),
    MESSAGES("Pesan", Icons.AutoMirrored.Filled.Chat)
}

@Composable
private fun SiagaOpsRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            AuthenticatedCommandHost(
                uid = user.uid,
                displayName = user.displayName ?: "Personel Siaga",
                email = user.email ?: "user@siagaops.local",
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedCommandHost(
    uid: String,
    displayName: String,
    email: String,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: SiagaOpsViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId).apply {
                    try {
                        firestoreSettings = firestoreSettings {
                            setLocalCacheSettings(
                                PersistentCacheSettings.newBuilder()
                                    .setSizeBytes(10L * 1024L * 1024L)
                                    .build()
                            )
                        }
                    } catch (_: IllegalStateException) {
                        // Settings already locked after first Firestore access
                    }
                }
                SiagaOpsViewModel(
                    repository = SiagaOpsRepository(db),
                    currentUserId = uid,
                    currentUserName = displayName,
                    currentUserEmail = email,
                    appContext = app
                )
            }
        }
    )

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val teamState by viewModel.teamState.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val telemetryState by viewModel.telemetryState.collectAsStateWithLifecycle()
    val alertsState by viewModel.alertsState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.intercomSessionsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()

    val localSensor by viewModel.localSensor.collectAsStateWithLifecycle()
    val isOnDuty by viewModel.isOnDuty.collectAsStateWithLifecycle()
    val busyAction by viewModel.busyAction.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val selectedChatChannelId by viewModel.selectedChatChannelId.collectAsStateWithLifecycle()

    val activeCallingCard by viewModel.activeCallingCard.collectAsStateWithLifecycle()
    val activeIntercom by viewModel.activeIntercomSession.collectAsStateWithLifecycle()
    val localVoiceRms by viewModel.localVoiceRms.collectAsStateWithLifecycle()
    val remoteVoiceRms by viewModel.remoteVoiceRms.collectAsStateWithLifecycle()
    val isMicMuted by viewModel.isMicMuted.collectAsStateWithLifecycle()
    val isSpeakerEnabled by viewModel.isSpeakerEnabled.collectAsStateWithLifecycle()
    val micPermissionMissing by viewModel.micPermissionMissing.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(CommandTab.MONITOR) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var alertTargetUid by remember { mutableStateOf<String?>(null) }
    var alertTargetName by remember { mutableStateOf<String?>(null) }
    var pendingIntercomTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val dutyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val grantedLocation = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (grantedLocation) {
            viewModel.onLocationPermissionGranted()
        }
        viewModel.setOnDuty(true)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            viewModel.onMicPermissionGranted()
            pendingIntercomTarget?.let { (tUid, tName) ->
                viewModel.startIntercomCall(tUid, tName)
                pendingIntercomTarget = null
            }
        } else {
            pendingIntercomTarget = null
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    fun triggerSignOut() {
        signOutSafely(
            credentialManager = credentialManager,
            scope = scope,
            beforeSignOut = { viewModel.prepareForSignOut() },
            onSignOutComplete = onSignedOut
        )
    }

    fun requestAndStartIntercom(calleeUid: String, calleeName: String) {
        if (hasMicPermission) {
            viewModel.startIntercomCall(calleeUid, calleeName)
        } else {
            pendingIntercomTarget = calleeUid to calleeName
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val profile = (profileState as? UiState.Success)?.data
    val team = (teamState as? UiState.Success)?.data

    if (profileState is UiState.Loading || (profile?.activeTeamId?.isNotBlank() == true && teamState is UiState.Loading)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(VoidObsidian),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = ElectricCyan)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Menghubungkan ke Pusat Komando…",
                    style = TelemetryMonoStyle,
                    color = ElectricCyan
                )
            }
        }
        return
    }

    if (profile == null || profile.activeTeamId.isBlank() || team == null) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = VoidObsidian,
            contentWindowInsets = WindowInsets.safeDrawing
        ) { innerPadding ->
            Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                TeamOnboardingScreen(
                    initialDisplayName = profile?.displayName?.ifBlank { displayName } ?: displayName,
                    isBusy = busyAction,
                    onCreateTeam = { tName, dName, cs -> viewModel.createTeam(tName, dName, cs) },
                    onJoinTeam = { code, dName, cs -> viewModel.joinTeam(code, dName, cs) },
                    onSignOut = ::triggerSignOut
                )
            }
        }
        return
    }

    // Sub-tab BackHandler returns to Monitor tab first
    if (currentTab != CommandTab.MONITOR) {
        BackHandler { currentTab = CommandTab.MONITOR }
    }

    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val telemetryList = (telemetryState as? UiState.Success)?.data.orEmpty()
    val alerts = (alertsState as? UiState.Success)?.data.orEmpty()
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()

    val workspaceMode = WorkspaceMode.fromRaw(profile.workspaceMode)
    val myMember = members.firstOrNull { it.uid == uid }
    val activeAlertsCount = alerts.count { it.status == "ACTIVE" && uid !in it.acknowledgedBy }
    val unreadMsgCount = messages.count { it.senderUid != uid && uid !in it.readBy }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(VoidObsidian)) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = VoidObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = TacticalSlate,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = team.name,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isOnDuty) TacticalEmerald else ElectricCyan)
                                )
                            }
                            Text(
                                text = "${if (workspaceMode == WorkspaceMode.COMMAND) "ADMIN" else "KARYAWAN"} • ${myMember?.callsign ?: "UNIT"} • KODE ${team.inviteCode}",
                                style = TelemetryMonoStyle,
                                color = ElectricCyan
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showSettingsSheet = true },
                            modifier = Modifier.testTag("open_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = "Pengaturan Tim & Peran",
                                tint = ElectricCyan
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = TacticalSlate,
                        tonalElevation = 0.dp
                    ) {
                        CommandTab.entries.forEach { tab ->
                            val badgeCount = when (tab) {
                                CommandTab.ALERTS -> activeAlertsCount
                                CommandTab.MESSAGES -> unreadMsgCount
                                else -> 0
                            }
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (badgeCount > 0) {
                                                Badge(containerColor = CrimsonAlert) {
                                                    Text("$badgeCount")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = VoidObsidian,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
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
                if (useNavRail) {
                    NavigationRail(
                        containerColor = TacticalSlate,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(12.dp))
                        CommandTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = VoidObsidian,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        CommandTab.MONITOR -> MonitorTabScreen(
                            team = team,
                            workspaceMode = workspaceMode,
                            currentUserId = uid,
                            members = members,
                            telemetryList = telemetryList,
                            localSensor = localSensor,
                            isOnDuty = isOnDuty,
                            onToggleDuty = { enable ->
                                if (enable) {
                                    val perms = buildList {
                                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                                        add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            add(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }.toTypedArray()
                                    dutyPermissionLauncher.launch(perms)
                                } else {
                                    viewModel.setOnDuty(false)
                                }
                            },
                            onForceSync = viewModel::forceSyncTelemetryNow,
                            onStartIntercom = ::requestAndStartIntercom,
                            onQuickCallingCard = { targetUid, targetName ->
                                alertTargetUid = targetUid
                                alertTargetName = targetName
                                currentTab = CommandTab.ALERTS
                            },
                            onOpenChat = { targetUid ->
                                viewModel.openDirectMessageWith(targetUid)
                                currentTab = CommandTab.MESSAGES
                            }
                        )

                        CommandTab.ALERTS -> AlertsTabScreen(
                            currentUserId = uid,
                            members = members,
                            alerts = alerts,
                            preselectedTargetUid = alertTargetUid,
                            preselectedTargetName = alertTargetName,
                            isBusy = busyAction,
                            onConsumePreselected = {
                                alertTargetUid = null
                                alertTargetName = null
                            },
                            onSendCallingCard = viewModel::sendCallingCard,
                            onResolveAlert = viewModel::resolveCallingCard
                        )

                        CommandTab.INTERCOM -> IntercomTabScreen(
                            currentUserId = uid,
                            members = members,
                            telemetryList = telemetryList,
                            sessions = sessions,
                            hasMicPermission = hasMicPermission,
                            onRequestMicPermission = {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onStartIntercom = ::requestAndStartIntercom
                        )

                        CommandTab.MESSAGES -> MessagingTabScreen(
                            currentUserId = uid,
                            members = members,
                            allMessages = messages,
                            selectedChannelId = selectedChatChannelId,
                            onSelectChannel = viewModel::selectChatChannel,
                            onSendMessage = viewModel::sendChatMessage,
                            onMarkRead = viewModel::markMessagesAsRead
                        )
                    }
                }
            }
        }
    }

    // Global Full-Screen Calling Card Takeover Overlay
    activeCallingCard?.let { alert ->
        CallingCardTakeoverDialog(
            alert = alert,
            onAcknowledge = { quickReply ->
                viewModel.acknowledgeCallingCard(alert, quickReply)
            }
        )
    }

    // Global Full-Screen 2-Way Auto-Answer Intercom Overlay
    activeIntercom?.let { session ->
        ActiveIntercomOverlayDialog(
            session = session,
            currentUserId = uid,
            localVoiceRms = localVoiceRms,
            remoteVoiceRms = remoteVoiceRms,
            isMuted = isMicMuted,
            isSpeakerOn = isSpeakerEnabled,
            micPermissionMissing = micPermissionMissing,
            onRequestMicPermission = {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onToggleMute = viewModel::toggleMicMute,
            onToggleSpeaker = viewModel::toggleSpeaker,
            onEndCall = viewModel::endActiveIntercom
        )
    }

    if (showSettingsSheet) {
        TeamSettingsSheet(
            team = team,
            currentDisplayName = viewModel.currentDisplayName(),
            currentCallsign = myMember?.callsign ?: "UNIT",
            workspaceMode = workspaceMode,
            onDismiss = { showSettingsSheet = false },
            onCopiedCode = {
                viewModel.clearSnackbar()
            },
            onChangeWorkspaceMode = viewModel::setWorkspaceMode,
            onUpdateIdentity = viewModel::updateMyIdentity,
            onLeaveTeam = viewModel::leaveTeam,
            onSignOut = ::triggerSignOut
        )
    }
}
