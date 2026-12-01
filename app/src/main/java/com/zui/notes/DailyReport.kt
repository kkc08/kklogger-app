package com.zui.notes

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.time.Instant
import java.time.LocalDate

private const val REPORT_ACTION = "com.zui.notes.DAILY_REPORT"
private const val REPORT_TAG = "notepad-phone-reports"
private val BOT_TOKEN_PATTERN = Regex("^[0-9]{5,20}:[A-Za-z0-9_-]{20,200}$")
private val CHAT_PATTERN = Regex("^-?[0-9]{1,25}$")

internal data class PhoneBot(val id: String, val name: String, val token: String, val chats: List<String>)

/** Upload a user-selected, locally stored study video directly from this phone to the chosen bot chat. */
internal suspend fun sendTelegramVideo(context: Context, bot: PhoneBot, chatId: String, videoUri: Uri) = withContext(Dispatchers.IO) {
    require(BOT_TOKEN_PATTERN.matches(bot.token)) { "This bot has no valid phone token configured." }
    require(chatId in bot.chats && CHAT_PATTERN.matches(chatId)) { "Choose one of this bot's configured chats." }
    val temp = File.createTempFile("telegram-video-", ".mp4", context.cacheDir)
    try {
        val input = context.contentResolver.openInputStream(videoUri) ?: error("Video is unavailable on this phone.")
        input.use { source -> FileOutputStream(temp).use { output ->
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = source.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                total += count
                require(total <= TELEGRAM_VIDEO_MAX_BYTES) { "Telegram video uploads are limited to 50 MiB." }
                output.write(buffer, 0, count)
            }
            output.fd.sync()
        } }
        require(validTelegramVideoSize(temp.length())) { "Telegram video uploads are limited to 50 MiB and cannot be empty." }
        val boundary = "Notepad-${UUID.randomUUID()}"
        val chatPart = "--$boundary\r\nContent-Disposition: form-data; name=\"chat_id\"\r\n\r\n$chatId\r\n".toByteArray(Charsets.UTF_8)
        val videoHeader = "--$boundary\r\nContent-Disposition: form-data; name=\"video\"; filename=\"study-video.mp4\"\r\nContent-Type: video/mp4\r\n\r\n".toByteArray(Charsets.UTF_8)
        val footer = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val conn = (URL("https://api.telegram.org/bot${bot.token}/sendVideo").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            connectTimeout = 15000
            readTimeout = 120000
            doOutput = true
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("Accept", "application/json")
            setFixedLengthStreamingMode(chatPart.size.toLong() + videoHeader.size + temp.length() + footer.size)
        }
        try {
            conn.outputStream.use { output ->
                output.write(chatPart)
                output.write(videoHeader)
                FileInputStream(temp).use { source ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = source.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                }
                output.write(footer)
            }
            val status = conn.responseCode
            val response = (if (status in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val text = StringBuilder()
                val buffer = CharArray(4096)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    check(text.length + count <= 64 * 1024) { "Telegram returned an oversized response." }
                    text.append(buffer, 0, count)
                }
                text.toString()
            }.orEmpty()
            val json = try { JSONObject(response) } catch (_: Exception) { JSONObject() }
            check(status in 200..299 && json.optBoolean("ok")) { "Telegram did not accept this video (HTTP $status)." }
        } finally { conn.disconnect() }
    } catch (e: CancellationException) { throw e }
    catch (e: IllegalArgumentException) { throw e }
    catch (_: Exception) { throw IllegalStateException("Could not send the video. Check the phone connection, bot token, and Telegram chat, then retry.") }
    finally { temp.delete() }
}

