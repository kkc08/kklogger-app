package com.zui.notes

import org.junit.Assert.*
import org.junit.Test

class SessionRestorePolicyTest {
    @Test fun aFreshProcessChecksForASavedOnlineSession() {
        assertFalse(ModeViewModel().restoreFinished)
    }

    @Test fun revokedSessionRequiresSignIn() {
        assertEquals(SessionRestoreFailure.SIGN_IN_AGAIN, sessionRestoreFailure(401))
    }

    @Test fun networkAndServerFailuresKeepSavedSessionForRetry() {
        assertEquals(SessionRestoreFailure.RETRY, sessionRestoreFailure(null))
        assertEquals(SessionRestoreFailure.RETRY, sessionRestoreFailure(404))
        assertEquals(SessionRestoreFailure.RETRY, sessionRestoreFailure(429))
        assertEquals(SessionRestoreFailure.RETRY, sessionRestoreFailure(503))
    }

    @Test fun savedAndServerAccountMustMatch() {
        assertTrue(restoredAccountMatches("account-a", "account-a"))
        assertFalse(restoredAccountMatches("account-a", "account-b"))
    }
}
