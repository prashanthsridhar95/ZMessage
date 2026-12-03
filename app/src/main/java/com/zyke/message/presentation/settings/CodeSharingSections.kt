package com.zyke.message.presentation.settings

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.device.AppCodeAlerts
import com.zyke.message.domain.device.CodeSharingProblem
import com.zyke.message.domain.sharing.CodeSharing
import com.zyke.message.domain.sharing.PhoneNumbers
import com.zyke.message.domain.sharing.SeenCodes
import com.zyke.message.domain.sharing.ShareSources
import com.zyke.message.domain.sharing.ShareWindow
import com.zyke.message.domain.sharing.TrustedContacts
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ChipOption
import com.zyke.message.presentation.common.Chips
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.TimeField
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle
import com.zyke.message.presentation.settings.CodeSharingContract.Intent as CodeIntent
import java.time.LocalTime
import kotlinx.coroutines.launch

/** What it is, and the care it needs. */
@Composable
internal fun CodeSharingIntro(shared: CodeSharingContract.State) {
    FintechCard {
        RowTitle("Pass a login code on, automatically")
        Caption(
            "When a login code from a sender you chose arrives on this phone, it is texted to the people you choose, so they can sign in while you are asleep or busy.",
            Modifier.padding(top = 4.dp), maxLines = 6
        )
    }
    FintechCard {
        RowTitle("Only add people you trust", color = MaterialTheme.colorScheme.error)
        Caption(
            "Anyone who gets a code can sign in to that account while it works. Only the code and the service name are sent, never the message. " +
                "Bank, UPI, card, payment, government, insurance and phone-company codes are never sent. " +
                "The texts go from your SIM and your mobile plan may charge for them.",
            Modifier.padding(top = 4.dp), maxLines = 10
        )
        SeeWhatIsSentLink()
    }

    FintechCard {
        RowTitle("How it works")
        Caption(
            "Choose any sender from the codes you've received. Bank and payment codes are never shared. " +
                "Some services send codes by email or in-app instead of SMS, which Zyke can't see.",
            Modifier.padding(top = 4.dp), maxLines = 6
        )
    }
}

/** The master switch. */
@Composable
internal fun CodeSharingSwitch(viewModel: CodeSharingViewModel, shared: CodeSharingContract.State, perms: SharePermissions) {
    val rules = shared.rules
    val granted = perms.granted
    val needed = perms.needed
    val askToTurnOn = perms.askToTurnOn
    val turnOn = perms.turnOn
    FintechCard {
        ToggleRow(
            title = "Share codes",
            description = "Off until you switch it on. Asks to receive and send texts.",
            checked = rules.enabled,
            onCheckedChange = { wanted ->
                when {
                    !wanted -> {
                        viewModel.onIntent(CodeIntent.SetEnabled(false))
                        AppCodeAlerts.refreshReceiver()
                    }
                    granted(Manifest.permission.RECEIVE_SMS) && granted(Manifest.permission.SEND_SMS) -> turnOn()
                    else -> askToTurnOn.launch(needed)
                }
            }
        )
    }
}

