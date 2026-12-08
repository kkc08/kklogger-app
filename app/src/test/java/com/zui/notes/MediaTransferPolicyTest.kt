package com.zui.notes

import org.junit.Assert.*
import org.junit.Test

class MediaTransferPolicyTest {
    private val id = "12345678-1234-4234-8234-123456789abc"
    private val hash = "a".repeat(64)

    @Test fun acceptsValidDescriptors() {
        assertEquals("image", MediaDescriptor(id, 1, hash, "image").mediaType)
        assertEquals(MEDIA_MAX_BYTES, MediaDescriptor(id, MEDIA_MAX_BYTES, hash, "video").size)
    }

    @Test fun rejectsUnsafeOrMalformedDescriptors() {
        fun invalid(id: String = this.id, size: Long = 1, digest: String = hash, type: String = "image") {
            assertThrows(IllegalArgumentException::class.java) { MediaDescriptor(id, size, digest, type) }
        }
        invalid(id = "../../escape")
        invalid(id = "1-1-1-1-1")
        invalid(size = 0)
        invalid(size = MEDIA_MAX_BYTES + 1)
        invalid(digest = "A".repeat(64))
        invalid(digest = "a".repeat(63))
        invalid(type = "text")
    }

    @Test fun validatesResumeOffsets() {
        assertTrue(validMediaPosition(0, 600000, MEDIA_MAX_CHUNK))
        assertTrue(validMediaPosition(MEDIA_MAX_CHUNK.toLong(), 600000, MEDIA_MAX_CHUNK))
        assertTrue(validMediaPosition(600000, 600000, MEDIA_MAX_CHUNK))
        assertFalse(validMediaPosition(1, 600000, MEDIA_MAX_CHUNK))
        assertFalse(validMediaPosition(-1, 600000, MEDIA_MAX_CHUNK))
        assertFalse(validMediaPosition(600001, 600000, MEDIA_MAX_CHUNK))
        assertFalse(validMediaPosition(0, 600000, 0))
        assertFalse(validMediaPosition(0, 600000, MEDIA_MAX_CHUNK + 1))
    }
}
