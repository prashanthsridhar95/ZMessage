package com.zyke.message.presentation.home

import androidx.compose.foundation.layout.Arrangement
import com.zyke.message.presentation.format.FormatCache
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import com.zyke.message.presentation.common.toggleRow
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.ledger.OverdueBill
import com.zyke.message.domain.ledger.ReviewQueue
import com.zyke.message.domain.ledger.ReviewQueues
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.fullWidthClickable
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle

/** What the review page's lists need of selection mode: whether it is on, what is picked, and how to start or toggle a pick. */
internal class ReviewPicking(
    val picking: Boolean,
    val picked: List<Long>,
    /** Starts selection mode in the section. */
    val begin: (section: String) -> Unit,
    val toggle: (id: Long, section: String) -> Unit
)

/** "Credit card bill payments?": each may be a bill payment, which is not spending. */
@Composable
internal fun CardBillSection(
    review: ReviewQueue,
    pick: ReviewPicking,
    alwaysSame: Boolean,
    onAlwaysSame: (Boolean) -> Unit,
    ledger: com.zyke.message.presentation.common.LedgerActions,
    onOpen: (Long) -> Unit
) {
    if (review.cardBills.isNotEmpty()) {
        SectionHeader("Credit card bill payments?", review.cardBills.size)
        Caption("These stay in your spending until you say. A card bill payment is not counted: the card's swipes already were.", maxLines = 3)
        if (!pick.picking) SelectHint { pick.begin(SECTION_CARDBILL) }
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .toggleRow(alwaysSame, androidx.compose.ui.semantics.Role.Checkbox) { onAlwaysSame(it) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { androidx.compose.material3.Checkbox(checked = alwaysSame, onCheckedChange = null) }
            Text("Remember my answer for the same payee", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        }
        review.cardBills.forEach { message ->
            val tx = message.content as MessageContent.Transaction
            PickableCard(
                message, pick.picking, message.id in pick.picked, { pick.toggle(message.id, SECTION_CARDBILL) }, { onOpen(message.id) },
                caption = stampOf(message) + " \u00B7 " + (message.cardBill?.reason ?: "May have paid a credit card bill"),
                amount = DisplayFormatters.rupees(tx.amount)
            ) {
                com.zyke.message.presentation.common.ResponsiveRow(Modifier.fillMaxWidth().padding(top = 10.dp), spacing = 8.dp) {
                    AppButton("Yes, card bill", { ledger.answerCardBill(listOf(message), true, alwaysSame) }, Modifier.cell(), size = ButtonSize.COMPACT)
                    AppButton("No, spending", { ledger.answerCardBill(listOf(message), false, alwaysSame) }, Modifier.cell(), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
                }
            }
        }
    }
}

/** "Same payment?": texts that may repeat a payment. */
@Composable
internal fun SamePaymentSection(
    review: ReviewQueue,
    pick: ReviewPicking,
    rememberSender: Boolean,
    onRememberSender: (Boolean) -> Unit,
    ledger: com.zyke.message.presentation.common.LedgerActions,
    onOpen: (Long) -> Unit
) {
    if (review.samePayments.isNotEmpty()) {
        SectionHeader("Same payment?", review.samePayments.size)
        Caption("One payment often sends several texts. Both are counted until you say, so one payment is not counted twice.", maxLines = 3)
        if (!pick.picking) SelectHint { pick.begin(SECTION_SAME) }
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .toggleRow(rememberSender, androidx.compose.ui.semantics.Role.Checkbox) { onRememberSender(it) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { androidx.compose.material3.Checkbox(checked = rememberSender, onCheckedChange = null) }
            Text("Remember my answer for this sender", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        }
        review.samePayments.forEach { message ->
            val tx = message.content as MessageContent.Transaction
            val link = message.samePayment
            PickableCard(
                message, pick.picking, message.id in pick.picked, { pick.toggle(message.id, SECTION_SAME) }, { onOpen(message.id) },
                caption = stampOf(message) + " \u00B7 " + (link?.reason ?: "May repeat another payment"),
                amount = DisplayFormatters.rupees(tx.amount)
            ) {
                com.zyke.message.presentation.common.ResponsiveRow(Modifier.fillMaxWidth().padding(top = 10.dp), spacing = 8.dp) {
                    AppButton("Yes, same payment", { ledger.answerSamePayment(listOf(message), true, rememberSender) }, Modifier.cell(), size = ButtonSize.COMPACT)
                    AppButton("No, separate", { ledger.answerSamePayment(listOf(message), false, rememberSender) }, Modifier.cell(), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
                }
            }
        }
    }
}

/** "Bills that need a look": overdue with no payment message. */
@Composable
internal fun OverdueBillsSection(review: ReviewQueue, onOpen: (Long) -> Unit, onMarkPaid: (OverdueBill) -> Unit) {
    if (review.bills.isNotEmpty()) {
        SectionHeader("Bills that need a look", review.bills.size)
        review.bills.forEach { bill ->
            FintechCard {
                RowTitle(bill.label)
                Text(
                    DisplayFormatters.rupees(bill.amount), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
                )
                Caption("Was this bill paid? It was due on ${DueFormat.format(bill.dueDate)} and no payment message was found.", Modifier.padding(top = 2.dp), maxLines = 3)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton("Yes, mark as paid", { onMarkPaid(bill) }, Modifier.weight(1f), size = ButtonSize.COMPACT)
                    AppButton("Open message", { onOpen(bill.message.id) }, Modifier.weight(1f), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
                }
            }
        }
    }
}

/** "Charged after you cancelled": a charge after a subscription was marked cancelled. */
@Composable
internal fun CancelledChargesSection(
    review: ReviewQueue,
    onOpen: (Long) -> Unit,
    onStillUsing: (com.zyke.message.domain.insights.CancelledCharge) -> Unit,
    onNotTransfer: (String) -> Unit
) {
    if (review.cancelledCharges.isNotEmpty()) {
        SectionHeader("Charged after you cancelled", review.cancelledCharges.size)
        review.cancelledCharges.forEach { charge ->
            val amount = DisplayFormatters.rupees(charge.amount)
            FintechCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        RowTitle(charge.name)
                        Caption(
                            stampOf(charge.message) + " \u00B7 you marked it cancelled on ${CancelledFormat.format(charge.cancelledOn)}. Was this expected?",
                            maxLines = 3
                        )
                    }
                    com.zyke.message.presentation.messages.components.AmountText(amount, MaterialTheme.colorScheme.error)
                }
                ActionButtons(
                    listOf(
                        RowAction("Open message", ButtonStyle.PRIMARY) { onOpen(charge.message.id) },
                        RowAction("Still using it", ButtonStyle.OUTLINE) { onStillUsing(charge) },
                        RowAction("Looks fine", ButtonStyle.OUTLINE) { onNotTransfer(charge.reviewKey) }
                    ),
                    Modifier.padding(top = 10.dp)
                )
            }
        }
    }
}

/** "Possible duplicates": two messages that may be one payment. */
@Composable
internal fun DuplicatesSection(
    review: ReviewQueue,
    onOpen: (Long) -> Unit,
    onSame: (com.zyke.message.domain.ledger.DuplicateCandidate) -> Unit,
    onNotTransfer: (String) -> Unit
) {
    if (review.duplicates.isNotEmpty()) {
        SectionHeader("Possible duplicates", review.duplicates.size)
        review.duplicates.forEach { candidate ->
            FintechCard {
                Text(
                    DisplayFormatters.rupees(candidate.amount), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
                )
                Caption("Tap a line to read its message", Modifier.padding(top = 2.dp))
                TransferLeg("First", candidate.first, onOpen)
                TransferLeg("Second", candidate.second, onOpen)
                Caption("If it is one payment, counting it twice overstates your spending.", Modifier.padding(top = 8.dp), maxLines = 2)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton("Same payment", { onSame(candidate) }, Modifier.weight(1f), size = ButtonSize.COMPACT)
                    AppButton("Different payments", { onNotTransfer(candidate.key) }, Modifier.weight(1f), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
                }
            }
        }
    }
}

/** "Possible transfers": a debit and a credit that may be money moving between the person's own accounts. */
@Composable
internal fun TransfersSection(
    review: ReviewQueue,
    onOpen: (Long) -> Unit,
    onLink: (debitId: Long, creditId: Long) -> Unit,
    onNotTransfer: (String) -> Unit
) {
    if (review.transfers.isNotEmpty()) {
        SectionHeader("Possible transfers", review.transfers.size)
        review.transfers.forEach { candidate ->
            FintechCard {
                Text(
                    DisplayFormatters.rupees(candidate.amount), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
                )
                Caption("Tap a line to read its message", Modifier.padding(top = 2.dp))
                // Each leg: when it happened, which account, and a tap to read the message itself.
                TransferLeg("Left", candidate.debit, onOpen)
                TransferLeg("Arrived", candidate.credit, onOpen)
                Caption("If it is your own money moving, it is not income or spending.", Modifier.padding(top = 8.dp), maxLines = 2)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton("It is a transfer", { onLink(candidate.debit.id, candidate.credit.id) }, Modifier.weight(1f), size = ButtonSize.COMPACT)
                    AppButton("Not a transfer", { onNotTransfer(candidate.key) }, Modifier.weight(1f), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
                }
            }
        }
    }
}

/** "Unusually large payments": far above what the person usually pays. */
@Composable
internal fun UnusualSection(review: ReviewQueue, pick: ReviewPicking, onOpen: (Long) -> Unit, onNotTransfer: (String) -> Unit) {
    if (review.unusual.isNotEmpty()) {
        SectionHeader("Unusually large payments", review.unusual.size)
        if (!pick.picking) SelectHint { pick.begin(SECTION_UNUSUAL) }
        review.unusual.forEach { message ->
            val tx = message.content as MessageContent.Transaction
            PickableCard(
                message, pick.picking, message.id in pick.picked, { pick.toggle(message.id, SECTION_UNUSUAL) }, { onOpen(message.id) },
                caption = stampOf(message) + " \u00B7 far more than you usually pay. Is this right?",
                amount = DisplayFormatters.rupees(tx.amount)
            ) {
                com.zyke.message.presentation.ai.AiUnusualRow(message)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton("Open message", { onOpen(message.id) }, Modifier.weight(1f), size = ButtonSize.COMPACT)
                    AppButton("Looks right", { onNotTransfer(ReviewQueues.unusualKey(message)) }, Modifier.weight(1f), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
                }
            }
        }
    }
}

/** "Payments with no category". */
@Composable
internal fun UncategorisedSection(review: ReviewQueue, pick: ReviewPicking, onOpen: (Long) -> Unit) {
    if (review.uncategorised.isNotEmpty()) {
        SectionHeader("Payments with no category", review.uncategorised.size)
        if (!pick.picking) SelectHint { pick.begin(SECTION_UNCATEGORISED) }
        review.uncategorised.forEach { message ->
            val tx = message.content as MessageContent.Transaction
            PickableCard(
                message, pick.picking, message.id in pick.picked,
                { pick.toggle(message.id, SECTION_UNCATEGORISED) }, { onOpen(message.id) },
                caption = stampOf(message) + " \u00B7 file it under a category",
                amount = DisplayFormatters.rupees(tx.amount)
            ) {}
        }
    }
}

/** "Messages not understood": the person can show the app where the amount is. */
@Composable
internal fun UnclearSection(
    review: ReviewQueue,
    onOpen: (Long) -> Unit,
    onTeach: (com.zyke.message.domain.teach.LearnedTemplate) -> Unit,
    onTeachMyself: (com.zyke.message.domain.model.ClassifiedMessage) -> Unit
) {
    if (review.unclear.isNotEmpty()) {
        SectionHeader("Messages not understood", review.unclear.size)
        review.unclear.forEach { message ->
            FintechCard(onClick = { onTeachMyself(message) }) {
                com.zyke.message.presentation.common.SenderTitle(
                    com.zyke.message.presentation.common.rememberSenderLabel(message.message.sender, message.merchant.name.takeIf { message.merchant.renamed }, message.merchant.name)
                )
                Caption(stampOf(message), Modifier.padding(top = 2.dp))
                Caption(message.message.body.replace(Regex("\\s+"), " ").trim(), Modifier.padding(top = 2.dp), maxLines = 2)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton("Teach the app", { onTeachMyself(message) }, Modifier.weight(1f), size = ButtonSize.COMPACT)
                    AppButton("Open message", { onOpen(message.id) }, Modifier.weight(1f), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
                }
                com.zyke.message.presentation.ai.AiUnderstandRow(message, onUse = onTeach, onTeachMyself = { onTeachMyself(message) })
            }
        }
        Caption("Tap one to show the app where the amount is. It then reads that kind of message on its own.", maxLines = 2)
        com.zyke.message.presentation.ai.AiReviewPileRow(review.unclear)
    }
}

private val DueFormat = FormatCache.pattern("d MMM yyyy", java.util.Locale.getDefault())
private val CancelledFormat = FormatCache.pattern("d MMM", java.util.Locale.getDefault())

private val StampFormat = FormatCache.pattern("d MMM yyyy, h:mm a", java.util.Locale.getDefault())

/** When the message arrived: the day and the time. */
private fun stampOf(message: com.zyke.message.domain.model.ClassifiedMessage): String =
    StampFormat.format(java.time.Instant.ofEpochMilli(message.message.date).atZone(java.time.ZoneId.systemDefault()))

/** One side of a possible transfer: what it was, when, in which account, tappable to read the message. */
@Composable
private fun TransferLeg(label: String, message: com.zyke.message.domain.model.ClassifiedMessage, onOpen: (Long) -> Unit) {
    val tx = message.content as MessageContent.Transaction
    val account = listOf(tx.bankName.displayString, "\u2022\u2022" + tx.accountNumber.takeLast(4)).filter { it.isNotBlank() }.joinToString(" ")
    Row(
        Modifier.fillMaxWidth().fullWidthClickable(onClickLabel = "Read the message", onClick = { onOpen(message.id) }).padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("$label \u00B7 $account", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Caption(stampOf(message) + (message.merchant.name.takeIf { it.isNotBlank() && tx.payee.isNotBlank() }?.let { " \u00B7 $it" } ?: ""), maxLines = 2)
        }
        Text("\u203A", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.secondary)
    }
}

internal const val SECTION_UNUSUAL = "unusual"
internal const val SECTION_UNCATEGORISED = "uncategorised"
internal const val SECTION_CARDBILL = "cardbill"
internal const val SECTION_SAME = "samepayment"

/** The way in to selection mode for people who do not long-press. */
@Composable
private fun SelectHint(onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Caption("Touch and hold a payment to pick several", Modifier.weight(1f), maxLines = 2)
        androidx.compose.material3.TextButton(onClick = onSelect, modifier = Modifier.heightIn(min = 48.dp)) { Text("Select") }
    }
}

/**
 * A payment in the review list. Touch and hold picks it; while picking, a tap picks or drops it and a checkbox shows
 * which are picked. [actions] (the card's own buttons) are hidden while picking.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PickableCard(
    message: com.zyke.message.domain.model.ClassifiedMessage,
    picking: Boolean,
    picked: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    caption: String,
    amount: String,
    actions: @Composable () -> Unit
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
    Box(
        Modifier
            .clip(shape)
            .combinedClickable(
                onClickLabel = if (picking) (if (picked) "Drop from selection" else "Add to selection") else "Open message",
                onClick = { if (picking) onToggle() else onOpen() },
                onLongClickLabel = "Pick several",
                onLongClick = onToggle
            )
            .then(
                if (picking) Modifier.semantics(mergeDescendants = true) {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(picked)
                } else Modifier
            )
    ) {
        FintechCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (picking) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Checkbox(checked = picked, onCheckedChange = null)
                    }
                }
                Column(Modifier.weight(1f)) {
                    RowTitle(message.merchant.name)
                    Caption(caption, maxLines = 2)
                }
                Text(amount, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            }
            if (!picking) actions()
        }
    }
}