/** Is it going to work? One line, and the button that fixes it. */
@Composable
internal fun CodeSharingStatusCard(viewModel: CodeSharingViewModel, shared: CodeSharingContract.State, ui: CodeSharingUi, perms: SharePermissions) {
    val rules = shared.rules
    val seen = shared.seen
    val lastReceiverAt = shared.lastReceiverAt
    val now by ui.now
    var recheck by ui.recheck
    val sharing by ui.sharing
    val needed = perms.needed
    val askToFix = perms.askToFix
    if (rules.enabled) {
        val facts = remember(rules, shared.readingPaused, recheck, now) { viewModel.facts(now) }
        val problem = com.zyke.message.domain.device.CodeSharingHealth.problem(facts)
        val title: String
        val detail: String
        val action: String?
        val run: () -> Unit
        when (problem) {
            null -> {
                title = "Ready"
                detail = "A code from a sender you chose will be sent to ${rules.activePeople} ${if (rules.activePeople == 1) "person" else "people"}, within a few minutes of arriving."
                action = null; run = {}
            }
            CodeSharingProblem.SWITCHED_OFF -> { title = "Off"; detail = ""; action = null; run = {} }
            CodeSharingProblem.NOBODY_ADDED -> { title = "Add someone"; detail = "Nothing is sent until you add at least one person."; action = null; run = {} }
            CodeSharingProblem.READING_PAUSED -> {
                title = "Paused: reading is paused"; detail = "Reading messages is paused in Privacy and security, so new codes are not seen."
                action = "Resume reading"; run = { viewModel.onIntent(CodeIntent.ResumeReading) }
            }
            CodeSharingProblem.PAUSED -> {
                title = "Off for now"; detail = "Paused until ${DisplayFormatters.time(rules.pausedUntil)}."
                action = "Resume sharing"; run = { viewModel.onIntent(CodeIntent.SetPausedUntil(0L)) }
            }
            CodeSharingProblem.CANNOT_HEAR_TEXTS -> {
                title = "Cannot hear new texts"; detail = "Allow SMS access so a code can be seen the moment it arrives."
                action = "Allow SMS access"; run = { askToFix.launch(needed) }
            }
            CodeSharingProblem.CANNOT_SEND_TEXTS -> {
                title = "Cannot send texts"; detail = "Allow sending texts so a code can be passed on."
                action = "Allow sending texts"; run = { askToFix.launch(needed) }
            }
            CodeSharingProblem.RECEIVER_OFF -> {
                title = "Not listening yet"; detail = "The part that hears new texts is switched off."
                action = "Fix"; run = { AppCodeAlerts.refreshReceiver(); recheck += 1 }
            }
        }
        FintechCard {
            RowTitle(title, color = if (problem == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
            if (detail.isNotEmpty()) Caption(detail, Modifier.padding(top = 4.dp), maxLines = 4)
            Caption(
                if (lastReceiverAt > 0L) "Last text seen by the receiver: " + DisplayFormatters.listStamp(lastReceiverAt)
                else "No text has reached the receiver yet since you switched this on",
                Modifier.padding(top = 4.dp), maxLines = 3
            )
            if (action != null) AppButton(action, run, Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
}

/** The people codes are passed on to, each with what they get. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CodeSharingPeople(viewModel: CodeSharingViewModel, shared: CodeSharingContract.State, ui: CodeSharingUi, perms: SharePermissions) {
    val rules = shared.rules
    var editing by ui.editing
    var testing by ui.testing
    var pendingTest by ui.pendingTest
    var pendingCode by ui.pendingCode
    var codeTesting by ui.codeTesting
    var codeTestService by ui.codeTestService
    val granted = perms.granted
    val askToTest = perms.askToTest
    Text("People", Modifier.padding(start = 4.dp, top = 8.dp).heading(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
    if (rules.contacts.isEmpty()) {
        FintechCard {
            RowTitle("Nobody added yet", color = MaterialTheme.colorScheme.onSurface)
            Caption("Add the people who share your account. You choose which senders each one gets.", Modifier.padding(top = 4.dp), maxLines = 3)
        }
    }
    rules.contacts.forEach { person ->
        androidx.compose.runtime.key(person.id) {
            FintechCard {
                ToggleRow(
                    title = person.name,
                    description = PhoneNumbers.mask(person.number) + if (person.enabled) "" else " · off",
                    checked = person.enabled,
                    onCheckedChange = { viewModel.onIntent(CodeIntent.SetContactEnabled(person.id, it)) }
                )
                val labels = if (person.everyCode) listOf("Every code")
                else ShareSources.all(rules.sources).filter { it.id in person.services }.map { it.label }
                if (person.everyCode) {
                    Caption(
                        "Gets every code from any sender, bank and payment codes included", Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.error, maxLines = 3
                    )
                }
                val perRow = evenRowSize(labels.size)
                SeenCodes.noServicesWarning(person, rules.sources)?.let { warning ->
                    Caption(warning, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error, maxLines = 3)
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = perRow
                ) { labels.forEach { ServiceTag(it) } }
                ResponsiveRow(Modifier.fillMaxWidth().padding(top = 12.dp), spacing = 8.dp) {
                    AppButton("Edit", { editing = person.id }, Modifier.cell(), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
                    AppButton(
                        "Test message",
                        { if (granted(Manifest.permission.SEND_SMS)) testing = person.id else { pendingTest = person.id; pendingCode = false; askToTest.launch(Manifest.permission.SEND_SMS) } },
                        Modifier.cell(), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT
                    )
                }
                AppButton(
                    "Send a test code",
                    {
                        codeTestService = ShareSources.all(rules.sources).firstOrNull { it.id in person.services && !it.isPhone }?.id
                            ?: ShareSources.builtIns.first().id.takeIf { person.everyCode }
                        if (granted(Manifest.permission.SEND_SMS)) codeTesting = person.id else { pendingTest = person.id; pendingCode = true; askToTest.launch(Manifest.permission.SEND_SMS) }
                    },
                    Modifier.fillMaxWidth().padding(top = 8.dp), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT,
                    enabled = person.everyCode || SeenCodes.noServicesWarning(person, rules.sources) == null &&
                        ShareSources.all(rules.sources).any { it.id in person.services && !it.isPhone }
                )
            }
        }
    }
    AppButton(
        if (rules.contacts.isEmpty()) "Add a person" else "Add another person",
        { editing = NEW },
        Modifier.fillMaxWidth(),
        style = if (rules.contacts.isEmpty()) ButtonStyle.PRIMARY else ButtonStyle.OUTLINE,
        enabled = rules.contacts.size < TrustedContacts.MAX_PEOPLE
    )
}

/** The senders chosen from the codes received. */
@Composable
internal fun CodeSharingSenders(shared: CodeSharingContract.State, ui: CodeSharingUi) {
    val rules = shared.rules
    var picking by ui.picking
    var pickFor by ui.pickFor
    var renaming by ui.renaming
    var renameText by ui.renameText
    var removing by ui.removing
    Text("Senders", Modifier.padding(start = 4.dp, top = 8.dp).heading(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
    FintechCard {
        RowTitle("Choose any sender")
        Caption(
            "Pick from the senders that texted you a login code in the last 90 days. Bank and payment senders are listed but can't be chosen.",
            Modifier.padding(top = 4.dp), maxLines = 4
        )
        if (rules.contacts.isEmpty()) {
            Caption("Add a person first, then choose what they get.", Modifier.padding(top = 8.dp), maxLines = 2)
        }
        AppButton(
            "Choose from codes you've received",
            { pickFor = rules.contacts.firstOrNull { it.enabled }?.id ?: rules.contacts.firstOrNull()?.id; picking = true },
            Modifier.fillMaxWidth().padding(top = 12.dp), style = ButtonStyle.OUTLINE, enabled = rules.contacts.isNotEmpty()
        )
        if (rules.sources.isNotEmpty()) {
            Caption("Your senders", Modifier.padding(top = 16.dp), maxLines = 1)
            rules.sources.sortedBy { it.label.lowercase() }.forEach { source ->
                androidx.compose.runtime.key(source.id) {
                    val people = rules.contacts.count { source.id in it.services }
                    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        RowTitle(source.label)
                        Caption(
                            (if (source.isPhone) "A phone number" else source.header.ifEmpty { source.key }) + " \u00b7 " +
                                if (people == 0) "nobody yet" else "$people ${if (people == 1) "person" else "people"}",
                            maxLines = 2
                        )
                        ResponsiveRow(Modifier.fillMaxWidth().padding(top = 4.dp), spacing = 8.dp) {
                            AppButton("Rename", { renameText = source.label; renaming = source.id }, Modifier.cell(), style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
                            AppButton("Remove", { removing = source.id }, Modifier.cell(), style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
                        }
                    }
                }
            }
        }
    }
}

/** Quick pause, hours and the name the texts carry. */
@Composable
internal fun CodeSharingPauseAndHours(viewModel: CodeSharingViewModel, shared: CodeSharingContract.State, ui: CodeSharingUi) {
    val rules = shared.rules
    var now by ui.now
    val sharing by ui.sharing
    if (rules.enabled) {
        FintechCard {
            RowTitle("Quick pause", color = MaterialTheme.colorScheme.onSurface)
            val paused = CodeSharing.isPaused(rules, now)
            Caption(
                if (paused) "Off until ${DisplayFormatters.time(rules.pausedUntil)}. Codes that arrive meanwhile are not sent later."
                else "Switch sharing off for a while, then it carries on by itself.",
                Modifier.padding(top = 4.dp), maxLines = 3
            )
            Chips(
                CodeSharing.pauseHours.map { ChipOption("Off for ${if (it == 1) "1 hour" else "$it hours"}", false) } +
                    (if (paused) listOf(ChipOption("Resume now", false)) else emptyList()),
                onSelect = { index ->
                    val hours = CodeSharing.pauseHours.getOrNull(index)
                    if (hours != null) viewModel.onIntent(CodeIntent.SetPausedUntil(CodeSharing.pausedUntil(System.currentTimeMillis(), hours))) else viewModel.onIntent(CodeIntent.SetPausedUntil(0L))
                    now = System.currentTimeMillis()
                },
                modifier = Modifier.padding(top = 12.dp)
            )
        }
        FintechCard {
            val window = rules.window
            ToggleRow(
                title = "Only at certain hours",
                description = if (window == null) "Any time of day" else "Only from ${window.label()}",
                checked = window != null,
                onCheckedChange = { on -> viewModel.onIntent(CodeIntent.SetWindow(if (on) ShareWindow(22 * 60, 8 * 60) else null)) }
            )
            if (window != null) {
                ResponsiveRow(Modifier.fillMaxWidth().padding(top = 12.dp), spacing = 12.dp) {
                    TimeField("From", LocalTime.of(window.startMinute / 60, window.startMinute % 60), { picked ->
                        if (picked != null) viewModel.onIntent(CodeIntent.SetWindow(ShareWindow(picked.hour * 60 + picked.minute, window.endMinute)))
                    }, Modifier.cell())
                    TimeField("Until", LocalTime.of(window.endMinute / 60, window.endMinute % 60), { picked ->
                        if (picked != null) viewModel.onIntent(CodeIntent.SetWindow(ShareWindow(window.startMinute, picked.hour * 60 + picked.minute)))
                    }, Modifier.cell())
                }
                Caption("A window can run past midnight, like 10:00 PM to 8:00 AM.", Modifier.padding(top = 8.dp), maxLines = 2)
            }
        }
        FintechCard {
            var name by rememberSaveable { mutableStateOf(rules.senderName) }
            FormField(
                "Your name in the message", name, { name = it; viewModel.onIntent(CodeIntent.SetSenderName(it)) },
                placeholder = "Zyke",
                supporting = "They see: “" + sampleText(name) + "”",
                capitalization = KeyboardCapitalization.Words
            )
        }
    }
}
