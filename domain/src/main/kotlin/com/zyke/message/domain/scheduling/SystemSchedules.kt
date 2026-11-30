package com.zyke.message.domain.scheduling

import com.zyke.message.domain.markets.WatchSettings
import com.zyke.message.domain.usecase.LoadProgress

/**
 * When a long inbox read has to outlive the screen. The first full read always does, so does a large inbox, and so does a visit that
 * finds many new messages waiting; a small inbox is read in moments and needs no service.
 */
object BackgroundReading {
    /** A phone with fewer messages than this reads them in moments, so no service is needed. */
    const val BIG_INBOX = 20_000

    /** A visit that finds this many new messages waiting reads them in the background too. */
    const val MANY_NEW = 300

    fun needsService(seen: LoadProgress): Boolean =
        seen.isWorking && (seen.isFirstSync || seen.messagesTotal >= BIG_INBOX || seen.pending >= MANY_NEW)
}

/**
 * The alarms, widgets and services the app keeps in step with what the person has switched on, as an activity asks for them without
 * knowing how they are made: the morning digest and weekly summary alarms, the timed-reminder alarm, the market-close alarms, the
 * "Your day" widget, the foreground service that keeps a large inbox being read, and the message notification of an opened chat.
 * The implementation (notifications) is installed by the `Application`, like the other ports; [AppSystemSchedules] is what the shell reads.
 */
interface SystemSchedules {
    fun setMorningDigest(enabled: Boolean)

    fun setWeeklySummary(enabled: Boolean)

    /** The alarm for the next timed reminder follows whatever reminders there are. */
    fun scheduleReminders()

    /** Every market's close alarm follows the market watch and its "Market close summary" switch. */
    fun scheduleMarketClose(settings: WatchSettings)

    /** Asks every placed "Your day" widget to redraw. */
    fun refreshDaysAheadWidget()

    /** Keeps the app alive while a large inbox is read ([BackgroundReading.needsService]). */
    fun startBackgroundReading()

    /** Takes away the message notification of a conversation that was opened in the app. */
    fun cancelMessageNotification(address: String)
}

object NoSystemSchedules : SystemSchedules {
    override fun setMorningDigest(enabled: Boolean) = Unit
    override fun setWeeklySummary(enabled: Boolean) = Unit
    override fun scheduleReminders() = Unit
    override fun scheduleMarketClose(settings: WatchSettings) = Unit
    override fun refreshDaysAheadWidget() = Unit
    override fun startBackgroundReading() = Unit
    override fun cancelMessageNotification(address: String) = Unit
}

/** The installed [SystemSchedules]; [NoSystemSchedules] until the `Application` installs one. */
object AppSystemSchedules : SystemSchedules {
    @Volatile private var installed: SystemSchedules = NoSystemSchedules

    fun install(schedules: SystemSchedules) { installed = schedules }

    override fun setMorningDigest(enabled: Boolean) = installed.setMorningDigest(enabled)
    override fun setWeeklySummary(enabled: Boolean) = installed.setWeeklySummary(enabled)
    override fun scheduleReminders() = installed.scheduleReminders()
    override fun scheduleMarketClose(settings: WatchSettings) = installed.scheduleMarketClose(settings)
    override fun refreshDaysAheadWidget() = installed.refreshDaysAheadWidget()
    override fun startBackgroundReading() = installed.startBackgroundReading()
    override fun cancelMessageNotification(address: String) = installed.cancelMessageNotification(address)
}
