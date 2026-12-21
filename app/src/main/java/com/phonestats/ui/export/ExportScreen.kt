package com.phonestats.ui.export

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonestats.data.export.ExportFormat
import com.phonestats.ui.components.dotMatrixBackground
import com.phonestats.ui.components.telemetryPanel
import com.phonestats.ui.theme.TelemetryColors
import java.time.LocalDate

enum class ExportRangeOption(val label: String) {
    DAY("TODAY"),
    YESTERDAY("YEST"),
    WEEK("7D"),
    MONTH("30D")
}

@Composable
fun ExportScreen(
    statusMessage: String?,
    isExporting: Boolean,
    onSaveExport: (fromDate: LocalDate, toDate: LocalDate, formats: List<ExportFormat>, includeExcluded: Boolean) -> Unit,
    onShareExport: (fromDate: LocalDate, toDate: LocalDate, formats: List<ExportFormat>, includeExcluded: Boolean) -> Unit
) {
    var selectedRange by remember { mutableStateOf(ExportRangeOption.WEEK) }
    var selectedFormats by remember {
        mutableStateOf(
            setOf(
                ExportFormat.SUMMARY,
                ExportFormat.SLOTS_15M_MATRIX,
                ExportFormat.SLOTS_15M_LONG
            )
        )
    }
    var includeExcluded by remember { mutableStateOf(false) }

    val today = LocalDate.now()
    val (fromDate, toDate) = when (selectedRange) {
        ExportRangeOption.DAY -> today to today
        ExportRangeOption.YESTERDAY -> today.minusDays(1) to today.minusDays(1)
        ExportRangeOption.WEEK -> today.minusDays(6) to today
        ExportRangeOption.MONTH -> today.minusDays(29) to today
    }
    val orderedFormats = ExportFormat.entries.filter { it in selectedFormats }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .dotMatrixBackground()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "● EXPORT // CSV_15M_TELEMETRY",
            color = TelemetryColors.InkMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            letterSpacing = 1.6.sp
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .telemetryPanel(showBrackets = true)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "DATE RANGE",
                color = TelemetryColors.InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExportRangeOption.entries.forEach { option ->
                    val active = option == selectedRange
                    Text(
                        text = option.label,
                        color = if (active) TelemetryColors.InkPrimary else TelemetryColors.InkMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .telemetryPanel(active = active, showBrackets = false)
                            .clickable { selectedRange = option }
                            .padding(vertical = 10.dp)
                    )
                }
            }
            Text(
                text = "SPAN: $fromDate → $toDate",
                color = TelemetryColors.InkSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .telemetryPanel(showBrackets = true)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "CSV FORMATS (UTF-8 BOM / RFC 4180)",
                color = TelemetryColors.InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp
            )

            FormatToggleRow(
                title = "SUMMARY",
                subtitle = "1 row/app: duration, opens, notif, avg, peak_slot_15m",
                checked = ExportFormat.SUMMARY in selectedFormats,
                onToggle = {
                    selectedFormats = toggleFormat(selectedFormats, ExportFormat.SUMMARY)
                }
            )
            FormatToggleRow(
                title = "SLOTS_15M_MATRIX",
                subtitle = "96 columns t00_00..t23_45 (minutes per 15m slot)",
                checked = ExportFormat.SLOTS_15M_MATRIX in selectedFormats,
                onToggle = {
                    selectedFormats = toggleFormat(selectedFormats, ExportFormat.SLOTS_15M_MATRIX)
                }
            )
            FormatToggleRow(
                title = "SLOTS_15M_LONG",
                subtitle = "Pivot-ready rows: date, slot_15m, time_label, metrics",
                checked = ExportFormat.SLOTS_15M_LONG in selectedFormats,
                onToggle = {
                    selectedFormats = toggleFormat(selectedFormats, ExportFormat.SLOTS_15M_LONG)
                }
            )
            FormatToggleRow(
                title = "RAW_SESSIONS",
                subtitle = "Every reconstructed segment with start/end timestamps",
                checked = ExportFormat.SESSIONS in selectedFormats,
                onToggle = {
                    selectedFormats = toggleFormat(selectedFormats, ExportFormat.SESSIONS)
                }
            )

            Spacer(modifier = Modifier.height(4.dp))

            FormatToggleRow(
                title = "INCLUDE EXCLUDED & SYSTEM APPS",
                subtitle = "When off, exports match your dashboard filter",
                checked = includeExcluded,
                onToggle = { includeExcluded = !includeExcluded }
            )
        }

        val bundleLabel = when {
            orderedFormats.isEmpty() -> "SELECT AT LEAST 1 FORMAT"
            orderedFormats.size == 1 -> "OUTPUT: SINGLE .CSV FILE"
            else -> "OUTPUT: .ZIP BUNDLE (${orderedFormats.size} CSV FILES)"
        }

        Text(
            text = bundleLabel,
            color = TelemetryColors.InkHairline,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp
        )

        val enabled = orderedFormats.isNotEmpty() && !isExporting

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isExporting) "EXPORTING..." else "[ SAVE FILE ]",
                color = if (enabled) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .telemetryPanel(active = enabled, showBrackets = true)
                    .clickable(enabled = enabled) {
                        onSaveExport(fromDate, toDate, orderedFormats, includeExcluded)
                    }
                    .padding(vertical = 14.dp)
            )
            Text(
                text = "[ SHARE ]",
                color = if (enabled) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .telemetryPanel(active = false, showBrackets = true)
                    .clickable(enabled = enabled) {
                        onShareExport(fromDate, toDate, orderedFormats, includeExcluded)
                    }
                    .padding(vertical = 14.dp)
            )
        }

        statusMessage?.let { msg ->
            Text(
                text = msg,
                color = TelemetryColors.InkPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .telemetryPanel(showBrackets = false)
                    .padding(12.dp)
            )
        }
    }
}

@Composable
private fun FormatToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .telemetryPanel(active = checked, showBrackets = false)
            .clickable(onClick = onToggle)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (checked) TelemetryColors.InkPrimary else TelemetryColors.InkSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp
            )
        }
        Text(
            text = if (checked) "[X]" else "[ ]",
            color = if (checked) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 10.dp)
        )
    }
}

private fun toggleFormat(current: Set<ExportFormat>, target: ExportFormat): Set<ExportFormat> {
    return if (target in current) current - target else current + target
}
