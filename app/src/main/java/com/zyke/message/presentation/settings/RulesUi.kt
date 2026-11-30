package com.zyke.message.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.categories.Rules
import com.zyke.message.domain.categories.TaughtRule
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.EmptyState
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.FormSheet
import com.zyke.message.presentation.common.PickField
import com.zyke.message.presentation.common.rememberLedgerActions
import com.zyke.message.presentation.ledger.LedgerContract.Intent
import com.zyke.message.presentation.ledger.LocalLedger
import com.zyke.message.presentation.dashboard.components.SectionCard
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle

/** "Your rules": what the person has taught the app about senders, receivers and single payments, to look at, change or forget. */
@Composable
internal fun RulesSection() {
    val ledger = LocalLedger.current
    val messages by remember(ledger) { ledger.messages() }.collectAsStateWithLifecycle(emptyList<ClassifiedMessage>())
    val taught by ledger.state.collectAsStateWithLifecycle()
    val overrides = taught.overrides
    val nicknames = taught.nicknames
    val pictures = taught.pictureKeys
    val words = taught.wordRules
    val actions = rememberLedgerActions()
    val customs = com.zyke.message.presentation.common.LocalCustomCategories.current
    val customState = taught.customCategories
    // Payees filed under one of the person's own categories are rules too (only those whose category still exists).
    val customAssignments = remember(customState) { customState.assignments.filterValues { id -> customState.categories.any { it.id == id } } }
    val view = remember(messages, overrides, nicknames, pictures, words, customAssignments) { Rules.describe(messages, overrides, nicknames, pictures, words, customAssignments) }
    val suggestions = remember(overrides, words) { Rules.suggestTokenRules(overrides, words) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var confirmForget by remember { mutableStateOf<TaughtRule?>(null) }
    val haptics = com.zyke.message.presentation.motion.rememberHaptics()

    if (view.isEmpty && suggestions.isEmpty()) {
        EmptyState("Nothing taught yet", "Rules appear when you file a payment or name a sender.", icon = com.zyke.message.R.drawable.baseline_list_24)
        return
    }
    suggestions.forEach { s ->
        SectionCard("Suggested rule") {
            RowTitle("Anything with \"${Rules.titleCase(s.token)}\" under ${s.category.displayString}?")
            Caption("You filed ${s.receivers} different receivers with that word there.", maxLines = 2)
            AppButton("Add rule", { ledger.onIntent(Intent.SetWordRule(s.token, s.category)) }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
        }
    }
    val payeeRules = view.rules.filter { it.payee }
    val senderRules = view.rules.filter { !it.payee }
    // The confirming tap in ConfirmDialog has already given the firmer buzz. A rule forgotten takes the name and every kind of category
    // away (a category of the person's own too) and comes back with Undo.
    val forget: (TaughtRule) -> Unit = { rule -> ledger.onIntent(Intent.Clear(listOf(rule.key), names = true, categories = true, undoText = "Rule forgotten")) }
    if (payeeRules.isNotEmpty()) {
        // What the person set for a person or shop they pay or are paid by; the sender's own rules are below.
        val shown = if (query.isBlank()) payeeRules else payeeRules.filter { it.label.contains(query.trim(), ignoreCase = true) || it.nickname?.contains(query.trim(), ignoreCase = true) == true }
        SectionCard("Payee rules") {
            Caption("For a person or shop you pay or are paid by. Rules for a sender are below.", maxLines = 2)
            if (payeeRules.size > SEARCH_FROM) FormField("Find a payee", query, { query = it }, placeholder = "Type a name")
            if (shown.isEmpty()) Caption("No payee matches \"${query.trim()}\"", maxLines = 2)
            shown.forEach { rule -> RuleRow(rule, customs, { editing = rule.key }, { confirmForget = rule }) }
        }
    }
    if (senderRules.isNotEmpty()) SectionCard("Senders") {
        senderRules.forEach { rule -> RuleRow(rule, customs, { editing = rule.key }, { confirmForget = rule }) }
    }
    if (view.tokenRules.isNotEmpty()) SectionCard("Word rules") {
        view.tokenRules.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    RowTitle("Anything with \"${Rules.titleCase(row.token)}\"")
                    Caption("${row.category.displayString} · ${count(row.affects)}", maxLines = 2)
                }
                AppButton("Delete", {
                    haptics.reject()
                    ledger.onIntent(Intent.ForgetWordRule(row.token, row.category))
                }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
            }
        }
    }
    if (view.singles.isNotEmpty()) SectionCard("Single payments") {
        view.singles.forEach { rule -> RuleRow(rule, customs, { editing = rule.key }, {
            haptics.reject()
            // A payment filed under one of the person's own categories is forgotten too, and comes back with Undo.
            ledger.onIntent(Intent.Clear(listOf(rule.key), names = true, categories = true, undoText = "Rule forgotten"))
        }) }
    }

    confirmForget?.let { rule ->
        com.zyke.message.presentation.common.ConfirmDialog(
            title = "Forget the rule for ${rule.label}?",
            body = "The category and name you gave it are forgotten for ${count(rule.affects)}; the picture stays. You can undo this right after.",
            confirmLabel = "Forget",
            onConfirm = { confirmForget = null; forget(rule) },
            onDismiss = { confirmForget = null }
        )
    }
    val open = (view.rules + view.singles).firstOrNull { it.key == editing }
    if (open != null) EditRuleSheet(
        rule = open,
        onSave = { category, name ->
            // A category picked here is a deliberate choice; a new name alone brings the category the name already has.
            val chosen = category?.takeIf { open.category != null && it != open.category }
            // A name can be given, changed or taken away here (empty); the sheet no longer needs a name to exist already.
            val newName = name?.trim().orEmpty()
            val rename = newName != open.nickname.orEmpty()
            if (chosen != null || rename) {
                val covered = if (open.key.startsWith("msg:")) open.key.removePrefix("msg:").toLongOrNull()?.let { setOf(it) } ?: emptySet()
                else messages.filter { com.zyke.message.domain.categories.CategoryKey.of(it) == open.key }.mapTo(HashSet()) { it.id }
                actions.edit(
                    com.zyke.message.domain.nickname.NamingEdits.Request(
                        listOf(com.zyke.message.domain.nickname.NamingEdits.Target(open.key, covered)),
                        if (rename) newName else null, chosen?.let { com.zyke.message.domain.nickname.CategoryChoice.of(it) }
                    ),
                    messages, pictures, customs,
                    copyPicture = { from, to -> ledger.onIntent(Intent.CopyPicture(from, to)) },
                    removePicture = { ledger.onIntent(Intent.RemovePicture(it)) },
                    summary = if (rename && newName.isEmpty()) "Name removed" else null
                )
            }
            editing = null
        },
        onDismiss = { editing = null }
    )
}

