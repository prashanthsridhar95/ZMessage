package com.zyke.message.di

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Manual dependency container; one instance lives in the Application. What it holds is wired by one module per feature
 * ([SettingsModule], [MoneyModule], [MessagingModule], [LogosModule], [BackupModule], [MarketsModule], [PlacesModule], [AiModule],
 * [EmailModule], [TripsModule], [InboxModule]); each is a class with a `...Parts` interface that this container implements by
 * delegation, so the rest of the app keeps asking `container.settings`, `container.cards`, ...
 *
 * With [demo] set (Demo mode) the caller passes a [com.zyke.message.data.demo.DemoContext]: every store below is the app's
 * ordinary one but reads and writes in-memory preferences, the inbox is [com.zyke.message.data.demo.DemoSmsRepository] (a fixed
 * made-up list, never the phone's), nothing is cached on disk, the market strip has fixed prices, and no backup place can run. A
 * demo container holds no reference to the real context's files or preferences.
 */
class AppContainer private constructor(context: Context, val demo: Boolean, private val m: Modules) :
    SettingsParts by m.settings, MoneyParts by m.money, MessagingParts by m.messaging, LogosParts by m.logos, BackupParts by m.backup,
    ContactsParts by m.contacts,
    PhoneParts by m.phone,
    CalendarParts by m.calendar,
    MarketsParts by m.markets, PlacesParts by m.places, AiParts by m.ai, EmailParts by m.email, TripsParts by m.trips, InboxParts by m.inbox {

    constructor(context: Context, demo: Boolean = false) : this(context, demo, Modules(context, demo))

    private val appContext: Context = context.applicationContext ?: context
    /** Decided first thing, before any store can write: whether this is a fresh install that should offer "Welcome back". */
    val needsWelcome: Boolean = !demo && com.zyke.message.data.backup.BackupPrefs.needsWelcome(context)
    /** Whether this is a fresh install, decided in the same breath (before any setup is written); it only picks how the tour is offered. */
    init { if (!demo) com.zyke.message.data.backup.FirstRun.step("tour kind", Unit) { com.zyke.message.data.repository.TourSeenRepositoryImpl.decideKindNow(context) } }
    /** [needsWelcome] and not answered yet. Never throws: if anything about the first launch fails, the app just opens. */
    fun welcomeStillPending(): Boolean =
        !demo && com.zyke.message.data.backup.FirstRun.step("welcome state", false) { needsWelcome && !com.zyke.message.data.backup.FirstRun.isDone(appContext) }

    val demoData: com.zyke.message.domain.demo.DemoDataset get() = m.demoData
    /** Sends the paired watch (if any) its small snapshot; does nothing unless built with -PwithWear=true. */
    val wearSync by lazy { com.zyke.message.wear.WearSync(com.zyke.message.wear.WatchLinks.create(context)) }

    /** Sends a text the person wrote (see [com.zyke.message.domain.messaging.SendSmsUseCase]); blocking, call it off the main thread. */
    fun sendSms(number: String, text: String, subscriptionId: Int = -1) = sendSmsUseCase(number, text, subscriptionId)
    fun markThreadRead(address: String) = markThreadReadUseCase(address)
    fun storeIncomingSms(sms: com.zyke.message.domain.messaging.IncomingSms) = storeIncomingSmsUseCase(sms)

    /** The checks of Settings, Developer options (never in the demo): see [com.zyke.message.domain.diag.DeveloperChecks]. */
    val developerChecks: com.zyke.message.domain.diag.DeveloperChecks by lazy { DevToolsChecks(this) }
    /** The parts of the person's own setup the Settings screen does not hold, for the export file. */
    fun setupExport(): org.json.JSONObject = com.zyke.message.data.export.SetupExport.extras(goals, reminders, calendarEvents, manualEntries)
    /** How many UPI Lite top-ups the RCS reader caught from Google Pay, for Settings. */
    fun rcsTopUpsCaught(): Int = rcsStore.all().count { com.zyke.message.domain.classification.UpiLiteNotification.isFromNotification(it.sender) }
    /** Places older than the keep-for setting, and those of deleted messages, are dropped once per start (see PlaceRetention). */
    fun startPlaceRetention(scope: CoroutineScope) =
        com.zyke.message.data.places.PlaceRetention.start(scope, spendPlaces, settings, observeMessages)
    /** After an update the phone can leave the notification reader unconnected until it is asked to reconnect. */
    fun requestNotificationReaderRebind() = android.service.notification.NotificationListenerService.requestRebind(
        android.content.ComponentName(appContext, com.zyke.message.data.sms.RcsNotificationListener::class.java)
    )

    /**
     * Builds, off the main thread and in parallel, what the first screen is certain to ask for. Every part is created on
     * first use, so asking early here only moves the cost (reading each store's saved JSON) away from the launch frame;
     * anything the screen asks for before this has built it simply waits for that one part.
     */
    fun warmUp() {
        val parts = listOf<() -> Any?>(
            { settings }, { userMessageState }, { cards }, { budgets }, { categoryOverrides }, { mutedSenders }, { nicknames },
            { merges }, { moneyPlan }, { goals }, { reminders }, { planActions }, { wishlist }, { splits }, { calendarEvents }, { hiddenAccounts }, { accountOverrides },
            { providentFundAccounts }, { setAsides }, { cardBills }, { samePayments }, { manualEntries }, { emailAlerts }, { recurringPayments }, { cancelledSubscriptions }, { loans }, { imageStore },
            { classificationCache }, { observeMessages }
        )
        for (part in parts) m.appScope.launch { runCatching { part() } }
    }

    init {
        // Last, so every store above exists: fill the in-memory ones with the made-up setup.
        if (demo) DemoSeeder.seed(this, demoData)
    }
}
