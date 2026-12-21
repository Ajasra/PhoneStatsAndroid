package com.phonestats.data.export

import com.phonestats.data.db.AppSessionEntity
import com.phonestats.data.repository.AppUsageSummary
import com.phonestats.data.repository.ExportBundleData
import com.phonestats.data.repository.SlotLongRecord
import com.phonestats.data.repository.SlotMatrixRow
import com.phonestats.util.TimeUtils
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat(val suffix: String, val label: String) {
    SUMMARY("summary", "SUMMARY"),
    SLOTS_15M_LONG("slots_15m_long", "SLOTS_15M_LONG"),
    SLOTS_15M_MATRIX("slots_15m_matrix", "SLOTS_15M_MATRIX"),
    SESSIONS("sessions", "RAW_SESSIONS")
}

/**
 * Pure Kotlin RFC 4180 CSV exporter with UTF-8 BOM (\uFEFF) and CRLF endings
 * so Windows Excel opens non-ASCII app names and 96-column matrices cleanly.
 */
object CsvExporter {
    private const val UTF8_BOM = "\uFEFF"
    private const val CRLF = "\r\n"

    fun escapeField(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\r' || it == '\n' }
        return if (needsQuotes) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    fun generateCsv(
        bundle: ExportBundleData,
        format: ExportFormat,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        return when (format) {
            ExportFormat.SUMMARY -> buildSummaryCsv(bundle.summaries)
            ExportFormat.SLOTS_15M_LONG -> buildSlots15mLongCsv(bundle.longRows)
            ExportFormat.SLOTS_15M_MATRIX -> buildSlots15mMatrixCsv(bundle.matrixRows)
            ExportFormat.SESSIONS -> buildSessionsCsv(bundle.sessions, bundle.appNamesByPackage, zoneId)
        }
    }

    fun buildSummaryCsv(summaries: List<AppUsageSummary>): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.append("app_name,package_name,total_duration_sec,total_duration_formatted,open_count,notification_count,avg_session_sec,peak_slot_15m")
        sb.append(CRLF)
        for (row in summaries) {
            val totalSec = row.totalDurationMs / 1000L
            val peakLabel = row.peakSlot15m?.let { TimeUtils.slotStartLabel(it) } ?: ""
            sb.append(escapeField(row.appName)).append(',')
            sb.append(escapeField(row.packageName)).append(',')
            sb.append(totalSec).append(',')
            sb.append(escapeField(TimeUtils.formatDurationCsv(totalSec))).append(',')
            sb.append(row.openCount).append(',')
            sb.append(row.notificationCount).append(',')
            sb.append(row.avgSessionSec).append(',')
            sb.append(peakLabel)
            sb.append(CRLF)
        }
        return sb.toString()
    }

    fun buildSlots15mLongCsv(rows: List<SlotLongRecord>): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.append("date,slot_15m,time_label,app_name,package_name,duration_sec,opens,notifications")
        sb.append(CRLF)
        for (row in rows) {
            val durationSec = row.durationMs / 1000L
            if (durationSec == 0L && row.opens == 0 && row.notifications == 0) continue
            sb.append(TimeUtils.formatYmdIso(row.dateYmd)).append(',')
            sb.append(row.slot15m).append(',')
            sb.append(TimeUtils.slotStartLabel(row.slot15m)).append(',')
            sb.append(escapeField(row.appName)).append(',')
            sb.append(escapeField(row.packageName)).append(',')
            sb.append(durationSec).append(',')
            sb.append(row.opens).append(',')
            sb.append(row.notifications)
            sb.append(CRLF)
        }
        return sb.toString()
    }

    fun buildSlots15mMatrixCsv(rows: List<SlotMatrixRow>): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.append("app_name,package_name,total_min")
        for (slot in 0 until TimeUtils.SLOTS_PER_DAY) {
            sb.append(',').append(TimeUtils.slotCsvHeader(slot))
        }
        sb.append(CRLF)
        for (row in rows) {
            sb.append(escapeField(row.appName)).append(',')
            sb.append(escapeField(row.packageName)).append(',')
            sb.append(TimeUtils.formatMinutesDecimal(row.totalDurationMs))
            for (slot in 0 until TimeUtils.SLOTS_PER_DAY) {
                val ms = if (slot < row.slotDurationsMs.size) row.slotDurationsMs[slot] else 0L
                sb.append(',').append(TimeUtils.formatMinutesDecimal(ms))
            }
            sb.append(CRLF)
        }
        return sb.toString()
    }

    fun buildSessionsCsv(
        sessions: List<AppSessionEntity>,
        appNamesByPackage: Map<String, String>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.append("start_time,end_time,duration_sec,slot_15m,is_launch,app_name,package_name")
        sb.append(CRLF)
        for (session in sessions) {
            val appName = appNamesByPackage[session.packageName] ?: session.packageName
            sb.append(TimeUtils.formatEpochIsoLocal(session.startTimeMs, zoneId)).append(',')
            sb.append(TimeUtils.formatEpochIsoLocal(session.endTimeMs, zoneId)).append(',')
            sb.append(session.durationMs / 1000L).append(',')
            sb.append(session.slot15m).append(',')
            sb.append(if (session.isLaunch) "1" else "0").append(',')
            sb.append(escapeField(appName)).append(',')
            sb.append(escapeField(session.packageName))
            sb.append(CRLF)
        }
        return sb.toString()
    }

    fun buildZipBytes(
        bundle: ExportBundleData,
        formats: List<ExportFormat>,
        baseName: String,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for (format in formats) {
                val entryName = "${baseName}_${format.suffix}.csv"
                val content = generateCsv(bundle, format, zoneId)
                zos.putNextEntry(ZipEntry(entryName))
                zos.write(content.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    fun buildRangeFileBaseName(fromYmd: Int, toYmd: Int, onlyPackageName: String? = null): String {
        val fromIso = TimeUtils.formatYmdIso(fromYmd)
        val toIso = TimeUtils.formatYmdIso(toYmd)
        val rangePart = if (fromYmd == toYmd) fromIso else "${fromIso}_to_${toIso}"
        val pkgPart = onlyPackageName?.replace(Regex("[^A-Za-z0-9._-]"), "_")?.let { "_$it" } ?: ""
        return "phonestats_${rangePart}${pkgPart}"
    }
}
