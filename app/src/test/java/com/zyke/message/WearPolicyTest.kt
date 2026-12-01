package com.zyke.message

import com.zyke.message.testsupport.Sources
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The watch support must not widen the privacy promise: the phone app's normal build knows nothing of Google Play
 * services, and the watch app asks for no permission at all and has no network code.
 */
class WearPolicyTest {
    @Test
    fun theNormalPhoneBuildHasNoWearableCode() {
        val offenders = Sources.allMain().files.filter { "com.google.android.gms.wearable" in it.text }.map { it.name }
        assertEquals(emptyList<String>(), offenders)
        // The Data Layer link exists only in the optional source set, compiled with -PwithWear=true.
        assertTrue(File(Sources.appRoot(), "src/wearOn").walkTopDown().any { it.name == "DataLayerWatchLink.kt" })
    }

    @Test
    fun theSnapshotSentToTheWatchIsBuiltInTheDomain_andNeverFromMessageText() {
        val sync = Sources.main("wear").text
        assertFalse("body" in sync)
        assertFalse("sender" in sync.lowercase())
    }

    @Test
    fun theWatchAppAsksForNoPermission_hasNoNetworkCode_andExportsOnlyWhatTheSystemMustBind() {
        val text = File(Sources.repoRoot(), "wear/src/main/AndroidManifest.xml").readText()
        assertFalse("<uses-permission" in text)
        val network = Regex("HttpURLConnection|openConnection|java\\.net\\.URL|okhttp|HttpClient|Socket\\(")
        val offenders = File(Sources.repoRoot(), "wear/src").walkTopDown()
            .filter { it.isFile && it.extension == "kt" && network.containsMatchIn(it.readText()) }.map { it.name }.toList()
        assertEquals(emptyList<String>(), offenders)
        assertTrue("BIND_TILE_PROVIDER" in text && "BIND_COMPLICATION_PROVIDER" in text)
    }
}
