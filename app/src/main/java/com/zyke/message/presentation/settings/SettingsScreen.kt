package com.zyke.message.presentation.settings

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.R
import com.zyke.message.domain.tour.TourAnchor
import com.zyke.message.presentation.common.LearnMore
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle
import com.zyke.message.presentation.settings.SettingsContract.Effect
import com.zyke.message.presentation.settings.SettingsContract.Intent
import com.zyke.message.presentation.settings.SettingsContract.State
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.tour.tourAnchor

@Composable
fun SettingsRoute(viewModel: SettingsViewModel, versionName: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val amountsHidden by androidx.compose.runtime.rememberUpdatedState(com.zyke.message.presentation.common.LocalPrivacyMode.current.hidden)

    LaunchedEffect(viewModel) {
        // Demo mode reads no messages, so it needs no permission and never asks for it.
        val granted = com.zyke.message.domain.demo.AppDemo.active || ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED
        viewModel.onIntent(Intent.ScreenStarted(granted))
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is Effect.ShareReport -> runCatching { ReportSharing.share(context, effect.fileName, effect.text) }
                    .onFailure { Toast.makeText(context, R.string.report_failed, Toast.LENGTH_LONG).show() }
                Effect.CloseApp -> {
                    // Closed at once, so nothing still in memory writes itself back.
                    (context as? android.app.Activity)?.finishAndRemoveTask()
                    android.os.Process.killProcess(android.os.Process.myPid())
                }
                is Effect.ShowMessage -> Toast.makeText(
                    context, if (amountsHidden) com.zyke.message.domain.privacy.AmountMasker.mask(effect.text) else effect.text, Toast.LENGTH_SHORT
                ).show()
                is Effect.ShareData -> runCatching { ReportSharing.share(context, effect.fileName, effect.text, effect.mimeType, effect.subject) }
                    .onFailure { Toast.makeText(context, R.string.report_failed, Toast.LENGTH_LONG).show() }
            }
        }
    }

    SettingsPage(state, versionName, viewModel::onIntent, onDismiss)
}

/** The pages Settings is made of; the hub lists them and each opens as a page of its own. */
internal enum class SettingsGroup(val title: String, val icon: Int) {
    MONEY("Money plan", R.drawable.ic_wallet_24),
    LIMITS("Budgets", R.drawable.ic_goal_24),
    CARDS("Cards and accounts", R.drawable.ic_card_24),
    MESSAGES("Messages and pictures", R.drawable.baseline_message_24),
    RULES("Your rules", R.drawable.baseline_list_24),
    ALERTS("Reminders and alerts", R.drawable.ic_reminder_24),
    MARKETS("Market watch", R.drawable.ic_trending_24),
    FLIGHTS("Flights and trains", R.drawable.baseline_flight_24),
    PRIVACY("Privacy and security", R.drawable.ic_lock_24),
    PLACES("Spending places", R.drawable.ic_place_24),
    APPEARANCE("Appearance", R.drawable.ic_sun_24),
    HELP("Help and tour", R.drawable.ic_info_24),
    DEMO("Demo mode", R.drawable.ic_demo_24),
    ABOUT("Your data and about", R.drawable.ic_info_24),
    LEGAL("Privacy and terms", R.drawable.ic_lock_24),
    LICENCES("Open-source licences", R.drawable.baseline_list_24),
    DEVELOPER("Developer options", R.drawable.ic_info_24),
    AI("On-device AI", R.drawable.baseline_message_24),
    EMAIL("Email alerts", R.drawable.baseline_message_24),
    DEFAULT_SMS("Default messaging app", R.drawable.baseline_message_24),
    SUITE("Zyke suite", R.drawable.baseline_dashboard_24),
    DEFAULT_PHONE("Default phone app", R.drawable.ic_contacts_call_24),
    CALL_RECORDING("Call recording", R.drawable.ic_incall_record_24)
}

