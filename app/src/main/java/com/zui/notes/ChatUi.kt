package com.zui.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

internal val chatGreen = AppPalette.Accent
internal val chatInk = AppPalette.TextPrimary
internal val chatMuted = AppPalette.TextMuted
internal val chatBorder = AppPalette.Border

/** The examples are not a live catalog; users can enter any compatible model ID. */
internal fun suggestedChatModels(provider: String): List<String> = when (provider) {
    "openrouter" -> listOf("openrouter/auto", "meta-llama/llama-3.3-70b-instruct:free")
    "nvidia" -> listOf("meta/llama-3.3-70b-instruct", "meta/llama-3.1-8b-instruct")
    else -> emptyList()
}

@Composable
internal fun ChatWelcome() {
    Column(Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(color = AppPalette.AccentContainer, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, chatBorder)) {
            Icon(Icons.Default.AutoAwesome, null, Modifier.padding(15.dp).size(26.dp), tint = chatGreen)
        }
        Text("What can I help with?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = chatInk)
        Text("Start a conversation below. Chats are saved on this phone; open History to return to one later.", style = MaterialTheme.typography.bodyMedium, color = chatMuted, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun ChatBubble(line: ChatLine, onSource: (ChatSource) -> Unit) {
    val user = line.role == "user"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (user) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Top) {
        if (!user) {
            Surface(shape = RoundedCornerShape(12.dp), color = AppPalette.AccentContainer) {
                Icon(Icons.Default.AutoAwesome, null, Modifier.padding(8.dp).size(18.dp), tint = chatGreen)
            }
            Spacer(Modifier.width(8.dp))
        }
        Surface(
            modifier = Modifier.fillMaxWidth(if (user) .88f else 1f),
            shape = RoundedCornerShape(18.dp),
            color = if (user) AppPalette.SurfaceVariant else AppPalette.Surface,
            border = BorderStroke(1.dp, if (user) AppPalette.Border else chatBorder),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (user) "YOU" else "ASSISTANT", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = chatGreen)
                Text(line.text, style = MaterialTheme.typography.bodyLarge, color = chatInk)
                line.attachmentName?.let { name ->
                    Surface(color = AppPalette.AccentContainer, shape = RoundedCornerShape(10.dp)) {
                        Text("Attached: $name", Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = chatInk, maxLines = 1)
                    }
                }
                if (line.truncated) Text("Response may be truncated.", style = MaterialTheme.typography.bodySmall, color = chatMuted)
                if (line.searched) Text("Search results provided to the model", style = MaterialTheme.typography.labelMedium, color = chatMuted)
                line.sources.forEach { source ->
                    TextButton(onClick = { onSource(source) }, contentPadding = PaddingValues(0.dp)) {
                        Text(source.title + " · " + source.url, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
