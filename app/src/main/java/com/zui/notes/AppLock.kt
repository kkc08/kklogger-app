package com.zui.notes

import androidx.compose.runtime.Composable

/** Launch the app straight into its offline Notepad; the PIN gate and first-run chooser are skipped. */
@Composable
internal fun AppLockGate(openDb: (String) -> NotesDb) {
    ModeApp(openDb = openDb)
}
