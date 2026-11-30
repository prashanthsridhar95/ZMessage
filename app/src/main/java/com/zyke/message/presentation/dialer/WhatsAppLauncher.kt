package com.zyke.message.presentation.dialer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.zyke.message.domain.dialer.WhatsAppApp

/**
 * The two Android calls the dialer needs: which of the two WhatsApp apps are installed, and opening a chat link. It makes no
 * network call (the link is handed to the phone, which opens it in WhatsApp or, failing that, in a browser) and logs nothing.
 *
 * Seeing whether an app is installed needs the manifest's `<queries>` entries for the two package names on Android 11 and later;
 * they are the only ones the manifest has, and WidgetPolicyTest keeps it so.
 */
object WhatsAppLauncher {

    /** The apps of [WhatsAppApp] that are installed and can be started, in the enum's order. */
    fun installed(context: Context): List<WhatsAppApp> =
        WhatsAppApp.entries.filter { context.packageManager.getLaunchIntentForPackage(it.packageName) != null }

    /**
     * Opens [uri] in [packageName]'s app, or, when that is null or the app does not take it, in whatever opens web links.
     * Returns whether something was started.
     */
    fun open(context: Context, uri: String, packageName: String?): Boolean {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (packageName != null && start(context, Intent(view).setPackage(packageName))) return true
        return start(context, view)
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
