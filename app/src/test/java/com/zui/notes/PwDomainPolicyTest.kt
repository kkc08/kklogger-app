package com.zui.notes

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PwDomainPolicyTest {
    @Test fun allowsPwLiveAndItsSubdomains() {
        assertTrue(isAllowedPwUrl("https://pw.live"))
        assertTrue(isAllowedPwUrl("https://www.pw.live/courses?ref=app"))
        assertTrue(isAllowedPwUrl("https://login.pw.live:443/sign-in"))
        assertTrue(isAllowedPwUrl("http://pw.live:80/"))
    }

    @Test fun blocksOtherHostsAndUnsafeUrlForms() {
        listOf(
            "https://example.com/",
            "https://pw.live.example.com/",
            "https://notpw.live/",
            "https://pw.live@attacker.example/",
            "https://attacker.example@pw.live/",
            "https://pw.live:8443/",
            "javascript:alert(1)",
            "file:///etc/passwd",
            "https://pw.live./",
        ).forEach { assertFalse("Unexpectedly allowed $it", isAllowedPwUrl(it)) }
    }
}
