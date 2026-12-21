package com.phonestats.ui.export

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonestats.data.export.ExportFormat
import com.phonestats.ui.theme.TelemetryColors
import java.time.LocalDate

enum class ExportRangeOption(val label: String) {
    DAY("TODAY"),
    YESTERDAY("YEST"),
    WEEK("7D"),
    MONTH("30D"),
    CUSTOM("CUSTOM")
}

@Composable
fun ExportScreen(
    statusMessage: String?,
    isExporting: Boolean,
    onSaveExport: (fromDate: LocalDate, toDate: LocalDate, formats: List<ExportFormat>, includeExcluded: Boolean) -> Unit,
    onShareExport: (fromDate: LocalDate, toDate: LocalDate, formats: List<ExportFormat>, includeExcluded: Boolean) -> Unit
) {
    val context = LocalContext.current
    var selectedRange by remember { mutableStateOf(ExportRangeOption.WEEK) }
    var customFromDate by remember { mutableStateOf(LocalDate.now().minusDays(6)) }
    var customToDate by remember { mutableStateOf(LocalDate.now()) }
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
        ExportRangeOption.CUSTOM -> {
            if (customFromDate <= customToDate) customFromDate to customToDate
            else customToDate to customFromDate
        }
    }
    val orderedFormats = ExportFormat.entries.filter { it in selectedFormats }

    fun pickDate(initial: LocalDate, onPicked: (LocalDate) -> Unit) {
        DatePickerDialog(
            context,
            android.R.style.Theme_DeviceDefault_Dialog_Alert,
            { _, year, monthZeroBased, dayOfMonth ->
                onPicked(LocalDate.of(year, monthZeroBased + 1, dayOfMonth))
                selectedRange = ExportRangeOption.CUSTOM
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth
        ).apply {
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TelemetryColors.BgVoid)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "EXPORT // CSV_15M",
            color = TelemetryColors.InkMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            letterSpacing = 1.6.sp
        )

        // Range tabs (minimal text style)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ExportRangeOption.entries.forEach { option ->
                val active = option == selectedRange
                Text(
                    text = option.label,
                    color = if (active) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    letterSpacing = 1.sp,
                    modifier = Modifier
                        .clickable { selectedRange = option }
                        .padding(vertical = 4.dp)
                )
            }
        }

        // Interactive FROM / TO date pickers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            DateField(
                label = "FROM",
                dateText = fromDate.toString(),
                onClick = { pickDate(fromDate) { customFromDate = it } },
                modifier = Modifier.weight(1f)
            )
            DateField(
                label = "TO",
                dateText = toDate.toString(),
                onClick = { pickDate(toDate) { customToDate = it } },
                modifier = Modifier.weight(1f)
            )
        }

        HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)

        Text(
            text = "FORMATS  •  UTF-8 BOM / RFC 4180",
            color = TelemetryColors.InkMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            letterSpacing = 1.2.sp
        )

        Column {
            FormatToggleRow(
                title = "SUMMARY",
                subtitle = "1 row/app: duration, opens, notif, avg, peak_slot_15m",
                checked = ExportFormat.SUMMARY in selectedFormats,
                onToggle = { selectedFormats = toggleFormat(selectedFormats, ExportFormat.SUMMARY) }
            )
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
            FormatToggleRow(
                title = "SLOTS_15M_MATRIX",
                subtitle = "96 columns t00_00..t23_45 (minutes per 15m slot)",
                checked = ExportFormat.SLOTS_15M_MATRIX in selectedFormats,
                onToggle = { selectedFormats = toggleFormat(selectedFormats, ExportFormat.SLOTS_15M_MATRIX) }
            )
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
            FormatToggleRow(
                title = "SLOTS_15M_LONG",
                subtitle = "Pivot-ready rows: date, slot_15m, time_label, metrics",
                checked = ExportFormat.SLOTS_15M_LONG in selectedFormats,
                onToggle = { selectedFormats = toggleFormat(selectedFormats, ExportFormat.SLOTS_15M_LONG) }
            )
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
            FormatToggleRow(
                title = "RAW_SESSIONS",
                subtitle = "Every reconstructed segment with start/end timestamps",
                checked = ExportFormat.SESSIONS in selectedFormats,
                onToggle = { selectedFormats = toggleFormat(selectedFormats, ExportFormat.SESSIONS) }
            )
            HorizontalDivider(color = TelemetryColors.BorderSubtle, thickness = 0.5.dp)
            FormatToggleRow(
                title = "INCLUDE EXCLUDED & SYSTEM",
                subtitle = "Off = match dashboard filter",
                checked = includeExcluded,
                onToggle = { includeExcluded = !includeExcluded }
            )
        }

        val bundleLabel = when {
            orderedFormats.isEmpty() -> "SELECT AT LEAST 1 FORMAT"
            orderedFormats.size == 1 -> "OUTPUT: SINGLE .CSV"
            else -> "OUTPUT: .ZIP (${orderedFormats.size} CSV FILES)"
        }

        Text(
            text = bundleLabel,
            color = TelemetryColors.InkHairline,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp
        )

        val enabled = orderedFormats.isNotEmpty() && !isExporting

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isExporting) "EXPORTING..." else "SAVE FILE",
                color = if (enabled) TelemetryColors.BgVoid else TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .background(if (enabled) TelemetryColors.InkPrimary else TelemetryColors.SurfaceNode)
                    .clickable(enabled = enabled) {
                        onSaveExport(fromDate, toDate, orderedFormats, includeExcluded)
                    }
                    .padding(vertical = 12.dp)
            )
            Text(
                text = "SHARE",
                color = if (enabled) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .border(0.75.dp, if (enabled) TelemetryColors.BorderStandard else TelemetryColors.BorderSubtle)
                    .clickable(enabled = enabled) {
                        onShareExport(fromDate, toDate, orderedFormats, includeExcluded)
                    }
                    .padding(vertical = 12.dp)
            )
        }

        statusMessage?.let { msg ->
            Text(
                text = msg,
                color = TelemetryColors.InkPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun DateField(
    label: String,
    dateText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .border(0.75.dp, TelemetryColors.BorderSubtle)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = TelemetryColors.InkHairline,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = dateText,
            color = TelemetryColors.InkPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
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
            .clickable(onClick = onToggle)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (checked) TelemetryColors.InkPrimary else TelemetryColors.InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal
            )
            Text(
                text = subtitle,
                color = TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp
            )
        }
        Text(
            text = if (checked) "ON" else "OFF",
            color = if (checked) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

private fun toggleFormat(current: Set<ExportFormat>, target: ExportFormat): Set<ExportFormat> {
    return if (target in current) current - target else current + target
}
