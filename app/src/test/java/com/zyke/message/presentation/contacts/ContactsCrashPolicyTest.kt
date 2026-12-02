package com.zyke.message.presentation.contacts

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Why the contact page crashed, and what keeps it from doing so again: a row that asks for intrinsic sizes over a text that measures itself
 * with constraints (a SubcomposeLayout, which cannot answer) took the app down on every contact with a number. These pins keep that class of
 * crash out of the Contacts app: no `!!`, no intrinsic sizes beside self-fitting text, keys that cannot repeat, flows that cannot throw
 * into the main thread, and one safe way to start another app.
 */
class ContactsCrashPolicyTest {
    private val contacts = Sources.presentation("contacts")
    private val data = Sources.data("contacts")

    @Test
    fun noDoubleBangInTheContactsApp() {
        val bang = Regex("""[\w)\]]!!""")
        (contacts.files + data.files).forEach { file ->
            assertFalse("${file.path} uses !!: use a safe call, a local or a default", bang.containsMatchIn(file.code))
        }
    }

    @Test
    fun noIntrinsicSizesBesideAFileThatFitsItsText() {
        // FitText (and anything built on BoxWithConstraints) is a SubcomposeLayout: asking it for intrinsic measurements throws.
        contacts.files.filter { "FitText(" in it.code || "BoxWithConstraints" in it.code }.forEach { file ->
            assertFalse("${file.path}: no IntrinsicSize next to FitText or BoxWithConstraints", "IntrinsicSize" in file.code)
        }
        assertFalse("the detail row measures without intrinsics", "IntrinsicSize" in Sources.body("fun DetailRow"))
    }

    @Test
    fun lazyKeysAreIdsOrPrefixedNeverPositionsOrRepeatableText() {
        val keys = Regex("""key = \{([^}]*)\}""").findAll(contacts.code).map { it.groupValues[1].trim() }.toList()
        assertTrue(keys.isNotEmpty())
        keys.forEach { key ->
            assertFalse("a lazy key is an id, never the position: '$key'", "index" in key.lowercase() && "_, " !in key)
            assertFalse("a lazy key is never a name: '$key'", "displayName" in key || ".name" in key || "number" in key)
        }
        assertFalse("the detail page has no lazy list: its rows repeat freely", "LazyColumn" in Sources.body("fun ContactDetailScreen"))
    }

    @Test
    fun everyFlowTheViewModelsCollectIsGuarded() {
        contacts.files.filter { it.name.endsWith("ViewModel.kt") }.forEach { file ->
            val collected = Regex("""\.launchIn\(""").findAll(file.code).count()
            val guarded = Regex("""\.guarded\(\)|guardedFlow \{""").findAll(file.code).count()
            assertTrue("${file.path}: $collected flows collected, $guarded guarded", guarded >= collected)
            assertFalse("${file.path}: launch through launchSafely", "viewModelScope.launch" in file.code)
        }
        assertTrue("guarded rethrows cancellation", "is CancellationException" in contacts.declaring("fun guarded").text)
        assertTrue("attempt rethrows cancellation", "is CancellationException" in contacts.declaring("fun attempt").text)
    }

    @Test
    fun otherAppsAreStartedOnlyThroughTheQuietLauncher() {
        val starts = contacts.files.filter { Regex("""\.startActivity\(""").containsMatchIn(it.code) }
        assertEquals(1, starts.size)
        val quiet = starts.single().body("fun startQuietly")
        assertTrue("ActivityNotFoundException" in quiet && "SecurityException" in quiet && "RuntimeException" in quiet)
        assertTrue("the clipboard is guarded too", "RuntimeException" in Sources.body("fun copyToClipboard"))
    }

    @Test
    fun providerReadsNeverThrow() {
        assertTrue("every provider query goes through rows(), which maps failures to empty", "catch (_: RuntimeException)" in data.declaring("fun rows").text)
        assertFalse("no column lookups that can throw", "getColumnIndexOrThrow" in data.code)
        assertFalse("no raw queries outside rows()", Regex("""resolver\.query\(""").findAll(data.code).count() > 0)
    }

    @Test
    fun photosAreDecodedDefensively() {
        val photos = Sources.declaring("fun rememberSuitePhoto")
        val body = photos.text
        assertTrue("OutOfMemoryError" in body && "RuntimeException" in body)
    }
}
