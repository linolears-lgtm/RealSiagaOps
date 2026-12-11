package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import com.example.data.TeamMember
import com.example.data.TeamMessage
import com.example.data.buildDirectChannelId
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
fun MessagingTabScreen(
    currentUserId: String,
    members: List<TeamMember>,
    allMessages: List<TeamMessage>,
    selectedChannelId: String,
    onSelectChannel: (String) -> Unit,
    onSendMessage: (body: String, urgent: Boolean) -> Unit,
    onMarkRead: (List<TeamMessage>) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var urgentFlag by remember { mutableStateOf(false) }

    val peers = remember(members, currentUserId) {
        members.filter { it.uid != currentUserId }
    }
    val channelMessages = remember(allMessages, selectedChannelId) {
        allMessages.filter { it.channelId == selectedChannelId }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(channelMessages.size, selectedChannelId) {
        if (channelMessages.isNotEmpty()) {
            listState.animateScrollToItem(channelMessages.lastIndex)
            onMarkRead(channelMessages)
        }
    }

    val quickReplies = listOf(
        "Siap Laksanakan",
        "Menuju Lokasi",
        "Posisi Aman",
        "Butuh Bantuan"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidObsidian)
    ) {
        // Channel Selector Strip (Saluran Tim + Direct 1-on-1 channels)
        Surface(
            color = TacticalSlate,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    val unreadTeam = allMessages.count {
                        it.channelId == "BROADCAST" && it.senderUid != currentUserId && currentUserId !in it.readBy
                    }
                    FilterChip(
                        selected = selectedChannelId == "BROADCAST",
                        onClick = { onSelectChannel("BROADCAST") },
                        leadingIcon = {
                            Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(if (unreadTeam > 0) "Saluran Tim ($unreadTeam)" else "Saluran Tim")
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan.copy(alpha = 0.22f),
                            selectedLabelColor = ElectricCyan
                        ),
                        modifier = Modifier.testTag("chat_channel_broadcast")
                    )
                }

                items(peers, key = { it.uid }) { peer ->
                    val dmId = buildDirectChannelId(currentUserId, peer.uid)
                    val unreadDm = allMessages.count {
                        it.channelId == dmId && it.senderUid != currentUserId && currentUserId !in it.readBy
                    }
                    FilterChip(
                        selected = selectedChannelId == dmId,
                        onClick = { onSelectChannel(dmId) },
                        leadingIcon = {
                            Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(if (unreadDm > 0) "${peer.displayName} ($unreadDm)" else peer.displayName)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan.copy(alpha = 0.22f),
                            selectedLabelColor = ElectricCyan
                        ),
                        modifier = Modifier.testTag("chat_channel_${peer.uid}")
                    )
                }
            }
        }

        // Message Feed
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (channelMessages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Saluran Komunikasi 2 Arah Siap",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Kirim instruksi atau laporan status langsung di bawah ini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(channelMessages, key = { it.id }) { msg ->
                        MessageBubbleRow(
                            message = msg,
                            isMine = msg.senderUid == currentUserId
                        )
                    }
                }
            }
        }

        // Quick Tactical Reply Strip
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(quickReplies) { quick ->
                Surface(
                    onClick = { onSendMessage(quick, false) },
                    color = CommandCard,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.testTag("quick_msg_$quick")
                ) {
                    Text(
                        text = quick,
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // Composer Row
        Surface(
            color = TacticalSlate,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { urgentFlag = !urgentFlag },
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (urgentFlag) CrimsonAlert.copy(alpha = 0.24f) else CommandCard,
                        contentColor = if (urgentFlag) CrimsonAlert else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_urgent_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PriorityHigh,
                        contentDescription = "Tandai pesan penting"
                    )
                }

                Spacer(Modifier.width(8.dp))

                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(1000) },
                    placeholder = {
                        Text(
                            if (urgentFlag) "Tulis pesan PENTING…" else "Tulis pesan 2 arah…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    singleLine = false,
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (urgentFlag) CrimsonAlert else ElectricCyan,
                        unfocusedBorderColor = HairlineBorder,
                        cursorColor = ElectricCyan
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )

                Spacer(Modifier.width(8.dp))

                IconButton(
                    onClick = {
                        val trimmed = draft.trim()
                        if (trimmed.isNotEmpty()) {
                            onSendMessage(trimmed, urgentFlag)
                            draft = ""
                            urgentFlag = false
                        }
                    },
                    enabled = draft.trim().isNotEmpty(),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (urgentFlag) CrimsonAlert else ElectricCyan,
                        contentColor = VoidObsidian,
                        disabledContainerColor = CommandCard,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Kirim pesan"
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageBubbleRow(
    message: TeamMessage,
    isMine: Boolean
) {
    val timeText = remember(message.createdAt) {
        val d = message.createdAt?.toDate() ?: Date()
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(d)
    }

    val bubbleColor = when {
        message.urgent -> CrimsonAlert.copy(alpha = 0.22f)
        isMine -> ElectricCyan.copy(alpha = 0.16f)
        else -> CommandCard
    }
    val borderColor = when {
        message.urgent -> CrimsonAlert.copy(alpha = 0.7f)
        isMine -> ElectricCyan.copy(alpha = 0.45f)
        else -> HairlineBorder
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isMine) 16.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 16.dp
            ),
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (message.senderRole == "ADMIN") ElectricCyan else SignalAmber
                    )
                    if (message.senderRole == "ADMIN") {
                        Surface(
                            color = ElectricCyan.copy(alpha = 0.18f),
                            shape = CircleShape
                        ) {
                            Text(
                                text = "ADMIN",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (message.urgent) {
                        Text(
                            text = "• PENTING",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonAlert
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message.body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = timeText,
                        style = TelemetryMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isMine && message.readBy.size > 1) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.DoneAll,
                            contentDescription = "Dibaca",
                            tint = TacticalEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}
