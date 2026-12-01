package com.zyke.message.presentation.messages.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.categories.CategoryOptions
import com.zyke.message.domain.categories.CustomCategories
import com.zyke.message.domain.categories.TransactionRules
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.CustomCategory
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.nickname.label
import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.common.ChipOption
import com.zyke.message.presentation.common.Chips
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.FormGroup
import com.zyke.message.presentation.ledger.LedgerContract.Intent
import com.zyke.message.presentation.ledger.LocalLedger

/** How the categories are grouped on the sheet, so one is found by where it belongs and not by reading the whole list. */
internal val CATEGORY_GROUPS = listOf(
    "Everyday" to listOf(MessageCategory.FOOD, MessageCategory.GROCERIES, MessageCategory.SHOPPING, MessageCategory.FUEL, MessageCategory.TRAVEL, MessageCategory.ENTERTAINMENT, MessageCategory.UPI_PAYMENT),
    "Bills and services" to listOf(MessageCategory.UTILITIES, MessageCategory.CREDIT_CARDS, MessageCategory.PAY_LATER, MessageCategory.NETWORK_CARRIERS, MessageCategory.INSURANCE, MessageCategory.FASTAG, MessageCategory.COURIER, MessageCategory.LOYALTY_PROGRAMMES),
    "Money" to listOf(MessageCategory.INVESTMENTS, MessageCategory.SAVINGS, MessageCategory.SALARY),
    "People and life" to listOf(MessageCategory.HEALTH, MessageCategory.EDUCATION, MessageCategory.FAMILY, MessageCategory.CHARITY)
)

/**
 * Filing a payment: the one in effect and the app's own guess come first, then the categories in groups, each a tap
 * away. Typing in the search box narrows them all to the ones that match. Tapping the one already chosen takes the choice away.
 */
