package com.phonestats.data.collector

import com.phonestats.util.TimeUtils
import java.time.ZoneId

/**
 * Lightweight event record decoupled from android.app.usage.UsageEvents
 * so SessionReconstructor can be unit-tested purely on the JVM.
 */
data class UsageEventRecord(
    val packageName: String,
    val className: String?,
    val eventType: Int,
    val timestampMs: Long
)

data class ReconstructedSegment(
    val packageName: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationMs: Long,
    val dateYmd: Int,
    val slot15m: Int,
    val isLaunch: Boolean
)

data class ReconstructionResult(
    val segments: List<ReconstructedSegment>,
    val openSessionStartMs: Long?
)

/**
 * Deterministic state machine that converts raw OS UsageEvents into
 * 15-minute-aligned foreground usage segments with accurate launch counts.
 *
 * Rules:
 * - Tracks ACTIVITY_RESUMED (1) / ACTIVITY_PAUSED (2) / ACTIVITY_STOPPED (23)
 *   plus SCREEN_NON_INTERACTIVE (16), KEYGUARD_SHOWN (17), DEVICE_SHUTDOWN (26).
 * - Collapses consecutive resumes of the same package into a single open.
 * - Drops sessions shorter than [minSessionMs] (flicker / overlay debounce).
 * - Splits sessions crossing local 15-minute boundaries (:00, :15, :30, :45)
 *   and midnight boundaries using [zoneId]; only the first segment has isLaunch = true.
 */
class SessionReconstructor(
    private val minSessionMs: Long = DEFAULT_MIN_SESSION_MS,
    private val zoneId: ZoneId = ZoneId.systemDefault()
) {
    private data class RawSession(
        val packageName: String,
        val startMs: Long,
        val endMs: Long
    )

    fun reconstruct(events: List<UsageEventRecord>): ReconstructionResult {
        if (events.isEmpty()) {
            return ReconstructionResult(emptyList(), null)
        }

        val sorted = events.sortedBy { it.timestampMs }
        val rawSessions = mutableListOf<RawSession>()

        var activePkg: String? = null
        var activeStartMs: Long = 0L

        fun closeActive(endMs: Long) {
            val pkg = activePkg ?: return
            if (endMs > activeStartMs) {
                rawSessions.add(RawSession(pkg, activeStartMs, endMs))
            }
            activePkg = null
            activeStartMs = 0L
        }

        for (event in sorted) {
            when (event.eventType) {
                EVENT_ACTIVITY_RESUMED -> {
                    val current = activePkg
                    if (current == null) {
                        activePkg = event.packageName
                        activeStartMs = event.timestampMs
                    } else if (current != event.packageName) {
                        closeActive(event.timestampMs)
                        activePkg = event.packageName
                        activeStartMs = event.timestampMs
                    }
                    // Same package resuming another internal activity: keep current session open.
                }

                EVENT_ACTIVITY_PAUSED, EVENT_ACTIVITY_STOPPED -> {
                    if (activePkg == event.packageName) {
                        closeActive(event.timestampMs)
                    }
                }

                EVENT_SCREEN_NON_INTERACTIVE,
                EVENT_KEYGUARD_SHOWN,
                EVENT_DEVICE_SHUTDOWN -> {
                    closeActive(event.timestampMs)
                }
            }
        }

        val openStart = if (activePkg != null) activeStartMs else null

        // Merge tiny transient flickers if the same package resumes quickly after a <minSessionMs interruption.
        val merged = mergeShortInterruptions(rawSessions)

        val segments = mutableListOf<ReconstructedSegment>()
        for (session in merged) {
            val totalDuration = session.endMs - session.startMs
            if (totalDuration < minSessionMs) continue
            splitInto15MinSegments(session, segments)
        }

        return ReconstructionResult(segments = segments, openSessionStartMs = openStart)
    }

    private fun mergeShortInterruptions(sessions: List<RawSession>): List<RawSession> {
        if (sessions.size < 2) return sessions
        val result = mutableListOf<RawSession>()
        var i = 0
        while (i < sessions.size) {
            var current = sessions[i]
            while (
                i + 2 < sessions.size &&
                sessions[i + 1].endMs - sessions[i + 1].startMs < minSessionMs &&
                sessions[i + 2].packageName == current.packageName &&
                sessions[i + 1].startMs - current.endMs <= minSessionMs &&
                sessions[i + 2].startMs - sessions[i + 1].endMs <= minSessionMs
            ) {
                current = current.copy(endMs = sessions[i + 2].endMs)
                i += 2
            }
            result.add(current)
            i++
        }
        return result
    }

    private fun splitInto15MinSegments(
        session: RawSession,
        out: MutableList<ReconstructedSegment>
    ) {
        var cursor = session.startMs
        var isFirst = true
        while (cursor < session.endMs) {
            val boundary = TimeUtils.nextQuarterHourBoundaryMs(cursor, zoneId)
            val segEnd = minOf(session.endMs, boundary)
            if (segEnd > cursor) {
                out.add(
                    ReconstructedSegment(
                        packageName = session.packageName,
                        startTimeMs = cursor,
                        endTimeMs = segEnd,
                        durationMs = segEnd - cursor,
                        dateYmd = TimeUtils.dateYmd(cursor, zoneId),
                        slot15m = TimeUtils.slot15m(cursor, zoneId),
                        isLaunch = isFirst
                    )
                )
                isFirst = false
            }
            cursor = segEnd
        }
    }

    companion object {
        const val DEFAULT_MIN_SESSION_MS = 1_000L

        // Android UsageEvents.Event numeric constants (kept pure for JVM tests)
        const val EVENT_ACTIVITY_RESUMED = 1      // == MOVE_TO_FOREGROUND
        const val EVENT_ACTIVITY_PAUSED = 2       // == MOVE_TO_BACKGROUND
        const val EVENT_SCREEN_NON_INTERACTIVE = 16
        const val EVENT_KEYGUARD_SHOWN = 17
        const val EVENT_ACTIVITY_STOPPED = 23
        const val EVENT_DEVICE_SHUTDOWN = 26
    }
}
