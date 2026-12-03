package com.zyke.message.presentation.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.zyke.message.domain.model.ThemeMode
import com.zyke.message.domain.tour.TourAnchor
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.LearnMore
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.runWhenRevealed
import com.zyke.message.presentation.dashboard.components.SectionCard
import com.zyke.message.presentation.dashboard.components.ShareBar
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle
import com.zyke.message.presentation.settings.SettingsContract.Intent
import com.zyke.message.presentation.settings.SettingsContract.State
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.tour.tourAnchor

/** Settings, Messages: pictures, tags, the deck, RCS, how well the texts are understood and the logo list. */
@Composable
internal fun MessagesGroup(state: State, onIntent: (Intent) -> Unit) {
    SectionCard("Pictures") {
        Caption("Tap the photo on any message sheet to change it", maxLines = 2)
        ToggleRow(
            title = "Fetch brand logos",
            description = "Only the brand name is sent",
            learnMore = "Looks up logos of well-known brands from the internet, once each. Only the brand name is sent: never message text, amounts or numbers.",
            checked = state.settings.fetchLogos,
            onCheckedChange = { onIntent(Intent.SetFetchLogos(it)) },
            modifier = Modifier.padding(top = Spacing.md)
        )
    }
    TagsEntry()
    com.zyke.message.presentation.home.HomeDeckEntry()
    RcsSection(topUps = state.rcsTopUps, onShown = { onIntent(Intent.RcsShown) })
    SectionCard("Parsing health") {
        val diagnostics = state.diagnostics
        if (diagnostics == null) {
            Caption("Allow SMS access to see how well your messages are understood.", maxLines = 2)
        } else if (diagnostics.moneyMessages == 0) {
            Caption("No money messages found yet.")
        } else {
            val fraction = diagnostics.recognised.toFloat() / diagnostics.moneyMessages
            RowTitle("${diagnostics.recognised} of ${diagnostics.moneyMessages} money messages understood")
            ShareBar(fraction)
            Caption(
                if (diagnostics.unrecognised == 0) "Everything was understood."
                else "${diagnostics.unrecognised} shown as plain text",
                Modifier.padding(top = Spacing.sm)
            )
            if (diagnostics.unrecognised > 0) LearnMore("Share a report as a file, with numbers, names and links masked, so these messages can be taught.")
            AppButton(
                text = "Share report",
                onClick = { onIntent(Intent.ShareDiagnostics) },
                style = ButtonStyle.OUTLINE,
                enabled = diagnostics.unrecognised > 0,
                modifier = Modifier.padding(top = Spacing.md)
            )
        }
    }
    LogoListCard(onExport = { onIntent(Intent.ExportLogoList) })
}

/** Settings, Alerts: reminders, the morning digest, code buttons, heads-up alerts and code sharing. */
@Composable
internal fun AlertsGroup(state: State, onIntent: (Intent) -> Unit) {
    SectionCard("Reminders and alerts") {
        CodeAlertStatus(
            switchedOn = state.settings.liveAlerts, readingPaused = state.settings.readingPaused,
            onTurnOn = { onIntent(Intent.SetLiveAlerts(true)) }, onResume = { onIntent(Intent.SetReadingPaused(false)) },
            onSendTest = { onIntent(Intent.SendTestCodeAlert) }
        )
        MorningDigestToggle(enabled = state.settings.morningDigest, onChange = { onIntent(Intent.SetMorningDigest(it)) })
        BalanceRefreshSetting(
            enabled = state.settings.refreshBalancesBeforeDigest, digestOn = state.settings.morningDigest, accounts = state.accounts,
            onChange = { onIntent(Intent.SetRefreshBalances(it)) }, modifier = Modifier.padding(top = Spacing.md)
        )
        LiveAlertsToggle(enabled = state.settings.liveAlerts, onChange = { onIntent(Intent.SetLiveAlerts(it)) }, modifier = Modifier.padding(top = Spacing.md))
        Box(Modifier.padding(top = Spacing.md)) {
            MorningDigestToggle(
                enabled = state.settings.weeklySummary, onChange = { onIntent(Intent.SetWeeklySummary(it)) },
                title = "Weekly summary", description = "Sunday at about 9 AM: the week's spending and what is due next"
            )
        }
        Box(Modifier.padding(top = Spacing.md)) {
            MorningDigestToggle(
                enabled = state.settings.headsUp && state.settings.liveAlerts, onChange = { onIntent(Intent.SetHeadsUp(it)) },
                title = "Heads-up alerts", description = "Unusual payments and low balances",
                learnMore = "A quiet note when a payment is far above usual or leaves an account low. Needs the Copy-code and Pay buttons above to be on."
            )
        }
        var floor by remember { mutableStateOf(state.settings.lowBalanceFloor?.toPlainString().orEmpty()) }
        com.zyke.message.presentation.common.FormField(
            "Low balance floor", floor, { floor = it; onIntent(Intent.SetLowBalanceFloor(it)) },
            modifier = Modifier.padding(top = Spacing.md), placeholder = "None", prefix = "\u20b9",
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Done
        )
        Caption("A \"Your day\" widget is in the widget list", Modifier.padding(top = Spacing.md), maxLines = 2)
    }
    CodeSharingEntry()
}

