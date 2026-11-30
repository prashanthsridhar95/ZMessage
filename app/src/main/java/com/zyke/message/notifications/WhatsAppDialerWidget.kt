package com.zyke.message.notifications

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.zyke.message.R

/**
 * "Chat on WhatsApp": a calm one-tap tile for the home screen. It shows an icon and "WhatsApp a number" (just the icon when it is
 * resized to a single cell) and, tapped, opens the dial-pad sheet (`DialerSheetActivity`), where the person types a number and the
 * chat opens in WhatsApp. The widget holds no data, reads nothing and makes no network call, so it has nothing to refresh and
 * nothing to hide in Demo mode: it is only a door to the sheet.
 *
 * The sheet is named by its class name, not imported, so this entry point does not depend on the presentation layer; WidgetPolicyTest
 * keeps the name equal to the manifest's.
 */
class WhatsAppDialerWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { update(context, manager, it) }
    }

    /** Resizing to one cell swaps the tile for its icon-only form. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        update(context, manager, appWidgetId)
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
    }

    private fun update(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
        val width = manager.getAppWidgetOptions(appWidgetId).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        // 0 means the launcher did not say: show the full tile.
        val compact = width in 1 until WIDE_MIN_DP
        val views = if (compact) {
            RemoteViews(context.packageName, R.layout.widget_whatsapp_dialer_compact)
        } else {
            RemoteViews(context.packageName, R.layout.widget_whatsapp_dialer)
        }
        views.setOnClickPendingIntent(R.id.dialer_root, openSheet(context))
        manager.updateAppWidget(appWidgetId, views)
    }

    private fun openSheet(context: Context): PendingIntent = PendingIntent.getActivity(
        context, REQUEST_CODE,
        Intent().setClassName(context, SHEET_ACTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        /** The dial-pad sheet's class, as in the manifest. */
        const val SHEET_ACTIVITY = "com.zyke.message.presentation.DialerSheetActivity"

        private const val REQUEST_CODE = 41
        /** Narrower than this many dp (a single cell reports about 40, two about 110) and the tile is only its icon. */
        private const val WIDE_MIN_DP = 90
    }
}
