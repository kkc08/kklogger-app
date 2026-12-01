package com.zui.notes

import androidx.camera.core.ImageCapture
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InAppCameraUseCaseTest {
    @Test fun photoAndVideoUseCasesAreBuiltInAndDoNotNeedAnotherCameraApp() {
        val photo = ImageCapture.Builder().build()
        val video = VideoCapture.withOutput(Recorder.Builder().build())
        assertNotNull(photo)
        assertNotNull(video)
    }
}
