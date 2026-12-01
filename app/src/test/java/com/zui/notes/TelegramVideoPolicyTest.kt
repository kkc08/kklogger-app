package com.zui.notes

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramVideoPolicyTest {
    @Test fun enforcesPositiveTelegramUploadLimit() {
        assertFalse(validTelegramVideoSize(0))
        assertTrue(validTelegramVideoSize(1))
        assertTrue(validTelegramVideoSize(TELEGRAM_VIDEO_MAX_BYTES))
        assertFalse(validTelegramVideoSize(TELEGRAM_VIDEO_MAX_BYTES + 1))
    }
}
