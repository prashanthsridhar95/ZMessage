package com.zyke.message.domain.diag

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLogTest {
    private class Recording : DevLogger {
        val lines = mutableListOf<String>()
        override fun d(tag: String, message: () -> String) { lines += "d/$tag/${message()}" }
        override fun e(tag: String, message: String, error: Throwable?) { lines += "e/$tag/$message/${error?.javaClass?.simpleName}" }
        override fun always(tag: String, message: String, error: Throwable?) { lines += "a/$tag/$message" }
    }

    @After fun reset() = AppLog.install(NoDevLogger)

    @Test fun writesNothingUntilALoggerIsInstalled() {
        var built = false
        AppLog.d("x") { built = true; "never" }
        AppLog.e("x", "failed", IllegalStateException())
        AppLog.always("x", "first run")
        assertFalse("the message is not even built", built)
    }

    @Test fun noDevLoggerNeverBuildsTheMessage() {
        var built = false
        NoDevLogger.d("x") { built = true; "never" }
        assertFalse(built)
    }

    @Test fun forwardsEveryKindOfLineToTheInstalledLogger() {
        val logger = Recording()
        AppLog.install(logger)
        AppLog.d("home") { "rebuilt in 3 ms" }
        AppLog.e("write", "could not write", IllegalStateException())
        AppLog.always("tour", "step failed")
        assertEquals(listOf("d/home/rebuilt in 3 ms", "e/write/could not write/IllegalStateException", "a/tour/step failed"), logger.lines)
    }

    @Test fun installingNoLoggerSilencesItAgain() {
        val logger = Recording()
        AppLog.install(logger)
        AppLog.install(NoDevLogger)
        AppLog.d("x") { "gone" }
        assertTrue(logger.lines.isEmpty())
    }

    @Test fun aStepMarkerGoesToTheInstalledLoggerAndIsIgnoredWithoutOne() {
        AppLog.mark("tour", "nothing installed yet")
        val marks = mutableListOf<String>()
        AppLog.install(object : DevLogger {
            override fun d(tag: String, message: () -> String) = Unit
            override fun e(tag: String, message: String, error: Throwable?) = Unit
            override fun always(tag: String, message: String, error: Throwable?) = Unit
            override fun mark(tag: String, step: String) { marks += "$tag/$step" }
        })
        AppLog.mark("tour", "scene closed")
        assertEquals(listOf("tour/scene closed"), marks)
        // A logger that has no crash record needs no change: the default marks nothing.
        AppLog.install(Recording())
        AppLog.mark("tour", "ignored")
    }
}
