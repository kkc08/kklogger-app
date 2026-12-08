package com.zui.notes

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WikimediaAudioSearchTest {
    @Test fun onlyOpenCommerciallyReusableOrPublicDomainLicensesPass() {
        assertTrue(isAllowedOpenLicense("CC0 1.0", ""))
        assertTrue(isAllowedOpenLicense("Public domain", ""))
        assertTrue(isAllowedOpenLicense("CC BY 4.0", "https://creativecommons.org/licenses/by/4.0/"))
        assertTrue(isAllowedOpenLicense("CC BY-SA 4.0", "https://creativecommons.org/licenses/by-sa/4.0/"))
        assertFalse(isAllowedOpenLicense("CC BY-NC 4.0", "https://creativecommons.org/licenses/by-nc/4.0/"))
        assertFalse(isAllowedOpenLicense("CC BY-ND 4.0", "https://creativecommons.org/licenses/by-nd/4.0/"))
        assertFalse(isAllowedOpenLicense("All rights reserved", "https://example.com/license"))
    }

    @Test fun mediaDownloadsMustUseWikimediaUploadHostsOverHttps() {
        assertTrue(isAllowedWikimediaMediaUrl("https://upload.wikimedia.org/wikipedia/commons/a/ab/song.ogg"))
        assertFalse(isAllowedWikimediaMediaUrl("http://upload.wikimedia.org/wikipedia/commons/song.ogg"))
        assertFalse(isAllowedWikimediaMediaUrl("https://example.com/wikipedia/commons/song.ogg"))
        assertFalse(isAllowedWikimediaMediaUrl("https://upload.wikimedia.org:8443/wikipedia/commons/song.ogg"))
        assertFalse(isAllowedWikimediaMediaUrl("https://upload.wikimedia.org.evil.example/wikipedia/commons/song.ogg"))
        assertFalse(isAllowedWikimediaMediaUrl("https://upload.wikimedia.org/wikipedia/commons/song.ogg?token=x"))
    }
}
