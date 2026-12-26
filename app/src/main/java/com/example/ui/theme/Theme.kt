package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class EloStatusColors(
    val live: Color,
    val liveContainer: Color,
    val offline: Color,
    val offlineContainer: Color,
    val sos: Color,
    val sosContainer: Color,
    val mapLand: Color,
    val mapContour: Color
)

val LocalEloStatusColors = staticCompositionLocalOf {
    EloStatusColors(
        live = EmeraldLive,
        liveContainer = EmeraldContainer,
        offline = AmberOffline,
        offlineContainer = AmberContainer,
        sos = TerracottaSos,
        sosContainer = TerracottaContainer,
        mapLand = Color(0xFFEEF4F1),
        mapContour = Color(0xFFD5E2DD)
    )
}

private val LightColorScheme = lightColorScheme(
    primary = ForestTeal,
    onPrimary = Color.White,
    primaryContainer = SageContainer,
    onPrimaryContainer = OnSageContainer,
    secondary = SlateSecondary,
    onSecondary = Color.White,
    secondaryContainer = SlateContainer,
    onSecondaryContainer = InkPrimary,
    tertiary = TerracottaSos,
    onTertiary = Color.White,
    tertiaryContainer = TerracottaContainer,
    onTertiaryContainer = OnTerracottaContainer,
    background = AlabasterCanvas,
    onBackground = InkPrimary,
    surface = CrispSurface,
    onSurface = InkPrimary,
    surfaceVariant = SoftSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    outline = SoftOutline,
    outlineVariant = OutlineSubtle,
    error = TerracottaSos,
    onError = Color.White,
    errorContainer = TerracottaContainer,
    onErrorContainer = OnTerracottaContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = MintPrimaryDark,
    onPrimary = OnMintDark,
    primaryContainer = MintContainerDark,
    onPrimaryContainer = OnMintContainerDark,
    secondary = InkLightSecondary,
    onSecondary = PineCanvas,
    secondaryContainer = PineSurfaceHigh,
    onSecondaryContainer = InkLight,
    tertiary = CoralDark,
    onTertiary = Color(0xFF3E0F0A),
    tertiaryContainer = CoralContainerDark,
    onTertiaryContainer = Color(0xFFFFDBD5),
    background = PineCanvas,
    onBackground = InkLight,
    surface = PineSurface,
    onSurface = InkLight,
    surfaceVariant = PineSurfaceHigh,
    onSurfaceVariant = InkLightSecondary,
    outline = PineOutline,
    outlineVariant = Color(0xFF233532),
    error = CoralDark,
    onError = Color(0xFF3E0F0A),
    errorContainer = CoralContainerDark,
    onErrorContainer = Color(0xFFFFDBD5)
)

private val LightStatusColors = EloStatusColors(
    live = EmeraldLive,
    liveContainer = EmeraldContainer,
    offline = AmberOffline,
    offlineContainer = AmberContainer,
    sos = TerracottaSos,
    sosContainer = TerracottaContainer,
    mapLand = Color(0xFFEEF4F1),
    mapContour = Color(0xFFD0DFDA)
)

private val DarkStatusColors = EloStatusColors(
    live = Color(0xFF42D69C),
    liveContainer = Color(0xFF143C2E),
    offline = Color(0xFFF0B354),
    offlineContainer = Color(0xFF3F2E12),
    sos = CoralDark,
    sosContainer = CoralContainerDark,
    mapLand = Color(0xFF12201E),
    mapContour = Color(0xFF233935)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun EloFamiliaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) DarkStatusColors else LightStatusColors

    CompositionLocalProvider(LocalEloStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
