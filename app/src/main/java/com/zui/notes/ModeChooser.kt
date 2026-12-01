package com.zui.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val modeInk = AppPalette.TextPrimary
private val modeMuted = AppPalette.TextMuted
private val modeGreen = AppPalette.Accent
private val modeBorder = AppPalette.Border

@Composable
internal fun ModeChooser(onOffline: () -> Unit, onOnline: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(AppPalette.Background).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(shape = RoundedCornerShape(13.dp), color = modeGreen) {
                Icon(Icons.Default.AutoStories, null, Modifier.padding(10.dp).size(22.dp), tint = Color.White)
            }
            Column {
                Text("NOTEPAD", style = MaterialTheme.typography.labelLarge, color = modeInk, fontWeight = FontWeight.Bold)
                Text("YOUR PERSONAL SPACE", style = MaterialTheme.typography.labelSmall, color = modeMuted)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Your notes,\nyour way.", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = modeInk)
        Text("Choose how you'd like to use Notepad on this device.", style = MaterialTheme.typography.bodyLarge, color = modeMuted)
        ModeOption(Icons.Default.CloudQueue, "ONLINE MODE", "Connected & in sync", "Sign in to sync your account across devices and use AI chat and Telegram reports.", true, "Continue online", onOnline)
        ModeOption(Icons.Default.PhoneAndroid, "OFFLINE MODE", "Just this device", "No account needed. Your notes stay on this device without server backup or sync.", false, "Continue offline", onOffline)
        Surface(shape = RoundedCornerShape(16.dp), color = AppPalette.AccentContainer, border = BorderStroke(1.dp, modeBorder)) {
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Lock, null, tint = modeGreen, modifier = Modifier.size(18.dp))
                Text("Offline and online data are separate. Online requires an approved account; a protected session token enables automatic sign-in. Your password is not saved. Choosing offline clears the saved session and disables phone reports. Offline data can be lost if the app is uninstalled or the device is lost.", style = MaterialTheme.typography.bodySmall, color = modeMuted)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ModeOption(icon: ImageVector, eyebrow: String, title: String, description: String, primary: Boolean, action: String, onClick: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = AppPalette.Surface, shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, modeBorder)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(color = AppPalette.SurfaceVariant, shape = RoundedCornerShape(14.dp)) {
                    Icon(icon, null, Modifier.padding(11.dp).size(23.dp), tint = modeGreen)
                }
                Column(Modifier.weight(1f)) {
                    Text(eyebrow, style = MaterialTheme.typography.labelSmall, color = modeGreen, fontWeight = FontWeight.Bold)
                    Text(title, style = MaterialTheme.typography.titleMedium, color = modeInk, fontWeight = FontWeight.Bold)
                }
            }
            Text(description, style = MaterialTheme.typography.bodyMedium, color = modeMuted)
            if (primary) SettingsPrimaryButton(action, Icons.Default.CloudQueue, onClick = onClick)
            else SettingsSecondaryButton(action, Icons.Default.PhoneAndroid, onClick = onClick)
        }
    }
}
