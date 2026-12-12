package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val HighContrastDarkColorScheme = darkColorScheme(
    primary = EmeraldMint,
    onPrimary = DeepMintInk,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldContainerText,
    secondary = ElectricAmber,
    onSecondary = DeepAmberInk,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberContainerText,
    tertiary = HighContrastSilver,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = HighContrastWhite,
    surface = CharcoalSurface,
    onSurface = HighContrastWhite,
    surfaceVariant = GraphiteCard,
    onSurfaceVariant = HighContrastSilver,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = GraphiteCard,
    surfaceContainerHigh = GraphiteElevated,
    surfaceContainerHighest = GraphiteElevated,
    outline = SlateBorder,
    outlineVariant = SlateBorder,
    error = CrimsonAlert,
    onError = DeepCrimsonInk,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonContainerText
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ReceiptLedgerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = HighContrastDarkColorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
