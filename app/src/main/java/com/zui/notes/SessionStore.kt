package com.zui.notes

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Only the short-lived bearer session is saved, never the user's password. */
internal class SessionStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = EncryptedSharedPreferences.create(
        app, "online_session", MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    fun read(): OnlineSession? {
        val text = prefs.getString("current", null) ?: return null
        val obj = JSONObject(text)
        val id = obj.getString("id")
        require(UUID.fromString(id).toString() == id) { "Invalid saved account" }
        val token = obj.getString("token")
        require(token.matches(Regex("[A-Za-z0-9_-]{32,256}"))) { "Invalid saved session" }
        val name = obj.getString("username")
        require(name.matches(Regex("[A-Za-z0-9_.-]{3,64}"))) { "Invalid saved account" }
        return OnlineSession(token, id, name, obj.getBoolean("is_admin"))
    }

    fun save(session: OnlineSession) {
        require(UUID.fromString(session.id).toString() == session.id)
        require(session.token.matches(Regex("[A-Za-z0-9_-]{32,256}")))
        require(session.username.matches(Regex("[A-Za-z0-9_.-]{3,64}")))
        val value = JSONObject().put("token", session.token).put("id", session.id)
            .put("username", session.username).put("is_admin", session.isAdmin).toString()
        check(prefs.edit().putString("current", value).commit()) { "Could not save the encrypted session" }
    }

    fun clear() { check(prefs.edit().remove("current").commit()) { "Could not remove the encrypted session" } }

    companion object {
        // Avoid creating a Keystore key or an encrypted store for a new offline-only user.
        fun exists(context: Context): Boolean = File(context.applicationInfo.dataDir, "shared_prefs/online_session.xml").exists()
    }
}
