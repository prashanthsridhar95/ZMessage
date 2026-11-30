package com.zyke.message.domain.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogSharingTest {
    @Test
    fun eachOutcomeHasItsLine() {
        assertNull(LogShareResult.SHARED.message)
        assertEquals("No logs yet", LogShareResult.NOTHING_YET.message)
        assertEquals("Could not share the logs", LogShareResult.FAILED.message)
    }

    @Test
    fun nothingInstalledMeansNothingToShare() {
        assertEquals(LogShareResult.NOTHING_YET, NoLogSharing.share())
        assertEquals(LogShareResult.NOTHING_YET, AppLogSharing.share())
    }

    @Test
    fun theHolderForwardsToWhatWasInstalled() {
        AppLogSharing.install(object : LogSharing { override fun share() = LogShareResult.SHARED })
        try {
            assertEquals(LogShareResult.SHARED, AppLogSharing.share())
        } finally {
            AppLogSharing.install(NoLogSharing)
        }
    }
}
