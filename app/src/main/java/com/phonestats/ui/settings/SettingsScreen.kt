package com.phonestats.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.phonestats.data.db.AppMetadataEntity
import com.phonestats.ui.components.dotMatrixBackground
import com.phonestats.ui.components.telemetryPanel
import com.phonestats.ui.theme.TelemetryColors
import com.phonestats.util.TimeUtils

@Composable
fun SettingsScreen(
    hasUsageAccess: Boolean,
    hasNotificationAccess: Boolean,
    hideSystemApps: Boolean,
    retentionDays: Int,
    lastSyncMs: Long,
    apps: List<AppMetadataEntity>,
    onOpenUsageSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onToggleHideSystemApps: (Boolean) -> Unit,
    onSelectRetentionDays: (Int) -> Unit,
    onToggleAppExcluded: (String, Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onDeleteAllData: () -> Unit
) {
    var showExcludedList by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = TelemetryColors.SurfaceNode,
            title = {
                Text(
                    text = "DELETE ALL LOCAL DATA?",
                    color = TelemetryColors.InkPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "This permanently removes all recorded sessions, notification counts, and sync history from this device.",
                    color = TelemetryColors.InkSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteAllData()
                }) {
                    Text(
                        text = "[ DELETE ]",
                        color = TelemetryColors.InkPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(
                        text = "[ CANCEL ]",
                        color = TelemetryColors.InkMuted,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        )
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
            Text(
                text = "● SETTINGS // SYSTEM_CONTROL",
                color = TelemetryColors.InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                letterSpacing = 1.6.sp
            )
        }

        // Permissions
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .telemetryPanel(showBrackets = true)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "PERMISSIONS",
                    color = TelemetryColors.InkMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    letterSpacing = 1.2.sp
                )
                SettingsActionRow(
                    title = "USAGE ACCESS",
                    status = if (hasUsageAccess) "[ GRANTED ]" else "[ MISSING ]",
                    onClick = onOpenUsageSettings
                )
                SettingsActionRow(
                    title = "NOTIFICATION ACCESS",
                    status = if (hasNotificationAccess) "[ GRANTED ]" else "[ OFF ]",
                    onClick = onOpenNotificationSettings
                )
                SettingsActionRow(
                    title = "OEM BATTERY TIP",
                    status = "[ OPEN APP INFO ]",
                    onClick = onOpenBatterySettings
                )
            }
        }

        // Filters & sync
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .telemetryPanel(showBrackets = true)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "COLLECTION & FILTERS",
                    color = TelemetryColors.InkMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    letterSpacing = 1.2.sp
                )
                SettingsActionRow(
                    title = "HIDE SYSTEM APPS",
                    status = if (hideSystemApps) "[ ON ]" else "[ OFF ]",
                    onClick = { onToggleHideSystemApps(!hideSystemApps) }
                )
                SettingsActionRow(
                    title = "SYNC NOW",
                    status = "[ RUN ]",
                    onClick = onSyncNow
                )
                Text(
                    text = "LAST SYNC: ${TimeUtils.formatShortDateTime(lastSyncMs)}",
                    color = TelemetryColors.InkHairline,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                )
            }
        }

        // Retention
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .telemetryPanel(showBrackets = false)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "DATA RETENTION",
                    color = TelemetryColors.InkMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    letterSpacing = 1.2.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0 to "ALL", 90 to "90D", 180 to "180D", 365 to "365D").forEach { (days, label) ->
                        val active = retentionDays == days
                        Text(
                            text = label,
                            color = if (active) TelemetryColors.InkPrimary else TelemetryColors.InkMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .weight(1f)
                                .telemetryPanel(active = active, showBrackets = false)
                                .clickable { onSelectRetentionDays(days) }
                                .padding(vertical = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        }

        // Excluded apps toggle
        item {
            SettingsActionRow(
                title = "EXCLUDED APPS (${apps.count { it.isExcluded }})",
                status = if (showExcludedList) "[ HIDE ]" else "[ MANAGE ]",
                onClick = { showExcludedList = !showExcludedList },
                modifier = Modifier
                    .fillMaxWidth()
                    .telemetryPanel(showBrackets = false)
                    .padding(14.dp)
            )
        }

        if (showExcludedList) {
            items(apps, key = { it.packageName }) { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .telemetryPanel(active = app.isExcluded, showBrackets = false)
                        .clickable { onToggleAppExcluded(app.packageName, !app.isExcluded) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.appName,
                            color = TelemetryColors.InkPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = app.packageName,
                            color = TelemetryColors.InkHairline,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (app.isExcluded) "[EXCLUDED]" else "[TRACKED]",
                        color = if (app.isExcluded) TelemetryColors.InkPrimary else TelemetryColors.InkMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Danger zone
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .telemetryPanel(showBrackets = false)
                    .clickable { showDeleteConfirm = true }
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "DELETE ALL DATA",
                    color = TelemetryColors.InkPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "[ RESET ]",
                    color = TelemetryColors.InkSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
        }

        item {
            Text(
                text = "OFFLINE // NO INTERNET PERMISSION // LOCAL SQLITE ONLY",
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 6.dp, bottom = 20.dp)
            )
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    status: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = TelemetryColors.InkPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = status,
            color = TelemetryColors.InkSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