/** Settings, Privacy: hidden amounts, unlocking them, screenshots, the app lock and pausing reading. */
@Composable
internal fun PrivacyGroup(state: State, onIntent: (Intent) -> Unit) {
    SectionCard("Privacy") {
        Caption("Messages stay on this phone", maxLines = 2)
        val reveal = com.zyke.message.presentation.common.LocalAmountReveal.current
        val screenLock = LocalContext.current.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true
        ToggleRow(
            title = "Hide amounts until tapped",
            description = "Money shows as dots, everywhere",
            learnMore = "Every money amount in the app shows as dots, including in messages and notifications. Tap one to show them for a short while.",
            checked = state.settings.hideAmounts,
            // Showing money for good needs the screen lock, like showing it for a minute does.
            onCheckedChange = { on ->
                if (on) onIntent(Intent.SetHideAmounts(true))
                else reveal.runWhenRevealed { onIntent(Intent.SetHideAmounts(false)) }
            },
            modifier = Modifier.padding(top = Spacing.md)
        )
        ToggleRow(
            title = "Ask to unlock amounts",
            description = if (screenLock) "Fingerprint, face or screen lock first" else "Needs a screen lock on the phone",
            learnMore = if (screenLock) "Your fingerprint, face, PIN, pattern or password is asked before hidden amounts are shown."
            else "Your phone has no screen lock, so a tap shows amounts for 5 seconds. Set a screen lock in the phone's settings to turn this on.",
            checked = state.settings.authForAmounts && screenLock,
            onCheckedChange = { on ->
                if (!screenLock) return@ToggleRow
                if (on) onIntent(Intent.SetAuthForAmounts(true))
                else reveal.runWhenRevealed { onIntent(Intent.SetAuthForAmounts(false)) }
            },
            modifier = Modifier.padding(top = Spacing.md)
        )
        if (state.settings.hideAmounts) {
            Caption("HIDE AMOUNTS AGAIN", Modifier.padding(top = Spacing.lg))
            com.zyke.message.presentation.common.ChoiceCards(
                choices = com.zyke.message.domain.privacy.RevealDuration.entries.map {
                    com.zyke.message.presentation.common.Choice(it, it.label, it.description)
                },
                selected = state.settings.revealDuration,
                onSelect = { onIntent(Intent.SetRevealDuration(it)) },
                modifier = Modifier.padding(top = Spacing.sm)
            )
            LearnMore("How long amounts stay shown after you unlock them. Without a screen lock a tap always shows them for 5 seconds.")
        }
        ToggleRow(
            title = "Block screenshots",
            description = "Also hides the recent-apps view",
            checked = state.settings.screenProtection,
            onCheckedChange = { onIntent(Intent.SetScreenProtection(it)) },
            modifier = Modifier.padding(top = Spacing.md)
        )
        AppLockToggle(enabled = state.settings.appLock, onChange = { onIntent(Intent.SetAppLock(it)) }, modifier = Modifier.padding(top = Spacing.md))
        ToggleRow(
            title = "Pause reading messages",
            description = "Stops reading until you carry on",
            learnMore = "Stops reading your messages and listening for new ones. What was already read stays, and you can carry on any time.",
            checked = state.settings.readingPaused,
            // Carrying on looks at what arrived while paused.
            onCheckedChange = { paused -> onIntent(if (paused) Intent.SetReadingPaused(true) else Intent.ResumeReading) },
            modifier = Modifier.padding(top = Spacing.md)
        )
    }
}

