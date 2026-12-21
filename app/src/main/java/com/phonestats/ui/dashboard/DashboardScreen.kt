package com.phonestats.ui.dashboard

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
import com.phonestats.data.repository.AppUsageSummary
import com.phonestats.data.repository.DashboardData
import com.phonestats.ui.components.ChartMetric
import com.phonestats.ui.components.MonochromeAppIcon
import com.phonestats.ui.components.Timeline15mChart
import com.phonestats.ui.components.dotMatrixBackground
import com.phonestats.ui.components.telemetryPanel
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
                    text = "● PHONESTATS // 15M",
                    color = TelemetryColors.InkMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.6.sp
                )
                Text(
                    text = if (isSyncing) "[ SYNCING... ]" else "[ SYNC ]",
                    color = if (isSyncing) TelemetryColors.InkSecondary else TelemetryColors.InkPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .telemetryPanel(active = isSyncing, showBrackets = false)
                        .clickable(enabled = !isSyncing, onClick = onSyncNow)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Text(
                text = "LAST SYNC: ${TimeUtils.formatShortDateTime(lastSyncMs)}",
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (!hasUsageAccess || !hasNotificationAccess) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .telemetryPanel(active = true, showBrackets = false)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!hasUsageAccess) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenUsageSettings),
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
                                text = "[ ENABLE ]",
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
                                .clickable(onClick = onOpenNotificationSettings),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "! NOTIFICATION ACCESS OFF",
                                color = TelemetryColors.InkPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                            Text(
                                text = "[ ENABLE ]",
                                color = TelemetryColors.InkSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }

        // Date range selector
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DateRangePreset.entries.forEach { preset ->
                    val selected = preset == selectedRange
                    Text(
                        text = if (preset == DateRangePreset.CUSTOM && selected) "[DATE]" else preset.label,
                        color = if (selected) TelemetryColors.InkPrimary else TelemetryColors.InkMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .weight(1f)
                            .telemetryPanel(active = selected, showBrackets = false)
                            .clickable {
                                if (preset == DateRangePreset.CUSTOM) {
                                    onOpenDatePicker()
                                } else {
                                    onSelectRange(preset)
                                }
                            }
                            .padding(vertical = 9.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            Text(
                text = "RANGE: $rangeLabel",
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        // KPI Row (3-tier node cards)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KpiCard(
                    label = "TIME",
                    value = TimeUtils.formatDurationCompact(data.totalDurationMs / 1000L),
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = "OPENS",
                    value = data.totalOpens.toString(),
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = "NOTIF",
                    value = data.totalNotifications.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Chart metric toggle + 96-slot chart
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ChartMetric.entries.forEach { metric ->
                    val active = metric == chartMetric
                    Text(
                        text = metric.label,
                        color = if (active) TelemetryColors.InkPrimary else TelemetryColors.InkMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .telemetryPanel(active = active, showBrackets = false)
                            .clickable { chartMetric = metric }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Timeline15mChart(
                slots = data.overallSlots,
                metric = chartMetric,
                title = "AGGREGATE PROFILE // $rangeLabel"
            )
        }

        // List header + sort toggle
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "APPLICATIONS (${sortedApps.size})",
                    color = TelemetryColors.InkMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    letterSpacing = 1.2.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppSortOrder.entries.forEach { order ->
                        val active = order == sortOrder
                        Text(
                            text = if (active) "[${order.label}]" else order.label,
                            color = if (active) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.clickable { sortOrder = order }
                        )
                    }
                }
            }
        }

        if (sortedApps.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .telemetryPanel(showBrackets = false)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "NO DATA RECORDED",
                        color = TelemetryColors.InkPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Grant Usage Access and tap [ SYNC ] to import OS events.",
                        color = TelemetryColors.InkSecondary,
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
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .telemetryPanel(showBrackets = true)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = TelemetryColors.InkMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            letterSpacing = 1.2.sp
        )
        Text(
            text = value,
            color = TelemetryColors.InkPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 15.sp,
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
            .telemetryPanel(showBrackets = false)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MonochromeAppIcon(packageName = app.packageName, appName = app.appName, size = 32.dp)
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
                text = "${app.openCount} OPENS • ${app.notificationCount} NOTIF",
                color = TelemetryColors.InkSecondary,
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
                    text = "[ ${TimeUtils.slotStartLabel(peak)} ]",
                    color = TelemetryColors.InkHairline,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                )
            }
        }
    }
}
