package com.zyke.message.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.ledger.ManualEntry
import com.zyke.message.domain.ledger.ManualKind
import com.zyke.message.domain.ledger.OverdueBill
import com.zyke.message.domain.ledger.ReviewQueue
import com.zyke.message.domain.ledger.ReviewSelection
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.presentation.common.AmountField
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.Choice
import com.zyke.message.presentation.common.DateField
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.FormSheet
import com.zyke.message.presentation.common.PickField
import com.zyke.message.presentation.common.SegmentedChoice
import com.zyke.message.presentation.messages.components.Caption
import kotlinx.coroutines.launch
import java.time.LocalDate

private val SPEND_SUGGESTIONS = listOf("Cash spend", "Auto", "Tea and snacks", "Vegetables", "Tip", "Parking", "Pocket money")
private val INCOME_SUGGESTIONS = listOf("Cash received", "Freelance", "Rent received", "Gift", "Refund")
private val TRANSFER_SUGGESTIONS = listOf("Cash withdrawal", "To savings", "To my other account", "Cash deposit")

/**
 * Money the person records by hand: cash spent, a payment that sent no message, income received another way, or a
 * transfer between their own accounts. It is then read like any other payment: in lists, totals, limits and the calendar.
 */
@Composable
internal fun ManualEntrySheet(today: LocalDate, onSave: (ManualEntry) -> Unit, onDismiss: () -> Unit, initial: EntryRequest? = null, onAddTrip: (() -> Unit)? = null) {
    var kind by rememberSaveable { mutableStateOf(initial?.kind ?: ManualKind.EXPENSE) }
    var amount by rememberSaveable { mutableStateOf(initial?.amount?.toPlainString().orEmpty()) }
    var title by rememberSaveable { mutableStateOf(initial?.title.orEmpty()) }
    var note by rememberSaveable { mutableStateOf("") }
    var dateText by rememberSaveable { mutableStateOf(today.toString()) }
    var categoryName by rememberSaveable { mutableStateOf<String?>(null) }
    var account by rememberSaveable { mutableStateOf("Cash") }
    val value = amount.toBigDecimalOrNull()
    val date = runCatching { LocalDate.parse(dateText) }.getOrDefault(today)
    val categories = MessageCategory.assignable
    val chosen = categories.firstOrNull { it.name == categoryName }

    FormSheet(
        title = "Add an entry",
        subtitle = "Money that did not come in a message",
        onDismiss = onDismiss,
        asPage = true,
        primaryLabel = "Save entry",
        primaryEnabled = value != null && value.signum() > 0 && title.isNotBlank(),
        hint = if (value == null || value.signum() <= 0) "Enter the amount" else "Say what it was for",
        onPrimary = {
            onSave(
                ManualEntry(
                    id = 0, kind = kind, amount = value!!, title = title.trim(),
                    category = if (kind == ManualKind.TRANSFER) MessageCategory.OTHERS else chosen ?: MessageCategory.OTHERS,
                    date = date, note = note.trim(), account = account
                )
            )
        }
    ) {
        SegmentedChoice(ManualKind.entries.map { Choice(it, it.label) }, kind, { kind = it })
        AmountField("Amount", amount, { amount = it }, quickAdds = listOf(100, 500, 1_000))
        FormField(
            label = when (kind) {
                ManualKind.EXPENSE -> "Paid to, or for"
                ManualKind.INCOME -> "Received from"
                ManualKind.TRANSFER -> "What moved"
            },
            value = title, onChange = { title = it },
            placeholder = when (kind) {
                ManualKind.EXPENSE -> "e.g. Auto, vegetables"
                ManualKind.INCOME -> "e.g. Freelance work"
                ManualKind.TRANSFER -> "e.g. Cash withdrawal"
            },
            suggestions = when (kind) {
                ManualKind.EXPENSE -> SPEND_SUGGESTIONS
                ManualKind.INCOME -> INCOME_SUGGESTIONS
                ManualKind.TRANSFER -> TRANSFER_SUGGESTIONS
            },
            capitalization = KeyboardCapitalization.Sentences
        )
        DateField("Date", date, { dateText = (it ?: date).toString() }, presets = listOf("Today" to today, "Yesterday" to today.minusDays(1)))
        if (kind != ManualKind.TRANSFER) {
            PickField(
                "Category (optional)", categories.map { it.displayString }, chosen?.displayString,
                onPick = { picked -> categoryName = categories.firstOrNull { it.displayString == picked }?.name },
                placeholder = "Choose a category"
            )
        }
        PickField("Account", listOf("Cash", "Bank account", "Card", "UPI"), account, onPick = { account = it })
        FormField(label = "Note (optional)", value = note, onChange = { note = it }, placeholder = "Anything to remember it by")
        if (kind == ManualKind.TRANSFER) {
            Caption("A transfer between your own accounts is not counted as income or spending.", maxLines = 3)
        }
        // Not money: a flight or train to track. Quiet, at the end of the form, so the sheet stays what it was.
        if (onAddTrip != null) AppButton("Adding a trip instead?", onAddTrip, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
    }
}

/** What the app is unsure of, each with the one thing to do about it. Nothing here is decided until the person says so. */
@Composable
internal fun ReviewPage(
    review: ReviewQueue,
    onLink: (debitId: Long, creditId: Long) -> Unit,
    onNotTransfer: (String) -> Unit,
    onOpen: (Long) -> Unit,
    onBack: () -> Unit,
    /** Folds the second message into the first as one payment. */
    onMerge: (primaryId: Long, duplicateId: Long) -> Unit = { _, _ -> },
    onUnmerge: (duplicateId: Long) -> Unit = {},
    /** The person says the bill was paid; [onUndoPaid] takes that back. */
    onMarkPaid: (OverdueBill) -> Unit = {},
    onUndoPaid: (OverdueBill) -> Unit = {},
    /** The person shows the app how to read a message it did not understand. */
    onTeach: (com.zyke.message.domain.teach.LearnedTemplate) -> Unit = {},
    taught: List<TaughtFormat> = emptyList(),
    onDeleteTaught: (TaughtFormat) -> Unit = {},
    /** The person still uses a subscription they had marked as cancelled. */
    onStillUsing: (com.zyke.message.domain.insights.CancelledCharge) -> Unit = {}
) {
    val snackbar = com.zyke.message.presentation.common.LocalAppSnackbar.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var teaching by androidx.compose.runtime.remember { mutableStateOf<com.zyke.message.domain.model.ClassifiedMessage?>(null) }
    teaching?.let { message ->
        TeachSheet(message, onSave = { onTeach(it); teaching = null }, onDismiss = { teaching = null })
    }
    // Picking several payments: which are picked survives rotation; leaving the page ends it.
    var picking by rememberSaveable { mutableStateOf(false) }
    var pickedIds by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var lastSection by rememberSaveable { mutableStateOf(SECTION_UNUSUAL) }
    var bulk by rememberSaveable { mutableStateOf<String?>(null) }
    val selectable = androidx.compose.runtime.remember(review) { ReviewSelection.selectable(review) }
    val selectableIds = androidx.compose.runtime.remember(selectable) { selectable.map { it.id } }
    // Payments that have left the list (handled elsewhere, or by the bulk edit) drop out of the choice.
    val picked = androidx.compose.runtime.remember(pickedIds, selectableIds) { ReviewSelection.prune(pickedIds, selectableIds) }
    androidx.compose.runtime.LaunchedEffect(picked) { if (picked != pickedIds) pickedIds = picked }
    val ledger = com.zyke.message.presentation.common.rememberLedgerActions()
    val cardBillIds = androidx.compose.runtime.remember(review) { review.cardBills.mapTo(HashSet()) { it.id } }
    // Payments to edit in bulk are the unusual and uncategorised ones; the card-bill question has its own two answers.
    val samePaymentIds = androidx.compose.runtime.remember(review) { review.samePayments.mapTo(HashSet()) { it.id } }
    val pickedMessages = androidx.compose.runtime.remember(picked, selectable, cardBillIds, samePaymentIds) { selectable.filter { it.id in picked && it.id !in cardBillIds && it.id !in samePaymentIds } }
    val pickedCardBills = androidx.compose.runtime.remember(picked, review) { review.cardBills.filter { it.id in picked } }
    val pickedSamePayments = androidx.compose.runtime.remember(picked, review) { review.samePayments.filter { it.id in picked } }
    // "Remember my answer for this sender" is on unless the person turns it off.
    var rememberSender by rememberSaveable { mutableStateOf(true) }
    // "Always treat payments to the same payee like this" is on unless the person turns it off.
    var alwaysSame by rememberSaveable { mutableStateOf(true) }
    val sectionIds = when (lastSection) {
        SECTION_UNUSUAL -> review.unusual.map { it.id }
        SECTION_CARDBILL -> review.cardBills.map { it.id }
        SECTION_SAME -> review.samePayments.map { it.id }
        else -> review.uncategorised.map { it.id }
    }
    fun endPicking() { picking = false; pickedIds = emptyList() }
    fun toggle(id: Long, section: String) {
        lastSection = section
        picking = true
        pickedIds = ReviewSelection.toggle(picked, id)
    }
    bulk?.let { modeName ->
        val mode = BulkMode.entries.firstOrNull { it.name == modeName }
        if (mode != null && pickedMessages.isNotEmpty()) {
            BulkEditSheet(
                mode, pickedMessages, ledger,
                onApplied = { bulk = null; endPicking() },
                onDismiss = { bulk = null }
            )
        }
    }
    AppPage(
        "Needs review", onBack,
        footer = if (picking) {
            {
                SelectionBar(
                    count = picked.size,
                    sectionTitle = when (lastSection) {
                        SECTION_UNUSUAL -> "unusually large payments"
                        SECTION_CARDBILL -> "possible credit card bill payments"
                        SECTION_SAME -> "texts that may repeat a payment"
                        else -> "payments with no category"
                    },
                    cardBillMode = lastSection == SECTION_CARDBILL,
                    onCardBillAnswer = { isBill -> ledger.answerCardBill(pickedCardBills, isBill, alwaysSame); endPicking() },
                    cardBillCount = pickedCardBills.size,
                    samePaymentMode = lastSection == SECTION_SAME,
                    onSamePaymentAnswer = { same -> ledger.answerSamePayment(pickedSamePayments, same, rememberSender); endPicking() },
                    samePaymentCount = pickedSamePayments.size,
                    sectionFull = ReviewSelection.allPicked(picked, sectionIds),
                    onSelectSection = { pickedIds = ReviewSelection.selectAll(picked, sectionIds) },
                    onClear = { pickedIds = emptyList() },
                    onAction = { bulk = it.name },
                    onDone = { endPicking() }
                )
            }
        } else null
    ) {
        // Back leaves selection mode first, and the page only after that.
        androidx.activity.compose.BackHandler(enabled = picking) { endPicking() }
        val pick = ReviewPicking(picking, picked, begin = { section -> lastSection = section; picking = true }, toggle = ::toggle)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (review.isEmpty) {
                com.zyke.message.presentation.common.EmptyState("All clear", "Nothing needs a look right now. Anything the app is unsure of will appear here.", icon = com.zyke.message.R.drawable.baseline_check_24)
            }
            CardBillSection(review, pick, alwaysSame, { alwaysSame = it }, ledger, onOpen)
            SamePaymentSection(review, pick, rememberSender, { rememberSender = it }, ledger, onOpen)
            OverdueBillsSection(review, onOpen) { bill ->
                onMarkPaid(bill)
                scope.launch {
                    val result = snackbar.showSnackbar("Marked ${bill.label} as paid", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Long)
                    if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) onUndoPaid(bill)
                }
            }
            CancelledChargesSection(review, onOpen, onStillUsing, onNotTransfer)
            DuplicatesSection(review, onOpen, onNotTransfer = onNotTransfer, onSame = { candidate ->
                onMerge(candidate.first.id, candidate.second.id)
                scope.launch {
                    val result = snackbar.showSnackbar("Merged into one payment", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Long)
                    if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) onUnmerge(candidate.second.id)
                }
            })
            TransfersSection(review, onOpen, onLink, onNotTransfer)
            UnusualSection(review, pick, onOpen, onNotTransfer)
            UncategorisedSection(review, pick, onOpen)
            UnclearSection(review, onOpen, onTeach, onTeachMyself = { teaching = it })
            TaughtFormats(taught, onDeleteTaught)
        }
    }
}

