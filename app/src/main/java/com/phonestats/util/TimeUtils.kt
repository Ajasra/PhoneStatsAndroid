package com.phonestats.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeUtils {
    const val SLOTS_PER_DAY = 96
    const val MINUTES_PER_SLOT = 15

    private val isoDateFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val isoDateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US)

    fun dateYmd(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): Int {
        val date = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()
        return dateToYmd(date)
    }

    fun dateToYmd(date: LocalDate): Int {
        return date.year * 10_000 + date.monthValue * 100 + date.dayOfMonth
    }

    fun ymdToDate(ymd: Int): LocalDate {
        val year = ymd / 10_000
        val month = (ymd / 100) % 100
        val day = ymd % 100
        return LocalDate.of(year, month, day)
    }

    fun formatYmdIso(ymd: Int): String = ymdToDate(ymd).format(isoDateFormatter)

    fun formatEpochIsoLocal(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDateTime().format(isoDateTimeFormatter)
    }

    /**
     * Local 15-minute slot index in 0..95.
     * Slot 0 = 00:00-00:15, Slot 95 = 23:45-24:00.
     */
    fun slot15m(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): Int {
        val ldt = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDateTime()
        return ldt.hour * 4 + (ldt.minute / MINUTES_PER_SLOT)
    }

    /**
     * Returns start label for a slot, e.g. 0 -> "00:00", 86 -> "21:30".
     */
    fun slotStartLabel(slot: Int): String {
        val clamped = slot.coerceIn(0, SLOTS_PER_DAY - 1)
        val hour = clamped / 4
        val minute = (clamped % 4) * MINUTES_PER_SLOT
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    /**
     * Returns CSV column header for a slot, e.g. 0 -> "t00_00", 86 -> "t21_30".
     */
    fun slotCsvHeader(slot: Int): String {
        val clamped = slot.coerceIn(0, SLOTS_PER_DAY - 1)
        val hour = clamped / 4
        val minute = (clamped % 4) * MINUTES_PER_SLOT
        return String.format(Locale.US, "t%02d_%02d", hour, minute)
    }

    /**
     * Returns range label for a slot, e.g. 86 -> "21:30–21:45".
     */
    fun slotRangeLabel(slot: Int): String {
        val clamped = slot.coerceIn(0, SLOTS_PER_DAY - 1)
        val start = slotStartLabel(clamped)
        val endLabel = if (clamped == SLOTS_PER_DAY - 1) {
            "24:00"
        } else {
            slotStartLabel(clamped + 1)
        }
        return "$start–$endLabel"
    }

    /**
     * Computes the epoch ms of the next local 15-minute boundary strictly after [epochMs].
     * DST-safe via ZonedDateTime arithmetic.
     */
    fun nextQuarterHourBoundaryMs(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        val zdt: ZonedDateTime = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        val currentMinute = zdt.minute
        val nextQuarterMinute = ((currentMinute / MINUTES_PER_SLOT) + 1) * MINUTES_PER_SLOT
        val base = zdt.withSecond(0).withNano(0)
        val next = if (nextQuarterMinute >= 60) {
            base.withMinute(0).plusHours(1)
        } else {
            base.withMinute(nextQuarterMinute)
        }
        val nextMs = next.toInstant().toEpochMilli()
        return if (nextMs > epochMs) nextMs else epochMs + 15 * 60_000L
    }

    fun startOfDayMs(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun formatDurationCompact(durationSec: Long): String {
        val safe = durationSec.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return when {
            hours > 0 -> String.format(Locale.US, "%dh %02dm", hours, minutes)
            minutes > 0 -> String.format(Locale.US, "%dm %02ds", minutes, seconds)
            else -> String.format(Locale.US, "%ds", seconds)
        }
    }

    fun formatDurationCsv(durationSec: Long): String {
        val safe = durationSec.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        return String.format(Locale.US, "%dh %02dm", hours, minutes)
    }

    fun formatShortDateTime(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (epochMs <= 0L) return "NEVER"
        val ldt: LocalDateTime = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDateTime()
        return ldt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US))
    }

    fun formatMinutesDecimal(durationMs: Long): String {
        val mins = durationMs / 60_000.0
        return String.format(Locale.US, "%.1f", mins)
    }
}
