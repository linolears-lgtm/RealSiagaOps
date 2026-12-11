package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.IntercomSession
import com.example.ui.theme.CommandCard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TacticalSlate
import com.example.ui.theme.TelemetryMonoLarge
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.theme.VoidObsidian
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.sin

@Composable
fun ActiveIntercomOverlayDialog(
    session: IntercomSession,
    currentUserId: String,
    localVoiceRms: Float,
    remoteVoiceRms: Float,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    micPermissionMissing: Boolean,
    onRequestMicPermission: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit
) {
    var elapsedSec by remember(session.id) { mutableIntStateOf(0) }
    LaunchedEffect(session.id) {
        while (true) {
            delay(1000L)
            elapsedSec += 1
        }
    }

    val isCaller = session.callerUid == currentUserId
    val peerDisplay = if (isCaller) session.calleeName else session.callerName
    val roleStatus = if (isCaller) "MEMANGGIL • TERSAMBUNG OTOMATIS" else "TERANGKAT OTOMATIS • HANDS-FREE"

    Dialog(
        onDismissRequest = { /* Keep intercom open until explicitly ended */ },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            CrimsonAlert.copy(alpha = 0.22f),
                            VoidObsidian,
                            TacticalSlate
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
                // Live On-Air Pill
                Surface(
                    color = CrimsonAlert.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.5.dp, CrimsonAlert)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(CrimsonAlert)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.intercom_live_badge),
                            style = MaterialTheme.typography.labelLarge,
                            color = CrimsonAlert
                        )
                    }
                }

                // Peer Identity & Dual Live Waveform Visualizer
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(ElectricCyan.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = "Intercom Aktif",
                            tint = ElectricCyan,
                            modifier = Modifier.size(48.dp)
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = peerDisplay,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = roleStatus,
                        style = TelemetryMonoStyle,
                        color = TacticalEmerald
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60),
                        style = TelemetryMonoLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Spacer(Modifier.height(22.dp))

                    // Dual Waveform Surface (Local Mic Cyan + Remote Speaker Emerald)
                    Surface(
                        color = CommandCard,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isMuted) "MIC ANDA: BISU" else "MIC ANDA: AKTIF",
                                    style = TelemetryMonoStyle,
                                    color = if (isMuted) SignalAmber else ElectricCyan
                                )
                                Text(
                                    text = if (remoteVoiceRms > 0.04f) "LAWAN BICARA: SUARA MASUK" else "LAWAN BICARA: STANDBY",
                                    style = TelemetryMonoStyle,
                                    color = TacticalEmerald
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(74.dp)
                            ) {
                                val bars = 28
                                val barWidth = (size.width / (bars * 1.6f)).coerceAtLeast(3.dp.toPx())
                                val gap = (size.width - barWidth * bars) / (bars - 1).coerceAtLeast(1)
                                val centerY = size.height / 2f

                                for (i in 0 until bars) {
                                    val isLeftHalf = i < bars / 2
                                    val localPos = if (isLeftHalf) i.toFloat() / (bars / 2f) else (i - bars / 2).toFloat() / (bars / 2f)
                                    val energy = if (isLeftHalf) {
                                        if (isMuted) 0.04f else localVoiceRms.coerceAtLeast(0.06f)
                                    } else {
                                        remoteVoiceRms.coerceAtLeast(0.06f)
                                    }
                                    val envelope = (0.35f + 0.65f * sin(localPos * Math.PI).toFloat())
                                    val barHeight = (size.height * 0.12f) + (size.height * 0.84f * energy * envelope)
                                    val x = i * (barWidth + gap)
                                    drawRoundRect(
                                        color = if (isLeftHalf) ElectricCyan else TacticalEmerald,
                                        topLeft = Offset(x, centerY - barHeight / 2f),
                                        size = Size(barWidth, barHeight),
                                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                                    )
                                }
                            }
                        }
                    }

                    if (micPermissionMissing) {
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onRequestMicPermission,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalAmber,
                                contentColor = VoidObsidian
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("intercom_grant_mic_button")
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Izinkan Mikrofon untuk Bicara 2 Arah")
                        }
                    }
                }

                // Bottom Tactile Controls (Mute, Speaker, End Call)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IntercomCircleControl(
                        icon = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        label = if (isMuted) stringResource(R.string.intercom_unmute) else stringResource(R.string.intercom_mute),
                        containerColor = if (isMuted) SignalAmber else CommandCard,
                        contentColor = if (isMuted) VoidObsidian else MaterialTheme.colorScheme.onSurface,
                        tag = "intercom_mute_button",
                        onClick = onToggleMute
                    )

                    IntercomCircleControl(
                        icon = Icons.Filled.CallEnd,
                        label = stringResource(R.string.intercom_end_call),
                        containerColor = CrimsonAlert,
                        contentColor = Color.White,
                        sizeDp = 72,
                        tag = "intercom_end_button",
                        onClick = onEndCall
                    )

                    IntercomCircleControl(
                        icon = if (isSpeakerOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.Filled.Hearing,
                        label = if (isSpeakerOn) stringResource(R.string.intercom_speaker) else stringResource(R.string.intercom_earpiece),
                        containerColor = if (isSpeakerOn) ElectricCyan else CommandCard,
                        contentColor = if (isSpeakerOn) VoidObsidian else MaterialTheme.colorScheme.onSurface,
                        tag = "intercom_speaker_button",
                        onClick = onToggleSpeaker
                    )
                }
            }
        }
    }
}

@Composable
private fun IntercomCircleControl(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    sizeDp: Int = 60,
    tag: String,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            color = containerColor,
            shape = CircleShape,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier
                .size(sizeDp.dp)
                .testTag(tag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size((sizeDp * 0.45f).dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
