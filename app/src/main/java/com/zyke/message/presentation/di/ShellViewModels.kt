package com.zyke.message.presentation.di

import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelProvider
import com.zyke.message.di.AppContainer
import com.zyke.message.domain.device.AppCodeAlerts
import com.zyke.message.domain.scheduling.AppSystemSchedules
import com.zyke.message.presentation.dashboard.DashboardViewModel
import com.zyke.message.presentation.home.HomeViewModel
import com.zyke.message.presentation.home.WatchSnapshots
import com.zyke.message.presentation.messages.MessagesViewModel
import com.zyke.message.presentation.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * The view models of the app shell (the five tabs, the settings page, messaging, the feature pages that read a `LocalXxx`), built from the
 * container on first use and kept across rotation by [activity]'s store, exactly as `by viewModels` did when [MainActivity] held them.
 * What the activity does on the phone's side (alarms, receiver, notifications) reaches them through the domain ports
 * (`AppSystemSchedules`, `AppCodeAlerts`), so nothing here knows `notifications`. [MainActivity] builds one and reads from it.
 */
class ShellViewModels(private val activity: ComponentActivity, private val container: AppContainer) {
    private fun <T : androidx.lifecycle.ViewModel> of(type: Class<T>, factory: ViewModelProvider.Factory): T = ViewModelProvider(activity, factory)[type]

    /**
     * The paired watch (if any) gets a small snapshot whenever what Home shows, or the Hide amounts switch, changes. Runs until cancelled;
     * the shell collects it while the app is in front.
     */
    suspend fun keepWatchInSync() {
        combine(home.state, container.settings.settings) { state, app -> WatchSnapshots.from(state, app.hideAmounts) }
            .flowOn(Dispatchers.Default)
            .collect { snapshot -> if (snapshot != null) container.wearSync.offer(snapshot) }
    }

    val messages: MessagesViewModel by lazy {
        of(
            MessagesViewModel::class.java,
            MessagesViewModel.Factory(
                container.observeMessages, container.userMessageState, container.categoryOverrides, container.mutedSenders, container.nicknames, container.merges,
                sentTexts = container.sentTexts,
                defaultApp = { container.defaultSmsRole.isDefault() },
                // As the default app, an opened conversation is marked read in the phone's store and its notification goes.
                onThreadOpened = { addresses -> addresses.forEach { container.markThreadRead(it); AppSystemSchedules.cancelMessageNotification(it) } },
                deleter = { ids -> container.deleteMessagesUseCase.messages(ids) }
            )
        )
    }

    val defaultSms: com.zyke.message.presentation.messaging.DefaultSmsViewModel by lazy {
        of(
            com.zyke.message.presentation.messaging.DefaultSmsViewModel::class.java,
            com.zyke.message.presentation.messaging.DefaultSmsViewModel.Factory(container.defaultSmsRole, container.messagingSettings, container.demo)
        )
    }

    val composer: com.zyke.message.presentation.messaging.ComposerViewModel by lazy {
        of(
            com.zyke.message.presentation.messaging.ComposerViewModel::class.java,
            com.zyke.message.presentation.messaging.ComposerViewModel.Factory(container.sendSmsUseCase, container.deleteMessagesUseCase, container.defaultSmsRole, container.demo)
        )
    }

    /** Settings, Zyke suite: the four apps, their launcher icons and the buttons that open them (ports installed by the Application). */
    val suite: com.zyke.message.presentation.suite.SuiteViewModel by lazy {
        of(
            com.zyke.message.presentation.suite.SuiteViewModel::class.java,
            com.zyke.message.presentation.suite.SuiteViewModel.Factory(
                com.zyke.message.domain.suite.AppSuiteIcons, com.zyke.message.domain.suite.AppSuiteNavigator, container.demo
            )
        )
    }

    val flights: com.zyke.message.presentation.flights.FlightsViewModel by lazy {
        of(
            com.zyke.message.presentation.flights.FlightsViewModel::class.java,
            com.zyke.message.presentation.flights.FlightsViewModel.Factory(
                container.flights, container.manualFlights, com.zyke.message.domain.trip.AppTripTracking.flights, container.demo
            )
        )
    }

    val trains: com.zyke.message.presentation.trains.TrainsViewModel by lazy {
        of(
            com.zyke.message.presentation.trains.TrainsViewModel::class.java,
            com.zyke.message.presentation.trains.TrainsViewModel.Factory(
                container.trains, container.manualTrains, com.zyke.message.domain.trip.AppTripTracking.trains, container.demo
            )
        )
    }

