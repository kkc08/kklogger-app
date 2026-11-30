package com.zui.notes

// A fixed PIN is only a convenience UI gate; it is recoverable from the APK.
internal fun isAppPinCorrect(value: String): Boolean = value == "8402"
