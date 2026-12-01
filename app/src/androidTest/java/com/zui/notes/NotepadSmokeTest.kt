package com.zui.notes

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Executed twice with a force-stop in between on a disposable emulator. */
@RunWith(AndroidJUnit4::class)
class NotepadSmokeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val title = "Notepad smoke note"
    private val body = "Saved note body"
    private val calendarText = "Smoke calendar entry"

    private fun find(selector: BySelector, name: String): UiObject2 {
        val result = device.wait(Until.findObject(selector), 15_000)
        if (result == null) {
            val dump = java.io.File(instrumentation.targetContext.cacheDir, "notepad-ui.xml")
            try {
                device.dumpWindowHierarchy(dump)
                android.util.Log.e("NotepadSmoke", "UI when missing $name: ${dump.readText()}")
            } catch (e: Exception) { android.util.Log.e("NotepadSmoke", "UI dump failed", e) }
        }
        assertNotNull("Could not find $name", result)
        return result!!
    }

    private fun tapText(text: String) = find(By.text(text), text).click()
    private fun fields(): List<UiObject2> = device.findObjects(By.clazz("android.widget.EditText"))
        .sortedBy { it.visibleBounds.top }

    private fun openOffline() {
        val app = instrumentation.targetContext
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        find(By.text("Unlock Notepad"), "unlock screen")
        find(By.clazz("android.widget.EditText"), "PIN field").text = "8402"
        tapText("Unlock")
        find(By.text("Your notes,\nyour way."), "mode chooser")
        if (!device.hasObject(By.text("Continue offline"))) {
            val width = device.displayWidth; val height = device.displayHeight
            device.swipe(width / 2, height * 4 / 5, width / 2, height / 3, 25)
        }
        tapText("Continue offline")
        find(By.desc("New note"), "new note button")
    }

    @Test fun offlineNotesAndCalendarSurviveRestart() {
        val stage = InstrumentationRegistry.getArguments().getString("stage")
        assertTrue("Unknown test stage: $stage", stage == "create" || stage == "verify")
        openOffline()
        if (stage == "create") {
            find(By.desc("New note"), "new note button").click()
            find(By.text("New note"), "note editor")
            assertTrue("Note editor fields missing", fields().size >= 2)
            fields()[0].text = title
            fields()[1].text = body
            tapText("Save")
        }
        find(By.text(title), "saved note").click()
        find(By.text("Edit note"), "reopened note editor")
        assertTrue("Saved note body missing", fields().any { it.text == body })
        tapText("Cancel")

        tapText("Calendar")
        find(By.text("24-HOUR PLAN     ·     SAVED ON DEVICE"), "calendar")
        if (stage == "create") {
            tapText("00:00")
            find(By.text("Plan this hour"), "calendar editor")
            find(By.clazz("android.widget.EditText"), "calendar text").text = calendarText
            tapText("Save")
        }
        find(By.text(calendarText), "saved calendar entry")
        tapText("Study")
        find(By.text("STUDY RECORDER"), "study screen")
        tapText("Notes")
        find(By.text(title), "note after switching tabs")
    }
}
