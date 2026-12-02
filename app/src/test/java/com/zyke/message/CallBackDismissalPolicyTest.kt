package com.zyke.message

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dismissed Call back cards stay dismissed, and the file that remembers them is private, never backed up, wiped and documented. */
class CallBackDismissalPolicyTest {
    private val store = Sources.declaring("class CallBackDismissalStore").text

    @Test
    fun theStoreIsItsOwnPrivateFileAndNeverLogsOrReadsAnythingElse() {
        assertTrue("MODE_PRIVATE" in store && "const val FILE = \"zyke_phone_dismissed\"" in store)
        assertFalse("never logged", Regex("""AppLog|Log\.|println""").containsMatchIn(store))
        assertTrue("read and written without throwing", "runCatching" in store)
        assertTrue("pruned on every read and write", store.contains("pruned(clock())"))
    }

    @Test
    fun theFileNeverTravelsAndIsWipedWithTheRest() {
        assertTrue("excluded from the app's own backup", "\"zyke_phone_dismissed\"" in Sources.declaring("object PrefsBackup").text)
        val wipe = Sources.declaring("object DataWipe").text
        assertTrue("Delete all my data removes every preference file", "deleteSharedPreferences" in wipe && "shared_prefs" in wipe)
    }

    @Test
    fun aPersonSeesDismissedWithUndoAndTheNumberKeyDecidesTheRule() {
        val activity = Sources.declaring("class PhoneActivity").text
        assertTrue("\"Dismissed\"" in activity && "UndoDismissCallBack" in activity)
        val rule = Sources.declaring("class DismissedCallBacks").text
        assertTrue("SuiteLinks.numberKey" in rule && "MAX_AGE_MILLIS" in rule)
        assertTrue("PRIVACY lists the file", "zyke_phone_dismissed" in Sources.text("docs/PRIVACY.md"))
    }
}
