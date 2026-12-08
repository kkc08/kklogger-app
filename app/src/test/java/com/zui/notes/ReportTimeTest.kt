package com.zui.notes

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class ReportTimeTest {
    @Test fun schedulesMidnightInKeralaForTheDayThatEnded() {
        val (instant, day) = nextReport(Instant.parse("2026-11-30T18:29:59Z"))
        assertEquals(Instant.parse("2026-11-30T18:30:00Z"), instant)
        assertEquals("2026-11-30", day)
    }
    @Test fun atMidnightSchedulesTheFollowingMidnight() {
        val (instant, day) = nextReport(Instant.parse("2026-11-30T18:30:00Z"))
        assertEquals(Instant.parse("2026-12-01T18:30:00Z"), instant)
        assertEquals("2026-12-01", day)
    }
    @Test fun handlesYearAndLeapDay() {
        assertEquals("2024-02-29", nextReport(Instant.parse("2024-02-29T12:00:00Z")).second)
        val (instant, day) = nextReport(Instant.parse("2025-12-31T12:00:00Z"))
        assertEquals(Instant.parse("2025-12-31T18:30:00Z"), instant)
        assertEquals("2025-12-31", day)
    }
}
