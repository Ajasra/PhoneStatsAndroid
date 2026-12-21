package com.phonestats.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Locked monochrome Retro-Cybernetic Telemetry palette
 * per VISUAL_AESTHETICS_PROTOCOL.md (zero neon, zero pastel, zero dynamic color).
 */
object TelemetryColors {
    val BgVoid = Color(0xFF000000)
    val BgSubtle = Color(0xFF08090B)
    val SurfaceNode = Color(0xFF0D0F12)
    val SurfaceActive = Color(0xFF13171F)

    val InkPrimary = Color(0xFFFFFFFF)
    val InkBright = Color(0xFFE4E7EC)
    val InkSecondary = Color(0xFF9AA2B1)
    val InkMuted = Color(0xFF8A909E)
    val InkHairline = Color(0xFF717684)

    val BorderSubtle = Color.White.copy(alpha = 0.15f)
    val BorderStandard = Color.White.copy(alpha = 0.25f)
    val BorderBracket = Color.White.copy(alpha = 0.40f)
    val BorderActive = Color.White

    val DotGrid = Color.White.copy(alpha = 0.08f)
    val BarNormal = Color(0xFFE4E7EC).copy(alpha = 0.70f)
    val BarPeak = Color(0xFFFFFFFF)
    val BarZero = Color.White.copy(alpha = 0.14f)
}

private val TelemetryColorScheme = darkColorScheme(
    primary = TelemetryColors.InkPrimary,
    onPrimary = TelemetryColors.BgVoid,
    secondary = TelemetryColors.InkBright,
    onSecondary = TelemetryColors.BgVoid,
    background = TelemetryColors.BgVoid,
    onBackground = TelemetryColors.InkPrimary,
    surface = TelemetryColors.SurfaceNode,
    onSurface = TelemetryColors.InkPrimary,
    surfaceVariant = TelemetryColors.SurfaceActive,
    onSurfaceVariant = TelemetryColors.InkSecondary,
    outline = TelemetryColors.BorderStandard,
    outlineVariant = TelemetryColors.BorderSubtle
)

val TelemetryTypography = Typography(
    titleMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        letterSpacing = 1.4.sp,
        color = TelemetryColors.InkPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        color = TelemetryColors.InkBright
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 9.sp,
        letterSpacing = 1.2.sp,
        color = TelemetryColors.InkMuted
    )
)

@Composable
fun PhoneStatsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TelemetryColorScheme,
        typography = TelemetryTypography,
        content = content
    )
}
