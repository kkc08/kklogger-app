package com.zui.notes

import org.junit.Assert.assertEquals
import org.junit.Test

class StudyTimingTest {
    @Test fun endingEarlyCountsOnlyElapsedBreak() {
        assertEquals(30L, elapsedBreakSeconds(1_000L, 301_000L, 31_000L))
    }
    @Test fun completedBreakIsCappedAtPlannedEnd() {
        assertEquals(300L, elapsedBreakSeconds(1_000L, 301_000L, 601_000L))
    }
    @Test fun missingOrInvalidBreakCountsNothing() {
        assertEquals(0L, elapsedBreakSeconds(0L, 0L, 123_000L))
        assertEquals(0L, elapsedBreakSeconds(20_000L, 10_000L, 30_000L))
        assertEquals(0L, elapsedBreakSeconds(20_000L, 30_000L, 10_000L))
    }
}
