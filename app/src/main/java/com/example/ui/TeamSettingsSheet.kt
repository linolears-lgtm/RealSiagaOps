package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.Team
import com.example.data.WorkspaceMode
import com.example.ui.theme.CommandCard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TacticalSlate
import com.example.ui.theme.TelemetryMonoLarge
import com.example.ui.theme.VoidObsidian

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamSettingsSheet(
    team: Team,
    currentDisplayName: String,
    currentCallsign: String,
    workspaceMode: WorkspaceMode,
    onDismiss: () -> Unit,
    onCopiedCode: () -> Unit,
    onChangeWorkspaceMode: (WorkspaceMode) -> Unit,
    onUpdateIdentity: (displayName: String, callsign: String) -> Unit,
    onLeaveTeam: () -> Unit,
    onSignOut: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var nameInput by remember(currentDisplayName) { mutableStateOf(currentDisplayName) }
    var callsignInput by remember(currentCallsign) { mutableStateOf(currentCallsign) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = TacticalSlate,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "PENGATURAN TIM & PERAN",
                style = MaterialTheme.typography.titleLarge,
                color = ElectricCyan
            )

            // Team Invite Code Card
            Surface(
                color = CommandCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "KODE UNDANGAN TIM (${team.name})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = team.inviteCode,
                            style = TelemetryMonoLarge,
                            color = ElectricCyan
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(team.inviteCode))
                            onCopiedCode()
                        },
                        modifier = Modifier.testTag("copy_invite_code_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Salin kode tim",
                            tint = ElectricCyan
                        )
                    }
                }
            }

            // Workspace View Switcher
            Column {
                Text(
                    text = "MODE TAMPILAN PERAN",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = workspaceMode == WorkspaceMode.COMMAND,
                        onClick = { onChangeWorkspaceMode(WorkspaceMode.COMMAND) },
                        label = { Text("Admin Komando") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan.copy(alpha = 0.22f),
                            selectedLabelColor = ElectricCyan
                        ),
                        modifier = Modifier.testTag("mode_command_chip")
                    )
                    FilterChip(
                        selected = workspaceMode == WorkspaceMode.FIELD,
                        onClick = { onChangeWorkspaceMode(WorkspaceMode.FIELD) },
                        label = { Text("Karyawan Lapangan") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TacticalEmerald.copy(alpha = 0.22f),
                            selectedLabelColor = TacticalEmerald
                        ),
                        modifier = Modifier.testTag("mode_field_chip")
                    )
                }
            }

            // Edit Display Name & Callsign
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricCyan,
                unfocusedBorderColor = HairlineBorder,
                cursorColor = ElectricCyan
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(80) },
                    label = { Text("Nama") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = callsignInput,
                    onValueChange = { callsignInput = it.uppercase().take(24) },
                    label = { Text("Callsign") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }

            Button(
                onClick = {
                    onUpdateIdentity(nameInput, callsignInput)
                    onDismiss()
                },
                enabled = nameInput.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = VoidObsidian
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_identity_button")
            ) {
                Text("Simpan Identitas", style = MaterialTheme.typography.labelLarge)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onLeaveTeam()
                    },
                    border = BorderStroke(1.dp, HairlineBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("switch_team_button")
                ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ganti Tim", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onSignOut()
                    },
                    border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Keluar Akun", style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}
