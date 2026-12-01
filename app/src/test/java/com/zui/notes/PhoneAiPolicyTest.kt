package com.zui.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class PhoneAiPolicyTest {
    @Test fun fixedProviderEndpoints() {
        assertEquals("https://openrouter.ai/api/v1/chat/completions", aiProviderEndpoint("openrouter"))
        assertEquals("https://integrate.api.nvidia.com/v1/chat/completions", aiProviderEndpoint("nvidia"))
        try { aiProviderEndpoint("https://attacker.example/"); throw AssertionError("Provider accepted") }
        catch (_: IllegalArgumentException) { }
    }
    @Test fun attachmentTypesAndSizesAreBounded() {
        assertTrue(validAiAttachment("image/png", 1))
        assertTrue(validAiAttachment("image/jpeg", AI_IMAGE_FILE_MAX_BYTES))
        assertTrue(validAiAttachment("text/plain", AI_TEXT_FILE_MAX_BYTES))
        assertTrue(validAiAttachment("application/json", 100))
        assertFalse(validAiAttachment("image/png", AI_IMAGE_FILE_MAX_BYTES + 1))
        assertFalse(validAiAttachment("text/plain", AI_TEXT_FILE_MAX_BYTES + 1))
        assertFalse(validAiAttachment("application/pdf", 100))
        assertFalse(validAiAttachment("image/svg+xml", 100))
    }
    @Test fun rejectsImplicitOnlineAndInvalidModels() {
        assertTrue(validAiModel("openrouter/auto"))
        assertTrue(validAiModel("meta/llama-3.3-70b-instruct"))
        assertFalse(validAiModel("openrouter/auto:online:free"))
        assertFalse(validAiModel("https://evil.example\n"))
        assertFalse(validAiModel("a".repeat(161)))
    }
    @Test fun rejectsLocalAndUnsafeResultUrls() {
        assertTrue(isSafeSourceUrl("https://example.org/article"))
        for (url in listOf("file:///etc/passwd", "http://127.0.0.1/", "http://192.168.1.1/", "http://localhost/", "http://machine.local/", "https://user:pass@example.com/", "http://[::1]/")) assertFalse(isSafeSourceUrl(url))
    }
}
