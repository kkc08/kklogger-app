package com.zui.notes

import android.content.Context
import android.net.Uri
import android.system.Os
import android.system.OsConstants
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

/** Experimental media transfer; device and power-interruption tests are still required. */
internal class MediaTransfer(context: Context, accountId: String, private val token: String) {
    private val app = context.applicationContext
    private val account = UUID.fromString(accountId).toString().also { require(it == accountId) }
    private val directory = File(app.filesDir, "account-media/$account")
    private val verified = mutableMapOf<String, MediaDescriptor>()

    private fun mediaFile(id: String): File = File(directory, id)
    private fun path(id: String): String = "/media/$id"

    private fun syncDirectory(dir: File) {
        val fd = Os.open(dir.absolutePath, OsConstants.O_RDONLY or OsConstants.O_DIRECTORY, 0)
        try { Os.fsync(fd) } finally { Os.close(fd) }
    }

    private fun ensureDirectory() {
        // Persist each new directory entry before it can be referenced by a Room transaction.
        val root = requireNotNull(directory.parentFile)
        for (dir in listOf(root, directory)) {
            check(dir.isDirectory || dir.mkdir() || dir.isDirectory) { "Cannot create private media folder" }
            syncDirectory(requireNotNull(dir.parentFile))
        }
    }

    /** Copy once into private storage so the upload is not affected by provider permissions or edits. */
    suspend fun snapshot(uri: Uri, mediaType: String): MediaDescriptor = withContext(Dispatchers.IO) {
        ensureDirectory()
        val id = UUID.randomUUID().toString()
        val temp = File.createTempFile("snapshot-", ".part", directory)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0L
            val input = app.contentResolver.openInputStream(uri) ?: error("Cannot open attachment")
            input.use { source -> FileOutputStream(temp).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    ensureActive()
                    val n = source.read(buffer)
                    if (n < 0) break
                    if (n == 0) continue
                    size += n
                    check(size <= MEDIA_MAX_BYTES) { "Attachment exceeds the supported size" }
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                }
                out.fd.sync()
            } }
            val descriptor = MediaDescriptor(id, size, digest.digest().hex(), mediaType)
            check(temp.renameTo(mediaFile(id))) { "Cannot save attachment snapshot" }
            syncDirectory(directory)
            descriptor
        } finally { temp.delete() }
    }

    /** A retry reuses the same ID and resumes at the server's acknowledged offset. */
    suspend fun upload(item: MediaDescriptor) = withContext(Dispatchers.IO) {
        val source = mediaFile(item.id)
        check(verifyFile(source, item)) { "Attachment snapshot is missing or changed" }
        val result = request("/media", "POST", token, JSONObject().put("id", item.id).put("size", item.size)
            .put("sha256", item.sha256).put("media_type", item.mediaType))
        val chunk = result.getInt("chunk_size")
        var offset = result.getLong("received")
        check(validMediaPosition(offset, item.size, chunk)) { "Invalid upload position" }
        if (!result.getBoolean("complete")) {
            FileInputStream(source).use { input ->
                input.channel.position(offset)
                while (offset < item.size) {
                    ensureActive()
                    val length = minOf(chunk.toLong(), item.size - offset).toInt()
                    val bytes = ByteArray(length)
                    var read = 0
                    while (read < length) {
                        val n = input.read(bytes, read, length - read)
                        check(n > 0) { "Attachment snapshot is incomplete" }
                        read += n
                    }
                    val response = binary("${path(item.id)}/chunks/$offset", "PUT", bytes)
                    val received = JSONObject(response.toString(Charsets.UTF_8)).getLong("received")
                    check(received == offset + length) { "Invalid upload acknowledgement" }
                    offset = received
                }
            }
            check(request("${path(item.id)}/complete", "POST", token).getBoolean("complete")) { "Media upload did not complete" }
        } else check(offset == item.size) { "Invalid completed upload" }
    }

    /** Download to a temporary private file and publish only after size and SHA-256 match. */
    suspend fun download(item: MediaDescriptor): Uri = withContext(Dispatchers.IO) {
        ensureDirectory()
        val destination = mediaFile(item.id)
        if (destination.exists()) {
            check(verifyFile(destination, item)) { "Local media failed integrity verification" }
            // It may have been renamed by a previous interrupted attempt.
            syncDirectory(directory)
            return@withContext mediaUri(destination)
        }
        val status = request(path(item.id), token = token)
        val remote = MediaDescriptor(status.getString("id"), status.getLong("size"), status.getString("sha256"), status.getString("media_type"))
        check(remote == item && status.getBoolean("complete") && status.getLong("received") == item.size) { "Server media does not match the record" }
        val chunk = status.getInt("chunk_size")
        check(validMediaPosition(0, item.size, chunk)) { "Invalid server media chunk size" }
        val temp = File.createTempFile("download-", ".part", directory)
        try {
            var offset = 0L
            val digest = MessageDigest.getInstance("SHA-256")
            FileOutputStream(temp).use { out ->
                while (offset < item.size) {
                    ensureActive()
                    val data = binary("${path(item.id)}/chunks/$offset", "GET")
                    val expected = minOf(chunk.toLong(), item.size - offset).toInt()
                    check(data.size == expected) { "Incomplete media download" }
                    digest.update(data)
                    out.write(data)
                    offset += data.size
                }
                out.fd.sync()
            }
            check(digest.digest().hex() == item.sha256) { "Media integrity check failed" }
            check(!destination.exists() && temp.renameTo(destination)) { "Cannot save restored media" }
            syncDirectory(directory)
            mediaUri(destination)
        } finally { temp.delete() }
    }

    suspend fun ensureLocal(item: MediaDescriptor) = withContext(Dispatchers.IO) {
        val file = mediaFile(item.id)
        if (!file.exists()) {
            verified.remove(item.id)
            download(item)
        }
        if (verified[item.id] != item) {
            check(verifyFile(file, item)) { "Local media is damaged; keep the file and contact the administrator" }
            verified[item.id] = item
        } else check(file.isFile && file.length() == item.size) { "Local media is damaged; keep the file and contact the administrator" }
    }

    fun uriFor(item: MediaDescriptor): Uri = mediaUri(mediaFile(item.id))

    private fun mediaUri(file: File): Uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)

    private suspend fun verifyFile(file: File, item: MediaDescriptor): Boolean {
        if (!file.isFile || file.length() != item.size) return false
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().hex() == item.sha256
    }

    private suspend fun binary(route: String, method: String, body: ByteArray? = null): ByteArray {
        val conn = (URL(BASE + route).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = 12000
            readTimeout = 30000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/octet-stream")
        }
        try {
            if (body != null) {
                require(body.size <= MEDIA_MAX_CHUNK)
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/octet-stream")
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            check(conn.responseCode in 200..299) { "Media transfer failed (HTTP ${conn.responseCode})" }
            return conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    check(out.size() + n <= MEDIA_MAX_CHUNK) { "Server media response too large" }
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
        } finally { conn.disconnect() }
    }
}

private fun ByteArray.hex(): String = joinToString("") { "%02x".format(java.util.Locale.ROOT, it.toInt() and 0xff) }
