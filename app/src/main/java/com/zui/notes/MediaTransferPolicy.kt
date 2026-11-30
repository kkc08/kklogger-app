package com.zui.notes

import java.util.UUID

internal const val MEDIA_MAX_BYTES = 512L * 1024 * 1024
internal const val MEDIA_MAX_CHUNK = 512 * 1024

/** Data from the server is untrusted, including IDs subsequently used in file paths. */
internal data class MediaDescriptor(val id: String, val size: Long, val sha256: String, val mediaType: String) {
    init {
        require(try { UUID.fromString(id).toString() == id } catch (_: IllegalArgumentException) { false }) { "Invalid media ID" }
        require(size in 1..MEDIA_MAX_BYTES) { "Media exceeds the supported size" }
        require(sha256.matches(Regex("[0-9a-f]{64}"))) { "Invalid media digest" }
        require(mediaType == "image" || mediaType == "video") { "Invalid media type" }
    }
}

internal fun validMediaPosition(received: Long, size: Long, chunk: Int): Boolean =
    size in 1..MEDIA_MAX_BYTES && chunk in 1..MEDIA_MAX_CHUNK && received in 0..size &&
        (received == size || received % chunk == 0L)