/**
 * Settings as a page of its own. The first screen is a short list of what can be set, each with its current state beside
 * it, so the answer to "how is this set?" needs no opening. Anything still to set up is called out above the list. A
 * row opens one page about that one thing.
 */
@Composable
fun SettingsPage(
    state: State,
    versionName: String,
    onIntent: (Intent) -> Unit,
    onDismiss: () -> Unit
) {
    var openName by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    // While the tour runs it asks for one of these pages (or the hub); the person's own taps are blocked meanwhile.
    androidx.compose.runtime.LaunchedEffect(com.zyke.message.presentation.tour.TourSettingsRequest.active, com.zyke.message.presentation.tour.TourSettingsRequest.group) {
        if (com.zyke.message.presentation.tour.TourSettingsRequest.active) openName = com.zyke.message.presentation.tour.TourSettingsRequest.group
    }
    val open = SettingsGroup.entries.firstOrNull { it.name == openName }
    val markets by com.zyke.message.presentation.markets.LocalMarkets.current.state.collectAsStateWithLifecycle()
    val watch = markets.watch
    val places by com.zyke.message.presentation.places.LocalPlaces.current.state.collectAsStateWithLifecycle()
    val placesState = places.places
    val flights by com.zyke.message.presentation.flights.LocalFlights.current.state.collectAsStateWithLifecycle()
    val trains by com.zyke.message.presentation.trains.LocalTrains.current.state.collectAsStateWithLifecycle()
    val flightsOn = flights.liveEnabled
    val trainsOn = trains.liveEnabled
    val developer by com.zyke.message.domain.diag.AppDeveloper.developerMode.collectAsStateWithLifecycle()
    val logging by com.zyke.message.domain.diag.AppDeveloper.logging.collectAsStateWithLifecycle()
    val ai by com.zyke.message.presentation.ai.LocalAi.current.state.collectAsStateWithLifecycle()
    val aiSettings = ai.settings
    val aiAvailability = ai.availability
    val emailState by com.zyke.message.presentation.email.LocalEmail.current.state.collectAsStateWithLifecycle()

    val demoOn = com.zyke.message.domain.demo.AppDemo.active
    val gate = com.zyke.message.presentation.motion.rememberEnterGate()
    // A search result for a setting asks for its page by name.
    LaunchedEffect(SettingsDeepLink.pending) {
        SettingsDeepLink.pending?.let { openName = it; SettingsDeepLink.pending = null }
    }
    val summaryOf: (SettingsGroup) -> String = { group ->
        when (group) {
            SettingsGroup.MONEY -> moneySummary(state)
            SettingsGroup.LIMITS -> limitsSummary(state)
            SettingsGroup.CARDS -> cardsSummary(state)
            SettingsGroup.MESSAGES -> messagesSummary(state)
            SettingsGroup.RULES -> "What you taught the app"
            SettingsGroup.ALERTS -> alertsSummary(state)
            SettingsGroup.MARKETS -> if (watch.enabled) "On \u00B7 " + com.zyke.message.presentation.format.DisplayFormatters.count(watch.symbols.size, "share", "shares") else "Off"
            SettingsGroup.FLIGHTS -> when { flightsOn && trainsOn -> "Flights and trains on"; flightsOn -> "Flights on"; trainsOn -> "Trains on"; else -> "Off" }
            SettingsGroup.PRIVACY -> if (state.settings.appLock) "App lock on" else "Private on this phone"
            SettingsGroup.PLACES -> when { demoOn -> "Made-up places in the demo"; placesState.settings.enabled -> "On \u00B7 " + com.zyke.message.presentation.format.DisplayFormatters.count(placesState.places.size, "place", "places"); else -> "Off" }
            SettingsGroup.APPEARANCE -> state.settings.themeMode.label + if (state.settings.accent != com.zyke.message.domain.model.AccentColor.DEFAULT) ", ${state.settings.accent.label}" else ""
            SettingsGroup.HELP -> "Take the app tour"
            SettingsGroup.DEMO -> if (demoOn) "On \u00B7 sample data" else "Show the app with sample data"
            SettingsGroup.ABOUT -> "Backup, export and delete \u00B7 version $versionName"
            SettingsGroup.LEGAL -> "What is sent, permissions, terms"
            SettingsGroup.LICENCES -> "Libraries, font and icons we use"
            SettingsGroup.DEVELOPER -> if (logging) "Writing a log file" else "Log is off"
            SettingsGroup.AI -> when { demoOn -> "Not used in the demo"; aiSettings.master && aiSettings.explained -> "On \u00B7 " + com.zyke.message.presentation.ai.availabilityLabel(aiAvailability); else -> "Off" }
            SettingsGroup.SUITE -> com.zyke.message.domain.suite.SuiteCopy.hubSummary()
            SettingsGroup.DEFAULT_PHONE -> com.zyke.message.domain.phone.incall.DefaultPhoneCopy.HUB_SUMMARY
            SettingsGroup.CALL_RECORDING -> com.zyke.message.domain.phone.recording.RecordingCopy.SETTINGS_SUMMARY
            SettingsGroup.DEFAULT_SMS -> if (demoOn) "Not used in the demo" else "Choose Zyke for your texts, or keep your current app"
            SettingsGroup.EMAIL -> when { demoOn -> "Not used in the demo"; emailState.settings.enabled && emailState.settings.connected -> "On \u00B7 " + com.zyke.message.presentation.format.DisplayFormatters.count(emailState.understood, "alert", "alerts"); emailState.settings.enabled -> "On, not connected"; else -> "Off" }
        }
    }

    com.zyke.message.presentation.common.AppPage("Settings", onDismiss) {
        SettingsHub(
            developer = developer, demo = demoOn, summaryOf = summaryOf, todo = setupSteps(state), gate = gate,
            onOpen = { openName = it.name }
        )
    }

    open?.takeIf { it != SettingsGroup.DEVELOPER || developer }?.let { group ->
        com.zyke.message.presentation.common.AppPage(group.title, { openName = null }) {
            // This page is about one thing, so its sections show their contents instead of folding away.
            CompositionLocalProvider(com.zyke.message.presentation.dashboard.components.LocalSectionsInline provides true) {
                Column(Modifier.fillMaxWidth().tourAnchor(TourAnchor.SETTINGS_GROUP_BODY), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    GroupContent(group, state, versionName, onIntent, onDeleteAll = { deleting = true }, onOpenGroup = { openName = it.name })
                }
            }
        }
    }

    if (deleting) DeleteAllSheet(onDelete = { onIntent(Intent.DeleteEverything) }, onDismiss = { deleting = false })

    if (state.confirmingReset) {
        com.zyke.message.presentation.common.ConfirmDialog(
            title = "Reset marks and budgets?",
            body = "This clears your read, pinned and archived marks, dismissed tips and every budget. Your messages are not touched. It can't be undone.",
            confirmLabel = "Reset",
            onConfirm = { onIntent(Intent.ConfirmReset) },
            onDismiss = { onIntent(Intent.CancelReset) }
        )
    }
}

