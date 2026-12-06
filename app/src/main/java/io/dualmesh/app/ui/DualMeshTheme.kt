package io.dualmesh.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Palette modelled on the Meshtastic Android dark theme: flat neutral surfaces with a green primary.
// The historical names are kept so existing call sites read the same.
internal val NeonBlue = Color(0xFF67EA94)          // primary accent (links, actions)
internal val NeonViolet = Color(0xFFB0C6FF)        // secondary accent (MeshCore highlights)
internal val SignalGreen = Color(0xFF67EA94)       // good / connected / delivered
internal val WarningAmber = Color(0xFFE8A33E)      // queued / connecting / fair
internal val SignalRed = Color(0xFFE05252)         // error / bad
internal val GlassSurface = Color(0xFF242533)      // surface container
internal val GlassSurfaceStrong = Color(0xFF2C2D3C) // surface container high
internal val ModalSurface = Color(0xFF242533)      // cards and sheets
internal val GlassOutline = Color(0xFF45464F)
internal val MutedStarlight = Color(0xFFC6C6D4)    // on-surface variant

private val AppBackground = Color(0xFF1A1B26)

private val DualMeshColors = darkColorScheme(
    primary = NeonBlue,
    onPrimary = Color(0xFF003919),
    primaryContainer = Color(0xFF00522A),
    onPrimaryContainer = Color(0xFFB5F5CE),
    inversePrimary = Color(0xFF2D8F52),
    secondary = Color(0xFFC5C5DA),
    onSecondary = Color(0xFF2E2F3F),
    secondaryContainer = Color(0xFF3A3B4C),
    onSecondaryContainer = Color(0xFFE1E1F6),
    tertiary = NeonViolet,
    onTertiary = Color(0xFF002E69),
    background = AppBackground,
    onBackground = Color(0xFFECEDF3),
    surface = AppBackground,
    onSurface = Color(0xFFECEDF3),
    surfaceVariant = GlassSurfaceStrong,
    onSurfaceVariant = MutedStarlight,
    surfaceContainerLowest = Color(0xFF15161F),
    surfaceContainerLow = Color(0xFF1F2029),
    surfaceContainer = GlassSurface,
    surfaceContainerHigh = GlassSurfaceStrong,
    surfaceContainerHighest = Color(0xFF36374A),
    outline = Color(0xFF8F909E),
    outlineVariant = GlassOutline,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val BaseTypography = Typography()
private val DualMeshTypography = Typography(
    titleLarge = BaseTypography.titleLarge.copy(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Medium,
    ),
    titleMedium = BaseTypography.titleMedium.copy(
        fontSize = 18.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.15).sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = BaseTypography.bodyLarge.copy(
        fontSize = 17.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = BaseTypography.bodyMedium.copy(
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = BaseTypography.labelLarge.copy(
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = BaseTypography.labelMedium.copy(
        fontSize = 12.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = BaseTypography.labelSmall.copy(
        fontSize = 11.sp,
        letterSpacing = 0.25.sp,
    ),
)

private val DualMeshShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(30.dp),
)

@Composable
internal fun DualMeshTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DualMeshColors,
        typography = DualMeshTypography,
        shapes = DualMeshShapes,
        content = content,
    )
}

/** Flat app background (formerly a starfield gradient). */
@Composable
internal fun SpaceBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize().background(AppBackground), content = content)
}
