package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VektorDarkColorScheme = darkColorScheme(
    primary = SignalOrange,
    onPrimary = OpticalPaper,
    primaryContainer = SignalOrangeContainer,
    onPrimaryContainer = SignalOrange,
    secondary = OpticalLime,
    onSecondary = CarbonVoid,
    secondaryContainer = OpticalLimeContainer,
    onSecondaryContainer = OpticalLime,
    tertiary = InstrumentAmber,
    onTertiary = CarbonVoid,
    tertiaryContainer = InstrumentAmberContainer,
    onTertiaryContainer = InstrumentAmber,
    error = PrecisionCrimson,
    onError = OpticalPaper,
    errorContainer = PrecisionCrimsonContainer,
    onErrorContainer = PrecisionCrimson,
    background = CarbonVoid,
    onBackground = OpticalPaper,
    surface = AnodizedSurface,
    onSurface = OpticalPaper,
    surfaceVariant = MilledControl,
    onSurfaceVariant = TitaniumSlate,
    outline = EngravedHairline,
    outlineVariant = EtchedMuted
)

private val VektorShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun Vektor3DTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VektorDarkColorScheme,
        typography = VektorTypography,
        shapes = VektorShapes,
        content = content
    )
}
