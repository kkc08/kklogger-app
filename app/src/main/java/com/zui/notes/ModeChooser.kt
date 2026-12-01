package com.zui.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private val modeInk = AppPalette.TextPrimary
private val modeMuted = AppPalette.TextMuted
private val modeGreen = AppPalette.Accent
private val modeBorder = AppPalette.Border

@Composable
internal fun ModeChooser(onOffline: () -> Unit, onOnline: () -> Unit) {
    AppAtmosphere {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(17.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                AppBrandMark(diameter = 54.dp)
                Column {
                    Text("NOTEPAD  /  YOUR SPACE", style = MaterialTheme.typography.labelLarge, color = modeInk, fontWeight = FontWeight.Bold)
                    Text("THOUGHTS, PLANS & SKETCHES", style = MaterialTheme.typography.labelSmall, color = modeMuted)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Your notes,\nyour way.", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = modeInk)
            Text("Choose how you want to settle in on this device.", style = MaterialTheme.typography.bodyLarge, color = modeMuted)
            ModeOption(Icons.Default.CloudQueue, "ONLINE MODE", "Connected & in sync", "Sync your account across devices, with AI chat and phone reports available when you sign in.", true, "Continue online", onOnline)
            ModeOption(Icons.Default.PhoneAndroid, "OFFLINE MODE", "Just this device", "No account required. Your notes stay on this device without server backup or sync.", false, "Continue offline", onOffline)
            Surface(shape = RoundedCornerShape(18.dp), color = AppPalette.AccentContainer.copy(alpha = 0.8f), border = BorderStroke(1.dp, modeBorder)) {
                Row(Modifier.fillMaxWidth().padding(15.dp), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.Lock, null, tint = modeGreen, modifier = Modifier.size(18.dp))
                    Text("Offline and online data are separate. Online requires an approved account. Offline data can be lost if the app is uninstalled or the device is lost.", style = MaterialTheme.typography.bodySmall, color = modeMuted)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ModeOption(icon: ImageVector, eyebrow: String, title: String, description: String, primary: Boolean, action: String, onClick: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(if (primary) 130 else 300)
        visible = true
    }
    AnimatedVisibility(visible = visible, enter = fadeIn(tween(480)) + slideInVertically(tween(500)) { it / 12 }) {
        Surface(modifier = Modifier.fillMaxWidth(), color = AppPalette.Surface.copy(alpha = 0.94f), shape = RoundedCornerShape(25.dp), border = BorderStroke(1.dp, modeBorder)) {
            Column(Modifier.padding(19.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = AppPalette.SurfaceVariant, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, modeBorder)) {
                        Icon(icon, null, Modifier.padding(12.dp).size(23.dp), tint = modeGreen)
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
}
