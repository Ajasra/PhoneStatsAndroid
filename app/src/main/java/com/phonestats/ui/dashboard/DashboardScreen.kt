package com.phonestats.ui.dashboard

import androidx.compose.foundation.background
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
import androidx.compose.material3.HorizontalDivider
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
import com.phonestats.data.repository.AppUsageSummary
import com.phonestats.data.repository.DashboardData
import com.phonestats.ui.components.ChartMetric
import com.phonestats.ui.components.MonochromeAppIcon
import com.phonestats.ui.components.Timeline15mChart
import com.phonestats.ui.theme.TelemetryColors
import com.phonestats.util.TimeUtils

enum class DateRangePreset(val label: String) {
    TODAY("TODAY"),
    YESTERDAY("YEST"),
    WEEK("7D"),
    MONTH("30D"),
    CUSTOM("DATE")
}

enum class AppSortOrder(val label: String) {
    TIME("TIME"),
    OPENS("OPENS"),
    NOTIF("NOTIF")
}

@Composable
fun DashboardScreen(
    data: DashboardData,
    selectedRange: DateRangePreset,
    rangeLabel: String,
    onSelectRange: (DateRangePreset) -> Unit,
    onOpenDatePicker: () -> Unit,
    lastSyncMs: Long,
    isSyncing: Boolean,
    hasUsageAccess: Boolean,
    hasNotificationAccess: Boolean,
    onSyncNow: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onAppClick: (String) -> Unit
) {
    var sortOrder by remember { mutableStateOf(AppSortOrder.TIME) }
    var chartMetric by remember { mutableStateOf(ChartMetric.TIME) }

    val sortedApps = remember(data.apps, sortOrder) {
        when (sortOrder) {
            AppSortOrder.TIME -> data.apps.sortedByDescending { it.totalDurationMs }
            AppSortOrder.OPENS -> data.apps.sortedByDescending { it.openCount }
            AppSortOrder.NOTIF -> data.apps.sortedByDescending { it.notificationCount }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TelemetryColors.BgVoid)
            .padding(horizontal = 16.dp)
    ) {
        // Minimal top header
        item {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "● PHONESTATS",
                    color = TelemetryColors.InkMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.6.sp
                )
                Text(
                    text = if (isSyncing) "SYNCING..." else "SYNC",
                    color = if (isSyncing) TelemetryColors.InkHairline else TelemetryColors.InkPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable(enabled = !isSyncing, onClick = onSyncNow)
                        .padding(vertical = 4.dp, horizontal = 4.dp)
                )
            }
            Text(
                text = "SYNC: ${TimeUtils.formatShortDateTime(lastSyncMs)}  •  $rangeLabel",
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
            )
        }

        if (!hasUsageAccess || !hasNotificationAccess) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!hasUsageAccess) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenUsageSettings)
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "! USAGE ACCESS MISSING",
                                color = TelemetryColors.InkPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ENABLE →",
                                color = TelemetryColors.InkSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                        }
                    }
                    if (!hasNotificationAccess) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenNotificationSettings)
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "! NOTIFICATION ACCESS OFF",
                                color = TelemetryColors.InkSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                            Text(
                                text = "ENABLE →",
                                color = TelemetryColors.InkSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                        }
                    }
                    HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
                }
            }
        }

        // Minimal range bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DateRangePreset.entries.forEach { preset ->
                    val selected = preset == selectedRange
                    Column(
                        modifier = Modifier
                            .clickable {
                                if (preset == DateRangePreset.CUSTOM) {
                                    onOpenDatePicker()
                                } else {
                                    onSelectRange(preset)
                                }
                            }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = preset.label,
                            color = if (selected) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }
            HorizontalDivider(
                color = TelemetryColors.BorderSubtle,
                thickness = 0.5.dp,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
            )
        }

        // Clean borderless KPI strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                KpiStat(
                    label = "TIME",
                    value = TimeUtils.formatDurationCompact(data.totalDurationMs / 1000L),
                    modifier = Modifier.weight(1.2f)
                )
                KpiStat(
                    label = "OPENS",
                    value = data.totalOpens.toString(),
                    modifier = Modifier.weight(1f)
                )
                KpiStat(
                    label = "NOTIF",
                    value = data.totalNotifications.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Metric toggle + 96-slot telemetry chart (only primary panel uses L-brackets)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ChartMetric.entries.forEach { metric ->
                    val active = metric == chartMetric
                    Text(
                        text = metric.label,
                        color = if (active) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        letterSpacing = 1.sp,
                        modifier = Modifier
                            .clickable { chartMetric = metric }
                            .padding(vertical = 2.dp)
                    )
                }
            }
            Timeline15mChart(
                slots = data.overallSlots,
                metric = chartMetric,
                title = "PROFILE // $rangeLabel"
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        // List header + minimal sort toggle
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "APPS (${sortedApps.size})",
                    color = TelemetryColors.InkMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    letterSpacing = 1.2.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppSortOrder.entries.forEach { order ->
                        val active = order == sortOrder
                        Text(
                            text = order.label,
                            color = if (active) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.clickable { sortOrder = order }
                        )
                    }
                }
            }
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
        }

        if (sortedApps.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "NO DATA RECORDED",
                        color = TelemetryColors.InkPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Grant Usage Access and tap SYNC.",
                        color = TelemetryColors.InkHairline,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                }
            }
        } else {
            items(sortedApps, key = { it.packageName }) { app ->
                AppTelemetryRow(
                    app = app,
                    onClick = { onAppClick(app.packageName) }
                )
                HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
            }
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun KpiStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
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
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AppTelemetryRow(
    app: AppUsageSummary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MonochromeAppIcon(packageName = app.packageName, appName = app.appName, size = 28.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.appName,
                color = TelemetryColors.InkPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${app.openCount} opens • ${app.notificationCount} notif",
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = TimeUtils.formatDurationCompact(app.totalDurationMs / 1000L),
                color = TelemetryColors.InkPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            app.peakSlot15m?.let { peak ->
                Text(
                    text = TimeUtils.slotStartLabel(peak),
                    color = TelemetryColors.InkHairline,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                )
            }
        }
    }
}
