package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WorkspaceMode {
    COMMAND,
    FIELD;

    companion object {
        fun fromRaw(raw: String?): WorkspaceMode =
            entries.firstOrNull { it.name == raw } ?: FIELD
    }
}

enum class MotionState(val labelId: String) {
    STATIONARY("Diam"),
    WALKING("Berjalan"),
    MOVING_FAST("Bergerak Cepat"),
    OFFLINE("Offline");

    companion object {
        fun fromRaw(raw: String?): MotionState =
            entries.firstOrNull { it.name == raw } ?: STATIONARY
    }
}

enum class AlertPriority(val labelId: String) {
    URGENT("DARURAT"),
    DIRECTIVE("INSTRUKSI");

    companion object {
        fun fromRaw(raw: String?): AlertPriority =
            entries.firstOrNull { it.name == raw } ?: DIRECTIVE
    }
}

enum class NetworkTransport(val labelId: String) {
    WIFI("Wi-Fi"),
    CELLULAR("Seluler"),
    OFFLINE("Offline");

    companion object {
        fun fromRaw(raw: String?): NetworkTransport =
            entries.firstOrNull { it.name == raw } ?: OFFLINE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeTeamId: String = "",
    val workspaceMode: String = WorkspaceMode.FIELD.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Team(
    @DocumentId val id: String = "",
    val name: String = "",
    val inviteCode: String = "",
    val adminUid: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeamInvite(
    @DocumentId val id: String = "",
    val inviteCode: String = "",
    val teamId: String = "",
    val teamName: String = "",
    val adminUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeamMember(
    @DocumentId val id: String = "",
    val uid: String = "",
    val teamId: String = "",
    val displayName: String = "",
    val roleLabel: String = "EMPLOYEE",
    val callsign: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeviceTelemetry(
    @DocumentId val id: String = "",
    val uid: String = "",
    val teamId: String = "",
    val displayName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val speedKmh: Double = 0.0,
    val motionState: String = MotionState.STATIONARY.name,
    val accelMagnitude: Double = 0.0,
    val batteryPercent: Int = 100,
    val charging: Boolean = false,
    val networkType: String = NetworkTransport.WIFI.name,
    val onDuty: Boolean = false,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallingCardAlert(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val title: String = "",
    val body: String = "",
    val priority: String = AlertPriority.DIRECTIVE.name,
    val senderUid: String = "",
    val senderName: String = "",
    val targetUid: String = "ALL",
    val targetName: String = "Semua Personel",
    val acknowledgedBy: List<String> = emptyList(),
    val status: String = "ACTIVE",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IntercomSession(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val calleeUid: String = "ALL",
    val calleeName: String = "Semua Personel",
    val status: String = "ACTIVE",
    val autoAnswer: Boolean = true,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IntercomAudioFrame(
    @DocumentId val id: String = "",
    val sessionId: String = "",
    val senderUid: String = "",
    val seq: Int = 0,
    val adpcmBase64: String = "",
    val rmsLevel: Double = 0.0,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeamMessage(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val channelId: String = "BROADCAST",
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = "EMPLOYEE",
    val body: String = "",
    val urgent: Boolean = false,
    val readBy: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

fun buildDirectChannelId(uidA: String, uidB: String): String {
    return if (uidA <= uidB) "${uidA}__${uidB}" else "${uidB}__${uidA}"
}