    val ai: com.zyke.message.presentation.ai.AiViewModel by lazy {
        of(
            com.zyke.message.presentation.ai.AiViewModel::class.java,
            com.zyke.message.presentation.ai.AiViewModel.Factory(
                container.ai,
                com.zyke.message.presentation.ai.AiInputs(
                    messages = { container.observeMessages().first() },
                    unclear = { messages, zone -> com.zyke.message.domain.ledger.ReviewQueues.build(messages, container.setAsides.state.value, zone).unclear },
                    digestFacts = { morning, zone ->
                        if (!container.settings.settings.value.morningDigest) null
                        else com.zyke.message.domain.ai.AiDigest.facts(
                            com.zyke.message.domain.insights.DailyDigest.build(
                                container.observeMessages().first(), container.userMessageState.state.value, morning, zone,
                                container.reminders.reminders.value, container.calendarEvents.events.value
                            )
                        )
                    }
                )
            )
        )
    }

    val askChat: com.zyke.message.presentation.ai.AskChatViewModel by lazy {
        of(
            com.zyke.message.presentation.ai.AskChatViewModel::class.java,
            com.zyke.message.presentation.ai.AskChatViewModel.Factory(container.ai)
        )
    }

    val markets: com.zyke.message.presentation.markets.MarketsViewModel by lazy {
        of(
            com.zyke.message.presentation.markets.MarketsViewModel::class.java,
            com.zyke.message.presentation.markets.MarketsViewModel.Factory(container.watchlist)
        )
    }

    val marketList: com.zyke.message.presentation.markets.MarketListViewModel by lazy {
        of(
            com.zyke.message.presentation.markets.MarketListViewModel::class.java,
            com.zyke.message.presentation.markets.MarketListViewModel.Factory(container.markets)
        )
    }

    val places: com.zyke.message.presentation.places.PlacesViewModel by lazy {
        of(
            com.zyke.message.presentation.places.PlacesViewModel::class.java,
            com.zyke.message.presentation.places.PlacesViewModel.Factory(
                container.spendPlaces,
                readingPaused = container.settings.settings.map { it.readingPaused }.distinctUntilChanged(),
                readingPausedNow = container.settings.settings.value.readingPaused,
                resumeReading = { container.settings.setReadingPaused(false); container.smsRepository.refreshRecent() },
                messages = container.observeMessages.calm(2_000L),
                system = com.zyke.message.domain.places.AppPlaces.system
            )
        )
    }

    val email: com.zyke.message.presentation.email.EmailViewModel by lazy {
        of(
            com.zyke.message.presentation.email.EmailViewModel::class.java,
            com.zyke.message.presentation.email.EmailViewModel.Factory(container.emailAlerts, container.emailSync)
        )
    }

    val dashboard: DashboardViewModel by lazy {
        of(
            DashboardViewModel::class.java,
            DashboardViewModel.Factory(
                container.observeMessages, container.budgets, container.cards, container.userMessageState, container.moneyPlan,
                container.hiddenAccounts, container.providentFundAccounts, container.insightsFilter, container.accountOverrides
            )
        )
    }

    val home: HomeViewModel by lazy {
        of(
            HomeViewModel::class.java,
            HomeViewModel.Factory(
                container.observeMessages, container.userMessageState, container.budgets, container.categoryOverrides, container.mutedSenders,
                container.wishlist, container.splits, container.nicknames, container.moneyPlan, container.cards,
                container.goals, container.reminders, container.hiddenAccounts, container.providentFundAccounts,
                container.calendarEvents, container.setAsides, container.manualEntries, container.merges, container.recurringPayments, container.loans, container.planActions, container.dailyBudgetOverride,
                container.cancelledSubscriptions, container.accountOverrides, container.recurringMerges, container.recurringGroups,
                container.receivedRefunds, container.triage, container.ai.summaries
            )
        )
    }

    val settings: SettingsViewModel by lazy {
        of(
            SettingsViewModel::class.java,
            SettingsViewModel.Factory(
                container.observeMessages, container.settings, container.userMessageState, container.budgets, container.cards,
                onLogosTurnedOff = container.imageStore::clearLogos,
                onDigestChanged = { AppSystemSchedules.setMorningDigest(it) },
                onLiveAlertsChanged = { AppCodeAlerts.refreshReceiver() },
                onWeeklySummaryChanged = { AppSystemSchedules.setWeeklySummary(it) },
                planRepository = container.moneyPlan,
                hiddenAccounts = container.hiddenAccounts,
                accountOverrides = container.accountOverrides,
                setupExtras = { container.setupExport() },
                logoList = container.logoList,
                dialerPreferences = container.dialerPreferences,
                onReadingResumed = { container.smsRepository.refreshRecent() },
                testCodeAlert = { AppCodeAlerts.postTest(container.messageClassifier) },
                rcsTopUps = { container.rcsTopUpsCaught() },
                dialerWidget = container.dialerWidgetPinner
            )
        )
    }
}
