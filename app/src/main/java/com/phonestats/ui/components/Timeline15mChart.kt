package com.phonestats.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonestats.data.repository.SlotBucket
import com.phonestats.ui.theme.TelemetryColors
import com.phonestats.util.TimeUtils

enum class ChartMetric(val label: String) {
    TIME("TIME"),
    OPENS("OPENS"),
    NOTIFICATIONS("NOTIF")
}

/**
 * 96-slot (15-minute resolution) monochrome telemetry bar chart
 * with dot-matrix coordinate backdrop, peak slot cap tick, and interactive scrub crosshair.
 */
@Composable
fun Timeline15mChart(
    slots: List<SlotBucket>,
    metric: ChartMetric,
    title: String,
    modifier: Modifier = Modifier
) {
    var selectedSlot by remember { mutableStateOf<Int?>(null) }

    val values = remember(slots, metric) {
        FloatArray(TimeUtils.SLOTS_PER_DAY) { idx ->
            val bucket = slots.getOrNull(idx)
            when (metric) {
                ChartMetric.TIME -> (bucket?.durationMs ?: 0L) / 1000f
                ChartMetric.OPENS -> (bucket?.opens ?: 0).toFloat()
                ChartMetric.NOTIFICATIONS -> (bucket?.notifications ?: 0).toFloat()
            }
        }
    }

    val maxValue = remember(values) { values.maxOrNull()?.coerceAtLeast(1f) ?: 1f }
    val peakSlot = remember(values) {
        var bestIdx = -1
        var best = 0f
        for (i in values.indices) {
            if (values[i] > best) {
                best = values[i]
                bestIdx = i
            }
        }
        if (bestIdx >= 0) bestIdx else null
    }

    val inspectedSlot = selectedSlot ?: peakSlot
    val inspectedBucket = inspectedSlot?.let { slots.getOrNull(it) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .telemetryPanel(showBrackets = true)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                color = TelemetryColors.InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp
            )
            Text(
                text = "[ 96×15M ]",
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.sp
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Scrub / peak telemetry readout strip
        val readoutText = if (inspectedSlot != null && inspectedBucket != null) {
            val range = TimeUtils.slotRangeLabel(inspectedSlot)
            val dur = TimeUtils.formatDurationCompact(inspectedBucket.durationMs / 1000L)
            val tag = if (selectedSlot != null) "CURSOR" else "PEAK"
            "$tag [ $range ]  $dur • ${inspectedBucket.opens} OPENS • ${inspectedBucket.notifications} NOTIF"
        } else {
            "NO SIGNAL RECORDED IN RANGE"
        }

        Text(
            text = readoutText,
            color = if (selectedSlot != null) TelemetryColors.InkPrimary else TelemetryColors.InkSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = if (selectedSlot != null) FontWeight.SemiBold else FontWeight.Normal
        )

        Spacer(modifier = Modifier.height(10.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(118.dp)
                .background(TelemetryColors.BgSubtle, RoundedCornerShape(2.dp))
                .border(0.5.dp, TelemetryColors.BorderSubtle, RoundedCornerShape(2.dp))
                .pointerInput(slots) {
                    detectTapGestures { offset ->
                        val slot = ((offset.x / size.width) * TimeUtils.SLOTS_PER_DAY)
                            .toInt()
                            .coerceIn(0, TimeUtils.SLOTS_PER_DAY - 1)
                        selectedSlot = if (selectedSlot == slot) null else slot
                    }
                }
                .pointerInput(slots) {
                    detectHorizontalDragGestures(
                        onDragEnd = { },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val slot = ((change.position.x / size.width) * TimeUtils.SLOTS_PER_DAY)
                                .toInt()
                                .coerceIn(0, TimeUtils.SLOTS_PER_DAY - 1)
                            selectedSlot = slot
                        }
                    )
                }
                .padding(horizontal = 4.dp, vertical = 8.dp)
        ) {
            val width = size.width
            val height = size.height
            val slotWidth = width / TimeUtils.SLOTS_PER_DAY
            val barWidth = (slotWidth * 0.68f).coerceAtLeast(1.2f)
            val baselineY = height - 4.dp.toPx()
            val usableHeight = baselineY - 6.dp.toPx()

            // Faint dot grid inside plot
            val gridStepX = width / 16f
            val gridStepY = usableHeight / 4f
            for (gx in 1 until 16) {
                for (gy in 0..3) {
                    drawCircle(
                        color = TelemetryColors.DotGrid,
                        radius = 0.7.dp.toPx(),
                        center = Offset(gx * gridStepX, 6.dp.toPx() + gy * gridStepY)
                    )
                }
            }

            // Dashed max reference line
            drawLine(
                color = TelemetryColors.BorderSubtle,
                start = Offset(0f, 6.dp.toPx()),
                end = Offset(width, 6.dp.toPx()),
                strokeWidth = 0.8.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            )

            // Baseline
            drawLine(
                color = TelemetryColors.BorderStandard,
                start = Offset(0f, baselineY),
                end = Offset(width, baselineY),
                strokeWidth = 1.dp.toPx()
            )

            // 96 bars
            for (i in 0 until TimeUtils.SLOTS_PER_DAY) {
                val value = values[i]
                val x = i * slotWidth + (slotWidth - barWidth) / 2f
                if (value <= 0f) {
                    drawRect(
                        color = TelemetryColors.BarZero,
                        topLeft = Offset(x, baselineY - 1.5.dp.toPx()),
                        size = Size(barWidth, 1.5.dp.toPx())
                    )
                } else {
                    val ratio = (value / maxValue).coerceIn(0.03f, 1f)
                    val barHeight = ratio * usableHeight
                    val topY = baselineY - barHeight
                    val isPeak = i == peakSlot
                    val isSelected = i == selectedSlot
                    drawRect(
                        color = if (isPeak || isSelected) TelemetryColors.BarPeak else TelemetryColors.BarNormal,
                        topLeft = Offset(x, topY),
                        size = Size(barWidth, barHeight)
                    )
                    if (isPeak) {
                        drawLine(
                            color = TelemetryColors.InkPrimary,
                            start = Offset(x - 1f, topY - 3.dp.toPx()),
                            end = Offset(x + barWidth + 1f, topY - 3.dp.toPx()),
                            strokeWidth = 1.4.dp.toPx()
                        )
                    }
                }
            }

            // Vertical scrub crosshair
            selectedSlot?.let { slot ->
                val cx = slot * slotWidth + slotWidth / 2f
                drawLine(
                    color = TelemetryColors.InkPrimary.copy(alpha = 0.85f),
                    start = Offset(cx, 0f),
                    end = Offset(cx, baselineY + 3.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("00:00", "06:00", "12:00", "18:00", "24:00").forEach { tick ->
                Text(
                    text = tick,
                    color = TelemetryColors.InkHairline,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                )
            }
        }
    }
}
