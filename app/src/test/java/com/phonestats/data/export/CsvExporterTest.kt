package com.phonestats.data.export

import com.phonestats.data.db.AppSessionEntity
import com.phonestats.data.repository.AppUsageSummary
import com.phonestats.data.repository.ExportBundleData
import com.phonestats.data.repository.SlotLongRecord
import com.phonestats.data.repository.SlotMatrixRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.time.ZoneId
import java.util.zip.ZipInputStream

class CsvExporterTest {
    private val utc = ZoneId.of("UTC")

    @Test
    fun matrixCsvHasExact96SlotColumnsAndUtf8Bom() {
        val slots = LongArray(96)
        slots[86] = 900_000L // 15.0 min at 21:30
        val bundle = sampleBundle(slots)

        val csv = CsvExporter.generateCsv(bundle, ExportFormat.SLOTS_15M_MATRIX, utc)
        assertTrue(csv.startsWith("\uFEFF"))

        val bytes = csv.toByteArray(StandardCharsets.UTF_8)
        assertEquals(0xEF.toByte(), bytes[0])
        assertEquals(0xBB.toByte(), bytes[1])
        assertEquals(0xBF.toByte(), bytes[2])

        val lines = csv.removePrefix("\uFEFF").split("\r\n").filter { it.isNotEmpty() }
        val headerCols = lines[0].split(",")
        // app_name, package_name, total_min + 96 slots = 99 columns
        assertEquals(99, headerCols.size)
        assertEquals("t00_00", headerCols[3])
        assertEquals("t21_30", headerCols[3 + 86])
        assertEquals("t23_45", headerCols[98])
    }

    @Test
    fun rfc4180EscapesCommasQuotesAndUnicode() {
        val escaped = CsvExporter.escapeField("Notes, \"Daily\" 日本語")
        assertEquals("\"Notes, \"\"Daily\"\" 日本語\"", escaped)
    }

    @Test
    fun summaryCsvContainsPeakSlot15m() {
        val slots = LongArray(96)
        slots[86] = 900_000L
        val csv = CsvExporter.generateCsv(sampleBundle(slots), ExportFormat.SUMMARY, utc)
        assertTrue(csv.contains("peak_slot_15m"))
        assertTrue(csv.contains("21:30"))
        assertTrue(csv.contains("日本語App"))
    }

    @Test
    fun zipBundleContainsAllRequestedEntries() {
        val slots = LongArray(96)
        slots[0] = 60_000L
        val zipBytes = CsvExporter.buildZipBytes(
            bundle = sampleBundle(slots),
            formats = listOf(ExportFormat.SUMMARY, ExportFormat.SLOTS_15M_MATRIX, ExportFormat.SESSIONS),
            baseName = "phonestats_2026-12-21",
            zoneId = utc
        )
        val names = mutableListOf<String>()
        ZipInputStream(zipBytes.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                names.add(entry.name)
                entry = zis.nextEntry
            }
        }
        assertEquals(3, names.size)
        assertTrue(names.contains("phonestats_2026-12-21_summary.csv"))
        assertTrue(names.contains("phonestats_2026-12-21_slots_15m_matrix.csv"))
        assertTrue(names.contains("phonestats_2026-12-21_sessions.csv"))
    }

    private fun sampleBundle(slots: LongArray): ExportBundleData {
        val summary = AppUsageSummary(
            packageName = "com.example.jp",
            appName = "日本語App",
            totalDurationMs = 900_000L,
            openCount = 3,
            notificationCount = 5,
            avgSessionSec = 300L,
            peakSlot15m = 86,
            isSystemApp = false,
            isExcluded = false
        )
        return ExportBundleData(
            fromYmd = 20261221,
            toYmd = 20261221,
            summaries = listOf(summary),
            longRows = listOf(
                SlotLongRecord(20261221, 86, "com.example.jp", "日本語App", 900_000L, 1, 2)
            ),
            matrixRows = listOf(
                SlotMatrixRow("com.example.jp", "日本語App", 900_000L, slots)
            ),
            sessions = listOf(
                AppSessionEntity(
                    id = 1L,
                    packageName = "com.example.jp",
                    startTimeMs = 1797888600000L,
                    endTimeMs = 1797889500000L,
                    durationMs = 900_000L,
                    dateYmd = 20261221,
                    slot15m = 86,
                    isLaunch = true
                )
            ),
            appNamesByPackage = mapOf("com.example.jp" to "日本語App")
        )
    }
}
