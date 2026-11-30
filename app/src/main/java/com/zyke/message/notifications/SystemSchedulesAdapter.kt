package com.zyke.message.notifications

import android.content.Context
import com.zyke.message.domain.markets.WatchSettings
import com.zyke.message.domain.scheduling.SystemSchedules

/** The alarms, the widget refresh, the reading service and the chat notification of [SystemSchedules], over the classes that make them. */
class SystemSchedulesAdapter(context: Context) : SystemSchedules {
    private val app = context.applicationContext

    override fun setMorningDigest(enabled: Boolean) = DigestScheduler(app).apply(enabled)

    override fun setWeeklySummary(enabled: Boolean) = WeeklyScheduler(app).apply(enabled)

    override fun scheduleReminders() = ReminderAlarms.schedule(app)

    override fun scheduleMarketClose(settings: WatchSettings) = MarketCloseScheduler(app).apply(settings)

    override fun refreshDaysAheadWidget() = DaysAheadWidget.refresh(app)

    override fun startBackgroundReading() = BackfillService.start(app)

    override fun cancelMessageNotification(address: String) = LiveAlerts.cancelMessageNotification(app, address)
}
