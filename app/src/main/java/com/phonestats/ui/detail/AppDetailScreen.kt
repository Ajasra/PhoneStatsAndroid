package com.phonestats.ui.detail

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonestats.data.repository.AppDetailData
import com.phonestats.ui.components.ChartMetric
import com.phonestats.ui.components.MonochromeAppIcon
import com.phonestats.ui.components.Timeline15mChart
import com.phonestats.ui.components.dotMatrixBackground
import com.phonestats.ui.components.telemetryPanel
import com.phonestats.ui.theme.TelemetryColors
import com.phonestats.util.TimeUtils

@Composable
fun AppDetailScreen(
    detail: AppDetailData?,
    rangeLabel: String,
    onBack: () -> Unit,
    onToggleExclude: (String, Boolean) -> Unit,
    onExportAppCsv: (String) -> Unit
) {
    var metric by remember { mutableStateOf(ChartMetric.TIME) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .dotMatrixBackground()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "← [ BACK ]",
                    color = TelemetryColors.InkPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onBack)
                )
                detail?.let {
                    Text(
                        text = "[ EXPORT APP CSV ]",
                        color = TelemetryColors.InkPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .telemetryPanel(active = false, showBrackets = false)
                            .clickable { onExportAppCsv(it.summary.packageName) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        if (detail == null) {
            item {
                Text(
                    text = "LOADING TELEMETRY...",
                    color = TelemetryColors.InkMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 24.dp)
                )
            }
            return@LazyColumn
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .telemetryPanel(showBrackets = true)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MonochromeAppIcon(
                    packageName = detail.summary.packageName,
                    appName = detail.summary.appName,
                    size = 42.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = detail.summary.appName,
                        color = TelemetryColors.InkPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 15.sp,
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
                    val peak = detail.summary.peakSlot15m?.let { TimeUtils.slotRangeLabel(it) } ?: "NONE"
                    Text(
                        text = "PEAK: [ $peak ] • AVG: ${TimeUtils.formatDurationCompact(detail.summary.avgSessionSec)}",
                        color = TelemetryColors.InkSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val excluded = detail.summary.isExcluded
                    Text(
                        text = if (excluded) "[ EXCLUDED — TAP TO TRACK ]" else "[ EXCLUDE FROM STATS ]",
                        color = if (excluded) TelemetryColors.InkPrimary else TelemetryColors.InkSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .telemetryPanel(active = excluded, showBrackets = false)
                            .clickable {
                                onToggleExclude(detail.summary.packageName, !excluded)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailKpi("TIME", TimeUtils.formatDurationCompact(detail.summary.totalDurationMs / 1000L), Modifier.weight(1f))
                DetailKpi("OPENS", detail.summary.openCount.toString(), Modifier.weight(1f))
                DetailKpi("NOTIF", detail.summary.notificationCount.toString(), Modifier.weight(1f))
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChartMetric.entries.forEach { m ->
                    val active = m == metric
                    Text(
                        text = m.label,
                        color = if (active) TelemetryColors.InkPrimary else TelemetryColors.InkMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .telemetryPanel(active = active, showBrackets = false)
                            .clickable { metric = m }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Timeline15mChart(
                slots = detail.slots,
                metric = metric,
                title = "APP 15-MIN PROFILE // $rangeLabel"
            )
        }

        item {
            Text(
                text = "DAILY BREAKDOWN (${detail.dailyBreakdown.size} DAYS)",
                color = TelemetryColors.InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(detail.dailyBreakdown, key = { it.dateYmd }) { day ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .telemetryPanel(showBrackets = false)
                    .padding(12.dp),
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
                    text = "${TimeUtils.formatDurationCompact(day.durationMs / 1000L)}  •  ${day.opens} OPENS  •  ${day.notifications} NOTIF",
                    color = TelemetryColors.InkSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun DetailKpi(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .telemetryPanel(showBrackets = false)
            .padding(10.dp)
    ) {
        Text(
            text = label,
            color = TelemetryColors.InkMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp
        )
        Text(
            text = value,
            color = TelemetryColors.InkPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
