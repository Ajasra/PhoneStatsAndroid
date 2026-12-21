package com.phonestats.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonestats.ui.dashboard.DateRangePreset
import com.phonestats.ui.theme.TelemetryColors

/**
 * Shared minimal range header:
 *   DAY    7D    30D    RANGE
 *   ‹     2026-12-21      ›
 */
@Composable
fun RangeHeaderBar(
    selectedRange: DateRangePreset,
    rangeLabel: String,
    canStepNext: Boolean,
    onSelectRange: (DateRangePreset) -> Unit,
    onOpenRangePicker: () -> Unit,
    onStepPrev: () -> Unit,
    onStepNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            DateRangePreset.entries.forEach { preset ->
                val selected = preset == selectedRange
                Text(
                    text = preset.label,
                    color = if (selected) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    letterSpacing = 1.2.sp,
                    modifier = Modifier
                        .clickable {
                            if (preset == DateRangePreset.RANGE) {
                                onOpenRangePicker()
                            } else {
                                onSelectRange(preset)
                            }
                        }
                        .padding(vertical = 4.dp)
                )
            }
        }

        HorizontalDivider(
            color = TelemetryColors.BorderSubtle,
            thickness = 0.5.dp,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "‹",
                color = TelemetryColors.InkPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clickable(onClick = onStepPrev)
                    .padding(horizontal = 10.dp, vertical = 2.dp)
            )
            Text(
                text = rangeLabel,
                color = TelemetryColors.InkBright,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenRangePicker)
                    .padding(vertical = 4.dp)
            )
            Text(
                text = "›",
                color = if (canStepNext) TelemetryColors.InkPrimary else TelemetryColors.InkHairline.copy(alpha = 0.35f),
                fontFamily = FontFamily.Monospace,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clickable(enabled = canStepNext, onClick = onStepNext)
                    .padding(horizontal = 10.dp, vertical = 2.dp)
            )
        }

        HorizontalDivider(
            color = TelemetryColors.BorderSubtle,
            thickness = 0.5.dp,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
        )
    }
}
