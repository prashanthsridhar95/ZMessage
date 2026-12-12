package com.zyke.message.presentation.messages.components

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.categories.CustomCategories
import com.zyke.message.domain.categories.TransactionRules
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.domain.nickname.label
import com.zyke.message.presentation.common.ChipOption
import com.zyke.message.presentation.common.Chips
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.FormGroup
import com.zyke.message.presentation.common.FormSheet
import com.zyke.message.presentation.ledger.LedgerContract.Intent
import com.zyke.message.presentation.ledger.LocalLedger

/** Giving the sender a nickname, in the app's one form shape. */
@Composable
internal fun NicknameSheet(
    item: ClassifiedMessage,
    shownName: String,
    startForTransaction: Boolean,
    ledger: com.zyke.message.presentation.common.LedgerActions,
    /** The payee's name when the person can pick between all payments to it and this one; null where the scope is fixed. */
    scopePayee: String?,
    onDismiss: () -> Unit
) {
    var forTransaction by rememberSaveable { mutableStateOf(startForTransaction) }
    // A name for this transaction, or for the sender or receiver: each is kept and cleared on its own.
    val named = if (forTransaction) item.nicknameOwn else item.merchant.renamed && !item.nicknameOwn
    var name by rememberSaveable { mutableStateOf(if (named) shownName else "") }
    // The category a name already has is taken by default; this switches that off before saving.
    var keepCategory by rememberSaveable { mutableStateOf(false) }
    val ledgerVm = LocalLedger.current
    val taught by ledgerVm.state.collectAsState()
    val nicknames = taught.nicknames
    val pictureKeys = taught.pictureKeys
    val messages by remember(ledgerVm) { ledgerVm.messages() }.collectAsState(initial = emptyList())
    val customs = com.zyke.message.presentation.common.LocalCustomCategories.current

    // What the thing being named is filed under: this one payment, or its sender or receiver.
    val targetKey = if (forTransaction) CategoryKey.messageKey(item.id) else CategoryKey.of(item)
    val coveredIds = androidx.compose.runtime.remember(messages, targetKey, forTransaction) {
        if (forTransaction || targetKey == null) setOf(item.id) else messages.filter { CategoryKey.of(it) == targetKey }.mapTo(HashSet()) { it.id }
    }
    // Names already given, best fit to what is typed first, never counting this thing's own current name.
    val suggestions = androidx.compose.runtime.remember(name, nicknames, targetKey) {
        com.zyke.message.domain.nickname.NicknameSuggestions.suggest(name, nicknames.filterKeys { it != targetKey })
    }
    // If the name is one already used, what its other payments have: the category most of them are filed under, and a picture.
    val profile = androidx.compose.runtime.remember(name, nicknames, messages, pictureKeys, targetKey, coveredIds) {
        targetKey?.let {
            com.zyke.message.domain.nickname.NicknameProfiles.profile(name, nicknames, messages, pictureKeys, coveredIds, setOf(it))
        }
    }
    val inheritedCategory = profile?.category?.takeIf { !it.isEmpty }
    // Other senders given the same name and category are one sender with this one (see SenderGroups); the editor says which, quietly.
    val alsoUsedBy = androidx.compose.runtime.remember(messages, item.message.sender) {
        com.zyke.message.domain.conversation.SenderGroups.alsoUsedBy(com.zyke.message.domain.conversation.SenderGroups.index(messages), item.message.sender)
    }

    FormSheet(
        title = if (forTransaction) "Name this transaction" else "Name ${shownName.ifBlank { CategoryKey.label(item) }}",
        onDismiss = onDismiss,
        primaryLabel = "Save",
        primaryEnabled = name.isNotBlank(),
        onPrimary = {
            com.zyke.message.domain.diag.AppLog.d("ui") { "name sheet: save id=${item.id} forTransaction=$forTransaction nameLength=${name.length} inherits=${profile != null && !keepCategory}" }
            if (targetKey != null) {
                ledger.edit(
                    com.zyke.message.domain.nickname.NamingEdits.Request(
                        listOf(com.zyke.message.domain.nickname.NamingEdits.Target(targetKey, coveredIds)), name, inherit = !keepCategory
                    ),
                    messages, pictureKeys, customs,
                    copyPicture = { from, to -> ledgerVm.onIntent(Intent.CopyPicture(from, to)) },
                    removePicture = { ledgerVm.onIntent(Intent.RemovePicture(it)) },
                    // The Undo says what was done; a name that brought its category along says that instead.
                    summary = if (inheritedCategory != null && !keepCategory) null else "Called \"${name.trim()}\"${if (forTransaction) " for this transaction" else ""}"
                )
            }
            onDismiss()
        },
        secondaryLabel = if (named) "Remove this name" else null,
        onSecondary = {
            com.zyke.message.domain.diag.AppLog.d("ui") { "name sheet: remove id=${item.id} forTransaction=$forTransaction" }
            if (targetKey != null) {
                ledger.edit(
                    com.zyke.message.domain.nickname.NamingEdits.Request(
                        listOf(com.zyke.message.domain.nickname.NamingEdits.Target(targetKey, coveredIds)), "", inherit = false
                    ),
                    messages, pictureKeys, customs, summary = "Name removed"
                )
            }
            onDismiss()
        }
    ) {
        if (scopePayee != null) ScopeChoice(scopePayee, forTransaction, TransactionRules.othersWithSamePayee(item, messages).size) { forTransaction = it }
        FormField(
            "Name", name, { name = it }, placeholder = CategoryKey.label(item),
            supporting = when {
                forTransaction -> "Only this payment is shown with this name"
                // No payee was read, so the key is the sender itself: say so before a merchant's name lands on the bank.
                CategoryKey.payeeOf(item).isBlank() && item.content is MessageContent.Transaction ->
                    "Renames ${CategoryKey.label(item)} itself: every text, alert and card bill from it. To name only this payment, " +
                        "use This transaction."
                else -> "Shown wherever ${CategoryKey.label(item)} appears"
            },
            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences
        )
        // A tidy name for a messy payee, from the on-device AI when that is switched on; it only fills the box, the person saves.
        com.zyke.message.presentation.ai.AiNameIdea(item.merchant.originalName ?: CategoryKey.label(item)) { name = it }
        if (suggestions.isNotEmpty()) {
            FormGroup(if (name.isBlank()) "Names you have used" else "Names you have used that fit") {
                com.zyke.message.presentation.common.SuggestionRow(
                    suggestions.map { if (it.uses > 1) "${it.name} \u00B7 ${it.uses}" else it.name }
                ) { picked -> name = suggestions.first { (if (it.uses > 1) "${it.name} \u00B7 ${it.uses}" else it.name) == picked }.name }
            }
        }
        if (profile != null && inheritedCategory != null) {
            val inheritedLabel = inheritedCategory.label(customs)
            val current = CustomCategories.label(item, customs)
            FormGroup("Category") {
                Chips(
                    listOf(ChipOption("Use $inheritedLabel", !keepCategory), ChipOption("Keep $current", keepCategory)),
                    onSelect = { keepCategory = it == 1 }
                )
                Caption(
                    "from ${profile.transactions} other \"${name.trim()}\" ${if (profile.transactions == 1) "payment" else "payments"}",
                    maxLines = 2
                )
            }
        }
        if (profile?.imageKey != null) {
            Caption("\"${name.trim()}\" is already in use: this will also take its picture.", maxLines = 3)
        }
        if (!forTransaction && alsoUsedBy.isNotEmpty()) {
            Caption("Also used by: ${alsoUsedBy.joinToString(", ")}", maxLines = 2)
        }
    }
}