/** The last way out: everything the app has saved, gone, after typing a word so it cannot happen by accident. */
@Composable
private fun DeleteAllSheet(onDelete: () -> Unit, onDismiss: () -> Unit) {
    val haptics = com.zyke.message.presentation.motion.rememberHaptics()
    var typed by rememberSaveable { mutableStateOf("") }
    com.zyke.message.presentation.common.FormSheet(
        title = "Delete all my data?",
        subtitle = "This cannot be undone",
        onDismiss = onDismiss,
        primaryLabel = "Delete everything",
        primaryEnabled = typed.trim().equals("DELETE", ignoreCase = false),
        hint = "Type DELETE to confirm",
        onPrimary = {
            haptics.reject()
            onDelete()
        }
    ) {
        Caption(
            "Removes the transactions read from your messages, your plan, limits, cards, goals, reminders, events, entries, names, categories, pictures and settings from this app. Your messages on the phone are not touched.",
            maxLines = 8
        )
        com.zyke.message.presentation.common.FormField("Type DELETE to confirm", typed, { typed = it }, placeholder = "DELETE", imeAction = androidx.compose.ui.text.input.ImeAction.Done, autoFocus = true)
    }
}

/** What is not set up yet and would help: the thing, why, and the page that sets it. */
private fun setupSteps(state: State): List<Triple<String, String, SettingsGroup>> = buildList {
    if (state.plan.salary == null && state.spottedSalary == null) {
        add(Triple("Add your salary", "So the app can show what is left to spend each month", SettingsGroup.MONEY))
    }
    if (state.limits.isEmpty()) {
        add(Triple("Set budgets", if (state.limitSuggestions.isNotEmpty()) "Suggestions are ready for you" else "Keep a category within what you choose", SettingsGroup.LIMITS))
    }
    if (state.cardSpend == null && state.accounts.any { it.kind == com.zyke.message.domain.accounts.AccountKind.CREDIT_CARD }) {
        add(Triple("Set a credit card limit", "One limit across all your cards", SettingsGroup.LIMITS))
    }
}.take(MAX_STEPS)

