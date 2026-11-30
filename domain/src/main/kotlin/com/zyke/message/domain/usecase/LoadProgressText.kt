package com.zyke.message.domain.usecase

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How the reading of an inbox is worded, on the screen and in the notification that keeps the reading alive. */
object LoadProgressText {
    /** "12 of 34 months · back to Mar 2025". */
    fun describe(progress: LoadProgress, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
        if (progress.monthsTotal == 0) return "Getting started"
        val back = progress.oldestLoaded?.let {
            DateTimeFormatter.ofPattern("MMM yyyy", locale).format(Instant.ofEpochMilli(it).atZone(zone))
        }
        return "${progress.monthsLoaded} of ${progress.monthsTotal} months" + (back?.let { " · back to $it" } ?: "")
    }
}
