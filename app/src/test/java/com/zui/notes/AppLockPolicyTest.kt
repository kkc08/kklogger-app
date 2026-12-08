package com.zui.notes

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockPolicyTest {
    @Test fun onlyExactFourDigitPinUnlocks() {
        assertTrue(isAppPinCorrect("8402"))
        for (attempt in listOf("", "840", "84020", "8403", "08402", " 8402", "8402\n", "８４０２")) {
            assertFalse(isAppPinCorrect(attempt))
        }
    }

    @Test fun newGateStartsLockedAndWrongPinCannotUnlock() {
        val lock = AppLockViewModel()
        assertFalse(lock.unlocked)
        assertFalse(lock.unlock("0000"))
        assertFalse(lock.unlocked)
        assertTrue(lock.unlock("8402"))
        assertTrue(lock.unlocked)
        assertFalse(AppLockViewModel().unlocked)
    }
}
