package com.phonestats.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.widget.RemoteViews
import com.phonestats.MainActivity
import com.phonestats.PhoneStatsApp
import com.phonestats.R
import com.phonestats.data.repository.SlotBucket
import com.phonestats.util.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Minimal monochrome Retro-Cybernetic Telemetry home-screen widget
 * showing Today's TIME / OPENS / NOTIF + a 96-slot (15-min) bar profile.
 */
class DayStatsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(context, appWidgetManager, appWidgetIds, triggerSync = false)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val mgr = AppWidgetManager.getInstance(context)
                    val ids = mgr.getAppWidgetIds(ComponentName(context, DayStatsWidgetProvider::class.java))
                    if (ids.isNotEmpty()) {
                        updateWidgets(context, mgr, ids, triggerSync = true)
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.phonestats.widget.ACTION_REFRESH"
        private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

        suspend fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, DayStatsWidgetProvider::class.java))
            if (ids.isEmpty()) return
            updateWidgets(context, mgr, ids, triggerSync = false)
        }

        private suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
            triggerSync: Boolean
        ) {
            val app = context.applicationContext as? PhoneStatsApp ?: return
            if (triggerSync) {
                runCatching { app.container.usageRepository.syncUsageEvents() }
            }

            val todayYmd = TimeUtils.dateToYmd(LocalDate.now())
            val hideSystem = runCatching { app.container.usageRepository.getHideSystemApps() }.getOrDefault(true)
            val data = runCatching {
                app.container.analyticsRepository.getDashboardData(
                    fromYmd = todayYmd,
                    toYmd = todayYmd,
                    hideSystemApps = hideSystem
                )
            }.getOrNull()

            val timeText = TimeUtils.formatDurationCompact((data?.totalDurationMs ?: 0L) / 1000L)
            val opensText = (data?.totalOpens ?: 0).toString()
            val notifText = (data?.totalNotifications ?: 0).toString()
            val clockTag = "[ ${LocalTime.now().format(TIME_FMT)} ]"
            val chartBitmap = renderMini96Chart(data?.overallSlots.orEmpty())

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val launchPending = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val refreshIntent = Intent(context, DayStatsWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                1,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (appWidgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_day_stats).apply {
                    setTextViewText(R.id.widget_time, timeText)
                    setTextViewText(R.id.widget_opens, opensText)
                    setTextViewText(R.id.widget_notif, notifText)
                    setTextViewText(R.id.widget_timestamp, clockTag)
                    setImageViewBitmap(R.id.widget_chart, chartBitmap)
                    setOnClickPendingIntent(R.id.widget_root, launchPending)
                    setOnClickPendingIntent(R.id.widget_refresh, refreshPending)
                }
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun renderMini96Chart(slots: List<SlotBucket>): Bitmap {
            val width = 576
            val height = 84
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // Matte void backdrop
            canvas.drawColor(Color.parseColor("#08090B"))

            // Subtle dot grid
            val dotPaint = Paint().apply {
                color = Color.argb(22, 255, 255, 255)
                isAntiAlias = true
            }
            for (gx in 1 until 16) {
                val x = gx * (width / 16f)
                for (gy in 1..3) {
                    val y = gy * (height / 4f)
                    canvas.drawCircle(x, y, 1.3f, dotPaint)
                }
            }

            val baselineY = height - 4f
            val usableH = baselineY - 8f

            val basePaint = Paint().apply {
                color = Color.argb(64, 255, 255, 255)
                strokeWidth = 1.5f
            }
            canvas.drawLine(0f, baselineY, width.toFloat(), baselineY, basePaint)

            val durations = FloatArray(TimeUtils.SLOTS_PER_DAY) { idx ->
                (slots.getOrNull(idx)?.durationMs ?: 0L) / 1000f
            }
            val maxVal = durations.maxOrNull()?.coerceAtLeast(1f) ?: 1f
            var peakIdx = -1
            var peakVal = 0f
            for (i in durations.indices) {
                if (durations[i] > peakVal) {
                    peakVal = durations[i]
                    peakIdx = i
                }
            }

            val slotW = width.toFloat() / TimeUtils.SLOTS_PER_DAY
            val barW = (slotW * 0.68f).coerceAtLeast(2f)

            val normalPaint = Paint().apply {
                color = Color.argb(180, 228, 231, 236)
                style = Paint.Style.FILL
            }
            val peakPaint = Paint().apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            val zeroPaint = Paint().apply {
                color = Color.argb(38, 255, 255, 255)
                style = Paint.Style.FILL
            }

            for (i in 0 until TimeUtils.SLOTS_PER_DAY) {
                val v = durations[i]
                val left = i * slotW + (slotW - barW) / 2f
                val right = left + barW
                if (v <= 0f) {
                    canvas.drawRect(left, baselineY - 2f, right, baselineY, zeroPaint)
                } else {
                    val ratio = (v / maxVal).coerceIn(0.05f, 1f)
                    val top = baselineY - ratio * usableH
                    canvas.drawRect(left, top, right, baselineY, if (i == peakIdx) peakPaint else normalPaint)
                    if (i == peakIdx) {
                        canvas.drawLine(left - 1f, top - 3f, right + 1f, top - 3f, peakPaint)
                    }
                }
            }

            return bitmap
        }
    }
}
