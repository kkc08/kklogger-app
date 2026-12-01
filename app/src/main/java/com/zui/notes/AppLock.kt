package com.zui.notes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.delay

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
    var launchFinished by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(1_450)
        launchFinished = true
    }
    NotepadTheme {
        AnimatedContent(
            targetState = launchFinished to lock.unlocked,
            transitionSpec = {
                (fadeIn(tween(430)) + scaleIn(initialScale = 0.97f, animationSpec = tween(430))) togetherWith fadeOut(tween(190))
            },
            label = "launch-to-app-gate",
        ) { (launched, unlocked) ->
            when {
                !launched -> AppLaunchScreen(onSkip = { launchFinished = true })
                unlocked -> ModeApp(openDb = openDb)
                else -> AppLockScreen(onUnlock = lock::unlock)
            }
        }
    }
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
    AppAtmosphere {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppBrandMark(diameter = 92.dp)
            Spacer(Modifier.height(20.dp))
            Text("NOTEPAD  /  PRIVATE SPACE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = AppPalette.Accent)
            Spacer(Modifier.height(8.dp))
            Text("Unlock Notepad", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = AppPalette.TextPrimary)
            Spacer(Modifier.height(8.dp))
            Text("Enter your four-digit app PIN to continue.", style = MaterialTheme.typography.bodyMedium, color = AppPalette.TextMuted)
            Spacer(Modifier.height(24.dp))
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = AppPalette.Surface, border = BorderStroke(1.dp, AppPalette.Border)) {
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
