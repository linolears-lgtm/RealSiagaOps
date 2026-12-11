package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AlertPriority
import com.example.data.CallingCardAlert
import com.example.data.DeviceTelemetry
import com.example.data.IntercomSession
import com.example.data.MotionState
import com.example.data.SiagaOpsRepository
import com.example.data.Team
import com.example.data.TeamMember
import com.example.data.TeamMessage
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.WorkspaceMode
import com.example.data.buildDirectChannelId
import com.example.engine.CallingCardNotifier
import com.example.engine.DeviceTelemetryTracker
import com.example.engine.DutyTelemetryService
import com.example.engine.IntercomAudioEngine
import com.example.engine.LocalSensorSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class SiagaOpsViewModel(
    private val repository: SiagaOpsRepository,
    val currentUserId: String,
    val currentUserName: String,
    val currentUserEmail: String,
    appContext: Context
) : ViewModel() {

    companion object {
        private const val TAG = "SiagaOpsVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    private val context = appContext.applicationContext
    private val telemetryTracker = DeviceTelemetryTracker(context)
    private val audioEngine = IntercomAudioEngine(context)

    val localSensor: StateFlow<LocalSensorSnapshot> = telemetryTracker.snapshot
    val localVoiceRms: StateFlow<Float> = audioEngine.localRms
    val remoteVoiceRms: StateFlow<Float> = audioEngine.remoteRms
    val isMicMuted: StateFlow<Boolean> = audioEngine.isMuted
    val isSpeakerEnabled: StateFlow<Boolean> = audioEngine.speakerEnabled
    val micPermissionMissing: StateFlow<Boolean> = audioEngine.micPermissionMissing

    private val _isOnDuty = MutableStateFlow(false)
    val isOnDuty: StateFlow<Boolean> = _isOnDuty.asStateFlow()

    private val _busyAction = MutableStateFlow(false)
    val busyAction: StateFlow<Boolean> = _busyAction.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _selectedChatChannelId = MutableStateFlow("BROADCAST")
    val selectedChatChannelId: StateFlow<String> = _selectedChatChannelId.asStateFlow()

    private val _dismissedAlertIds = MutableStateFlow<Set<String>>(emptySet())
    private var lastNotifiedAlertId: String? = null
    private var activeIntercomSessionId: String? = null
    private var frameObserverJob: Job? = null
    private var telemetrySyncJob: Job? = null
    private val playedFrameIds = LinkedHashSet<String>()

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .toUiState("Gagal memuat profil pengguna")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val activeTeamIdFlow: Flow<String> = userProfileState
        .map { state -> (state as? UiState.Success)?.data?.activeTeamId.orEmpty() }
        .distinctUntilChanged()

    val teamState: StateFlow<UiState<Team?>> = activeTeamIdFlow
        .flatMapLatest { teamId ->
            if (teamId.isBlank()) flowOf(UiState.Success(null))
            else repository.observeTeam(teamId, currentUserId).toUiState("Gagal memuat data tim")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val membersState: StateFlow<UiState<List<TeamMember>>> = activeTeamIdFlow
        .flatMapLatest { teamId ->
            if (teamId.isBlank()) flowOf(UiState.Success(emptyList()))
            else repository.observeTeamMembers(teamId, currentUserId).toUiState("Gagal memuat personel tim")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val telemetryState: StateFlow<UiState<List<DeviceTelemetry>>> = activeTeamIdFlow
        .flatMapLatest { teamId ->
            if (teamId.isBlank()) flowOf(UiState.Success(emptyList()))
            else repository.observeTeamTelemetry(teamId, currentUserId).toUiState("Gagal memuat telemetri perangkat")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val alertsState: StateFlow<UiState<List<CallingCardAlert>>> = activeTeamIdFlow
        .flatMapLatest { teamId ->
            if (teamId.isBlank()) flowOf(UiState.Success(emptyList()))
            else repository.observeAlerts(teamId, currentUserId).toUiState("Gagal memuat peringatan")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val intercomSessionsState: StateFlow<UiState<List<IntercomSession>>> = activeTeamIdFlow
        .flatMapLatest { teamId ->
            if (teamId.isBlank()) flowOf(UiState.Success(emptyList()))
            else repository.observeIntercomSessions(teamId, currentUserId).toUiState("Gagal memuat sesi intercom")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val messagesState: StateFlow<UiState<List<TeamMessage>>> = activeTeamIdFlow
        .flatMapLatest { teamId ->
            if (teamId.isBlank()) flowOf(UiState.Success(emptyList()))
            else repository.observeMessages(teamId, currentUserId).toUiState("Gagal memuat pesan tim")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    // Active incoming Calling Card targeting this user (unacknowledged & ACTIVE)
    val activeCallingCard: StateFlow<CallingCardAlert?> = combine(
        alertsState,
        _dismissedAlertIds
    ) { state, dismissed ->
        val list = (state as? UiState.Success)?.data ?: return@combine null
        list.firstOrNull { alert ->
            alert.status == "ACTIVE" &&
                alert.id.isNotBlank() &&
                alert.id !in dismissed &&
                currentUserId !in alert.acknowledgedBy &&
                (alert.targetUid == currentUserId || alert.targetUid == "ALL") &&
                // Avoid hijacking sender's own screen on broadcast unless they explicitly targeted themselves
                (alert.senderUid != currentUserId || alert.targetUid == currentUserId)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    // Active 2-Way Auto-Answer Intercom Session involving this user
    val activeIntercomSession: StateFlow<IntercomSession?> = intercomSessionsState
        .map { state ->
            val list = (state as? UiState.Success)?.data ?: return@map null
            list.firstOrNull { session ->
                session.status == "ACTIVE" && (
                    session.callerUid == currentUserId ||
                        session.calleeUid == currentUserId ||
                        session.calleeUid == "ALL"
                    )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    init {
        CallingCardNotifier.ensureChannels(context)
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserName, currentUserEmail)
        }
        observeCallingCardSideEffects()
        observeIntercomAutoAnswerLifecycle()
        observeTeamMembershipSync()
        telemetryTracker.startTracking()
    }

    private fun observeCallingCardSideEffects() {
        viewModelScope.launch {
            activeCallingCard.collect { alert ->
                if (alert != null && alert.id != lastNotifiedAlertId) {
                    lastNotifiedAlertId = alert.id
                    val urgent = AlertPriority.fromRaw(alert.priority) == AlertPriority.URGENT
                    CallingCardNotifier.triggerAlertSoundAndVibration(context, urgent)
                    CallingCardNotifier.postFullScreenCallingCardNotification(context, alert)
                } else if (alert == null && lastNotifiedAlertId != null) {
                    CallingCardNotifier.stopAlertSoundAndVibration(context)
                    lastNotifiedAlertId = null
                }
            }
        }
    }

    private fun observeIntercomAutoAnswerLifecycle() {
        viewModelScope.launch {
            activeIntercomSession.collect { session ->
                if (session != null && session.id != activeIntercomSessionId) {
                    startAutoAnswerAudioForSession(session)
                } else if (session == null && activeIntercomSessionId != null) {
                    stopAutoAnswerAudio()
                }
            }
        }
    }

    private fun observeTeamMembershipSync() {
        viewModelScope.launch {
            teamState
                .map { (it as? UiState.Success)?.data }
                .distinctUntilChanged { a, b -> a?.id == b?.id && a?.memberUids == b?.memberUids }
                .collect { team ->
                    if (team != null && team.id.isNotBlank()) {
                        // Keep our own telemetry & member docs synced whenever team membership updates
                        pushTelemetryNow(team, _isOnDuty.value)
                    }
                }
        }
    }

    private fun startAutoAnswerAudioForSession(session: IntercomSession) {
        stopAutoAnswerAudio()
        activeIntercomSessionId = session.id
        playedFrameIds.clear()

        audioEngine.start { seq, base64Adpcm, rms ->
            val team = currentTeam() ?: return@start
            repository.sendAudioFrame(
                teamId = team.id,
                sessionId = session.id,
                seq = seq,
                adpcmBase64 = base64Adpcm,
                rmsLevel = rms.toDouble(),
                memberUids = team.memberUids
            )
        }

        frameObserverJob = viewModelScope.launch {
            repository.observeAudioFrames(session.teamId, session.id, currentUserId)
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    Log.w(TAG, "Intercom audio stream warning: ${error.message}")
                }
                .collect { frames ->
                    for (frame in frames) {
                        if (frame.id.isBlank() || frame.id in playedFrameIds) continue
                        playedFrameIds.add(frame.id)
                        if (playedFrameIds.size > 120) {
                            playedFrameIds.remove(playedFrameIds.first())
                        }
                        if (frame.senderUid != currentUserId) {
                            audioEngine.playRemoteFrame(frame.adpcmBase64, frame.rmsLevel.toFloat())
                        }
                    }
                }
        }
    }

    private fun stopAutoAnswerAudio() {
        activeIntercomSessionId = null
        frameObserverJob?.cancel()
        frameObserverJob = null
        audioEngine.stop()
        playedFrameIds.clear()
    }

    // --- TEAM & PROFILE ACTIONS ---

    fun createTeam(teamName: String, displayName: String, callsign: String) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.createTeam(teamName, displayName, callsign)
            _busyAction.value = false
            res.onSuccess { team ->
                _snackbarMessage.value = "Pusat Komando '${team.name}' aktif. Kode Tim: ${team.inviteCode}"
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Gagal membuat tim."
            }
        }
    }

    fun joinTeam(inviteCode: String, displayName: String, callsign: String) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.joinTeamByInviteCode(inviteCode, displayName, callsign)
            _busyAction.value = false
            res.onSuccess { team ->
                _snackbarMessage.value = "Berhasil bergabung ke tim '${team.name}'."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Kode Tim tidak ditemukan atau gagal bergabung."
            }
        }
    }

    fun setWorkspaceMode(mode: WorkspaceMode) {
        viewModelScope.launch {
            repository.updateWorkspaceMode(mode).onFailure { err ->
                _snackbarMessage.value = err.message ?: "Gagal mengubah tampilan peran."
            }
        }
    }

    fun updateMyIdentity(displayName: String, callsign: String) {
        val team = currentTeam() ?: return
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.updateMyCallsign(team.id, displayName, callsign, team.memberUids)
            _busyAction.value = false
            res.onSuccess {
                _snackbarMessage.value = "Identitas & callsign diperbarui."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Gagal memperbarui identitas."
            }
        }
    }

    fun leaveTeam() {
        val team = currentTeam() ?: return
        viewModelScope.launch {
            stopDutyTracking()
            stopAutoAnswerAudio()
            _busyAction.value = true
            val res = repository.leaveActiveTeam(team)
            _busyAction.value = false
            res.onSuccess {
                _snackbarMessage.value = "Keluar dari tim '${team.name}'."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Gagal keluar dari tim."
            }
        }
    }

    // --- TELEMETRY & ON-DUTY TRACKING ---

    fun setOnDuty(enabled: Boolean) {
        _isOnDuty.value = enabled
        val team = currentTeam()
        if (enabled) {
            telemetryTracker.startTracking()
            if (team != null) {
                DutyTelemetryService.start(context, team.name)
            }
            startPeriodicTelemetrySync()
        } else {
            stopDutyTracking()
        }
        if (team != null) {
            viewModelScope.launch { pushTelemetryNow(team, enabled) }
        }
    }

    fun onLocationPermissionGranted() {
        telemetryTracker.stopTracking()
        telemetryTracker.startTracking()
        currentTeam()?.let { team ->
            viewModelScope.launch { pushTelemetryNow(team, _isOnDuty.value) }
        }
    }

    private fun startPeriodicTelemetrySync() {
        telemetrySyncJob?.cancel()
        telemetrySyncJob = viewModelScope.launch {
            while (_isOnDuty.value) {
                val team = currentTeam()
                if (team != null) {
                    pushTelemetryNow(team, true)
                }
                val moving = localSensor.value.motionState != MotionState.STATIONARY
                delay(if (moving) 12000L else 25000L)
            }
        }
    }

    private fun stopDutyTracking() {
        _isOnDuty.value = false
        telemetrySyncJob?.cancel()
        telemetrySyncJob = null
        DutyTelemetryService.stop(context)
    }

    fun forceSyncTelemetryNow() {
        val team = currentTeam() ?: return
        viewModelScope.launch {
            pushTelemetryNow(team, _isOnDuty.value)
            _snackbarMessage.value = "Telemetri perangkat disinkronkan ke pusat komando."
        }
    }

    private suspend fun pushTelemetryNow(team: Team, onDuty: Boolean) {
        val sensor = telemetryTracker.refreshDeviceHealth()
        val displayName = currentDisplayName()
        repository.publishTelemetry(
            teamId = team.id,
            memberUids = team.memberUids,
            displayName = displayName,
            latitude = sensor.latitude,
            longitude = sensor.longitude,
            accuracyMeters = sensor.accuracyMeters,
            speedKmh = sensor.speedKmh,
            motionState = if (onDuty) sensor.motionState else MotionState.OFFLINE,
            accelMagnitude = sensor.accelMagnitude,
            batteryPercent = sensor.batteryPercent,
            charging = sensor.charging,
            networkType = sensor.networkType,
            onDuty = onDuty
        )
    }

    // --- CALLING CARD ALERTS ---

    fun sendCallingCard(
        targetUid: String,
        targetName: String,
        title: String,
        body: String,
        priority: AlertPriority
    ) {
        val team = currentTeam() ?: return
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.sendCallingCardAlert(
                teamId = team.id,
                memberUids = team.memberUids,
                senderName = currentDisplayName(),
                targetUid = targetUid,
                targetName = targetName,
                title = title,
                body = body,
                priority = priority
            )
            _busyAction.value = false
            res.onSuccess {
                _snackbarMessage.value = "Calling Card terkirim ke $targetName."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Gagal mengirim peringatan."
            }
        }
    }

    fun acknowledgeCallingCard(alert: CallingCardAlert, quickReplyMessage: String? = null) {
        CallingCardNotifier.stopAlertSoundAndVibration(context)
        _dismissedAlertIds.value = _dismissedAlertIds.value + alert.id
        val team = currentTeam() ?: return
        viewModelScope.launch {
            repository.acknowledgeAlert(team.id, alert)
            if (!quickReplyMessage.isNullOrBlank()) {
                val channelId = if (alert.senderUid == currentUserId || alert.targetUid == "ALL") {
                    "BROADCAST"
                } else {
                    buildDirectChannelId(currentUserId, alert.senderUid)
                }
                repository.sendMessage(
                    teamId = team.id,
                    channelId = channelId,
                    senderName = currentDisplayName(),
                    senderRole = currentRoleLabel(),
                    body = "[Konfirmasi: ${alert.title}] $quickReplyMessage",
                    urgent = false,
                    memberUids = team.memberUids
                )
            }
        }
    }

    fun resolveCallingCard(alertId: String) {
        val team = currentTeam() ?: return
        viewModelScope.launch {
            repository.resolveAlert(team.id, alertId)
        }
    }

    // --- 2-WAY AUTO-ANSWER INTERCOM ---

    fun startIntercomCall(calleeUid: String, calleeName: String) {
        val team = currentTeam() ?: return
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.startIntercomSession(
                teamId = team.id,
                memberUids = team.memberUids,
                callerName = currentDisplayName(),
                calleeUid = calleeUid,
                calleeName = calleeName
            )
            _busyAction.value = false
            res.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Gagal membuka saluran intercom."
            }
        }
    }

    fun endActiveIntercom() {
        val session = activeIntercomSession.value
        stopAutoAnswerAudio()
        if (session != null) {
            viewModelScope.launch {
                repository.endIntercomSession(session.teamId, session.id)
            }
        }
    }

    fun toggleMicMute() {
        audioEngine.setMuted(!audioEngine.isMuted.value)
    }

    fun toggleSpeaker() {
        audioEngine.setSpeakerphone(!audioEngine.speakerEnabled.value)
    }

    fun onMicPermissionGranted() {
        val session = activeIntercomSession.value ?: return
        startAutoAnswerAudioForSession(session)
    }

    // --- 2-WAY MESSAGING ---

    fun selectChatChannel(channelId: String) {
        _selectedChatChannelId.value = channelId
    }

    fun openDirectMessageWith(peerUid: String) {
        _selectedChatChannelId.value = buildDirectChannelId(currentUserId, peerUid)
    }

    fun sendChatMessage(body: String, urgent: Boolean) {
        val team = currentTeam() ?: return
        val channelId = _selectedChatChannelId.value
        viewModelScope.launch {
            val res = repository.sendMessage(
                teamId = team.id,
                channelId = channelId,
                senderName = currentDisplayName(),
                senderRole = currentRoleLabel(),
                body = body,
                urgent = urgent,
                memberUids = team.memberUids
            )
            res.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Gagal mengirim pesan."
            }
        }
    }

    fun markMessagesAsRead(messages: List<TeamMessage>) {
        val team = currentTeam() ?: return
        val unread = messages.filter { it.senderUid != currentUserId && currentUserId !in it.readBy }
        if (unread.isEmpty()) return
        viewModelScope.launch {
            unread.take(15).forEach { msg ->
                repository.markMessageRead(team.id, msg)
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun prepareForSignOut() {
        stopDutyTracking()
        stopAutoAnswerAudio()
        CallingCardNotifier.stopAlertSoundAndVibration(context)
        telemetryTracker.stopTracking()
    }

    fun currentTeam(): Team? = (teamState.value as? UiState.Success)?.data

    fun currentDisplayName(): String {
        val profileName = (userProfileState.value as? UiState.Success)?.data?.displayName
        return profileName?.ifBlank { currentUserName } ?: currentUserName.ifBlank { "Personel" }
    }

    fun currentRoleLabel(): String {
        val team = currentTeam()
        return if (team != null && team.adminUid == currentUserId) "ADMIN" else "EMPLOYEE"
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackError, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackError))
            }

    override fun onCleared() {
        super.onCleared()
        prepareForSignOut()
    }
}
