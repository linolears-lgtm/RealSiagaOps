package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.AlertPriority
import com.example.data.CallingCardAlert
import com.example.ui.theme.CommandCard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.theme.VoidObsidian
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CallingCardTakeoverDialog(
    alert: CallingCardAlert,
    onAcknowledge: (quickReply: String?) -> Unit
) {
    Dialog(
        onDismissRequest = { /* Mandatory acknowledgment prevents accidental dismissal */ },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        CallingCardFullScreenContent(
            title = alert.title,
            body = alert.body,
            senderName = alert.senderName,
            priority = AlertPriority.fromRaw(alert.priority),
            timestampMs = alert.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            onAcknowledge = onAcknowledge
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallingCardFullScreenContent(
    title: String,
    body: String,
    senderName: String,
    priority: AlertPriority,
    timestampMs: Long,
    onAcknowledge: (quickReply: String?) -> Unit
) {
    val isUrgent = priority == AlertPriority.URGENT
    val accent = if (isUrgent) CrimsonAlert else SignalAmber

    val formattedTime = remember(timestampMs) {
        SimpleDateFormat("HH:mm:ss • dd MMM", Locale.getDefault()).format(Date(timestampMs))
    }

    val quickReplies = listOf(
        "Siap Laksanakan",
        "Menuju Lokasi",
        "Sudah Ditangani",
        "Butuh Bantuan"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        accent.copy(alpha = 0.28f),
                        VoidObsidian,
                        VoidObsidian
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Priority Banner
            Surface(
                color = accent.copy(alpha = 0.2f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.5.dp, accent)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isUrgent) Icons.Filled.Warning else Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUrgent) "CALLING CARD • DARURAT" else "CALLING CARD • INSTRUKSI",
                        style = MaterialTheme.typography.labelLarge,
                        color = accent
                    )
                }
            }

            // Center Pulsing Emblem & Alert Card
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier.size(132.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val baseRadius = size.minDimension * 0.34f
                        drawCircle(
                            color = accent.copy(alpha = 0.45f),
                            radius = baseRadius * 1.32f,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = accent.copy(alpha = 0.25f),
                            radius = baseRadius * 1.12f,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isUrgent) Icons.Filled.Warning else Icons.Filled.NotificationsActive,
                            contentDescription = "Peringatan Masuk",
                            tint = VoidObsidian,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = senderName.uppercase(),
                    style = TelemetryMonoStyle,
                    color = ElectricCyan
                )
                Text(
                    text = formattedTime,
                    style = TelemetryMonoStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(16.dp))

                Surface(
                    color = CommandCard,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.5.dp, accent.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Bottom Quick Replies & Acknowledge CTA
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "BALAS CEPAT & KONFIRMASI",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    quickReplies.forEach { reply ->
                        Surface(
                            onClick = { onAcknowledge(reply) },
                            color = CommandCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.testTag("calling_card_reply_$reply")
                        ) {
                            Text(
                                text = reply,
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = { onAcknowledge(null) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TacticalEmerald,
                        contentColor = VoidObsidian
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("calling_card_acknowledge_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.acknowledge_alert),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
