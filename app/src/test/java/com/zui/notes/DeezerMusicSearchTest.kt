package com.zui.notes

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeezerMusicSearchTest {
    @Test fun previewUrlsMustUseDeezerCdnOverHttps() {
        assertTrue(isAllowedDeezerPreviewUrl("https://cdns-preview-1.dzcdn.net/stream.mp3"))
        assertTrue(isAllowedDeezerPreviewUrl("https://dzcdn.net/preview.mp3"))
        assertFalse(isAllowedDeezerPreviewUrl("http://cdns-preview-1.dzcdn.net/stream.mp3"))
        assertFalse(isAllowedDeezerPreviewUrl("https://example.com/stream.mp3"))
        assertFalse(isAllowedDeezerPreviewUrl("https://user@cdns-preview-1.dzcdn.net/stream.mp3"))
        assertFalse(isAllowedDeezerPreviewUrl("https://cdns-preview-1.dzcdn.net/stream.mp3?token=secret"))
    }
}
