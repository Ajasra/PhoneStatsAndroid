package com.phonestats.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonestats.data.repository.AppDetailData
import com.phonestats.data.repository.DailyAppBreakdown
import com.phonestats.ui.components.ChartMetric
import com.phonestats.ui.components.MonochromeAppIcon
import com.phonestats.ui.components.RangeHeaderBar
import com.phonestats.ui.components.Timeline15mChart
import com.phonestats.ui.dashboard.DateRangePreset
import com.phonestats.ui.theme.TelemetryColors
import com.phonestats.util.TimeUtils

@Composable
fun AppDetailScreen(
    detail: AppDetailData?,
    selectedRange: DateRangePreset,
    rangeLabel: String,
    canStepNext: Boolean,
    onSelectRange: (DateRangePreset) -> Unit,
    onOpenRangePicker: () -> Unit,
    onStepPrev: () -> Unit,
    onStepNext: () -> Unit,
    onBack: () -> Unit,
    onToggleExclude: (String, Boolean) -> Unit,
    onExportAppCsv: (String) -> Unit
) {
    var metric by remember { mutableStateOf(ChartMetric.TIME) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TelemetryColors.BgVoid)
            .padding(horizontal = 16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "← BACK",
                    color = TelemetryColors.InkPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable(onClick = onBack)
                        .padding(vertical = 4.dp)
                )
                detail?.let {
                    Text(
                        text = "EXPORT CSV",
                        color = TelemetryColors.InkPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { onExportAppCsv(it.summary.packageName) }
                            .padding(vertical = 4.dp)
                    )
                }
            }
            HorizontalDivider(
                color = TelemetryColors.BorderSubtle,
                thickness = 0.5.dp,
                modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
            )
        }

        if (detail == null) {
            item {
                Text(
                    text = "LOADING...",
                    color = TelemetryColors.InkMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
            return@LazyColumn
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MonochromeAppIcon(
                    packageName = detail.summary.packageName,
                    appName = detail.summary.appName,
                    size = 38.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = detail.summary.appName,
                        color = TelemetryColors.InkPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = detail.summary.packageName,
                        color = TelemetryColors.InkHairline,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val excluded = detail.summary.isExcluded
                Text(
                    text = if (excluded) "EXCLUDED" else "EXCLUDE",
                    color = if (excluded) TelemetryColors.BgVoid else TelemetryColors.InkSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(if (excluded) TelemetryColors.InkPrimary else TelemetryColors.SurfaceNode)
                        .clickable {
                            onToggleExclude(detail.summary.packageName, !excluded)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            val peak = detail.summary.peakSlot15m?.let { TimeUtils.slotRangeLabel(it) } ?: "NONE"
            Text(
                text = "PEAK: $peak  •  AVG/OPEN: ${TimeUtils.formatDurationCompact(detail.summary.avgSessionSec)}",
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                modifier = Modifier.padding(bottom = 10.dp)
            )

            // Inline range switcher + ‹ prev / next › stepper inside App Detail
            RangeHeaderBar(
                selectedRange = selectedRange,
                rangeLabel = rangeLabel,
                canStepNext = canStepNext,
                onSelectRange = onSelectRange,
                onOpenRangePicker = onOpenRangePicker,
                onStepPrev = onStepPrev,
                onStepNext = onStepNext
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DetailKpi("TIME", TimeUtils.formatDurationCompact(detail.summary.totalDurationMs / 1000L), Modifier.weight(1.2f))
                DetailKpi("OPENS", detail.summary.openCount.toString(), Modifier.weight(1f))
                DetailKpi("NOTIF", detail.summary.notificationCount.toString(), Modifier.weight(1f))
            }
        }

        item {
            Row(
                modifier = Modifier.padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ChartMetric.entries.forEach { m ->
                    val active = m == metric
                    Text(
                        text = m.label,
                        color = if (active) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.clickable { metric = m }
                    )
                }
            }
            Timeline15mChart(
                slots = detail.slots,
                metric = metric,
                title = "PROFILE // $rangeLabel"
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        item {
            if (detail.dailyBreakdown.size > 1) {
                DailyTrendChart(
                    days = detail.dailyBreakdown,
                    metric = metric,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
            Text(
                text = "DAILY (${detail.dailyBreakdown.size})",
                color = TelemetryColors.InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
        }

        items(detail.dailyBreakdown, key = { it.dateYmd }) { day ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = TimeUtils.formatYmdIso(day.dateYmd),
                    color = TelemetryColors.InkPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${TimeUtils.formatDurationCompact(day.durationMs / 1000L)}  •  ${day.opens} opens  •  ${day.notifications} notif",
                    color = TelemetryColors.InkSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun DailyTrendChart(
    days: List<DailyAppBreakdown>,
    metric: ChartMetric,
    modifier: Modifier = Modifier
) {
    // Chronological order (oldest -> newest) so upward/downward trend reads left-to-right.
    val ordered = remember(days) { days.sortedBy { it.dateYmd } }
    var selectedIdx by remember(ordered) { mutableStateOf<Int?>(null) }

    val values = remember(ordered, metric) {
        ordered.map { day ->
            when (metric) {
                ChartMetric.TIME -> day.durationMs / 1000f
                ChartMetric.OPENS -> day.opens.toFloat()
                ChartMetric.NOTIFICATIONS -> day.notifications.toFloat()
            }
        }
    }
    val maxVal = remember(values) { values.maxOrNull() ?: 0f }
    val minVal = remember(values) { values.minOrNull() ?: 0f }
    val avgVal = remember(values) { if (values.isNotEmpty()) values.sum() / values.size else 0f }
    val scaleMax = maxVal.coerceAtLeast(1f)

    fun formatMetricValue(v: Float): String {
        return when (metric) {
            ChartMetric.TIME -> TimeUtils.formatDurationCompact(v.toLong())
            ChartMetric.OPENS, ChartMetric.NOTIFICATIONS -> v.toInt().toString()
        }
    }

    val inspectedDay = selectedIdx?.let { ordered.getOrNull(it) }
    val readoutText = if (inspectedDay != null) {
        val dateStr = TimeUtils.formatYmdIso(inspectedDay.dateYmd)
        val durStr = TimeUtils.formatDurationCompact(inspectedDay.durationMs / 1000L)
        "CURSOR [ $dateStr ]  $durStr • ${inspectedDay.opens} opens • ${inspectedDay.notifications} notif"
    } else {
        "AVG: ${formatMetricValue(avgVal)}  •  MAX: ${formatMetricValue(maxVal)}  •  MIN: ${formatMetricValue(minVal)}"
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "DAILY TREND // ${metric.label}",
                color = TelemetryColors.InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp
            )
            Text(
                text = "TOP ${formatMetricValue(maxVal)}",
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp
            )
        }
        Text(
            text = readoutText,
            color = if (inspectedDay != null) TelemetryColors.InkPrimary else TelemetryColors.InkSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = if (inspectedDay != null) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .background(TelemetryColors.BgSubtle)
                .border(0.5.dp, TelemetryColors.BorderSubtle)
                .pointerInput(ordered) {
                    detectTapGestures { offset ->
                        if (ordered.isEmpty()) return@detectTapGestures
                        val idx = ((offset.x / size.width) * ordered.size)
                            .toInt()
                            .coerceIn(0, ordered.lastIndex)
                        selectedIdx = if (selectedIdx == idx) null else idx
                    }
                }
                .pointerInput(ordered) {
                    detectHorizontalDragGestures { change, _ ->
                        if (ordered.isEmpty()) return@detectHorizontalDragGestures
                        change.consume()
                        val idx = ((change.position.x / size.width) * ordered.size)
                            .toInt()
                            .coerceIn(0, ordered.lastIndex)
                        selectedIdx = idx
                    }
                }
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val count = values.size.coerceAtLeast(1)
            val step = size.width / count
            val barW = (step * 0.62f).coerceIn(2f, 24.dp.toPx())
            val baselineY = size.height - 2.dp.toPx()
            val usableH = baselineY - 2.dp.toPx()
            val dashEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

            // Top reference line (MAX)
            drawLine(
                color = TelemetryColors.BorderSubtle,
                start = Offset(0f, 2.dp.toPx()),
                end = Offset(size.width, 2.dp.toPx()),
                strokeWidth = 0.7.dp.toPx(),
                pathEffect = dashEffect
            )

            // Baseline (0)
            drawLine(
                color = TelemetryColors.BorderStandard,
                start = Offset(0f, baselineY),
                end = Offset(size.width, baselineY),
                strokeWidth = 0.8.dp.toPx()
            )

            values.forEachIndexed { idx, v ->
                val x = idx * step + (step - barW) / 2f
                val isSelected = idx == selectedIdx
                if (v <= 0f) {
                    drawRect(
                        color = if (isSelected) TelemetryColors.BarPeak else TelemetryColors.BarZero,
                        topLeft = Offset(x, baselineY - 1.5.dp.toPx()),
                        size = Size(barW, 1.5.dp.toPx())
                    )
                } else {
                    val h = (v / scaleMax).coerceIn(0.05f, 1f) * usableH
                    val isHighlighted = isSelected || (selectedIdx == null && idx == values.lastIndex)
                    drawRect(
                        color = if (isHighlighted) TelemetryColors.BarPeak else TelemetryColors.BarNormal,
                        topLeft = Offset(x, baselineY - h),
                        size = Size(barW, h)
                    )
                }
            }

            // Average reference dashed line
            if (avgVal > 0f) {
                val avgY = baselineY - (avgVal / scaleMax).coerceIn(0f, 1f) * usableH
                drawLine(
                    color = TelemetryColors.InkPrimary.copy(alpha = 0.55f),
                    start = Offset(0f, avgY),
                    end = Offset(size.width, avgY),
                    strokeWidth = 0.9.dp.toPx(),
                    pathEffect = dashEffect
                )
            }

            // Vertical scrub crosshair on selected day
            selectedIdx?.let { idx ->
                val cx = idx * step + step / 2f
                drawLine(
                    color = TelemetryColors.InkPrimary.copy(alpha = 0.85f),
                    start = Offset(cx, 0f),
                    end = Offset(cx, baselineY + 2.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = TimeUtils.formatYmdIso(ordered.first().dateYmd),
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp
            )
            Text(
                text = "MIN ${formatMetricValue(minVal)}  •  ${TimeUtils.formatYmdIso(ordered.last().dateYmd)}",
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp
            )
        }
    }
}

@Composable
private fun DetailKpi(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = TelemetryColors.InkHairline,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            letterSpacing = 1.2.sp
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = TelemetryColors.InkPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
