package com.zui.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

internal class AppLockViewModel : ViewModel() {
    var unlocked by mutableStateOf(false)
        private set

    fun unlock(pin: String): Boolean {
        if (!isAppPinCorrect(pin)) return false
        unlocked = true
        return true
    }
}

@Composable
internal fun AppLockGate(openDb: (String) -> NotesDb, lock: AppLockViewModel = viewModel()) {
    if (lock.unlocked) ModeApp(openDb = openDb)
    else AppLockScreen(onUnlock = lock::unlock)
}

@Composable
private fun AppLockScreen(onUnlock: (String) -> Boolean) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    fun submit() {
        if (pin.length != 4) return
        if (onUnlock(pin)) keyboard?.hide() else error = true
        pin = ""
    }
    MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF286A54), surface = Color.White)) {
        Column(
            Modifier.fillMaxSize().background(Color(0xFFF7F8F5)).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(shape = RoundedCornerShape(22.dp), color = Color(0xFFEAF4ED), border = BorderStroke(1.dp, Color(0xFFD6E5DB))) {
                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.padding(18.dp).size(28.dp), tint = Color(0xFF286A54))
            }
            Spacer(Modifier.height(20.dp))
            Text("NOTEPAD  /  PRIVATE SPACE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF286A54))
            Spacer(Modifier.height(8.dp))
            Text("Unlock Notepad", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color(0xFF19332B))
            Spacer(Modifier.height(8.dp))
            Text("Enter your four-digit app PIN to continue.", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5E7069))
            Spacer(Modifier.height(24.dp))
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = Color.White, border = BorderStroke(1.dp, Color(0xFFD7E5DC))) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { candidate -> if (candidate.length <= 4 && candidate.all { it in '0'..'9' }) { pin = candidate; error = false } },
                        label = { Text("App PIN") },
                        supportingText = if (error) ({ Text("Incorrect PIN. Try again.", modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }) else null,
                        isError = error, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                    )
                    SettingsPrimaryButton("Unlock", Icons.Default.LockOpen, enabled = pin.length == 4) { submit() }
                }
            }
        }
    }
}
