package com.phonestats.ui.onboarding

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonestats.ui.components.dotMatrixBackground
import com.phonestats.ui.components.telemetryPanel
import com.phonestats.ui.theme.TelemetryColors

@Composable
fun OnboardingScreen(
    hasUsageAccess: Boolean,
    hasNotificationAccess: Boolean,
    onOpenUsageSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .dotMatrixBackground()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "● PHONESTATS // INITIALIZATION",
            color = TelemetryColors.InkMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            letterSpacing = 1.8.sp
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .telemetryPanel(showBrackets = true)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "LOCAL TELEMETRY SPEC",
                color = TelemetryColors.InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp
            )
            Text(
                text = "OFFLINE • ZERO ADS • 15-MIN PRECISION",
                color = TelemetryColors.InkPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "No INTERNET permission. Tracks app duration, opens, and notification timestamps only — never message text.",
                color = TelemetryColors.InkSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
        }

        PermissionStepCard(
            step = "STEP 01 // REQUIRED",
            title = "USAGE ACCESS",
            description = "Reads Android's built-in UsageEvents log every 4h for <1% daily battery drain.",
            granted = hasUsageAccess,
            onClick = onOpenUsageSettings
        )

        PermissionStepCard(
            step = "STEP 02 // OPTIONAL",
            title = "NOTIFICATION ACCESS",
            description = "Counts incoming alerts per app (package + timestamp only). Skips ongoing & group summaries.",
            granted = hasNotificationAccess,
            onClick = onOpenNotificationSettings
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .telemetryPanel(
                    active = hasUsageAccess,
                    showBrackets = true
                )
                .clickable(enabled = hasUsageAccess, onClick = onContinue)
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = if (hasUsageAccess) "[ ENTER TELEMETRY ] →" else "[ GRANT USAGE ACCESS TO CONTINUE ]",
                color = if (hasUsageAccess) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp
            )
        }
    }
}

@Composable
private fun PermissionStepCard(
    step: String,
    title: String,
    description: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .telemetryPanel(active = granted, showBrackets = true)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = step,
                color = TelemetryColors.InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp
            )
            Text(
                text = if (granted) "[ GRANTED ]" else "[ TAP TO ENABLE ]",
                color = if (granted) TelemetryColors.InkPrimary else TelemetryColors.InkSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = title,
            color = TelemetryColors.InkPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = description,
            color = TelemetryColors.InkSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            lineHeight = 14.sp
        )
    }
}