private const val MAX_STEPS = 3

private fun moneySummary(state: State): String {
    val salary = state.plan.salary?.let { com.zyke.message.presentation.format.DisplayFormatters.rupees(it) }
    return when {
        salary != null -> salary
        state.spottedSalary != null -> "Salary found in messages"
        else -> "Not set up"
    }
}

private fun limitsSummary(state: State): String {
    val count = state.limits.size
    val limits = if (count == 0) "None set" else com.zyke.message.presentation.format.DisplayFormatters.count(count, "budget", "budgets")
    return if (state.cardSpend != null) "$limits \u00B7 card limit" else limits
}

private fun cardsSummary(state: State): String {
    val cards = state.accounts.count { it.isCard }
    val accounts = state.accounts.size - cards
    if (cards == 0 && accounts == 0) return "None found"
    return listOfNotNull(
        cards.takeIf { it > 0 }?.let { com.zyke.message.presentation.format.DisplayFormatters.count(it, "card", "cards") },
        accounts.takeIf { it > 0 }?.let { com.zyke.message.presentation.format.DisplayFormatters.count(it, "account", "accounts") }
    ).joinToString(" \u00B7 ")
}

private fun messagesSummary(state: State): String {
    val d = state.diagnostics ?: return "Allow SMS access"
    if (d.moneyMessages == 0) return "No money messages yet"
    return "${d.recognised * 100 / d.moneyMessages}% understood"
}

private fun alertsSummary(state: State): String = when {
    state.settings.weeklySummary || state.settings.headsUp -> "Summaries and heads-ups on"
    state.settings.morningDigest && state.settings.liveAlerts -> "Morning summary and code buttons on"
    state.settings.morningDigest -> "Morning summary on"
    state.settings.liveAlerts -> "Code buttons on"
    else -> "Off"
}

