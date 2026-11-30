package com.zyke.message.domain

import com.zyke.message.domain.mms.NoMmsPictureSource
import com.zyke.message.domain.repository.NoSenderPictures
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureStoresTest {
    @Test fun withNoPictureStoreNothingIsChosenInMemoryOrLoaded() = runBlocking {
        val none = NoSenderPictures<String>()
        assertTrue(none.keysWithImage.value.isEmpty())
        assertTrue(none.hiddenLogos.value.isEmpty())
        assertNull(none.peekChosen("a"))
        assertNull(none.peekLogo("Swiggy"))
        assertNull(none.loadChosen("a"))
        assertNull(none.loadLogoDomain("swiggy.com"))
        assertNull(none.fetchPicked("https://example.com/a.png"))
        assertFalse(none.showsLogo("Swiggy", null))
    }

    @Test fun aPictureThatCannotBeKeptSaysSo() {
        var answer: Boolean? = null
        NoSenderPictures<String>().saveChosenDetached("a", "content://x") { answer = it }
        assertEquals(false, answer)
        answer = null
        NoSenderPictures<String>().saveChosenBitmapDetached("a", "picture") { answer = it }
        assertEquals(false, answer)
    }

    @Test fun withNoMmsReaderThereAreNoPicturesAndNoStructure() = runBlocking {
        assertTrue(NoMmsPictureSource.pictures(1L).isEmpty())
        assertNull(NoMmsPictureSource.structureDump(1L))
    }
}
