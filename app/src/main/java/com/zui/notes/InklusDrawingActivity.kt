package com.zui.notes

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

/** Hosts the GPL-3.0-or-later Inklus editor for a single Notepad note. */
class InklusDrawingActivity : FlutterActivity() {
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                // Use Android's app-private directories directly for embedded storage.
                // This is the same backing location as path_provider_android, and avoids
                // relying on a separate plugin channel during cold FlutterEngine startup.
                "getApplicationSupportPath" -> result.success(filesDir.absolutePath)
                "getTemporaryPath" -> result.success(cacheDir.absolutePath)
                "close" -> {
                    result.success(null)
                    finish()
                }
                else -> result.notImplemented()
            }
        }
    }

    companion object {
        private const val CHANNEL = "com.zui.notes/inklus"

        fun createIntent(context: Context, noteId: String, legacySketch: String?): Intent {
            val route = Uri.Builder().path("/embedded")
                .appendQueryParameter("noteId", noteId)
                .apply {
                    if (!legacySketch.isNullOrBlank()) {
                        val encoded = Base64.encodeToString(
                            legacySketch.toByteArray(Charsets.UTF_8),
                            Base64.URL_SAFE or Base64.NO_WRAP,
                        )
                        appendQueryParameter("legacySketch", encoded)
                    }
                }
                .build().toString()
            return FlutterActivity.withNewEngine()
                .initialRoute(route)
                .build(context)
                .setClass(context, InklusDrawingActivity::class.java)
        }
    }
}
