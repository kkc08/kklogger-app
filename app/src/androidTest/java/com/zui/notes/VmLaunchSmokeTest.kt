package com.zui.notes

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.nextvm.app.NextVmApplication
import com.nextvm.core.model.EngineStatus
import com.nextvm.core.model.VmResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** End-to-end check: install a real APK and observe its Activity in a stub process. */
@RunWith(AndroidJUnit4::class)
class VmLaunchSmokeTest {
    @Test fun installsAndDisplaysGuestActivity() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as NextVmApplication
        // A visible host activity avoids Android's background-activity launch restrictions.
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Thread.sleep(2_000)
        val engine = app.engineProvider.get()
        val deadline = System.currentTimeMillis() + 60_000
        while (engine.status.value != EngineStatus.READY && System.currentTimeMillis() < deadline) {
            if (engine.status.value == EngineStatus.ERROR) break
            Thread.sleep(100)
        }
        assertEquals("VM initialization failed or timed out", EngineStatus.READY, engine.status.value)
        val apk = File(app.cacheDir, "vm-smoke-guest.apk")
        instrumentation.context.assets.open("vm-smoke-guest.apk").use { input ->
            apk.outputStream().use { output -> input.copyTo(output) }
        }
        val cloneInstalled = InstrumentationRegistry.getArguments().getString("cloneInstalled") == "true"
        val install = if (cloneInstalled) {
            @Suppress("DEPRECATION")
            val installed = app.packageManager.getInstalledApplications(0)
                .first { it.packageName == "com.zui.vmguest" }
            val paths = installed.splitSourceDirs?.toList() ?: emptyList()
            val names = installed.splitNames?.toList() ?: emptyList()
            if (InstrumentationRegistry.getArguments().getString("requireSplit") == "true") {
                assertTrue("Fixture must be installed with a real language split: $names", names.any { it == "config.en" })
                assertEquals("Installed split paths and names must align", paths.size, names.size)
            }
            engine.installApp(installed.sourceDir, paths, names)
        } else {
            engine.installApp(apk.absolutePath)
        }
        assertTrue("Guest installation failed: $install", install is VmResult.Success<*>)
        val guest = (install as VmResult.Success<com.nextvm.core.model.VirtualApp>).data
        if (InstrumentationRegistry.getArguments().getString("requireSplit") == "true") {
            assertTrue("Clone did not retain the language split", guest.splitNames.contains("config.en"))
            assertEquals(guest.splitNames.size, guest.splitApkPaths.size)
            assertTrue("Clone must use copied split APKs", guest.splitApkPaths.all { File(it).isFile && it.startsWith(app.filesDir.absolutePath) })
            val result = instrumentation.uiAutomation.executeShellCommand("pm uninstall com.zui.vmguest").use { descriptor ->
                android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().use { it.readText() }
            }
            assertTrue("Could not remove original fixture before launching clone: $result", result.contains("Success"))
        }
        val instance = guest.instanceId
        try {
            var launch: VmResult<Unit>? = null
            instrumentation.runOnMainSync { launch = engine.launchApp(instance) }
            assertTrue("Guest launch request failed: $launch", launch is VmResult.Success<*>)
            val device = UiDevice.getInstance(instrumentation)
            assertTrue("Guest activity did not appear", device.wait(
                Until.hasObject(By.text("VM guest launched successfully")), 30_000
            ))
        } finally {
            engine.uninstallApp(instance)
            apk.delete()
        }
    }
}
