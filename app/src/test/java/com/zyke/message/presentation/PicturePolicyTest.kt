package com.zyke.message.presentation

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A picture the person picks is saved whatever happens to the screen that asked for it. */
class PicturePolicyTest {
    private val picker = File("src/main/java/com/zyke/message/presentation/common/PicturePicker.kt").readText()
    private val store = File("src/main/java/com/zyke/message/data/images/ImageStore.kt").readText()

    @Test
    fun thePickerSavesThroughTheStoreNotOnTheScreensOwnScope() {
        assertFalse("a save on a screen's scope is dropped silently once the screen has left", "rememberCoroutineScope" in picker)
        assertTrue("saveChosenDetached(key, uri.toString())" in picker)
        assertTrue("saveChosenBitmapDetached(key, bitmap)" in picker)
    }

    @Test
    fun theStoresSaveScopeOutlivesScreens() {
        assertTrue("SupervisorJob()" in store && "saveScope" in store)
    }

    @Test
    fun aSavedPictureIsInMemoryBeforeScreensAreTold() {
        val keep = store.substringAfter("private fun keep(").substringBefore("/** Gives [toKey]")
        assertTrue(keep.indexOf("cache.put(CHOSEN + key, bitmap)") in 0 until keep.indexOf("updateKeys(_keys.value + key)"))
    }

    @Test
    fun aChosenPicturesTimeIsKeptSoAGroupShowsTheNewestAndItIsStampedBeforeItsKeyIsPublished() {
        assertTrue("override val chosenAt" in store)
        val keep = store.substringAfter("private fun keep(").substringBefore("/** Gives [toKey]")
        assertTrue(keep.indexOf("stamp(key)") in 0 until keep.indexOf("updateKeys(_keys.value + key)"))
        assertTrue("a removed picture's time goes with it", store.substringAfter("fun removeChosen(").substringBefore("/** The picture if it is already").contains("unstamp(key)"))
        assertFalse("a group's picture is never made by copying bytes in the picker", "copyChosen" in picker)
    }
}
