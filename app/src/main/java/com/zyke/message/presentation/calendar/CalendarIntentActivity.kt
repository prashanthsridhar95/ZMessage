package com.zyke.message.presentation.calendar

import android.app.Activity
import android.os.Bundle
import android.provider.CalendarContract as DeviceCalendar
import com.zyke.message.domain.calendar.CalendarIntents
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.presentation.suite.SuiteIntents
import java.time.Instant
import java.time.ZoneId

/**
 * The one door other apps can knock on: the standard calendar intents (VIEW an event or a day, INSERT or EDIT an event). It has no screen. It
 * reads only the few extras it understands, lets [CalendarIntents] validate them (a bad id, a huge text or an absurd time is dropped), hands
 * the result to [CalendarActivity] as a suite link and finishes. Nothing from the intent is logged or kept.
 */
class CalendarIntentActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val source = intent
        val begin = source?.getLongExtra(DeviceCalendar.EXTRA_EVENT_BEGIN_TIME, NONE)?.takeIf { it != NONE }
        val request = CalendarIntents.Request(
            source?.action, source?.dataString, begin, source?.getStringExtra(DeviceCalendar.Events.TITLE),
            source?.getStringExtra(DeviceCalendar.Events.DESCRIPTION), source?.getStringExtra(DeviceCalendar.Events.EVENT_LOCATION)
        )
        val link = CalendarIntents.linkFor(request, Instant.now(), ZoneId.systemDefault())
        SuiteIntents.intentFor(this, SuiteApps.CALENDAR, link)?.let { runCatching { startActivity(it) } }
        finish()
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
    }
}
