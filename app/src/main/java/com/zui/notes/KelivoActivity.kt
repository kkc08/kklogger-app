package com.zui.notes

import android.content.Context
import android.content.Intent
import android.util.Log
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.plugin.common.MethodChannel
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray

/** Hosts the AGPL-3.0 Kelivo client in its own Flutter route. */
class KelivoActivity : FlutterActivity() {
    private val nativePluginRegistrationStatuses = linkedMapOf<String, String>()

    override fun getDartEntrypointFunctionName(): String = "kelivoMain"

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        ensureFlutterPluginRegistered(
            flutterEngine,
            "path_provider_android",
            "io.flutter.plugins.pathprovider.PathProviderPlugin",
        )
        ensureFlutterPluginRegistered(
            flutterEngine,
            "shared_preferences_android",
            "io.flutter.plugins.sharedpreferences.SharedPreferencesPlugin",
        )
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "pathProviderRegistrationStatus" ->
                        result.success(nativePluginRegistrationStatuses.entries.joinToString("; ") {
                            "${it.key}=${it.value}"
                        })
                    "loadNotepadKeys" -> {
                        val accountId = intent.getStringExtra(EXTRA_ACCOUNT_ID)
                        val token = intent.getStringExtra(EXTRA_SESSION_TOKEN)
                        if (accountId.isNullOrBlank() || token.isNullOrBlank()) {
                            result.error("not_signed_in", "Sign in to Notepad to load saved API keys.", null)
                            return@setMethodCallHandler
                        }
                        lifecycleScope.launch {
                            try {
                                val store = PhoneAiKeys(applicationContext)
                                val snapshot = store.snapshot(accountId)
                                val response = request("/keys", token = token)
                                val keys = response.getJSONArray("keys")
                                val serverIds = (0 until keys.length())
                                    .map { keys.getJSONObject(it).getString("id") }
                                    .toSet()
                                store.reconcile(accountId, serverIds, snapshot)
                                val available = JSONArray()
                                for (index in 0 until keys.length()) {
                                    val metadata = keys.getJSONObject(index)
                                    val id = metadata.getString("id")
                                    val secret = store.get(accountId, id) ?: continue
                                    available.put(org.json.JSONObject()
                                        .put("id", id)
                                        .put("name", metadata.optString("name", "API key"))
                                        .put("provider", metadata.optString("provider"))
                                        .put("secret", secret))
                                }
                                result.success(available.toString())
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                result.error("keys_unavailable", "Could not load saved phone API keys.", null)
                            }
                        }
                    }
                    else -> result.notImplemented()
                }
            }
    }

    /** Ensure Pigeon handlers are attached to this exact engine's messenger. */
    private fun ensureFlutterPluginRegistered(
        engine: FlutterEngine,
        pluginName: String,
        implementationClass: String,
    ) {
        try {
            val pluginClass = Class.forName(implementationClass)
                .asSubclass(FlutterPlugin::class.java)
            val wasRegistered = engine.plugins.has(pluginClass)
            engine.plugins.remove(pluginClass)
            engine.plugins.add(pluginClass.getDeclaredConstructor().newInstance())
            val status =
                "reattached; previously_registered=$wasRegistered; currently_registered=${engine.plugins.has(pluginClass)}"
            nativePluginRegistrationStatuses[pluginName] = status
            Log.i(TAG, "$pluginName plugin $status")
        } catch (error: Exception) {
            val status =
                "failed:${error.javaClass.simpleName}:${error.message.orEmpty().take(120)}"
            nativePluginRegistrationStatuses[pluginName] = status
            Log.e(TAG, "Could not register $pluginName", error)
        }
    }

    companion object {
        private const val TAG = "KelivoActivity"
        private const val CHANNEL = "com.zui.notes/kelivo"
        private const val EXTRA_ACCOUNT_ID = "kelivo.account_id"
        private const val EXTRA_SESSION_TOKEN = "kelivo.session_token"

        fun createIntent(context: Context, session: OnlineSession): Intent =
            FlutterActivity.withNewEngine()
                .build(context)
                .setClass(context, KelivoActivity::class.java)
                .putExtra(EXTRA_ACCOUNT_ID, session.id)
                .putExtra(EXTRA_SESSION_TOKEN, session.token)
    }
}