/** Settings, Appearance: theme, colour, launcher icon, home layout, feel, performance and the dialer. */
@Composable
internal fun AppearanceGroup(state: State, onIntent: (Intent) -> Unit) {
    SectionCard("Theme") {
        com.zyke.message.presentation.common.ChoiceCards(
            choices = ThemeMode.entries.map { com.zyke.message.presentation.common.Choice(it, it.label) },
            selected = state.settings.themeMode,
            onSelect = { onIntent(Intent.SetThemeMode(it)) }
        )
        LearnMore("Automatic follows your phone. True black is pure black, easy on OLED screens.")
        Caption("COLOUR", Modifier.padding(top = Spacing.lg))
        var picking by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
        val customSeed = state.settings.customAccent
        com.zyke.message.presentation.theme.AccentSwatches(
            selected = state.settings.accent,
            onSelect = { onIntent(Intent.SetAccent(it)) },
            modifier = Modifier.padding(top = Spacing.sm),
            customAccent = customSeed,
            onCustom = { picking = true },
            defaultSwatch = phoneColours(),
            defaultLabel = "Your phone's colours"
        )
        LearnMore("The first follows your wallpaper colours (Material You), like the rest of your phone. The ring is your own colour.")
        val demoOn = com.zyke.message.domain.demo.AppDemo.active
        if (!demoOn) Caption("APP ICON", Modifier.padding(top = Spacing.lg))
        val context = LocalContext.current
        var pendingIcon by rememberSaveable { mutableStateOf<String?>(null) }
        // The launcher icon is the phone's, not the demo's: Demo mode leaves it alone.
        if (!demoOn) {
            com.zyke.message.presentation.theme.AppIconChoices(
                selected = state.settings.appIcon,
                onSelect = { if (it != state.settings.appIcon) pendingIcon = it.id },
                modifier = Modifier.padding(top = Spacing.sm)
            )
            LearnMore("The colour of the icon on your home screen. Only these colours are possible: Android cannot recolour an icon freely.")
        }
        pendingIcon?.let { id ->
            val icon = com.zyke.message.domain.model.AppIconChoice.fromStored(id)
            com.zyke.message.presentation.common.ConfirmDialog(
                title = "Change app icon to ${icon.label}?",
                body = "Your launcher may take a few seconds to update, and some launchers close the app or move the icon.",
                confirmLabel = "Change icon",
                destructive = false,
                onConfirm = {
                    onIntent(Intent.SetAppIcon(icon))
                    AppIconSwitcher.applyAsync(context, icon)
                    pendingIcon = null
                },
                onDismiss = { pendingIcon = null }
            )
        }
        if (picking) {
            CustomAccentSheet(
                initial = customSeed,
                onSave = { onIntent(Intent.SetCustomAccent(it)); picking = false },
                onReset = { onIntent(Intent.SetAccent(com.zyke.message.domain.model.AccentColor.DEFAULT)); picking = false },
                onDismiss = { picking = false }
            )
        }
    }
    com.zyke.message.presentation.home.HomeLayoutEntry()
    SectionCard("Feel") {
        ToggleRow(
            title = "Haptic feedback",
            description = "A light tick on switches, a firmer one on deletes",
            learnMore = "A light tick when you flip a switch or choose an option, and a firmer one when you confirm something that cannot be undone.",
            checked = state.settings.hapticFeedback,
            onCheckedChange = { onIntent(Intent.SetHapticFeedback(it)) }
        )
    }
    PerformanceCard(state.settings.performanceMode) { onIntent(Intent.SetPerformanceMode(it)) }
    DialerSettingsSection(state, onIntent)
}

/** Settings, About: exporting data, backups, clearing data, the version and the legal pages. */
@Composable
internal fun AboutGroup(
    versionName: String,
    onIntent: (Intent) -> Unit,
    onDeleteAll: () -> Unit,
    onOpenGroup: (SettingsGroup) -> Unit
) {
    SectionCard("Take your data with you") {
        Caption("Nothing leaves the phone unless you share the file yourself.", maxLines = 2)
        AppButton(
            text = "Export transactions (spreadsheet)",
            onClick = { onIntent(Intent.ExportTransactions) },
            style = ButtonStyle.OUTLINE,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.md)
        )
        Caption("The transactions read so far. Message text is not included.", Modifier.padding(top = Spacing.xs), maxLines = 2)
        AppButton(
            text = "Export my setup",
            onClick = { onIntent(Intent.ExportSetup) },
            style = ButtonStyle.OUTLINE,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.md)
        )
        Caption("Plan, limits, cards, goals, reminders, events and entries you added.", Modifier.padding(top = Spacing.xs), maxLines = 2)
    }
    val demo = com.zyke.message.domain.demo.AppDemo.active
    androidx.compose.foundation.layout.Box(Modifier.tourAnchor(TourAnchor.SETTINGS_BACKUP)) {
        if (demo) com.zyke.message.presentation.demo.DemoBackupNote() else com.zyke.message.presentation.backup.AutoBackupCard()
    }
    if (!demo) BackupCard()
    SectionCard("Clear data") {
        Caption("Reset keeps your messages. Delete removes everything saved here.", maxLines = 2)
        AppButton(
            text = "Reset marks and budgets",
            onClick = { onIntent(Intent.AskReset) },
            style = ButtonStyle.OUTLINE,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.md)
        )
        if (!demo) {
            AppButton(
                text = "Delete all my data",
                onClick = onDeleteAll,
                style = ButtonStyle.OUTLINE,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm)
            )
        }
    }
    SectionCard("About") {
        VersionRow(versionName)
        if (!demo) ShareLogsLink()
        Caption("Plus Jakarta Sans, SIL Open Font License 1.1", Modifier.padding(top = Spacing.xs))
        TextButton(onClick = { onOpenGroup(SettingsGroup.LEGAL) }) { Text("Privacy and terms") }
        TextButton(onClick = { onOpenGroup(SettingsGroup.LICENCES) }) { Text("Open-source licences") }
    }
}

/** The phone's own accent (Material You) for the first colour swatch, where the phone has one (Android 12 and later). */
@Composable
private fun phoneColours(): Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>? {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return null
    val dark = com.zyke.message.presentation.theme.isDarkScheme()
    val scheme = com.zyke.message.presentation.suite.systemScheme(LocalContext.current, dark)
    return scheme.primary to scheme.onPrimary
}