/** Pinned under the list while payments are picked: how many, and what to do with them. Wraps for large type. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SelectionBar(
    count: Int,
    sectionTitle: String,
    sectionFull: Boolean,
    onSelectSection: () -> Unit,
    onClear: () -> Unit,
    onAction: (BulkMode) -> Unit,
    onDone: () -> Unit,
    cardBillMode: Boolean = false,
    cardBillCount: Int = 0,
    onCardBillAnswer: (Boolean) -> Unit = {},
    samePaymentMode: Boolean = false,
    samePaymentCount: Int = 0,
    onSamePaymentAnswer: (Boolean) -> Unit = {}
) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "$count selected",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite; contentDescription = ReviewSelection.announcement(count) },
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary
        )
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (cardBillMode) {
                com.zyke.message.presentation.common.ResponsiveRow(Modifier.fillMaxWidth(), spacing = 8.dp) {
                    AppButton("Yes, card bill payments", { onCardBillAnswer(true) }, Modifier.cell(), size = ButtonSize.COMPACT, enabled = cardBillCount > 0)
                    AppButton("No, spending", { onCardBillAnswer(false) }, Modifier.cell(), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT, enabled = cardBillCount > 0)
                }
            } else if (samePaymentMode) {
                com.zyke.message.presentation.common.ResponsiveRow(Modifier.fillMaxWidth(), spacing = 8.dp) {
                    AppButton("Yes, same payment", { onSamePaymentAnswer(true) }, Modifier.cell(), size = ButtonSize.COMPACT, enabled = samePaymentCount > 0)
                    AppButton("No, separate", { onSamePaymentAnswer(false) }, Modifier.cell(), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT, enabled = samePaymentCount > 0)
                }
            } else BulkMode.entries.forEach { mode ->
                AppButton(mode.title, { onAction(mode) }, size = ButtonSize.COMPACT, enabled = count > 0)
            }
        }
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppButton(
                "Select all in this section", onSelectSection, style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT, enabled = !sectionFull,
                modifier = Modifier.semantics { contentDescription = "Select all $sectionTitle" }
            )
            AppButton("Clear", onClear, style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT, enabled = count > 0)
            AppButton("Done", onDone, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
        }
    }
}
