package com.zui.notes

import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudyVideoCaptureIntentTest {
    @Test fun cameraGetsOutputUriAndExplicitReadWriteGrants() {
        val output = Uri.parse("content://com.zui.notes.fileprovider/recordings/study-test.mp4")
        val intent = buildStudyVideoCaptureIntent(output)

        assertEquals(MediaStore.ACTION_VIDEO_CAPTURE, intent.action)
        @Suppress("DEPRECATION")
        assertEquals(output, intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT))
        assertEquals(1, intent.getIntExtra(MediaStore.EXTRA_VIDEO_QUALITY, -1))
        assertNotNull(intent.clipData)
        assertEquals(output, intent.clipData!!.getItemAt(0).uri)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertTrue(intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
    }
}
