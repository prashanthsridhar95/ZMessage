package com.zyke.message.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.sharing.CodeSharing
import com.zyke.message.domain.sharing.PhoneNumbers
import com.zyke.message.domain.sharing.ReceivedCodeSenders
import com.zyke.message.domain.sharing.SeenCodes
import com.zyke.message.domain.sharing.ShareSources
import com.zyke.message.domain.sharing.ShareTestResult
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ChipOption
import com.zyke.message.presentation.common.Chips
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.LocalAppSnackbar
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.settings.CodeSharingContract.Intent as CodeIntent
import kotlinx.coroutines.launch

/** The clearing confirmation, the person editor and the share-this-sender dialog. */
@Composable
internal fun CodeSharingDialogsA(viewModel: CodeSharingViewModel, shared: CodeSharingContract.State, ui: CodeSharingUi, perms: SharePermissions) {
    val rules = shared.rules
    val log = shared.log
    val seen = shared.seen
    var now by ui.now
    var editing by ui.editing
    var clearing by ui.clearing
    var sharing by ui.sharing
    var shareTargets by ui.shareTargets
    val say = perms.say
    val scope = rememberCoroutineScope()
    val snackbar = LocalAppSnackbar.current
    if (clearing != 0) {
        val seenList = clearing == 1
        com.zyke.message.presentation.common.ConfirmDialog(
            title = if (seenList) "Clear the list of texts seen?" else "Clear the log of codes passed on?",
            body = if (seenList) "The senders listed here are forgotten, and with them the one-tap way to share one. Senders you already chose stay."
            else "Every line of what was passed on, to whom and when, is removed. Nothing is sent again.",
            confirmLabel = "Clear",
            onConfirm = { if (seenList) viewModel.onIntent(CodeIntent.ClearSeen) else viewModel.onIntent(CodeIntent.ClearLog); clearing = 0 },
            onDismiss = { clearing = 0 }
        )
    }
    editing?.let { id ->
        val initial = rules.contacts.firstOrNull { it.id == id }
        if (id == NEW || initial != null) {
            PersonSheet(
                initial = initial,
                everyone = rules.contacts,
                sources = rules.sources,
                now = now,
                onDismiss = { editing = null },
                onSave = { contact, created ->
                    created.forEach { viewModel.onIntent(CodeIntent.AddSource(it)) }
                    viewModel.onIntent(CodeIntent.SaveContact(contact))
                    editing = null
                },
                onRemove = if (initial == null) null else {
                    {
                        viewModel.onIntent(CodeIntent.RemoveContact(initial.id))
                        editing = null
                        undoRemove(scope, snackbar, initial) { viewModel.onIntent(CodeIntent.SaveContact(initial)) }
                    }
                }
            )
        } else editing = null
    }
    sharing?.let { id ->
        val row = seen.firstOrNull { it.id == id }
        val candidate = row?.let { SeenCodes.shareable(it, rules.sources) }
        if (row == null || candidate == null) sharing = null else {
            val chosen = rules.contacts.filter { it.id in shareTargets }
            val problem = ShareSources.problem(candidate.key, candidate.label, rules.sources)
            AlertDialog(
                onDismissRequest = { sharing = null },
                title = { Text("Share ${candidate.label} codes?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            if (rules.contacts.isEmpty()) "Add a person first, then choose what they get."
                            else if (problem != null) ShareSources.explain(problem)
                            else "A login code from \u201c${row.header}\u201d will be texted to the people you tick, as \u201c${candidate.label} code\u201d: " +
                                "only the code and the name, never the message. Bank and payment texts are still never sent."
                        )
                        rules.contacts.forEach { person ->
                            androidx.compose.runtime.key(person.id) {
                                ServiceChoice(
                                    person.name, person.id in shareTargets,
                                    { on -> shareTargets = if (on) (shareTargets + person.id).distinct() else shareTargets - person.id },
                                    Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    AppButton("Share with ${chosen.size}", {
                        if (problem == null && chosen.isNotEmpty()) {
                            viewModel.onIntent(CodeIntent.AddSource(candidate))
                            chosen.forEach { viewModel.onIntent(CodeIntent.SaveContact(it.copy(services = it.services + candidate.id))) }
                            say("${candidate.label} codes will go to ${chosen.joinToString { it.name }}")
                        }
                        sharing = null
                    }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT, enabled = problem == null && chosen.isNotEmpty())
                },
                dismissButton = { AppButton("Cancel", { sharing = null }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT) }
            )
        }
    }
}

/** Renaming and removing a sender, choosing senders, and the two test sends. */
@Composable
internal fun CodeSharingDialogsB(viewModel: CodeSharingViewModel, shared: CodeSharingContract.State, ui: CodeSharingUi, perms: SharePermissions) {
    val rules = shared.rules
    var now by ui.now
    var testing by ui.testing
    var codeTesting by ui.codeTesting
    var codeTestService by ui.codeTestService
    var picking by ui.picking
    var pickFor by ui.pickFor
    var renaming by ui.renaming
    var renameText by ui.renameText
    var removing by ui.removing
    val say = perms.say
    val scope = rememberCoroutineScope()
    val haptics = com.zyke.message.presentation.motion.rememberHaptics()
    renaming?.let { id ->
        val source = rules.sources.firstOrNull { it.id == id }
        if (source == null) renaming = null else {
            AlertDialog(
                onDismissRequest = { renaming = null },
                title = { Text("Rename ${source.label}") },
                text = {
                    FormField(
                        "Name in the text", renameText, { renameText = it }, placeholder = "JioHotstar",
                        supporting = "They see: \u201c" + CodeSharing.text(source.copy(label = ShareSources.cleanLabel(renameText).ifEmpty { source.label }), "482913", rules.senderName) + "\u201d",
                        capitalization = KeyboardCapitalization.Words
                    )
                },
                confirmButton = {
                    AppButton("Save", { viewModel.onIntent(CodeIntent.RenameSource(id, renameText)); renaming = null }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT, enabled = ShareSources.cleanLabel(renameText).isNotEmpty())
                },
                dismissButton = { AppButton("Cancel", { renaming = null }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT) }
            )
        }
    }
    removing?.let { id ->
        val source = rules.sources.firstOrNull { it.id == id }
        if (source == null) removing = null else {
            val people = rules.contacts.count { id in it.services }
            com.zyke.message.presentation.common.ConfirmDialog(
                title = "Remove ${source.label}?",
                body = if (people == 0) "It leaves your list of senders. Nothing is sent for it."
                else "It stops being sent to $people ${if (people == 1) "person" else "people"}. Their other senders stay.",
                confirmLabel = "Remove",
                onConfirm = { haptics.reject(); viewModel.onIntent(CodeIntent.RemoveSource(id)); removing = null },
                onDismiss = { removing = null }
            )
        }
    }
    if (picking) {
        val person = rules.contacts.firstOrNull { it.id == pickFor } ?: rules.contacts.firstOrNull()
        if (person == null) picking = false else {
            val received by rememberReceivedSenders(true, rules.sources)
            ReceivedSendersSheet(
                title = "Choose from codes you've received",
                subtitle = "For ${person.name}",
                senders = received,
                selected = person.services,
                now = now,
                onToggle = { sender, on ->
                    val source = ReceivedCodeSenders.sourceFor(sender, rules.sources)
                    if (source != null) {
                        if (on) viewModel.onIntent(CodeIntent.AddSource(source))
                        viewModel.onIntent(CodeIntent.SaveContact(person.copy(services = if (on) person.services + source.id else person.services - source.id)))
                    }
                },
                onDismiss = { picking = false },
                header = if (rules.contacts.size < 2) null else {
                    {
                        Chips(rules.contacts.map { ChipOption(it.name, it.id == person.id) }, onSelect = { index -> pickFor = rules.contacts[index].id })
                    }
                }
            )
        }
    }
    codeTesting?.let { id ->
        val person = rules.contacts.firstOrNull { it.id == id }
        if (person == null) codeTesting = null else {
            val choices = ShareSources.all(rules.sources).filter { it.id in person.services && !it.isPhone }
            val chosen = codeTestService ?: choices.firstOrNull()?.id
            AlertDialog(
                onDismissRequest = { codeTesting = null },
                title = { Text("Send a test code to ${person.name}?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Chips(choices.map { ChipOption(it.label, it.id == chosen) }, onSelect = { index -> codeTestService = choices[index].id })
                        Text(
                            "A made-up code goes through the same steps as a real one and is texted from your SIM to ${PhoneNumbers.mask(person.number)}: " +
                                "\u201cZyke TEST - ${ShareSources.find(chosen.orEmpty(), rules.sources)?.label ?: "Netflix"} code ${CodeSharing.TEST_CODE}\u201d. " +
                                "It follows your pause, hours and switches. Your mobile plan may charge for it."
                        )
                    }
                },
                confirmButton = {
                    AppButton("Send test code", {
                        val service = chosen
                        codeTesting = null
                        if (service != null) {
                            scope.launch { say(viewModel.sendTestCode(person, service)) }
                        }
                    }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT, enabled = chosen != null)
                },
                dismissButton = { AppButton("Cancel", { codeTesting = null }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT) }
            )
        }
    }
    testing?.let { id ->
        val person = rules.contacts.firstOrNull { it.id == id }
        if (person == null) testing = null else {
            AlertDialog(
                onDismissRequest = { testing = null },
                title = { Text("Send a test message to ${person.name}?") },
                text = {
                    Text(
                        "This sends a real text from your SIM to ${PhoneNumbers.mask(person.number)}: “${CodeSharing.TEST_TEXT}”. " +
                            "It holds no code. Your mobile plan may charge for it."
                    )
                },
                confirmButton = {
                    AppButton("Send test", {
                        testing = null
                        scope.launch {
                            val result = viewModel.sendTest(person)
                            say(
                                when (result) {
                                    ShareTestResult.QUEUED -> "Test message sent to ${person.name}"
                                    ShareTestResult.TOO_SOON -> "A test was just sent: wait a minute"
                                    ShareTestResult.NO_PERMISSION -> "Allow sending texts first"
                                    ShareTestResult.FAILED -> "Couldn't send the test message"
                                }
                            )
                        }
                    }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
                },
                dismissButton = { AppButton("Cancel", { testing = null }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT) }
            )
        }
    }
}

