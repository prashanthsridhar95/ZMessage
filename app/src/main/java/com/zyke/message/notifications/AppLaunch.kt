package com.zyke.message.notifications

import android.content.Context
import android.content.Intent
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks

/**
 * The intent that opens the app, for a notification, widget or tile to wrap in a PendingIntent. The activity is named, not
 * imported: the entry points in this package must not depend on the screens, and the name is the same one the manifest declares.
 */
internal object AppLaunch {
    private const val MAIN_ACTIVITY = "com.zyke.message.presentation.MainActivity"
    private const val CALENDAR_ACTIVITY = "com.zyke.message.presentation.calendar.CalendarActivity"

    fun main(context: Context): Intent = Intent().setClassName(context, MAIN_ACTIVITY)

    /** The intent that opens Zyke Calendar on [link] (named, not imported, like [main]); it carries the link in the suite's wire format. */
    fun calendar(context: Context, link: SuiteLink): Intent {
        val intent = Intent().setClassName(context, CALENDAR_ACTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val wire = SuiteLinks.encode(link)
        intent.putExtra(SuiteLinks.INTENT_KIND, wire.kind)
        wire.extras.forEach { (key, value) -> intent.putExtra(SuiteLinks.INTENT_PREFIX + key, value) }
        return intent
    }
}
