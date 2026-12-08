package com.zui.notes

import java.net.URI

internal fun aiProviderEndpoint(provider: String): String = when (provider) {
    "openrouter" -> "https://openrouter.ai/api/v1/chat/completions"
    "nvidia" -> "https://integrate.api.nvidia.com/v1/chat/completions"
    else -> throw IllegalArgumentException("Unsupported AI provider.")
}

internal fun validAiModel(model: String): Boolean =
    model.matches(Regex("^[A-Za-z0-9][A-Za-z0-9_./:-]{0,159}$")) && !model.contains(":online", ignoreCase = true)

internal const val AI_TEXT_FILE_MAX_BYTES = 128 * 1024
internal const val AI_IMAGE_FILE_MAX_BYTES = 3 * 1024 * 1024
internal fun validAiAttachment(mimeType: String, size: Int): Boolean = when {
    mimeType in setOf("image/jpeg", "image/png", "image/webp") -> size in 1..AI_IMAGE_FILE_MAX_BYTES
    mimeType.startsWith("text/") || mimeType in setOf("application/json", "application/xml") -> size in 1..AI_TEXT_FILE_MAX_BYTES
    else -> false
}

internal fun isSafeSourceUrl(value: String): Boolean {
    if (value.length > 2000 || value.any { it.code < 32 }) return false
    return try {
        val uri = URI(value)
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (uri.scheme?.lowercase() !in listOf("http", "https") || uri.userInfo != null || host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return false
        if (host.contains(":") || host.matches(Regex("[0-9.]+"))) return false
        true
    } catch (_: Exception) { false }
}
