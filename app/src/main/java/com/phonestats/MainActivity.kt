package com.phonestats

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.phonestats.data.export.CsvExporter
import com.phonestats.data.export.ExportFormat
import com.phonestats.data.export.ExportPayload
import com.phonestats.data.repository.AppDetailData
import com.phonestats.data.repository.DashboardData
import com.phonestats.ui.dashboard.DashboardScreen
import com.phonestats.ui.dashboard.DateRangePreset
import com.phonestats.ui.detail.AppDetailScreen
import com.phonestats.ui.export.ExportScreen
import com.phonestats.ui.onboarding.OnboardingScreen
import com.phonestats.ui.settings.SettingsScreen
import com.phonestats.ui.theme.PhoneStatsTheme
import com.phonestats.ui.theme.TelemetryColors
import com.phonestats.util.PermissionUtils
import com.phonestats.util.TimeUtils
import com.phonestats.widget.DayStatsWidgetProvider
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class MainTab(val label: String) {
    DASHBOARD("DASHBOARD"),
    EXPORT("EXPORT"),
    SETTINGS("SETTINGS")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as PhoneStatsApp).container
        setContent {
            PhoneStatsTheme {
                PhoneStatsRoot(container)
            }
        }
    }
}

@Composable
private fun PhoneStatsRoot(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasUsageAccess by remember { mutableStateOf(PermissionUtils.hasUsageAccess(context)) }
    var hasNotificationAccess by remember { mutableStateOf(PermissionUtils.hasNotificationAccess(context)) }
    var onboardingCompleted by remember { mutableStateOf(hasUsageAccess) }

    var activeTab by remember { mutableStateOf(MainTab.DASHBOARD) }
    var selectedRange by remember { mutableStateOf(DateRangePreset.TODAY) }
    var customDate by remember { mutableStateOf(LocalDate.now().minusDays(1)) }
    var selectedPackage by remember { mutableStateOf<String?>(null) }

    var isSyncing by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var pendingSavePayload by remember { mutableStateOf<ExportPayload?>(null) }

    val lastSyncMs by container.usageRepository.observeLastSyncMs().collectAsState(initial = 0L)
    val hideSystemApps by container.usageRepository.observeHideSystemApps().collectAsState(initial = true)
    val retentionDays by container.usageRepository.observeRetentionDays().collectAsState(initial = 0)
    val allAppsMetadata by container.usageRepository.observeAllAppMetadata().collectAsState(initial = emptyList())

    var dashboardData by remember {
        mutableStateOf(
            DashboardData(
                totalDurationMs = 0L,
                totalOpens = 0,
                totalNotifications = 0,
                overallSlots = emptyList(),
                apps = emptyList()
            )
        )
    }
    var appDetailData by remember { mutableStateOf<AppDetailData?>(null) }
    var refreshTick by remember { mutableStateOf(0) }

    fun currentRangeDates(): Pair<LocalDate, LocalDate> {
        val today = LocalDate.now()
        return when (selectedRange) {
            DateRangePreset.TODAY -> today to today
            DateRangePreset.YESTERDAY -> today.minusDays(1) to today.minusDays(1)
            DateRangePreset.WEEK -> today.minusDays(6) to today
            DateRangePreset.MONTH -> today.minusDays(29) to today
            DateRangePreset.CUSTOM -> customDate to customDate
        }
    }

    fun currentRangeYmd(): Pair<Int, Int> {
        val (fromDate, toDate) = currentRangeDates()
        return TimeUtils.dateToYmd(fromDate) to TimeUtils.dateToYmd(toDate)
    }

    fun currentRangeLabel(): String {
        val (fromDate, toDate) = currentRangeDates()
        return if (fromDate == toDate) fromDate.toString() else "$fromDate → $toDate"
    }

    fun openDatePicker() {
        val initial = customDate
        android.app.DatePickerDialog(
            context,
            android.R.style.Theme_DeviceDefault_Dialog_Alert,
            { _, year, monthZeroBased, dayOfMonth ->
                customDate = LocalDate.of(year, monthZeroBased + 1, dayOfMonth)
                selectedRange = DateRangePreset.CUSTOM
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth
        ).apply {
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    fun triggerSync() {
        if (isSyncing) return
        scope.launch {
            isSyncing = true
            runCatching {
                container.usageRepository.syncUsageEvents()
                DayStatsWidgetProvider.updateAll(context)
            }
            isSyncing = false
            refreshTick++
        }
    }

    // SAF document saver launcher
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val payload = pendingSavePayload
        pendingSavePayload = null
        if (uri != null && payload != null) {
            scope.launch {
                val result = container.exportManager.writeToUri(uri, payload.bytes)
                exportStatus = result.fold(
                    onSuccess = { "SAVED: ${payload.suggestedFileName}" },
                    onFailure = { "ERROR: ${it.message ?: "WRITE FAILED"}" }
                )
            }
        }
    }

    fun preparePayload(
        fromDate: LocalDate,
        toDate: LocalDate,
        formats: List<ExportFormat>,
        includeExcluded: Boolean,
        onlyPackage: String? = null,
        onReady: (ExportPayload) -> Unit
    ) {
        scope.launch {
            isExporting = true
            exportStatus = null
            runCatching {
                container.usageRepository.syncUsageEvents()
                val fromYmd = TimeUtils.dateToYmd(fromDate)
                val toYmd = TimeUtils.dateToYmd(toDate)
                val bundle = container.analyticsRepository.buildExportBundle(
                    fromYmd = fromYmd,
                    toYmd = toYmd,
                    includeExcludedAndSystem = includeExcluded,
                    onlyPackageName = onlyPackage
                )
                val baseName = CsvExporter.buildRangeFileBaseName(fromYmd, toYmd, onlyPackage)
                val singleCsv = if (formats.size == 1) {
                    CsvExporter.generateCsv(bundle, formats.first())
                } else {
                    null
                }
                val zipBytes = if (formats.size > 1) {
                    CsvExporter.buildZipBytes(bundle, formats, baseName)
                } else {
                    null
                }
                container.exportManager.toPayload(baseName, formats, singleCsv, zipBytes)
            }.onSuccess { payload ->
                isExporting = false
                onReady(payload)
            }.onFailure { err ->
                isExporting = false
                exportStatus = "ERROR: ${err.message ?: "EXPORT FAILED"}"
            }
        }
    }

    // Refresh permissions on resume (after returning from Android Settings)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasUsageAccess = PermissionUtils.hasUsageAccess(context)
                hasNotificationAccess = PermissionUtils.hasNotificationAccess(context)
                if (hasUsageAccess) {
                    onboardingCompleted = true
                    triggerSync()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Load dashboard data
    LaunchedEffect(selectedRange, customDate, hideSystemApps, refreshTick, onboardingCompleted) {
        if (!onboardingCompleted) return@LaunchedEffect
        val (fromYmd, toYmd) = currentRangeYmd()
        dashboardData = container.analyticsRepository.getDashboardData(
            fromYmd = fromYmd,
            toYmd = toYmd,
            hideSystemApps = hideSystemApps
        )
    }

    // Load app detail when selected
    LaunchedEffect(selectedPackage, selectedRange, customDate, refreshTick) {
        val pkg = selectedPackage
        if (pkg == null) {
            appDetailData = null
        } else {
            val (fromYmd, toYmd) = currentRangeYmd()
            appDetailData = container.analyticsRepository.getAppDetail(pkg, fromYmd, toYmd)
        }
    }

    // System back / swipe-to-back returns to Dashboard instead of closing the app.
    BackHandler(enabled = selectedPackage != null || activeTab != MainTab.DASHBOARD) {
        if (selectedPackage != null) {
            selectedPackage = null
        } else {
            activeTab = MainTab.DASHBOARD
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TelemetryColors.BgVoid)
            .safeDrawingPadding()
    ) {
        if (!onboardingCompleted) {
            OnboardingScreen(
                hasUsageAccess = hasUsageAccess,
                hasNotificationAccess = hasNotificationAccess,
                onOpenUsageSettings = {
                    context.startActivity(PermissionUtils.usageAccessSettingsIntent())
                },
                onOpenNotificationSettings = {
                    context.startActivity(PermissionUtils.notificationAccessSettingsIntent())
                },
                onContinue = {
                    onboardingCompleted = true
                    triggerSync()
                }
            )
            return@Column
        }

        Box(modifier = Modifier.weight(1f)) {
            if (selectedPackage != null) {
                AppDetailScreen(
                    detail = appDetailData,
                    selectedRange = selectedRange,
                    rangeLabel = currentRangeLabel(),
                    onSelectRange = { selectedRange = it },
                    onOpenDatePicker = { openDatePicker() },
                    onBack = { selectedPackage = null },
                    onToggleExclude = { pkg, excluded ->
                        scope.launch {
                            container.usageRepository.setAppExcluded(pkg, excluded)
                            DayStatsWidgetProvider.updateAll(context)
                            refreshTick++
                        }
                    },
                    onExportAppCsv = { pkg ->
                        val (fromDate, toDate) = currentRangeDates()
                        preparePayload(
                            fromDate = fromDate,
                            toDate = toDate,
                            formats = listOf(ExportFormat.SLOTS_15M_MATRIX),
                            includeExcluded = true,
                            onlyPackage = pkg
                        ) { payload ->
                            scope.launch {
                                container.exportManager.createShareIntent(payload).onSuccess { intent ->
                                    context.startActivity(Intent.createChooser(intent, "Export App CSV"))
                                }
                            }
                        }
                    }
                )
            } else {
                when (activeTab) {
                    MainTab.DASHBOARD -> DashboardScreen(
                        data = dashboardData,
                        selectedRange = selectedRange,
                        rangeLabel = currentRangeLabel(),
                        onSelectRange = { selectedRange = it },
                        onOpenDatePicker = { openDatePicker() },
                        lastSyncMs = lastSyncMs,
                        isSyncing = isSyncing,
                        hasUsageAccess = hasUsageAccess,
                        hasNotificationAccess = hasNotificationAccess,
                        onSyncNow = { triggerSync() },
                        onOpenUsageSettings = {
                            context.startActivity(PermissionUtils.usageAccessSettingsIntent())
                        },
                        onOpenNotificationSettings = {
                            context.startActivity(PermissionUtils.notificationAccessSettingsIntent())
                        },
                        onAppClick = { pkg -> selectedPackage = pkg }
                    )

                    MainTab.EXPORT -> ExportScreen(
                        statusMessage = exportStatus,
                        isExporting = isExporting,
                        onSaveExport = { fromDate, toDate, formats, includeExcluded ->
                            preparePayload(fromDate, toDate, formats, includeExcluded) { payload ->
                                pendingSavePayload = payload
                                createDocumentLauncher.launch(payload.suggestedFileName)
                            }
                        },
                        onShareExport = { fromDate, toDate, formats, includeExcluded ->
                            preparePayload(fromDate, toDate, formats, includeExcluded) { payload ->
                                scope.launch {
                                    container.exportManager.createShareIntent(payload).fold(
                                        onSuccess = { intent ->
                                            context.startActivity(Intent.createChooser(intent, "Share PhoneStats Export"))
                                            exportStatus = "SHARED: ${payload.suggestedFileName}"
                                        },
                                        onFailure = { err ->
                                            exportStatus = "ERROR: ${err.message ?: "SHARE FAILED"}"
                                        }
                                    )
                                }
                            }
                        }
                    )

                    MainTab.SETTINGS -> SettingsScreen(
                        hasUsageAccess = hasUsageAccess,
                        hasNotificationAccess = hasNotificationAccess,
                        hideSystemApps = hideSystemApps,
                        retentionDays = retentionDays,
                        lastSyncMs = lastSyncMs,
                        apps = allAppsMetadata,
                        onOpenUsageSettings = {
                            context.startActivity(PermissionUtils.usageAccessSettingsIntent())
                        },
                        onOpenNotificationSettings = {
                            context.startActivity(PermissionUtils.notificationAccessSettingsIntent())
                        },
                        onOpenBatterySettings = {
                            context.startActivity(PermissionUtils.appDetailsSettingsIntent(context))
                        },
                        onToggleHideSystemApps = { hide ->
                            scope.launch {
                                container.usageRepository.setHideSystemApps(hide)
                                refreshTick++
                            }
                        },
                        onSelectRetentionDays = { days ->
                            scope.launch {
                                container.usageRepository.setRetentionDays(days)
                                container.usageRepository.applyRetentionPolicy()
                                refreshTick++
                            }
                        },
                        onToggleAppExcluded = { pkg, excluded ->
                            scope.launch {
                                container.usageRepository.setAppExcluded(pkg, excluded)
                                refreshTick++
                            }
                        },
                        onSyncNow = { triggerSync() },
                        onDeleteAllData = {
                            scope.launch {
                                container.usageRepository.deleteAllData()
                                exportStatus = "LOCAL DATABASE CLEARED"
                                refreshTick++
                            }
                        }
                    )
                }
            }
        }

        // Minimal monochrome bottom nav bar
        if (selectedPackage == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TelemetryColors.BgVoid)
                    .border(0.5.dp, TelemetryColors.BorderSubtle)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Text(
                        text = tab.label,
                        color = if (selected) TelemetryColors.InkPrimary else TelemetryColors.InkHairline,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        letterSpacing = 1.4.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { activeTab = tab }
                            .padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}
