package com.phonestats.ui.settings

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
                    text = "Permanently removes all recorded sessions, notification counts, and sync history from this device.",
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
                        text = "DELETE",
                        color = TelemetryColors.InkPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(
                        text = "CANCEL",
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
            .background(TelemetryColors.BgVoid)
            .padding(horizontal = 16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "SETTINGS",
                color = TelemetryColors.InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
        }

        // Permissions
        item {
            SectionLabel("PERMISSIONS")
            SettingsActionRow("USAGE ACCESS", if (hasUsageAccess) "ON" else "OFF", onOpenUsageSettings)
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
            SettingsActionRow("NOTIFICATION ACCESS", if (hasNotificationAccess) "ON" else "OFF", onOpenNotificationSettings)
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
            SettingsActionRow("BATTERY SETTINGS", "OPEN →", onOpenBatterySettings)
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
        }

        // Collection & filters
        item {
            SectionLabel("COLLECTION")
            SettingsActionRow("HIDE SYSTEM APPS", if (hideSystemApps) "ON" else "OFF") {
                onToggleHideSystemApps(!hideSystemApps)
            }
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
            SettingsActionRow("SYNC NOW", "RUN", onSyncNow)
            Text(
                text = "LAST SYNC: ${TimeUtils.formatShortDateTime(lastSyncMs)}",
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
        }

        // Retention
        item {
            SectionLabel("RETENTION")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                listOf(0 to "ALL", 90 to "90D", 180 to "180D", 365 to "365D").forEach { (days, label) ->
                    val active = retentionDays == days
                    Text(
                        text = label,
                        color = if (active) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .clickable { onSelectRetentionDays(days) }
                            .padding(vertical = 4.dp)
                    )
                }
            }
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
        }

        // Excluded apps
        item {
            SettingsActionRow(
                title = "EXCLUDED APPS (${apps.count { it.isExcluded }})",
                status = if (showExcludedList) "HIDE" else "MANAGE",
                onClick = { showExcludedList = !showExcludedList }
            )
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
        }

        if (showExcludedList) {
            items(apps, key = { it.packageName }) { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleAppExcluded(app.packageName, !app.isExcluded) }
                        .padding(vertical = 9.dp),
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
                        text = if (app.isExcluded) "EXCLUDED" else "TRACKED",
                        color = if (app.isExcluded) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = if (app.isExcluded) FontWeight.Bold else FontWeight.Normal
                    )
                }
                HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
            }
        }

        // Danger zone
        item {
            Spacer(modifier = Modifier.height(6.dp))
            SettingsActionRow("DELETE ALL DATA", "RESET") { showDeleteConfirm = true }
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
            Text(
                text = "OFFLINE  •  NO INTERNET PERMISSION  •  LOCAL SQLITE ONLY",
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 18.dp, bottom = 24.dp)
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = TelemetryColors.InkHairline,
        fontFamily = FontFamily.Monospace,
        fontSize = 8.sp,
        letterSpacing = 1.2.sp,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun SettingsActionRow(
    title: String,
    status: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = TelemetryColors.InkPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Normal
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
