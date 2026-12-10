package com.zui.notes

import org.junit.Assert.*
import org.junit.Test

class ChatModelSuggestionsTest {
    @Test fun examplesAreProviderSpecificAndValidModelIds() {
        val openRouter = suggestedChatModels("openrouter")
        val nvidia = suggestedChatModels("nvidia")
        assertEquals("openrouter/free", openRouter.first())
        assertTrue(openRouter.contains("openrouter/auto"))
        assertTrue(nvidia.contains("meta/llama-3.3-70b-instruct"))
        assertTrue((openRouter + nvidia).all(::validAiModel))
        assertTrue(openRouter.intersect(nvidia.toSet()).isEmpty())
        assertTrue(suggestedChatModels("unknown").isEmpty())
    }
}
