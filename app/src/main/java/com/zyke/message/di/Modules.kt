package com.zyke.message.di

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Builds the wiring modules of one [AppContainer] and says which of them needs which. Nothing here builds a store: every
 * member of every module is created on first use, so building the modules costs a handful of small objects.
 */
internal class Modules(context: Context, demo: Boolean) {
    /** Outlives every screen, so the inbox is read once and shared, and keeps being read when a screen goes. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    /** The made-up inbox and setup of Demo mode; built only when asked for. */
    val demoData: com.zyke.message.domain.demo.DemoDataset by lazy { com.zyke.message.domain.demo.DemoData.build(System.currentTimeMillis()) }
    val settings = SettingsModule(context, demo)
    val money = MoneyModule(context, demo)
    val messaging = MessagingModule(context, demo) { demoData }
    val logos = LogosModule(context, demo) { settings.settings }
    val backup = BackupModule(context, demo) { logos.imageStore }
    val markets = MarketsModule(context, demo) { demoData }
    val places = PlacesModule(context, demo)
    val ai = AiModule(context, demo, appScope) { settings.customCategories }
    val email = EmailModule(context, demo)
    val trips = TripsModule(context, demo)
    val contacts = ContactsModule(context, demo) { messaging }
    val phone = PhoneModule(context, demo)
    val inbox = InboxModule(demo, appScope, messaging, settings, money, logos, email)
    val calendar = CalendarModule(context, demo, { inbox }, { settings }, { money }, { trips })
}
