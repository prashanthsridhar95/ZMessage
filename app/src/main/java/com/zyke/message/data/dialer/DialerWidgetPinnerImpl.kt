package com.zyke.message.data.dialer

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.zyke.message.domain.dialer.DialerWidgetPinner

/**
 * Asks the launcher to add the "Chat on WhatsApp" widget (`AppWidgetManager.requestPinAppWidget`); the launcher shows its own
 * confirmation and may refuse. The widget's receiver is named by its class name so this layer does not import the entry point;
 * WidgetPolicyTest keeps the name equal to the manifest's.
 */
class DialerWidgetPinnerImpl(private val context: Context) : DialerWidgetPinner {

    override fun canPin(): Boolean = runCatching {
        context.getSystemService(AppWidgetManager::class.java)?.isRequestPinAppWidgetSupported == true
    }.getOrDefault(false)

    override fun requestPin(): Boolean = runCatching {
        val manager = context.getSystemService(AppWidgetManager::class.java)
        manager?.requestPinAppWidget(ComponentName(context.packageName, RECEIVER_CLASS), null, null) == true
    }.getOrDefault(false)

    companion object {
        const val RECEIVER_CLASS = "com.zyke.message.notifications.WhatsAppDialerWidget"
    }
}
