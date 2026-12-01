package com.zyke.message

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The black box is always on, so it must stay free of anything a person typed or received: an exception's own message
 * (which can quote text) is never written, and it must be started before everything else.
 */
class BlackBoxPolicyTest {
    private val blackBox = Sources.declaring("object BlackBox").text

    @Test
    fun exceptionMessagesAreNeverWritten() {
        // The message is read in exactly one place, which can only produce a fixed phrase (see safeNote).
        assertFalse(Regex("""\.localizedMessage|stackTraceToString""").containsMatchIn(blackBox))
        assertTrue(Regex("""\.message\b(?!\.)""").findAll(blackBox).count() <= 2)
        assertTrue("fun safeNote" in blackBox)
        assertFalse(Regex("""append\([^)]*\.message""").containsMatchIn(blackBox))
        assertTrue(".stackTrace.take(" in blackBox)
    }

    @Test
    fun writingNeverThrowsAndStaysSmall() {
        assertTrue("MAX_BYTES = 256L * 1024L" in blackBox)
        assertTrue("runCatching" in blackBox)
    }

    @Test
    fun theApplicationInstallsItFirst() {
        val app = Sources.declaring("class ZykeMessagesApplication").text
        val onCreate = app.substringAfter("override fun onCreate()")
        assertTrue(onCreate.indexOf("BlackBox.install(this)") in 0 until onCreate.indexOf("DevLog.init"))
        assertTrue(onCreate.indexOf("DevLog.init") < onCreate.indexOf("container"))
    }

    @Test
    fun theShareHelperDoesNotNeedTheApp() {
        val share = Sources.declaring("object LogShare").text
        assertFalse("AppContainer" in share || "SharedPreferences" in share || "androidx.compose" in share)
    }
}