@Composable
private fun GroupContent(
    group: SettingsGroup,
    state: State,
    versionName: String,
    onIntent: (Intent) -> Unit,
    onDeleteAll: () -> Unit,
    onOpenGroup: (SettingsGroup) -> Unit
) {
    when (group) {
        SettingsGroup.MONEY -> {
            PlanSection(
                plan = state.plan,
                spotted = state.spottedSalary,
                onSalary = { amount, day -> onIntent(Intent.SetSalary(amount, day)) },
                onSavingsGoal = { onIntent(Intent.SetSavingsGoal(it)) },
                onSaveItem = { onIntent(Intent.SavePlanItem(it)) },
                onDeleteItem = { onIntent(Intent.DeletePlanItem(it)) }
            )
            CycleSection(
                plan = state.plan,
                spotted = state.spottedSalary,
                current = state.cycleRange,
                onChange = { mode, day -> onIntent(Intent.SetCycle(mode, day)) }
            )
        }
        SettingsGroup.LIMITS -> LimitsSection(
            limits = state.limits,
            onSave = { category, daily, monthly, carry -> onIntent(Intent.SetLimits(category, daily, monthly, carry)) },
            onRemove = { onIntent(Intent.RemoveLimits(it)) },
            onMove = { from, to, amount -> onIntent(Intent.MoveBudget(from, to, amount)) },
            onUndoMove = { onIntent(Intent.UndoBudgetMove) },
            status = state.budgetStatus,
            spendable = state.spendable,
            suggestions = state.limitSuggestions,
            cardSpend = state.cardSpend,
            onCardLimit = { onIntent(Intent.SetCardLimit(it)) }
        )
        SettingsGroup.CARDS -> CardsSection(state.accounts, state.cards, onSave = { onIntent(Intent.SaveCard(it)) }, onDelete = { onIntent(Intent.DeleteCard(it)) })
        SettingsGroup.RULES -> {
            CustomCategoriesSection()
            RulesSection()
        }
        SettingsGroup.MESSAGES -> MessagesGroup(state, onIntent)
        SettingsGroup.ALERTS -> AlertsGroup(state, onIntent)
        SettingsGroup.MARKETS -> com.zyke.message.presentation.markets.MarketSettingsSection()
        SettingsGroup.PLACES -> com.zyke.message.presentation.places.PlacesSettingsContent()
        SettingsGroup.AI -> com.zyke.message.presentation.ai.AiSettingsContent()
        SettingsGroup.EMAIL -> com.zyke.message.presentation.email.EmailSettingsContent()
        SettingsGroup.DEFAULT_SMS -> com.zyke.message.presentation.messaging.DefaultSmsContent()
        SettingsGroup.SUITE -> com.zyke.message.presentation.suite.SuiteSettingsContent(
            appearance = state.settings.themeMode.label, onOpenAppearance = { onOpenGroup(SettingsGroup.APPEARANCE) }
        )
        SettingsGroup.DEFAULT_PHONE -> com.zyke.message.presentation.suite.DefaultPhoneContent()
        SettingsGroup.CALL_RECORDING -> com.zyke.message.presentation.phone.recording.RecordingSettingsContent()
        SettingsGroup.FLIGHTS -> {
            com.zyke.message.presentation.flights.FlightSettingsSection()
            com.zyke.message.presentation.trains.TrainSettingsSection()
            val developerOn by com.zyke.message.domain.diag.AppDeveloper.developerMode.collectAsStateWithLifecycle()
            if (developerOn) LiveStatusChecks()
        }
        SettingsGroup.PRIVACY -> PrivacyGroup(state, onIntent)
        SettingsGroup.APPEARANCE -> AppearanceGroup(state, onIntent)
        SettingsGroup.HELP -> com.zyke.message.presentation.tour.TourHelpSection()
        SettingsGroup.DEMO -> com.zyke.message.presentation.demo.DemoModeSettings()
        SettingsGroup.DEVELOPER -> DeveloperContent()
        SettingsGroup.LEGAL -> LegalContent(onOpenLicences = { onOpenGroup(SettingsGroup.LICENCES) })
        SettingsGroup.LICENCES -> LicencesContent()
        SettingsGroup.ABOUT -> AboutGroup(versionName, onIntent, onDeleteAll, onOpenGroup)
    }
}

/**
 * A switch as a row: a title, one line saying what it does and the switch; the whole row toggles and gives the light tick.
 * Anything longer than a line goes in [learnMore], a "Learn more" line under the row that opens it.
 */
@Composable
internal fun ToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    learnMore: String? = null
) {
    val tick = com.zyke.message.presentation.common.rememberTick()
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = checked, onValueChange = { tick(); onCheckedChange(it) }, role = Role.Switch),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                RowTitle(title)
                Caption(description, maxLines = 2)
            }
            Switch(checked = checked, onCheckedChange = null, modifier = Modifier.padding(start = Spacing.md))
        }
        if (learnMore != null) com.zyke.message.presentation.common.LearnMore(learnMore)
    }
}
