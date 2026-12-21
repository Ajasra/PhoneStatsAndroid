package com.phonestats.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.phonestats.ui.theme.TelemetryColors

/**
 * Draws a subtle orthogonal dot-matrix field over a matte-black surface.
 * Kept understated so data stays dominant.
 */
fun Modifier.dotMatrixBackground(
    spacing: Dp = 28.dp,
    dotColor: Color = TelemetryColors.DotGrid.copy(alpha = 0.04f)
): Modifier = this
    .background(TelemetryColors.BgVoid)
    .drawBehind {
        val step = spacing.toPx()
        val radius = 0.75.dp.toPx()
        var x = step / 2f
        while (x < size.width) {
            var y = step / 2f
            while (y < size.height) {
                drawCircle(color = dotColor, radius = radius, center = Offset(x, y))
                y += step
            }
            x += step
        }
    }

/**
 * Minimal monochrome telemetry surface: sharp 2dp radius, hairline border only when needed,
 * and L-brackets reserved strictly for primary chart frames ([showBrackets] = true).
 */
fun Modifier.telemetryPanel(
    active: Boolean = false,
    showBrackets: Boolean = false,
    backgroundColor: Color = if (active) TelemetryColors.SurfaceActive else TelemetryColors.SurfaceNode
): Modifier {
    val borderColor = if (active) TelemetryColors.BorderActive.copy(alpha = 0.75f) else TelemetryColors.BorderSubtle
    val borderWidth = if (active) 1.dp else 0.75.dp
    val shape = RoundedCornerShape(2.dp)

    val base = this
        .background(backgroundColor, shape)
        .border(borderWidth, borderColor, shape)

    if (!showBrackets) return base

    return base.drawWithContent {
        drawContent()
        val len = 7.dp.toPx()
        val stroke = 1.2.dp.toPx()
        val c = if (active) TelemetryColors.InkPrimary else TelemetryColors.BorderBracket
        val w = size.width
        val h = size.height

        // Top-left ⌜
        drawLine(c, Offset(0f, 0f), Offset(len, 0f), stroke, StrokeCap.Square)
        drawLine(c, Offset(0f, 0f), Offset(0f, len), stroke, StrokeCap.Square)
        // Top-right ⌝
        drawLine(c, Offset(w - len, 0f), Offset(w, 0f), stroke, StrokeCap.Square)
        drawLine(c, Offset(w, 0f), Offset(w, len), stroke, StrokeCap.Square)
        // Bottom-left ⌞
        drawLine(c, Offset(0f, h - len), Offset(0f, h), stroke, StrokeCap.Square)
        drawLine(c, Offset(0f, h), Offset(len, h), stroke, StrokeCap.Square)
        // Bottom-right ⌟
        drawLine(c, Offset(w - len, h), Offset(w, h), stroke, StrokeCap.Square)
        drawLine(c, Offset(w, h - len), Offset(w, h), stroke, StrokeCap.Square)
    }
}
