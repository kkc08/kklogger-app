package com.zui.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun KelivoLaunchScreen(session: OnlineSession, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = AppPalette.Surface,
        border = BorderStroke(1.dp, chatBorder),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = chatGreen,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    "Kelivo AI",
                    modifier = Modifier.padding(start = 10.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = chatInk,
                )
            }
            Text(
                "Open Kelivo's full chat workspace. Keys with an encrypted phone copy are loaded automatically for ${session.username}. If a key is missing, restore account keys in Settings and reopen Kelivo.",
                style = MaterialTheme.typography.bodyMedium,
                color = chatMuted,
            )
            Spacer(Modifier.height(2.dp))
            Button(
                onClick = {
                    context.startActivity(KelivoActivity.createIntent(context, session))
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = chatGreen),
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                Text("Open Kelivo", modifier = Modifier.padding(start = 8.dp), fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Default.Settings, contentDescription = null)
                Text("Manage saved API keys", modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}
