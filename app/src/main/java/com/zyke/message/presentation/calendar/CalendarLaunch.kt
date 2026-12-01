package com.zyke.message.presentation.calendar

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** The two doors out of Zyke Calendar that are not suite links: this app's page in the phone's settings, and a map. Both start only from a tap. */
internal object CalendarLaunch {
    /** The phone's settings page of this app, where the calendar permission can be allowed again. */
    fun appSettings(context: Context): Boolean = start(
        context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )

    /** A map app, searched for [query] through the standard `geo:` intent; nothing is sent by us, the map app does what it does. */
    fun map(context: Context, query: String): Boolean = start(context, Intent(Intent.ACTION_VIEW,
        Uri.parse("geo:0,0?q=" + Uri.encode(query))))

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
