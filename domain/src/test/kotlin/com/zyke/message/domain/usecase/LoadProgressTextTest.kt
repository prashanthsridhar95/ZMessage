package com.zyke.message.domain.usecase

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class LoadProgressTextTest {
    private val utc = ZoneId.of("UTC")

    @Test
    fun nothingKnownYetSaysSo() {
        assertEquals("Getting started", LoadProgressText.describe(LoadProgress(), utc, Locale.ENGLISH))
    }

    @Test
    fun monthsReadAndHowFarBack() {
        val march = Instant.parse("2025-03-01T00:00:00Z").toEpochMilli()
        val progress = LoadProgress(monthsLoaded = 12, monthsTotal = 34, oldestLoaded = march, isDone = false)
        assertEquals("12 of 34 months · back to Mar 2025", LoadProgressText.describe(progress, utc, Locale.ENGLISH))
    }

    @Test
    fun withoutAnOldestMonthThereIsNoTail() {
        assertEquals("1 of 3 months", LoadProgressText.describe(LoadProgress(monthsLoaded = 1, monthsTotal = 3), utc, Locale.ENGLISH))
    }
}
