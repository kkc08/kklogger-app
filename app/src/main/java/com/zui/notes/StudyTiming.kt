package com.zui.notes

/** Actual break time, capped at the planned end, even if the session ends early. */
internal fun elapsedBreakSeconds(start: Long, end: Long, now: Long): Long {
    if (start <= 0L || end <= start) return 0L
    return ((minOf(now, end) - start).coerceAtLeast(0L)) / 1000L
}