private const val SEARCH_FROM = 6

private fun count(n: Int) = if (n == 1) "1 message" else "$n messages"

@Composable
private fun RuleRow(rule: TaughtRule, customs: List<com.zyke.message.domain.model.CustomCategory>, onEdit: () -> Unit, onDelete: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        RowTitle(rule.label)
        val parts = buildList {
            rule.category?.let { add(it.displayString) }
            rule.customCategoryId?.let { id -> customs.firstOrNull { it.id == id }?.let { add(it.name) } }
            rule.nickname?.let { add("Called $it") }
            if (rule.hasPicture) add("Has a picture")
            add(count(rule.affects))
        }
        Caption(parts.joinToString(" · "), maxLines = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppButton("Edit", onEdit, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
            AppButton("Delete", onDelete, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
        }
    }
}

@Composable
private fun EditRuleSheet(rule: TaughtRule, onSave: (MessageCategory?, String?) -> Unit, onDismiss: () -> Unit) {
    var category by rememberSaveable { mutableStateOf(rule.category) }
    var name by rememberSaveable { mutableStateOf(rule.nickname.orEmpty()) }
    val categories = MessageCategory.assignable
    FormSheet(
        title = rule.label,
        onDismiss = onDismiss,
        primaryLabel = "Save",
        primaryEnabled = true,
        onPrimary = { onSave(category, name) }
    ) {
        if (rule.category != null) PickField(
            "Category", categories.map { it.displayString }, category?.displayString,
            onPick = { picked -> category = categories.firstOrNull { it.displayString == picked } }
        )
        FormField(
            "Name", name, { name = it }, placeholder = rule.label,
            supporting = if (rule.nickname != null) "Leave empty to show ${rule.label} again" else "Shown instead of ${rule.label} wherever it appears",
            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences
        )
    }
}