/** Bot secrets and delivery receipts are encrypted using a Keystore-backed key. */
internal class PhoneReportStore(context: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        context.applicationContext, "phone_reports", MasterKey.Builder(context.applicationContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
    private fun botKey(account: String, bot: String) = "bot:$account:$bot"
    fun activeAccount(): String? = prefs.getString("active_account", null)
    fun isActive(account: String): Boolean = activeAccount() == account
    fun enable(account: String) { check(prefs.edit().putString("active_account", account).commit()) { "Could not enable reports on this phone." } }
    fun disable() { check(prefs.edit().remove("active_account").commit()) { "Could not disable phone reports." } }
    fun status(): String = prefs.getString("last_status", "No report has been sent yet.") ?: ""
    fun status(value: String) { prefs.edit().putString("last_status", value).apply() }
    fun saveBot(account: String, id: String, name: String, token: String, chats: List<String>) {
        require(BOT_TOKEN_PATTERN.matches(token)) { "Invalid Telegram bot token." }
        require(chats.isNotEmpty() && chats.all { CHAT_PATTERN.matches(it) }) { "Invalid chat ID." }
        val obj = JSONObject().put("id", id).put("name", name).put("token", token).put("chats", JSONArray(chats))
        check(prefs.edit().putString(botKey(account, id), obj.toString()).commit()) { "Could not save this bot on the phone." }
    }
    fun removeBot(account: String, id: String) { prefs.edit().remove(botKey(account, id)).apply() }
    fun bots(account: String): List<PhoneBot> = prefs.all.entries.filter { it.key.startsWith("bot:$account:") }.mapNotNull {
        try {
            val obj = JSONObject(it.value as String); val chats = obj.getJSONArray("chats")
            val item = PhoneBot(obj.getString("id"), obj.getString("name"), obj.getString("token"), (0 until chats.length()).map { i -> chats.getString(i) })
            item.takeIf { BOT_TOKEN_PATTERN.matches(it.token) && it.chats.isNotEmpty() && it.chats.all(CHAT_PATTERN::matches) }
        } catch (_: Exception) { null }
    }
    fun updateChats(account: String, bots: List<JSONObject>) {
        val existing = bots(account).associateBy { it.id }
        val ids = bots.map { it.getString("id") }.toSet()
        existing.values.filter { it.id !in ids }.forEach { removeBot(account, it.id) }
        bots.forEach { obj ->
            existing[obj.getString("id")]?.let { previous ->
                val chats = obj.getJSONArray("chats")
                saveBot(account, previous.id, obj.getString("name"), previous.token, (0 until chats.length()).map { chats.getString(it) })
            }
        }
    }
    private fun receiptKey(account: String, date: String, bot: String, chat: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$account|$date|$bot|$chat".toByteArray())
        return "sent:$date:" + digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
    fun wasSent(account: String, date: String, bot: String, chat: String) = prefs.getBoolean(receiptKey(account, date, bot, chat), false)
    fun markSent(account: String, date: String, bot: String, chat: String) {
        val cutoff = LocalDate.now(reportZone).minusDays(90).toString()
        val edit = prefs.edit().putBoolean(receiptKey(account, date, bot, chat), true)
        prefs.all.keys.filter { it.startsWith("sent:") && it.length >= 15 && it.substring(5, 15) < cutoff }.forEach { edit.remove(it) }
        check(edit.commit()) { "Could not save delivery receipt." }
    }
}

internal object PhoneReportScheduler {
    private fun alarmIntent(context: Context, account: String, day: String): PendingIntent {
        val intent = Intent(context, DailyReportReceiver::class.java).setAction(REPORT_ACTION).putExtra("account", account).putExtra("day", day)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    fun exactAllowed(context: Context): Boolean = Build.VERSION.SDK_INT < 31 || (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
    fun schedule(context: Context) {
        val account = PhoneReportStore(context).activeAccount() ?: return
        val (instant, day) = nextReport(Instant.now())
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = alarmIntent(context, account, day)
        if (exactAllowed(context)) {
            try { alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, instant.toEpochMilli(), intent); return }
            catch (_: SecurityException) { /* Permission was revoked between check and scheduling. */ }
        }
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, instant.toEpochMilli(), intent)
    }
    fun disable(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.cancel(alarmIntent(context, "", ""))
        WorkManager.getInstance(context).cancelAllWorkByTag(REPORT_TAG)
        // A fresh offline installation should not need Android Keystore access.
        val file = java.io.File(context.applicationInfo.dataDir, "shared_prefs/phone_reports.xml")
        if (file.exists()) PhoneReportStore(context).disable()
    }
    fun enqueue(context: Context, account: String, day: String) {
        val request = OneTimeWorkRequestBuilder<DailyReportWorker>()
            .setInputData(workDataOf("account" to account, "day" to day))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag(REPORT_TAG).build()
        WorkManager.getInstance(context).enqueueUniqueWork("notepad-report-$account-$day", ExistingWorkPolicy.KEEP, request)
    }
}

class DailyReportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            val store = PhoneReportStore(context)
            if (intent.action == REPORT_ACTION) {
                val account = intent.getStringExtra("account") ?: return
                val day = intent.getStringExtra("day") ?: return
                if (store.isActive(account)) PhoneReportScheduler.enqueue(context, account, day)
            }
            // AlarmManager alarms disappear on reboot and must be recreated.
            if (store.activeAccount() != null) PhoneReportScheduler.schedule(context)
        } catch (_: Exception) { /* Do not log credentials; user can reopen app to re-enable. */ }
    }
}

class DailyReportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val account = inputData.getString("account") ?: return@withContext Result.failure()
        val day = inputData.getString("day") ?: return@withContext Result.failure()
        try {
            require(java.util.UUID.fromString(account).toString() == account)
            LocalDate.parse(day)
            val store = PhoneReportStore(applicationContext)
            if (!store.isActive(account)) return@withContext Result.success()
            val bots = store.bots(account)
            if (bots.isEmpty()) { store.status("No local bot tokens configured; no report was sent."); return@withContext Result.success() }
            val db = openNotesDb(applicationContext, "notepad-online-$account.db")
            val entries = try { db.calendar().all().filter { it.date == day }.sortedBy { it.hour } } finally { db.close() }
            var message = "Calendar update for $day\n" + if (entries.isEmpty()) "No entries." else entries.joinToString("\n") { "%02d:00 %s".format(java.util.Locale.ROOT, it.hour, it.text) }
            if (message.length > 3800) message = message.take(3770) + "\n… (truncated)"
            var failures = 0
            for (bot in bots) for (chat in bot.chats) {
                ensureActive()
                if (isStopped || !store.isActive(account)) return@withContext Result.success()
                if (store.wasSent(account, day, bot.id, chat)) continue
                if (sendTelegram(bot.token, chat, message)) store.markSent(account, day, bot.id, chat) else failures++
            }
            if (failures > 0) { store.status("Report for $day: $failures delivery attempt(s) failed; retry scheduled."); Result.retry() }
            else { store.status("Report for $day sent to this phone's configured destinations."); Result.success() }
        } catch (_: kotlinx.coroutines.CancellationException) { throw kotlinx.coroutines.CancellationException() }
        catch (_: Exception) { try { PhoneReportStore(applicationContext).status("Could not send report; retry scheduled.") } catch (_: Exception) {}; Result.retry() }
    }

    private fun sendTelegram(token: String, chat: String, text: String): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("https://api.telegram.org/bot$token/sendMessage").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; instanceFollowRedirects = false; connectTimeout = 12000; readTimeout = 30000; doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(JSONObject().put("chat_id", chat).put("text", text).toString().toByteArray(Charsets.UTF_8)) }
            conn.responseCode == 200 && conn.inputStream.bufferedReader().use { JSONObject(it.readText()).optBoolean("ok") }
        } catch (_: Exception) { false } finally { conn?.disconnect() }
    }
}
