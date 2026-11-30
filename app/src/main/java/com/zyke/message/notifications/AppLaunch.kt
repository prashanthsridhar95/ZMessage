package com.zyke.message.notifications

import android.content.Context
import android.content.Intent

/**
 * The intent that opens the app, for a notification, widget or tile to wrap in a PendingIntent. The activity is named, not
 * imported: the entry points in this package must not depend on the screens, and the name is the same one the manifest declares.
 */
internal object AppLaunch {
    private const val MAIN_ACTIVITY = "com.zyke.message.presentation.MainActivity"

    fun main(context: Context): Intent = Intent().setClassName(context, MAIN_ACTIVITY)
}
