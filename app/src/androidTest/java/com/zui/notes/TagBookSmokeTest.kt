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

@RunWith(AndroidJUnit4::class)
class TagBookSmokeTest {
    @Test fun groupsAndOpensNotesByHierarchicalTags() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        fun find(selector: BySelector, name: String): UiObject2 {
            val value = device.wait(Until.findObject(selector), 15_000)
            assertNotNull("Missing $name", value)
            return value!!
        }
        fun tap(text: String) = find(By.text(text), text).click()
        val context = instrumentation.targetContext
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        find(By.text("Unlock Notepad"), "unlock screen")
        find(By.clazz("android.widget.EditText"), "PIN field").text = "8402"
        tap("Unlock")
        find(By.text("Your notes,\nyour way."), "mode chooser")
        if (!device.hasObject(By.text("Continue offline"))) {
            device.swipe(device.displayWidth / 2, device.displayHeight * 4 / 5, device.displayWidth / 2, device.displayHeight / 3, 25)
        }
        tap("Continue offline")
        find(By.desc("New note"), "new note button").click()
        find(By.text("New note"), "note editor")
        val fields = device.findObjects(By.clazz("android.widget.EditText")).sortedBy { it.visibleBounds.top }
        assertTrue("Expected title, body and tags fields", fields.size >= 3)
        fields[0].text = "Tag hierarchy test note"
        fields[1].text = "A note in three levels"
        fields[2].text = "Science / Cells / Membranes, Revision"
        tap("Save")
        tap("Book view")
        find(By.text("Notes by tag"), "tag library")
        tap("Science")
        tap("Cells")
        tap("Membranes")
        find(By.text("Tag hierarchy test note"), "note in nested tag")
        tap("All tags")
        tap("Revision")
        find(By.text("Tag hierarchy test note"), "note in second tag")
        tap("Manual books")
        find(By.text("Notes by book"), "existing manual books")
    }
}
