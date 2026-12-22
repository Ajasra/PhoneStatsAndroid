package com.phonestats.data.collector

import com.phonestats.util.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class SessionReconstructorTest {
    private val utc: ZoneId = ZoneId.of("UTC")
    private val reconstructor = SessionReconstructor(minSessionMs = 1_000L, zoneId = utc)

    private fun ts(y: Int, m: Int, d: Int, h: Int, min: Int, sec: Int = 0): Long {
        return LocalDateTime.of(y, m, d, h, min, sec).atZone(utc).toInstant().toEpochMilli()
    }

    @Test
    fun splitsAcross15MinuteBoundariesWithoutDoubleCountingLaunch() {
        val events = listOf(
            UsageEventRecord("com.example.app", "Main", SessionReconstructor.EVENT_ACTIVITY_RESUMED, ts(2026, 12, 21, 14, 10)),
            UsageEventRecord("com.example.app", "Main", SessionReconstructor.EVENT_ACTIVITY_PAUSED, ts(2026, 12, 21, 14, 35))
        )

        val result = reconstructor.reconstruct(events)
        assertNull(result.openSessionStartMs)
        assertEquals(3, result.segments.size)

        // 14:10-14:15 (slot 56, 5m, launch=true)
        assertEquals(56, result.segments[0].slot15m)
        assertEquals(5 * 60_000L, result.segments[0].durationMs)
        assertTrue(result.segments[0].isLaunch)

        // 14:15-14:30 (slot 57, 15m, launch=false)
        assertEquals(57, result.segments[1].slot15m)
        assertEquals(15 * 60_000L, result.segments[1].durationMs)
        assertFalse(result.segments[1].isLaunch)

        // 14:30-14:35 (slot 58, 5m, launch=false)
        assertEquals(58, result.segments[2].slot15m)
        assertEquals(5 * 60_000L, result.segments[2].durationMs)
        assertFalse(result.segments[2].isLaunch)
    }

    @Test
    fun splitsAcrossMidnightBoundaryCorrectly() {
        val events = listOf(
            UsageEventRecord("com.video", "Player", SessionReconstructor.EVENT_ACTIVITY_RESUMED, ts(2026, 12, 21, 23, 50)),
            UsageEventRecord("com.video", "Player", SessionReconstructor.EVENT_ACTIVITY_PAUSED, ts(2026, 12, 22, 0, 10))
        )

        val result = reconstructor.reconstruct(events)
        assertEquals(2, result.segments.size)

        assertEquals(20261221, result.segments[0].dateYmd)
        assertEquals(95, result.segments[0].slot15m)
        assertTrue(result.segments[0].isLaunch)
        assertEquals(10 * 60_000L, result.segments[0].durationMs)

        assertEquals(20261222, result.segments[1].dateYmd)
        assertEquals(0, result.segments[1].slot15m)
        assertFalse(result.segments[1].isLaunch)
        assertEquals(10 * 60_000L, result.segments[1].durationMs)
    }

    @Test
    fun ignoresDelayedPauseFromPreviousActivityInSamePackage() {
        // Exact Android 10-15 transition order (e.g., WeChat LauncherUI -> VoipActivity call):
        // Act2 resumes FIRST, then Act1 pauses/stops 50ms later.
        val events = listOf(
            UsageEventRecord("com.tencent.mm", "LauncherUI", SessionReconstructor.EVENT_ACTIVITY_RESUMED, ts(2026, 12, 22, 14, 0, 0)),
            UsageEventRecord("com.tencent.mm", "VoipActivity", SessionReconstructor.EVENT_ACTIVITY_RESUMED, ts(2026, 12, 22, 14, 0, 5)),
            UsageEventRecord("com.tencent.mm", "LauncherUI", SessionReconstructor.EVENT_ACTIVITY_PAUSED, ts(2026, 12, 22, 14, 0, 5) + 50L),
            UsageEventRecord("com.tencent.mm", "LauncherUI", SessionReconstructor.EVENT_ACTIVITY_STOPPED, ts(2026, 12, 22, 14, 0, 6)),
            UsageEventRecord("com.tencent.mm", "VoipActivity", SessionReconstructor.EVENT_ACTIVITY_PAUSED, ts(2026, 12, 22, 15, 0, 0))
        )

        val result = reconstructor.reconstruct(events)
        val totalMs = result.segments.sumOf { it.durationMs }
        assertEquals(60 * 60_000L, totalMs)
        assertEquals(1, result.segments.count { it.isLaunch })
    }

    @Test
    fun collapsesInternalActivitySwitchesIntoOneLaunch() {
        val events = listOf(
            UsageEventRecord("com.social", "Feed", SessionReconstructor.EVENT_ACTIVITY_RESUMED, ts(2026, 12, 21, 9, 0)),
            UsageEventRecord("com.social", "Profile", SessionReconstructor.EVENT_ACTIVITY_RESUMED, ts(2026, 12, 21, 9, 2)),
            UsageEventRecord("com.social", "Settings", SessionReconstructor.EVENT_ACTIVITY_RESUMED, ts(2026, 12, 21, 9, 4)),
            UsageEventRecord("com.social", "Settings", SessionReconstructor.EVENT_ACTIVITY_STOPPED, ts(2026, 12, 21, 9, 5))
        )

        val result = reconstructor.reconstruct(events)
        assertEquals(1, result.segments.size)
        assertEquals(1, result.segments.count { it.isLaunch })
        assertEquals(5 * 60_000L, result.segments[0].durationMs)
    }

    @Test
    fun closesActiveSessionOnScreenOffAndShutdown() {
        val events = listOf(
            UsageEventRecord("com.reader", "Book", SessionReconstructor.EVENT_ACTIVITY_RESUMED, ts(2026, 12, 21, 22, 0)),
            UsageEventRecord("android", null, SessionReconstructor.EVENT_SCREEN_NON_INTERACTIVE, ts(2026, 12, 21, 22, 8)),
            UsageEventRecord("com.reader", "Book", SessionReconstructor.EVENT_ACTIVITY_RESUMED, ts(2026, 12, 21, 22, 10)),
            UsageEventRecord("android", null, SessionReconstructor.EVENT_DEVICE_SHUTDOWN, ts(2026, 12, 21, 22, 12))
        )

        val result = reconstructor.reconstruct(events)
        assertEquals(2, result.segments.size)
        assertEquals(8 * 60_000L, result.segments[0].durationMs)
        assertEquals(2 * 60_000L, result.segments[1].durationMs)
        assertEquals(2, result.segments.count { it.isLaunch })
    }

    @Test
    fun reportsOpenSessionStartWhenTrailingSessionIsUnclosed() {
        val start = ts(2026, 12, 21, 10, 0)
        val events = listOf(
            UsageEventRecord("com.phonestats", "MainActivity", SessionReconstructor.EVENT_ACTIVITY_RESUMED, start)
        )
        val result = reconstructor.reconstruct(events)
        assertTrue(result.segments.isEmpty())
        assertNotNull(result.openSessionStartMs)
        assertEquals(start, result.openSessionStartMs)
    }

    @Test
    fun dropsSubSecondSessionsAndFormatsSlotLabels() {
        val start = ts(2026, 12, 21, 21, 30, 0)
        val events = listOf(
            UsageEventRecord("com.flicker", "Overlay", SessionReconstructor.EVENT_ACTIVITY_RESUMED, start),
            UsageEventRecord("com.flicker", "Overlay", SessionReconstructor.EVENT_ACTIVITY_PAUSED, start + 400L)
        )
        val result = reconstructor.reconstruct(events)
        assertTrue(result.segments.isEmpty())

        assertEquals("00:00", TimeUtils.slotStartLabel(0))
        assertEquals("21:30", TimeUtils.slotStartLabel(86))
        assertEquals("t23_45", TimeUtils.slotCsvHeader(95))
        assertEquals("23:45–24:00", TimeUtils.slotRangeLabel(95))
    }
}
