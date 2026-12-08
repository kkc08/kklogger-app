package com.zui.notes

import java.time.Instant
import java.time.ZoneId

internal val reportZone: ZoneId = ZoneId.of("Asia/Kolkata")

/** Returns the next Kerala midnight and the local calendar date it will report. */
internal fun nextReport(now: Instant): Pair<Instant, String> {
    val nextDay = now.atZone(reportZone).toLocalDate().plusDays(1)
    return nextDay.atStartOfDay(reportZone).toInstant() to nextDay.minusDays(1).toString()
}
