package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DeviceTelemetry
import com.example.data.MotionState
import com.example.data.NetworkTransport
import com.example.data.Team
import com.example.data.TeamMember
import com.example.data.WorkspaceMode
import com.example.engine.LocalSensorSnapshot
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private enum class TelemetryFilter(val label: String) {
    ALL("Semua"),
    MOVING("Bergerak"),
    STATIONARY("Diam"),
    LOW_BATTERY("Baterai <25%")
}

@Composable
fun MonitorTabScreen(
    team: Team,
    workspaceMode: WorkspaceMode,
    currentUserId: String,
    members: List<TeamMember>,
    telemetryList: List<DeviceTelemetry>,
    localSensor: LocalSensorSnapshot,
    isOnDuty: Boolean,
    onToggleDuty: (Boolean) -> Unit,
    onForceSync: () -> Unit,
    onStartIntercom: (targetUid: String, targetName: String) -> Unit,
    onQuickCallingCard: (targetUid: String, targetName: String) -> Unit,
    onOpenChat: (targetUid: String) -> Unit
) {
    var activeFilter by remember { mutableStateOf(TelemetryFilter.ALL) }
    val memberMap = remember(members) { members.associateBy { it.uid } }

    val filteredDevices = remember(telemetryList, activeFilter) {
        when (activeFilter) {
            TelemetryFilter.ALL -> telemetryList
            TelemetryFilter.MOVING -> telemetryList.filter {
                val m = MotionState.fromRaw(it.motionState)
                m == MotionState.WALKING || m == MotionState.MOVING_FAST
            }
            TelemetryFilter.STATIONARY -> telemetryList.filter {
                MotionState.fromRaw(it.motionState) == MotionState.STATIONARY
            }
            TelemetryFilter.LOW_BATTERY -> telemetryList.filter { it.batteryPercent < 25 }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidObsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Device Duty & Local Sensor Panel (always accessible so single/multi devices report real telemetry)
        item {
            LocalDutyTelemetryCard(
                isOnDuty = isOnDuty,
                localSensor = localSensor,
                workspaceMode = workspaceMode,
                onToggleDuty = onToggleDuty,
                onForceSync = onForceSync
            )
        }

        // 2. Tactical Radar Canvas
        item {
            TacticalRadarCard(
                teamName = team.name,
                inviteCode = team.inviteCode,
                devices = telemetryList,
                currentUserId = currentUserId
            )
        }

        // 3. KPI Metrics Strip
        item {
            val activeCount = telemetryList.count { it.onDuty }
            val movingCount = telemetryList.count {
                val m = MotionState.fromRaw(it.motionState)
                m == MotionState.WALKING || m == MotionState.MOVING_FAST
            }
            val lowBatCount = telemetryList.count { it.batteryPercent < 25 }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiMiniTile(
                    label = "SIAGA",
                    value = "$activeCount/${telemetryList.size}",
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                KpiMiniTile(
                    label = "BERGERAK",
                    value = "$movingCount",
                    accent = TacticalEmerald,
                    modifier = Modifier.weight(1f)
                )
                KpiMiniTile(
                    label = "BAT. LEMAH",
                    value = "$lowBatCount",
                    accent = if (lowBatCount > 0) CrimsonAlert else SignalAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 4. Filter Chips
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(TelemetryFilter.entries) { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                            selectedLabelColor = ElectricCyan,
                            containerColor = TacticalSlate,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = activeFilter == filter,
                            borderColor = HairlineBorder,
                            selectedBorderColor = ElectricCyan
                        ),
                        modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        // 5. Device Telemetry List
        if (filteredDevices.isEmpty()) {
            item {
                Surface(
                    color = TacticalSlate,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GpsFixed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Belum ada perangkat sesuai filter",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Bagikan Kode Tim ${team.inviteCode} agar personel lapangan bergabung dan menyalakan Siaga Tugas.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredDevices, key = { it.uid.ifBlank { it.id } }) { device ->
                val member = memberMap[device.uid]
                DeviceTelemetryCard(
                    device = device,
                    callsign = member?.callsign?.ifBlank { "UNIT" } ?: "UNIT",
                    roleLabel = member?.roleLabel ?: "EMPLOYEE",
                    isSelf = device.uid == currentUserId,
                    onIntercom = { onStartIntercom(device.uid, device.displayName) },
                    onCallingCard = { onQuickCallingCard(device.uid, device.displayName) },
                    onChat = { onOpenChat(device.uid) }
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun LocalDutyTelemetryCard(
    isOnDuty: Boolean,
    localSensor: LocalSensorSnapshot,
    workspaceMode: WorkspaceMode,
    onToggleDuty: (Boolean) -> Unit,
    onForceSync: () -> Unit
) {
    val accent = if (isOnDuty) TacticalEmerald else SignalAmber
    Surface(
        color = CommandCard,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, if (isOnDuty) TacticalEmerald.copy(alpha = 0.55f) else HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PowerSettingsNew,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (isOnDuty) "SIAGA TUGAS AKTIF" else "PERANGKAT SIAGA NONAKTIF",
                            style = MaterialTheme.typography.titleMedium,
                            color = accent
                        )
                        Text(
                            text = if (workspaceMode == WorkspaceMode.COMMAND) "Mode Pusat Komando • Sensor Perangkat Ini"
                            else "Kirim GPS, sensor gerak & baterai otomatis",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = isOnDuty,
                    onCheckedChange = onToggleDuty,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VoidObsidian,
                        checkedTrackColor = TacticalEmerald,
                        uncheckedTrackColor = TacticalSlate
                    ),
                    modifier = Modifier.testTag("duty_mode_switch")
                )
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SensorReadoutPill(
                    icon = Icons.Filled.Sensors,
                    label = "GERAK",
                    value = localSensor.motionState.labelId,
                    sub = String.format(Locale.US, "%.1f m/s²", localSensor.accelMagnitude),
                    accent = motionColor(localSensor.motionState),
                    modifier = Modifier.weight(1f)
                )
                SensorReadoutPill(
                    icon = Icons.Filled.Speed,
                    label = "KECEPATAN",
                    value = String.format(Locale.US, "%.1f km/j", localSensor.speedKmh),
                    sub = if (localSensor.hasLocationLock) "GPS Terkunci" else "Mencari GPS",
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val coordText = if (localSensor.hasLocationLock) {
                    String.format(
                        Locale.US,
                        "%.5f, %.5f (±%.0fm)",
                        localSensor.latitude,
                        localSensor.longitude,
                        localSensor.accuracyMeters
                    )
                } else {
                    "GPS belum terkunci — aktifkan Siaga Tugas"
                }
                Text(
                    text = coordText,
                    style = TelemetryMonoStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onForceSync,
                    modifier = Modifier.testTag("force_sync_telemetry_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = "Sinkronkan telemetri sekarang",
                        tint = ElectricCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun SensorReadoutPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = TacticalSlate,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, color = accent, maxLines = 1)
            Text(sub, style = TelemetryMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun TacticalRadarCard(
    teamName: String,
    inviteCode: String,
    devices: List<DeviceTelemetry>,
    currentUserId: String
) {
    Surface(
        color = TacticalSlate,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "RADAR POSISI TIM",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )
                    Text(
                        text = teamName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    color = ElectricCyan.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "KODE: $inviteCode",
                        style = TelemetryMonoStyle,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(VoidObsidian)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = minOf(size.width, size.height) * 0.44f

                    // Static high-contrast concentric tactical rings (zero idle GPU redraws)
                    listOf(0.33f, 0.66f, 1f).forEach { factor ->
                        drawCircle(
                            color = ElectricCyan.copy(alpha = 0.2f),
                            radius = maxRadius * factor,
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                    // Crosshairs
                    drawLine(
                        color = ElectricCyan.copy(alpha = 0.16f),
                        start = Offset(center.x - maxRadius, center.y),
                        end = Offset(center.x + maxRadius, center.y),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = ElectricCyan.copy(alpha = 0.16f),
                        start = Offset(center.x, center.y - maxRadius),
                        end = Offset(center.x, center.y + maxRadius),
                        strokeWidth = 1.dp.toPx()
                    )

                    // Crisp static directional radar sector
                    drawArc(
                        brush = Brush.radialGradient(
                            colors = listOf(ElectricCyan.copy(alpha = 0.2f), Color.Transparent),
                            center = center,
                            radius = maxRadius
                        ),
                        startAngle = -65f,
                        sweepAngle = 55f,
                        useCenter = true,
                        topLeft = Offset(center.x - maxRadius, center.y - maxRadius),
                        size = androidx.compose.ui.geometry.Size(maxRadius * 2, maxRadius * 2)
                    )

                    val gpsDevices = devices.filter { it.latitude != 0.0 || it.longitude != 0.0 }
                    val avgLat = if (gpsDevices.isNotEmpty()) gpsDevices.map { it.latitude }.average() else 0.0
                    val avgLng = if (gpsDevices.isNotEmpty()) gpsDevices.map { it.longitude }.average() else 0.0

                    devices.forEachIndexed { idx, dev ->
                        val hasGps = dev.latitude != 0.0 || dev.longitude != 0.0
                        val pos = if (hasGps) {
                            val dLat = ((dev.latitude - avgLat) * 9000.0).coerceIn(-1.0, 1.0)
                            val dLng = ((dev.longitude - avgLng) * 9000.0).coerceIn(-1.0, 1.0)
                            Offset(
                                x = (center.x + dLng * maxRadius * 0.78f).toFloat(),
                                y = (center.y - dLat * maxRadius * 0.78f).toFloat()
                            )
                        } else {
                            val angleRad = Math.toRadians((idx * 72.0) + 30.0)
                            val r = if (devices.size == 1) 0f else maxRadius * 0.45f
                            Offset(
                                x = center.x + (cos(angleRad) * r).toFloat(),
                                y = center.y + (sin(angleRad) * r).toFloat()
                            )
                        }

                        val nodeColor = when {
                            !dev.onDuty -> HairlineBorder
                            dev.uid == currentUserId -> ElectricCyan
                            else -> motionColor(MotionState.fromRaw(dev.motionState))
                        }

                        if (dev.onDuty) {
                            drawCircle(
                                color = nodeColor.copy(alpha = 0.25f),
                                radius = 12.dp.toPx(),
                                center = pos,
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }
                        drawCircle(
                            color = nodeColor,
                            radius = 5.5.dp.toPx(),
                            center = pos
                        )
                    }
                }

                Text(
                    text = "${devices.size} UNIT • MODE HEMAT",
                    style = TelemetryMonoStyle,
                    color = ElectricCyan.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                )
            }
        }
    }
}

@Composable
private fun KpiMiniTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CommandCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = TelemetryMonoLarge,
                color = accent
            )
        }
    }
}

@Composable
private fun DeviceTelemetryCard(
    device: DeviceTelemetry,
    callsign: String,
    roleLabel: String,
    isSelf: Boolean,
    onIntercom: () -> Unit,
    onCallingCard: () -> Unit,
    onChat: () -> Unit
) {
    val motion = MotionState.fromRaw(device.motionState)
    val transport = NetworkTransport.fromRaw(device.networkType)
    val statusColor = if (device.onDuty) motionColor(motion) else MaterialTheme.colorScheme.onSurfaceVariant
    val timeText = remember(device.updatedAt) {
        val date = device.updatedAt?.toDate() ?: Date()
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(date)
    }

    Surface(
        color = CommandCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (device.onDuty) statusColor.copy(alpha = 0.45f) else HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("telemetry_card_${device.uid}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = device.displayName + if (isSelf) " (Anda)" else "",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = if (roleLabel == "ADMIN") ElectricCyan.copy(alpha = 0.16f) else TacticalSlate,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = callsign,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (roleLabel == "ADMIN") ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Update $timeText • ${if (device.onDuty) motion.labelId else "Off-Duty"}",
                            style = TelemetryMonoStyle,
                            color = statusColor
                        )
                    }
                }

                // Battery & Network badges
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (transport == NetworkTransport.WIFI) Icons.Filled.Wifi else Icons.Filled.CellTower,
                        contentDescription = transport.labelId,
                        tint = if (transport == NetworkTransport.OFFLINE) CrimsonAlert else ElectricCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = if (device.charging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                        contentDescription = "Baterai ${device.batteryPercent}%",
                        tint = when {
                            device.batteryPercent < 25 -> CrimsonAlert
                            device.charging -> TacticalEmerald
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${device.batteryPercent}%",
                        style = TelemetryMonoStyle,
                        color = if (device.batteryPercent < 25) CrimsonAlert else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // GPS + Speed + Accel metrics strip
            Surface(
                color = TacticalSlate,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.GpsFixed,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (device.latitude != 0.0 || device.longitude != 0.0) {
                                String.format(Locale.US, "%.4f, %.4f", device.latitude, device.longitude)
                            } else "Menunggu GPS",
                            style = TelemetryMonoStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.DirectionsRun,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f km/j • %.1fG", device.speedKmh, device.accelMagnitude / 9.81),
                            style = TelemetryMonoStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Quick tactical action bar: Intercom Auto-Answer, Calling Card, 2-Way Chat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onIntercom,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonAlert.copy(alpha = 0.2f),
                        contentColor = CrimsonAlert
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag("quick_intercom_${device.uid}")
                ) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Intercom", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }

                Button(
                    onClick = onCallingCard,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalAmber.copy(alpha = 0.2f),
                        contentColor = SignalAmber
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag("quick_calling_card_${device.uid}")
                ) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Card", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }

                if (!isSelf) {
                    Button(
                        onClick = onChat,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan.copy(alpha = 0.18f),
                            contentColor = ElectricCyan
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("quick_chat_${device.uid}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pesan", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }
    }
}

fun motionColor(state: MotionState): Color = when (state) {
    MotionState.MOVING_FAST -> ElectricCyan
    MotionState.WALKING -> TacticalEmerald
    MotionState.STATIONARY -> SignalAmber
    MotionState.OFFLINE -> Color(0xFF64748B)
}
