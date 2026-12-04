package com.zui.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PwDomainPolicyTest {
    @Test fun allowsHttpAndHttpsPagesOnAnyHost() {
        listOf(
            "https://pw.live",
            "https://www.pw.live/courses?ref=app",
            "https://login.pw.live/sign-in",
            "https://example.com/",
            "https://video-cdn.example.net/watch?id=123",
            "http://localhost:8080/",
            "https://pw.live:8443/",
        ).forEach { assertTrue("Expected web URL to be allowed: $it", isHttpOrHttpsUrl(it)) }
    }

    @Test fun addressBarAcceptsUrlsAndSearchesPlainQueries() {
        assertEquals("https://pw.live", normalizeBrowserAddress("pw.live"))
        assertEquals("https://video.example.org/watch", normalizeBrowserAddress("video.example.org/watch"))
        assertEquals("https://localhost:8080/app", normalizeBrowserAddress("localhost:8080/app"))
        assertEquals("https://www.google.com/search?q=jee%20physics", normalizeBrowserAddress("jee physics"))
        assertEquals("https://example.com/path", normalizeBrowserAddress("https://example.com/path"))
    }

    @Test fun rejectsNonWebAndMalformedUrls() {
        listOf(
            "",
            "pw.live",
            "javascript:alert(1)",
            "file:///etc/passwd",
            "content://provider/item",
            "ftp://example.com/file.zip",
            "https:///missing-host",
            "https://example.com:99999/",
        ).forEach { assertFalse("Unexpectedly allowed $it", isHttpOrHttpsUrl(it)) }
    }
}