@Composable
internal fun CategorySheet(
    item: ClassifiedMessage, actions: FeedActions, startForTransaction: Boolean,
    ledger: com.zyke.message.presentation.common.LedgerActions,
    /** The payee's name when the person can pick between all payments to it and this one; null where the scope is fixed. */
    scopePayee: String?,
    /** The name the person sees for this payee or sender (their nickname if they gave one): sheet titles and captions use it. */
    shownName: String,
    onDismiss: () -> Unit
) {
    // Which the choice is for: this one transaction, or everything with the same payee (or sender).
    var forTransaction by rememberSaveable { mutableStateOf(startForTransaction) }
    // What is in effect for the thing being filed: this one transaction's own choice, or its sender's or receiver's.
    val chosenHere = if (forTransaction) item.categoryOwn else item.categoryOverridden && !item.categoryOwn
    val suggestion = item.suggestedCategory?.takeIf { !item.categoryOverridden && it != item.category }
    val ledgerVm = LocalLedger.current
    val customs = com.zyke.message.presentation.common.LocalCustomCategories.current
    // What this choice is filed under: this one payment, or its sender or receiver.
    val fileKey = if (forTransaction) CategoryKey.messageKey(item.id) else CategoryKey.of(item)
    val customHere = item.customCategoryId.takeIf { chosenHere }
    // Other payments that carry the same nickname: the choice can be carried to them too.
    val taught by ledgerVm.state.collectAsState()
    val nicknames = taught.nicknames
    val messages by remember(ledgerVm) { ledgerVm.messages() }.collectAsState(initial = emptyList())
    val nick = item.merchant.name.takeIf { item.merchant.renamed }
    val coveredIds = remember(messages, fileKey, forTransaction) {
        if (forTransaction || fileKey == null) setOf(item.id) else messages.filter { CategoryKey.of(it) == fileKey }.mapTo(HashSet()) { it.id }
    }
    val sameName = remember(nick, nicknames, messages, fileKey, coveredIds) {
        if (nick == null || fileKey == null) emptyList()
        else com.zyke.message.domain.nickname.NicknameProfiles.holders(nick, nicknames, messages, coveredIds, setOf(fileKey))
    }
    val sameNameCount = sameName.sumOf { it.messageIds.size }
    // On for a sender or receiver (the whole name moves together), off for one payment (the person has not asked for more).
    var alsoSameName by rememberSaveable { mutableStateOf(!forTransaction) }
    fun fileSameName(choice: com.zyke.message.domain.nickname.CategoryChoice) {
        if (!alsoSameName || sameName.isEmpty() || nick == null) return
        ledger.edit(
            com.zyke.message.domain.nickname.NamingEdits.Request(
                sameName.map { com.zyke.message.domain.nickname.NamingEdits.Target(it.key, it.messageIds) }, category = choice, inherit = false
            ),
            messages, emptySet(), customs,
            summary = "Also filed $sameNameCount other \"$nick\" ${if (sameNameCount == 1) "payment" else "payments"} under ${choice.label(customs)}"
        )
    }
    val set: (MessageCategory?) -> Unit = { category ->
        // A built-in choice (or taking the choice away) replaces any category of the person's own for the same thing.
        fileKey?.let { ledgerVm.onIntent(Intent.AssignCustom(it, null)) }
        if (forTransaction) actions.onSetMessageCategory(item.id, category) else actions.onSetCategory(item.id, category)
    }
    fun chooseCustom(category: CustomCategory) {
        com.zyke.message.domain.diag.AppLog.d("category") { "category sheet: chose custom ${category.id} id=${item.id} forTransaction=$forTransaction alreadyChosen=${customHere == category.id}" }
        val key = fileKey ?: return
        if (customHere == category.id) {
            ledgerVm.onIntent(Intent.AssignCustom(key, null))
        } else {
            // One thing is filed one way: the built-in choice for the same key is cleared so the two never compete.
            if (forTransaction) actions.onSetMessageCategory(item.id, null) else actions.onSetCategory(item.id, null)
            ledgerVm.onIntent(Intent.AssignCustom(key, category.id))
            fileSameName(com.zyke.message.domain.nickname.CategoryChoice.custom(category.id))
        }
    }
    var adding by remember { mutableStateOf(false) }
    val available = CategoryOptions.forMessage(item)
    var query by rememberSaveable { mutableStateOf("") }

    fun choose(category: MessageCategory) {
        com.zyke.message.domain.diag.AppLog.d("ui") { "category sheet: chose $category id=${item.id} forTransaction=$forTransaction alreadyChosen=${chosenHere && item.category == category}" }
        // Choosing the one already chosen takes the choice away.
        val removing = chosenHere && customHere == null && item.category == category
        val before = fileKey?.let { ledgerVm.snapshot(listOf(it)) }
        set(if (removing) null else category)
        if (!removing) fileSameName(com.zyke.message.domain.nickname.CategoryChoice.of(category))
        val key = fileKey
        if (key != null) {
            ledger.withUndo(if (removing) "Category back to automatic" else "Filed under ${category.displayString}${if (forTransaction) " for this transaction" else ""}") {
                before?.let { ledgerVm.onIntent(Intent.Undo(it)) }
            }
        }
        onDismiss()
    }

    AdaptiveSheet(if (forTransaction) "Category for this transaction" else "Category for $shownName", onDismiss, asPage = true) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (scopePayee != null) {
                ScopeChoice(scopePayee, forTransaction, TransactionRules.othersWithSamePayee(item, messages).size) { forTransaction = it }
            } else {
                Column {
                    Caption(
                        if (forTransaction) "Other payments to $shownName are not changed" else "Every payment to $shownName",
                        Modifier.padding(top = 2.dp), maxLines = 2
                    )
                }
            }

            if (sameNameCount > 0 && nick != null) {
                SwitchRow("Also file the $sameNameCount other \"$nick\" ${if (sameNameCount == 1) "payment" else "payments"} here", alsoSameName) { alsoSameName = !alsoSameName }
            }

            val undecided = item.category == MessageCategory.OTHERS && !chosenHere && suggestion == null
            if (query.isBlank() && undecided) {
                com.zyke.message.presentation.ai.AiCategoryIdea(shownName, available) { idea ->
                    val built = idea.builtIn
                    val own = customs.firstOrNull { it.id == idea.customId }
                    if (built != null) choose(built) else if (own != null) { chooseCustom(own); onDismiss() }
                }
            }
            FormField(label = "Find a category", value = query, onChange = { query = it }, placeholder = "Type to search")

            CategoryChoices(
                item, query, forTransaction, chosenHere, customHere, suggestion, available,
                onChoose = { choose(it) }, onChooseCustom = { chooseCustom(it) }, onAdd = { adding = true }, onDismiss = onDismiss
            )
        }
    }
    if (adding) {
        com.zyke.message.presentation.common.CategoryEditSheet(
            existing = null,
            onDismiss = { adding = false },
            onSaved = { made -> chooseCustom(made); adding = false; onDismiss() }
        )
    }
}

