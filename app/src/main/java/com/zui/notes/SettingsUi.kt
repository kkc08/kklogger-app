package com.zui.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val settingsInk = AppPalette.TextPrimary
private val settingsMuted = AppPalette.TextMuted
private val settingsGreen = AppPalette.Accent
private val settingsBorder = AppPalette.Border
private val settingsTint = AppPalette.AccentContainer
private val settingsError = AppPalette.Danger

@Composable
internal fun SettingsHeader(mode: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("YOUR SPACE  /  PREFERENCES", style = MaterialTheme.typography.labelSmall, color = settingsGreen, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = settingsInk, modifier = Modifier.weight(1f))
            SettingsBadge(mode)
        }
        Text(description, style = MaterialTheme.typography.bodyMedium, color = settingsMuted)
    }
}

@Composable
internal fun SettingsBadge(label: String) {
    Surface(shape = RoundedCornerShape(50), color = settingsTint, border = BorderStroke(1.dp, settingsBorder)) {
        Text(label, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = settingsGreen, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun SettingsSection(icon: ImageVector, title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
        color = AppPalette.Surface, border = BorderStroke(1.dp, settingsBorder),
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Surface(shape = RoundedCornerShape(13.dp), color = settingsTint, border = BorderStroke(1.dp, settingsBorder)) {
                    Icon(icon, contentDescription = null, tint = settingsGreen, modifier = Modifier.padding(10.dp).size(20.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = settingsInk)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = settingsMuted)
                }
            }
            HorizontalDivider(color = settingsBorder)
            content()
        }
    }
}

@Composable
internal fun SettingsInset(content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = AppPalette.SurfaceElevated, shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, settingsBorder)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun SettingsBody(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = settingsMuted)
}

@Composable
internal fun SettingsStatus(text: String, prominent: Boolean = false) {
    Surface(modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, shape = RoundedCornerShape(14.dp), color = settingsTint, border = BorderStroke(1.dp, settingsBorder)) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.Info, contentDescription = null, tint = if (prominent) AppPalette.Warning else settingsGreen, modifier = Modifier.size(18.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = settingsInk, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
internal fun SettingsPrimaryButton(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = settingsGreen)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(9.dp))
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun SettingsSecondaryButton(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, if (enabled) settingsBorder else settingsBorder.copy(alpha = .5f)), colors = ButtonDefaults.outlinedButtonColors(contentColor = settingsGreen)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(9.dp))
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun SettingsDangerButton(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, AppPalette.Danger.copy(alpha = 0.55f)), colors = ButtonDefaults.outlinedButtonColors(contentColor = settingsError)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(9.dp))
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}
