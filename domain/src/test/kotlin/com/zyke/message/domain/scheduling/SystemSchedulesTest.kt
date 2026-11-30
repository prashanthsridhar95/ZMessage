package com.zyke.message.domain.scheduling

import com.zyke.message.domain.markets.WatchSettings
import com.zyke.message.domain.usecase.LoadProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemSchedulesTest {
    private val reading = LoadProgress(monthsLoaded = 1, monthsTotal = 12, messagesTotal = 500, isDone = false)

    @Test
    fun theFirstFullReadAlwaysGetsAService() {
        assertTrue(BackgroundReading.needsService(reading.copy(isFirstSync = true)))
    }

    @Test
    fun aLargeInboxOrManyNewMessagesGetAService() {
        assertTrue(BackgroundReading.needsService(reading.copy(messagesTotal = BackgroundReading.BIG_INBOX)))
        assertTrue(BackgroundReading.needsService(reading.copy(pending = BackgroundReading.MANY_NEW)))
    }

    @Test
    fun aSmallVisitNeedsNoService() {
        assertFalse(BackgroundReading.needsService(reading))
        assertFalse(BackgroundReading.needsService(reading.copy(messagesTotal = BackgroundReading.BIG_INBOX - 1, pending = BackgroundReading.MANY_NEW - 1)))
    }

    @Test
    fun nothingLeftToReadNeedsNoService() {
        assertFalse(BackgroundReading.needsService(reading.copy(isDone = true, isFirstSync = true, messagesTotal = 99_999)))
    }

    @Test
    fun theThresholdsAreTheOnesTheServiceAlwaysUsed() {
        assertEquals(20_000, BackgroundReading.BIG_INBOX)
        assertEquals(300, BackgroundReading.MANY_NEW)
    }

    @Test
    fun theHolderForwardsEveryCallToWhatWasInstalled() {
        val calls = mutableListOf<String>()
        AppSystemSchedules.install(object : SystemSchedules {
            override fun setMorningDigest(enabled: Boolean) { calls += "digest=$enabled" }
            override fun setWeeklySummary(enabled: Boolean) { calls += "weekly=$enabled" }
            override fun scheduleReminders() { calls += "reminders" }
            override fun scheduleMarketClose(settings: WatchSettings) { calls += "market" }
            override fun refreshDaysAheadWidget() { calls += "widget" }
            override fun startBackgroundReading() { calls += "reading" }
            override fun cancelMessageNotification(address: String) { calls += "cancel=$address" }
        })
        try {
            AppSystemSchedules.setMorningDigest(true)
            AppSystemSchedules.setWeeklySummary(false)
            AppSystemSchedules.scheduleReminders()
            AppSystemSchedules.scheduleMarketClose(WatchSettings())
            AppSystemSchedules.refreshDaysAheadWidget()
            AppSystemSchedules.startBackgroundReading()
            AppSystemSchedules.cancelMessageNotification("HDFCBK")
            assertEquals(listOf("digest=true", "weekly=false", "reminders", "market", "widget", "reading", "cancel=HDFCBK"), calls)
        } finally {
            AppSystemSchedules.install(NoSystemSchedules)
        }
    }
}
