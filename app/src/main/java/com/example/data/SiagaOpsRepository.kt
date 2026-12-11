package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class SiagaOpsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val random = SecureRandom()

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "Pengguna harus masuk dengan Google terlebih dahulu." }
        return uid
    }

    private fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) { append(chars[random.nextInt(chars.length)]) }
        }
    }

    private fun defaultCallsign(roleLabel: String, uid: String): String {
        val suffix = uid.takeLast(3).uppercase().filter { it.isLetterOrDigit() }.ifEmpty { "01" }
        return if (roleLabel == "ADMIN") "CMD-$suffix" else "UNIT-$suffix"
    }

    // --- USER PROFILE ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String
    ): Result<UserProfile> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(uid = uid, displayName = displayName, email = email)
                Result.success(existing)
            } else {
                val safeName = displayName.trim().ifBlank { "Personel Siaga" }.take(80)
                val safeEmail = email.trim().ifBlank { "user@siagaops.local" }.take(120)
                val payload = mapOf(
                    "uid" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "activeTeamId" to "",
                    "workspaceMode" to WorkspaceMode.FIELD.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(
                    UserProfile(
                        id = uid,
                        uid = uid,
                        displayName = safeName,
                        email = safeEmail,
                        activeTeamId = "",
                        workspaceMode = WorkspaceMode.FIELD.name
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWorkspaceMode(mode: WorkspaceMode): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "workspaceMode" to mode.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- TEAMS & ONBOARDING ---

    fun observeTeam(teamId: String, currentUserId: String): Flow<Team?> = flow {
        require(teamId.isNotBlank() && currentUserId.isNotBlank())
        val path = "teams/$teamId"
        emitAll(
            db.collection("teams").document(teamId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(Team::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.GET, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun createTeam(
        teamName: String,
        displayName: String,
        callsign: String
    ): Result<Team> {
        var path = "teams"
        return try {
            val uid = requireUserId()
            val cleanTeamName = teamName.trim().take(60)
            require(cleanTeamName.length >= 2) { "Nama tim minimal 2 karakter." }
            val safeName = displayName.trim().ifBlank { "Komandan" }.take(80)
            val safeCallsign = callsign.trim().ifBlank { defaultCallsign("ADMIN", uid) }.take(24)

            val teamRef = db.collection("teams").document()
            val teamId = teamRef.id
            val inviteCode = generateInviteCode()
            path = "teams/$teamId"

            val memberUids = listOf(uid)
            teamRef.set(
                mapOf(
                    "name" to cleanTeamName,
                    "inviteCode" to inviteCode,
                    "adminUid" to uid,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            path = "teamInvites/$inviteCode"
            db.collection("teamInvites").document(inviteCode).set(
                mapOf(
                    "inviteCode" to inviteCode,
                    "teamId" to teamId,
                    "teamName" to cleanTeamName,
                    "adminUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            path = "teams/$teamId/members/$uid"
            db.collection("teams").document(teamId).collection("members").document(uid).set(
                mapOf(
                    "uid" to uid,
                    "teamId" to teamId,
                    "displayName" to safeName,
                    "roleLabel" to "ADMIN",
                    "callsign" to safeCallsign,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            path = "teams/$teamId/telemetry/$uid"
            db.collection("teams").document(teamId).collection("telemetry").document(uid).set(
                mapOf(
                    "uid" to uid,
                    "teamId" to teamId,
                    "displayName" to safeName,
                    "latitude" to 0.0,
                    "longitude" to 0.0,
                    "accuracyMeters" to 0.0,
                    "speedKmh" to 0.0,
                    "motionState" to MotionState.STATIONARY.name,
                    "accelMagnitude" to 0.0,
                    "batteryPercent" to 100,
                    "charging" to false,
                    "networkType" to NetworkTransport.WIFI.name,
                    "onDuty" to true,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "activeTeamId" to teamId,
                    "workspaceMode" to WorkspaceMode.COMMAND.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                Team(
                    id = teamId,
                    name = cleanTeamName,
                    inviteCode = inviteCode,
                    adminUid = uid,
                    memberUids = memberUids
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinTeamByInviteCode(
        rawCode: String,
        displayName: String,
        callsign: String
    ): Result<Team> {
        var path = "teamInvites"
        return try {
            val uid = requireUserId()
            val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
            require(code.length in 6..12) { "Kode Tim harus terdiri dari 6 karakter huruf/angka." }
            val safeName = displayName.trim().ifBlank { "Personel Lapangan" }.take(80)

            path = "teamInvites/$code"
            val inviteSnap = db.collection("teamInvites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Kode Tim '$code' tidak ditemukan."))
            }
            val invite = inviteSnap.toObject(TeamInvite::class.java)
                ?: return Result.failure(IllegalStateException("Data undangan tim tidak valid."))

            val teamId = invite.teamId
            path = "teams/$teamId"
            val teamRef = db.collection("teams").document(teamId)

            // Try reading team first (if already a member) or join via arrayUnion
            val existingTeam = try {
                teamRef.get().await().toObject(Team::class.java)
            } catch (_: Exception) {
                null
            }

            if (existingTeam == null || uid !in existingTeam.memberUids) {
                teamRef.update(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val updatedTeam = teamRef.get().await()
                .toObject(Team::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Gagal memuat data tim."))

            val memberUids = updatedTeam.memberUids
            val isTeamAdmin = updatedTeam.adminUid == uid
            val roleLabel = if (isTeamAdmin) "ADMIN" else "EMPLOYEE"
            val safeCallsign = callsign.trim().ifBlank { defaultCallsign(roleLabel, uid) }.take(24)

            // Create or update own member document
            path = "teams/$teamId/members/$uid"
            val memberRef = teamRef.collection("members").document(uid)
            val memberExists = try { memberRef.get().await().exists() } catch (_: Exception) { false }
            if (memberExists) {
                memberRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "callsign" to safeCallsign,
                        "memberUids" to memberUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                memberRef.set(
                    mapOf(
                        "uid" to uid,
                        "teamId" to teamId,
                        "displayName" to safeName,
                        "roleLabel" to roleLabel,
                        "callsign" to safeCallsign,
                        "memberUids" to memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Create or update own telemetry document
            path = "teams/$teamId/telemetry/$uid"
            val telemetryRef = teamRef.collection("telemetry").document(uid)
            val telemetryExists = try { telemetryRef.get().await().exists() } catch (_: Exception) { false }
            if (telemetryExists) {
                telemetryRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "memberUids" to memberUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                telemetryRef.set(
                    mapOf(
                        "uid" to uid,
                        "teamId" to teamId,
                        "displayName" to safeName,
                        "latitude" to 0.0,
                        "longitude" to 0.0,
                        "accuracyMeters" to 0.0,
                        "speedKmh" to 0.0,
                        "motionState" to MotionState.STATIONARY.name,
                        "accelMagnitude" to 0.0,
                        "batteryPercent" to 100,
                        "charging" to false,
                        "networkType" to NetworkTransport.WIFI.name,
                        "onDuty" to false,
                        "memberUids" to memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Sync canonical memberUids onto existing peers so everyone sees each other immediately
            syncPeerMemberUids(teamId, memberUids)

            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "activeTeamId" to teamId,
                    "workspaceMode" to if (isTeamAdmin) WorkspaceMode.COMMAND.name else WorkspaceMode.FIELD.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(updatedTeam)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun syncPeerMemberUids(teamId: String, memberUids: List<String>) {
        if (teamId.isBlank() || memberUids.isEmpty()) return
        val teamRef = db.collection("teams").document(teamId)
        for (peerUid in memberUids) {
            try {
                teamRef.collection("members").document(peerUid).update(
                    mapOf(
                        "memberUids" to memberUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (_: Exception) {
                // Peer doc may not exist yet; safe to skip
            }
            try {
                teamRef.collection("telemetry").document(peerUid).update(
                    mapOf(
                        "memberUids" to memberUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (_: Exception) {
                // Peer doc may not exist yet; safe to skip
            }
        }
    }

    suspend fun leaveActiveTeam(team: Team): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            if (team.adminUid != uid && uid in team.memberUids) {
                path = "teams/${team.id}"
                db.collection("teams").document(team.id).update(
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "activeTeamId" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- MEMBERS & TELEMETRY ---

    fun observeTeamMembers(teamId: String, currentUserId: String): Flow<List<TeamMember>> = flow {
        require(teamId.isNotBlank() && currentUserId.isNotBlank())
        val path = "teams/$teamId/members"
        emitAll(
            db.collection("teams").document(teamId).collection("members")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TeamMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    fun observeTeamTelemetry(teamId: String, currentUserId: String): Flow<List<DeviceTelemetry>> = flow {
        require(teamId.isNotBlank() && currentUserId.isNotBlank())
        val path = "teams/$teamId/telemetry"
        emitAll(
            db.collection("teams").document(teamId).collection("telemetry")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DeviceTelemetry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.onDuty }
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun publishTelemetry(
        teamId: String,
        memberUids: List<String>,
        displayName: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        speedKmh: Double,
        motionState: MotionState,
        accelMagnitude: Double,
        batteryPercent: Int,
        charging: Boolean,
        networkType: NetworkTransport,
        onDuty: Boolean
    ): Result<Unit> {
        var path = "teams/$teamId/telemetry"
        return try {
            val uid = requireUserId()
            require(teamId.isNotBlank())
            path = "teams/$teamId/telemetry/$uid"
            val docRef = db.collection("teams").document(teamId).collection("telemetry").document(uid)
            val safeMembers = if (uid in memberUids) memberUids else memberUids + uid
            val safeLat = latitude.coerceIn(-90.0, 90.0)
            val safeLng = longitude.coerceIn(-180.0, 180.0)
            val safeAcc = accuracyMeters.coerceIn(0.0, 100000.0)
            val safeSpeed = speedKmh.coerceIn(0.0, 500.0)
            val safeAccel = accelMagnitude.coerceIn(0.0, 100.0)
            val safeBattery = batteryPercent.coerceIn(0, 100)
            val safeName = displayName.trim().ifBlank { "Personel" }.take(80)

            val updatePayload = mapOf(
                "displayName" to safeName,
                "latitude" to safeLat,
                "longitude" to safeLng,
                "accuracyMeters" to safeAcc,
                "speedKmh" to safeSpeed,
                "motionState" to motionState.name,
                "accelMagnitude" to safeAccel,
                "batteryPercent" to safeBattery,
                "charging" to charging,
                "networkType" to networkType.name,
                "onDuty" to onDuty,
                "memberUids" to safeMembers,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            try {
                docRef.update(updatePayload).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                    val createPayload = updatePayload + mapOf(
                        "uid" to uid,
                        "teamId" to teamId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    docRef.set(createPayload).await()
                } else {
                    throw e
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMyCallsign(teamId: String, displayName: String, callsign: String, memberUids: List<String>): Result<Unit> {
        var path = "teams/$teamId/members"
        return try {
            val uid = requireUserId()
            path = "teams/$teamId/members/$uid"
            val safeName = displayName.trim().ifBlank { "Personel" }.take(80)
            val safeCallsign = callsign.trim().ifBlank { "UNIT-01" }.take(24)
            val safeMembers = if (uid in memberUids) memberUids else memberUids + uid
            db.collection("teams").document(teamId).collection("members").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "callsign" to safeCallsign,
                    "memberUids" to safeMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- CALLING CARD ALERTS ---

    fun observeAlerts(teamId: String, currentUserId: String): Flow<List<CallingCardAlert>> = flow {
        require(teamId.isNotBlank() && currentUserId.isNotBlank())
        val path = "teams/$teamId/alerts"
        emitAll(
            db.collection("teams").document(teamId).collection("alerts")
                .whereArrayContains("memberUids", currentUserId)
                .limit(80)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallingCardAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun sendCallingCardAlert(
        teamId: String,
        memberUids: List<String>,
        senderName: String,
        targetUid: String,
        targetName: String,
        title: String,
        body: String,
        priority: AlertPriority
    ): Result<String> {
        var path = "teams/$teamId/alerts"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            val cleanBody = body.trim().take(500)
            require(cleanTitle.isNotEmpty()) { "Judul peringatan wajib diisi." }
            require(cleanBody.isNotEmpty()) { "Isi instruksi wajib diisi." }

            val docRef = db.collection("teams").document(teamId).collection("alerts").document()
            path = docRef.path
            val safeMembers = if (uid in memberUids) memberUids else memberUids + uid

            docRef.set(
                mapOf(
                    "teamId" to teamId,
                    "title" to cleanTitle,
                    "body" to cleanBody,
                    "priority" to priority.name,
                    "senderUid" to uid,
                    "senderName" to senderName.trim().ifBlank { "Pusat Komando" }.take(80),
                    "targetUid" to targetUid.ifBlank { "ALL" }.take(128),
                    "targetName" to targetName.trim().ifBlank { "Semua Personel" }.take(80),
                    "acknowledgedBy" to emptyList<String>(),
                    "status" to "ACTIVE",
                    "memberUids" to safeMembers,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeAlert(teamId: String, alert: CallingCardAlert): Result<Unit> {
        var path = "teams/$teamId/alerts/${alert.id}"
        return try {
            val uid = requireUserId()
            require(alert.id.isNotBlank())
            if (alert.status == "RESOLVED") return Result.success(Unit)

            val docRef = db.collection("teams").document(teamId).collection("alerts").document(alert.id)
            path = docRef.path
            val updatedAck = (alert.acknowledgedBy + uid).distinct()
            val nextStatus = if (alert.targetUid != "ALL" && alert.targetUid == uid) "RESOLVED" else "ACTIVE"
            docRef.update(
                mapOf(
                    "acknowledgedBy" to updatedAck,
                    "status" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveAlert(teamId: String, alertId: String): Result<Unit> {
        var path = "teams/$teamId/alerts/$alertId"
        return try {
            requireUserId()
            require(alertId.isNotBlank())
            db.collection("teams").document(teamId).collection("alerts").document(alertId).update(
                mapOf(
                    "status" to "RESOLVED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 2-WAY AUTO-ANSWER INTERCOM ---

    fun observeIntercomSessions(teamId: String, currentUserId: String): Flow<List<IntercomSession>> = flow {
        require(teamId.isNotBlank() && currentUserId.isNotBlank())
        val path = "teams/$teamId/intercom"
        emitAll(
            db.collection("teams").document(teamId).collection("intercom")
                .whereArrayContains("memberUids", currentUserId)
                .limit(40)
                .snapshots()
                .map { snap ->
                    snap.toObjects(IntercomSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun startIntercomSession(
        teamId: String,
        memberUids: List<String>,
        callerName: String,
        calleeUid: String,
        calleeName: String
    ): Result<String> {
        var path = "teams/$teamId/intercom"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("teams").document(teamId).collection("intercom").document()
            path = docRef.path
            val safeMembers = if (uid in memberUids) memberUids else memberUids + uid

            docRef.set(
                mapOf(
                    "teamId" to teamId,
                    "callerUid" to uid,
                    "callerName" to callerName.trim().ifBlank { "Komandan" }.take(80),
                    "calleeUid" to calleeUid.ifBlank { "ALL" }.take(128),
                    "calleeName" to calleeName.trim().ifBlank { "Semua Personel" }.take(80),
                    "status" to "ACTIVE",
                    "autoAnswer" to true,
                    "memberUids" to safeMembers,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun endIntercomSession(teamId: String, sessionId: String): Result<Unit> {
        var path = "teams/$teamId/intercom/$sessionId"
        return try {
            requireUserId()
            require(sessionId.isNotBlank())
            db.collection("teams").document(teamId).collection("intercom").document(sessionId).update(
                mapOf(
                    "status" to "ENDED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeAudioFrames(
        teamId: String,
        sessionId: String,
        currentUserId: String
    ): Flow<List<IntercomAudioFrame>> = flow {
        require(teamId.isNotBlank() && sessionId.isNotBlank() && currentUserId.isNotBlank())
        val path = "teams/$teamId/intercom/$sessionId/frames"
        emitAll(
            db.collection("teams").document(teamId)
                .collection("intercom").document(sessionId)
                .collection("frames")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(IntercomAudioFrame::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.seq }
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun sendAudioFrame(
        teamId: String,
        sessionId: String,
        seq: Int,
        adpcmBase64: String,
        rmsLevel: Double,
        memberUids: List<String>
    ): Result<Unit> {
        var path = "teams/$teamId/intercom/$sessionId/frames"
        return try {
            val uid = requireUserId()
            if (adpcmBase64.isBlank() || adpcmBase64.length > 16000) return Result.success(Unit)
            val docRef = db.collection("teams").document(teamId)
                .collection("intercom").document(sessionId)
                .collection("frames").document()
            path = docRef.path
            val safeMembers = if (uid in memberUids) memberUids else memberUids + uid

            docRef.set(
                mapOf(
                    "sessionId" to sessionId,
                    "senderUid" to uid,
                    "seq" to seq.coerceIn(0, 1000000),
                    "adpcmBase64" to adpcmBase64,
                    "rmsLevel" to rmsLevel.coerceIn(0.0, 1.0),
                    "memberUids" to safeMembers,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- 2-WAY MESSAGING ---

    fun observeMessages(teamId: String, currentUserId: String): Flow<List<TeamMessage>> = flow {
        require(teamId.isNotBlank() && currentUserId.isNotBlank())
        val path = "teams/$teamId/messages"
        emitAll(
            db.collection("teams").document(teamId).collection("messages")
                .whereArrayContains("memberUids", currentUserId)
                .limit(120)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TeamMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun sendMessage(
        teamId: String,
        channelId: String,
        senderName: String,
        senderRole: String,
        body: String,
        urgent: Boolean,
        memberUids: List<String>
    ): Result<Unit> {
        var path = "teams/$teamId/messages"
        return try {
            val uid = requireUserId()
            val cleanBody = body.trim().take(1000)
            require(cleanBody.isNotEmpty()) { "Pesan tidak boleh kosong." }
            val docRef = db.collection("teams").document(teamId).collection("messages").document()
            path = docRef.path
            val safeMembers = if (uid in memberUids) memberUids else memberUids + uid
            val safeRole = if (senderRole == "ADMIN") "ADMIN" else "EMPLOYEE"

            docRef.set(
                mapOf(
                    "teamId" to teamId,
                    "channelId" to channelId.take(160),
                    "senderUid" to uid,
                    "senderName" to senderName.trim().ifBlank { "Personel" }.take(80),
                    "senderRole" to safeRole,
                    "body" to cleanBody,
                    "urgent" to urgent,
                    "readBy" to listOf(uid),
                    "memberUids" to safeMembers,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markMessageRead(teamId: String, message: TeamMessage): Result<Unit> {
        var path = "teams/$teamId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            if (message.id.isBlank() || uid in message.readBy) return Result.success(Unit)
            val updatedReadBy = (message.readBy + uid).distinct()
            db.collection("teams").document(teamId).collection("messages").document(message.id).update(
                mapOf(
                    "readBy" to updatedReadBy,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun logFlowErrorIfSignedIn(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val toLog = firestoreError ?: error
        if (auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(toLog, operationType, path)
        }
    }
}