/** The categories a payment can be filed under: where it is now, the groups, the person's own, or what the search matched. */
@Composable
private fun CategoryChoices(
    item: ClassifiedMessage,
    query: String,
    forTransaction: Boolean,
    chosenHere: Boolean,
    customHere: String?,
    suggestion: MessageCategory?,
    available: List<MessageCategory>,
    onChoose: (MessageCategory) -> Unit,
    onChooseCustom: (CustomCategory) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    val customs = com.zyke.message.presentation.common.LocalCustomCategories.current
    val matches = available.filter { it.displayString.contains(query.trim(), ignoreCase = true) }
    val customMatches = customs.filter { it.name.contains(query.trim(), ignoreCase = true) }
    if (query.isBlank()) {
        // Where it is now, and what the app thinks it is.
        val now = item.category.takeIf { chosenHere && customHere == null }
        val nowCustom = customs.firstOrNull { it.id == customHere }
        if (nowCustom != null) {
            FormGroup("Now") {
                Chips(listOf(ChipOption(com.zyke.message.presentation.common.lookText(CustomCategories.look(MessageCategory.OTHERS, nowCustom.id, customs)), true)), onSelect = { onChooseCustom(nowCustom) })
            }
        } else if (now != null || (!forTransaction && suggestion != null)) {
            FormGroup("Now") {
                Chips(
                    buildList {
                        now?.let { add(ChipOption(it.displayString, true)) }
                        if (!forTransaction) suggestion?.let { add(ChipOption("Looks like ${it.displayString}", false)) }
                    },
                    onSelect = { index ->
                        if (now != null && index == 0) onChoose(now)
                        else suggestion?.let { onChoose(it) }
                    }
                )
            }
        }
        val shown = HashSet<MessageCategory>()
        CATEGORY_GROUPS.forEach { (title, members) ->
            val inGroup = members.filter { it in available }
            shown += inGroup
            if (inGroup.isNotEmpty()) {
                FormGroup(title) {
                    Chips(inGroup.map { ChipOption(it.displayString, chosenHere && customHere == null && item.category == it) }, onSelect = { onChoose(inGroup[it]) })
                }
            }
        }
        FormGroup("Your categories") {
            Chips(
                customs.map { ChipOption(com.zyke.message.presentation.common.lookText(CustomCategories.look(MessageCategory.OTHERS, it.id, customs)), customHere == it.id) } +
                    ChipOption("\uFF0B Add category", false),
                onSelect = { i -> if (i < customs.size) { onChooseCustom(customs[i]); onDismiss() } else onAdd() }
            )
        }
        // Anything this payment can be filed under that the groups above do not hold.
        val rest = available.filter { it !in shown }
        if (rest.isNotEmpty()) {
            FormGroup("More") {
                Chips(rest.map { ChipOption(it.displayString, chosenHere && customHere == null && item.category == it) }, onSelect = { onChoose(rest[it]) })
            }
        }
    } else if (matches.isEmpty() && customMatches.isEmpty()) {
        Caption("Nothing matches \"${query.trim()}\"", maxLines = 2)
        Chips(listOf(ChipOption("\uFF0B Add \"${CustomCategories.tidy(query)}\" as a category", false)), onSelect = { onAdd() })
    } else {
        if (customMatches.isNotEmpty()) Chips(
            customMatches.map { ChipOption(com.zyke.message.presentation.common.lookText(CustomCategories.look(MessageCategory.OTHERS, it.id, customs)), customHere == it.id) },
            onSelect = { onChooseCustom(customMatches[it]); onDismiss() }
        )
        Chips(matches.map { ChipOption(it.displayString, chosenHere && customHere == null && item.category == it) }, onSelect = { onChoose(matches[it]) })
    }
}
