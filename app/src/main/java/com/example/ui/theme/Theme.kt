package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorOutlineSubtle = HairlineBorder.copy(alpha = 0.6f)

private val SiagaOpsColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = SignalAmber,
    onSecondary = OnSignalAmber,
    secondaryContainer = DeepAmberContainer,
    onSecondaryContainer = SignalAmber,
    tertiary = TacticalEmerald,
    onTertiary = OnElectricCyan,
    tertiaryContainer = DeepEmeraldContainer,
    onTertiaryContainer = TacticalEmerald,
    error = CrimsonAlert,
    onError = OnCrimsonAlert,
    errorContainer = DeepCrimsonContainer,
    onErrorContainer = CrimsonAlert,
    background = VoidObsidian,
    onBackground = CrispWhite,
    surface = TacticalSlate,
    onSurface = CrispWhite,
    surfaceVariant = CommandCard,
    onSurfaceVariant = MutedSteel,
    surfaceContainerLowest = VoidObsidian,
    surfaceContainerLow = TacticalSlate,
    surfaceContainer = CommandCard,
    surfaceContainerHigh = ElevatedPanel,
    surfaceContainerHighest = ElevatedPanel,
    outline = HairlineBorder,
    outlineVariant = ColorOutlineSubtle
)

private val SiagaOpsShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SiagaOpsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SiagaOpsColorScheme,
        typography = SiagaOpsTypography,
        shapes = SiagaOpsShapes,
        content = content
    )
}
