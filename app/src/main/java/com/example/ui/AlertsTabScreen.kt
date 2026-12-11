package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AlertPriority
import com.example.data.CallingCardAlert
import com.example.data.TeamMember
import com.example.ui.theme.CommandCard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TacticalSlate
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.theme.VoidObsidian
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AlertsTabScreen(
    currentUserId: String,
    members: List<TeamMember>,
    alerts: List<CallingCardAlert>,
    preselectedTargetUid: String?,
    preselectedTargetName: String?,
    isBusy: Boolean,
    onConsumePreselected: () -> Unit,
    onSendCallingCard: (
        targetUid: String,
        targetName: String,
        title: String,
        body: String,
        priority: AlertPriority
    ) -> Unit,
    onResolveAlert: (alertId: String) -> Unit
) {
    var targetUid by remember { mutableStateOf("ALL") }
    var targetName by remember { mutableStateOf("Semua Personel") }
    var priority by remember { mutableStateOf(AlertPriority.URGENT) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    LaunchedEffect(preselectedTargetUid) {
        if (!preselectedTargetUid.isNullOrBlank()) {
            targetUid = preselectedTargetUid
            targetName = preselectedTargetName ?: "Personel"
            onConsumePreselected()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidObsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                color = CommandCard,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = SignalAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "KIRIM CALLING CARD LAYAR PENUH",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Mengambil alih layar perangkat target disertai nada & getaran sampai dikonfirmasi.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = "TARGET PENERIMA",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = targetUid == "ALL",
                                onClick = {
                                    targetUid = "ALL"
                                    targetName = "Semua Personel"
                                },
                                label = { Text("Semua Personel") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = ElectricCyan
                                ),
                                modifier = Modifier.testTag("alert_target_all")
                            )
                        }
                        items(members, key = { it.uid }) { member ->
                            val label = if (member.uid == currentUserId) {
                                "${member.displayName} (Uji Perangkat Ini)"
                            } else {
                                "${member.displayName} (${member.callsign})"
                            }
                            FilterChip(
                                selected = targetUid == member.uid,
                                onClick = {
                                    targetUid = member.uid
                                    targetName = member.displayName
                                },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = ElectricCyan
                                ),
                                modifier = Modifier.testTag("alert_target_${member.uid}")
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = "TINGKAT URGENSI",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AlertPriority.entries.forEach { p ->
                            val accent = if (p == AlertPriority.URGENT) CrimsonAlert else SignalAmber
                            FilterChip(
                                selected = priority == p,
                                onClick = { priority = p },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (p == AlertPriority.URGENT) Icons.Filled.Warning else Icons.Filled.NotificationsActive,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(p.labelId) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.22f),
                                    selectedLabelColor = accent
                                ),
                                modifier = Modifier.testTag("alert_priority_${p.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = HairlineBorder,
                        focusedLabelColor = ElectricCyan,
                        cursorColor = ElectricCyan
                    )

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(100) },
                        label = { Text("Judul Peringatan") },
                        placeholder = { Text("Mis. Segera Merapat ke Gerbang B") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alert_title_input")
                    )

                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it.take(500) },
                        label = { Text("Detail Instruksi") },
                        placeholder = { Text("Tulis instruksi operasional yang harus segera dibaca…") },
                        minLines = 2,
                        maxLines = 4,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alert_body_input")
                    )

                    Spacer(Modifier.height(14.dp))

                    val accent = if (priority == AlertPriority.URGENT) CrimsonAlert else SignalAmber
                    Button(
                        onClick = {
                            onSendCallingCard(targetUid, targetName, title, body, priority)
                            title = ""
                            body = ""
                        },
                        enabled = !isBusy && title.trim().isNotEmpty() && body.trim().isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = VoidObsidian
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("send_calling_card_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "KIRIM CALLING CARD KE ${targetName.uppercase()}",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "RIWAYAT & STATUS KONFIRMASI (${alerts.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (alerts.isEmpty()) {
            item {
                Surface(
                    color = TacticalSlate,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Belum ada riwayat Calling Card. Pilih target (atau pilih 'Uji Perangkat Ini' untuk menguji langsung) lalu kirim peringatan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(alerts, key = { it.id }) { alert ->
                AlertLogCard(
                    alert = alert,
                    members = members,
                    canResolve = alert.status == "ACTIVE" && alert.senderUid == currentUserId,
                    onResolve = { onResolveAlert(alert.id) }
                )
            }
        }
    }
}

@Composable
private fun AlertLogCard(
    alert: CallingCardAlert,
    members: List<TeamMember>,
    canResolve: Boolean,
    onResolve: () -> Unit
) {
    val isUrgent = AlertPriority.fromRaw(alert.priority) == AlertPriority.URGENT
    val isResolved = alert.status == "RESOLVED"
    val accent = when {
        isResolved -> TacticalEmerald
        isUrgent -> CrimsonAlert
        else -> SignalAmber
    }
    val timeText = remember(alert.createdAt) {
        val d = alert.createdAt?.toDate() ?: Date()
        SimpleDateFormat("HH:mm • dd MMM", Locale.getDefault()).format(d)
    }
    val ackNames = remember(alert.acknowledgedBy, members) {
        val map = members.associateBy { it.uid }
        alert.acknowledgedBy.mapNotNull { map[it]?.displayName ?: it.take(6) }
    }

    Surface(
        color = CommandCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "${alert.priority} • ${if (isResolved) "SELESAI" else "AKTIF"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = timeText,
                    style = TelemetryMonoStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = alert.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = alert.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (ackNames.isNotEmpty()) Icons.Filled.CheckCircle else Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = if (ackNames.isNotEmpty()) TacticalEmerald else SignalAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (ackNames.isEmpty()) "Menunggu konfirmasi ${alert.targetName}"
                        else "Dikonfirmasi: ${ackNames.joinToString(", ")}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (ackNames.isNotEmpty()) TacticalEmerald else SignalAmber
                    )
                }

                if (canResolve) {
                    OutlinedButton(
                        onClick = onResolve,
                        border = BorderStroke(1.dp, HairlineBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Tutup", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
