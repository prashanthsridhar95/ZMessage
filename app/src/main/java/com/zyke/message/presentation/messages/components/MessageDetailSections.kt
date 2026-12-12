package com.zyke.message.presentation.messages.components

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.accounts.PaymentInstrument
import com.zyke.message.domain.classification.TelecomNotices
import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.conversation.SenderLabel
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.domain.nickname.label
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.LocalImageStore
import com.zyke.message.presentation.common.LocalOpenLink
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.addToCalendar
import com.zyke.message.presentation.common.linksIn
import com.zyke.message.presentation.format.DateFormatters
import com.zyke.message.presentation.format.DetailFact
import com.zyke.message.presentation.motion.AppearVisibility
import com.zyke.message.presentation.theme.Spacing

/** How the sheet names what it is about: the payee case, the title of the payee's group and of the sender's. */
internal class DetailNaming(
    val canTag: Boolean,
    val payeeCase: Boolean,
    val payeeTitle: String,
    val senderName: String
)

/**
 * What the detail sheet worked out about pictures for one message, so its sections can read it without the sheet
 * passing a dozen loose values: the pickers (null when none is offered) and which pictures exist.
 */
internal class DetailPictures(
    val pickPicture: (() -> Unit)?,
    val pickThisPicture: (() -> Unit)?,
    val pictureKeys: Set<String>,
    val logoShown: Boolean,
    val thisHasPicture: Boolean,
    val senderHasPicture: Boolean,
    val thisMessageKey: String
)

/** Who and when: the picture (tap to change it), the sender, the date and category, and a state just changed below. */
@Composable
internal fun DetailHeader(
    item: ClassifiedMessage,
    title: String,
    senderLabel: SenderLabel,
    isPinned: Boolean,
    isArchived: Boolean,
    onChangePicture: (() -> Unit)?
) {
    val message = item.message
    Row(verticalAlignment = Alignment.CenterVertically) {
        MerchantChip(
            item.merchant.logo, imageKey = item.merchant.imageKey, name = item.merchant.name, originalName = item.merchant.originalName, description = title, size = 52.dp,
            modifier = if (onChangePicture != null) Modifier.clip(RoundedCornerShape(13.dp)).clickable(role = Role.Button, onClickLabel = "Change picture", onClick = onChangePicture) else Modifier
        )
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            // The sender, named alone with a check when its header is a registered one, above when it arrived.
            if (senderLabel.verified || senderLabel.name != title) {
                com.zyke.message.presentation.common.SenderTitle(senderLabel, style = MaterialTheme.typography.bodyMedium)
            }
            Caption("${DateFormatters.detailTimestamp(message.date)} · ${com.zyke.message.presentation.common.categoryText(item)}", maxLines = 1)
            // A state the person just changed below says so, opening and closing lightly.
            AppearVisibility(isPinned || isArchived) {
                Caption(if (isArchived) "Archived" else "Pinned", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** The facts understood from the text: amount, account, dates; a usage bar under a row that has one. */
@Composable
internal fun DetailFactsCard(facts: List<DetailFact>, instrument: PaymentInstrument) {
    if (facts.isNotEmpty()) {
        FintechCard {
            facts.forEachIndexed { index, fact ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                Row(Modifier.fillMaxWidth().padding(vertical = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                    val factInstrument = if (fact.isInstrument) instrument else PaymentInstrument.UNKNOWN
                    Caption(
                        if (factInstrument == PaymentInstrument.UNKNOWN) fact.label else factInstrument.spoken.replaceFirstChar { it.uppercase() },
                        Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(Spacing.md))
                    val factIcon = factInstrument.icon()
                    if (factIcon != null) {
                        Image(
                            modifier = Modifier.size(Spacing.lg),
                            painter = painterResource(factIcon),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.secondary)
                        )
                        Spacer(Modifier.width(Spacing.xs))
                    }
                    Text(
                        text = fact.value,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                        textAlign = TextAlign.End,
                        maxLines = 2
                    )
                }
                // An amount of something used (data): a thin bar under its row, drawn from theme colours so it follows dark mode.
                val progress = fact.progress
                if (progress != null) {
                    Box(
                        Modifier.fillMaxWidth().padding(bottom = Spacing.md).height(4.dp).clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                    ) {
                        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                    }
                }
            }
        }
    }
}

/** The one action that matters most for this kind of message, then the links the text holds. */
@Composable
internal fun DetailActions(item: ClassifiedMessage, actions: FeedActions) {
    val message = item.message
    val content = item.content
    // The one action that matters most for this kind of message.
    val billLink = (content as? MessageContent.CardBill)?.paymentLink
    val openLink = LocalOpenLink.current
    when {
        content is MessageContent.Otp && content.code.isNotEmpty() ->
            AppButton("Copy code", { actions.onCopyOtp(item.id, content.code) }, Modifier.fillMaxWidth())
        billLink != null ->
            AppButton("View / pay bill", { openLink(billLink) }, Modifier.fillMaxWidth())
        content is MessageContent.Life && content.date != null && !content.isDone -> {
            val context = LocalContext.current
            AppButton(
                "Add to calendar",
                {
                    if (!addToCalendar(context, content)) {
                        Toast.makeText(context, "No calendar app found", Toast.LENGTH_SHORT).show()
                    }
                },
                Modifier.fillMaxWidth()
            )
        }
    }
    // A telecom text writes its top-up address without "https://" (i.airtel.in/Prepaidservice); the operator's own address gets the same button.
    val links = remember(message.body, content) {
        val written = linksIn(message.body).filter { it != billLink }
        val bare = if (content is MessageContent.DataUsage) TelecomNotices.topUpLink(message.body)?.takeIf { it !in written } else null
        (written + listOfNotNull(bare)).take(3)
    }
    links.forEach { link ->
        AppButton(
            "Open ${Uri.parse(link).host?.removePrefix("www.") ?: "link"}",
            { openLink(link) },
            Modifier.fillMaxWidth(),
            style = ButtonStyle.TONAL
        )
    }
    val split = actions.onSplit
    if (split != null && content is MessageContent.Transaction && !content.isReceived) {
        AppButton("Split with friends", { split(item.id) }, Modifier.fillMaxWidth(), style = ButtonStyle.TONAL)
    }
}

@Composable
internal fun DetailSourceCard(item: ClassifiedMessage) {
    val message = item.message
    FintechCard {
        Caption(message.sourceHeading())
        SelectionContainer {
            Text(
                text = message.body,
                modifier = Modifier.padding(top = Spacing.sm),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }
        if (item.isModelParsed) Caption("Read by on-device AI", Modifier.padding(top = Spacing.sm))
        if (message.isChat() && !message.isMms) ChatNote()
    }
}

/** The settings that belong to this message's payee or sender: category, nickname, picture, mute and the text's own actions. */
@Composable
internal fun DetailRules(
    item: ClassifiedMessage,
    title: String,
    canDelete: Boolean,
    actions: FeedActions,
    naming: DetailNaming,
    pictures: DetailPictures,
    onCategoryScope: (Boolean) -> Unit,
    onNameScope: (Boolean) -> Unit,
    onPictureScope: (Boolean) -> Unit
) {
    val message = item.message
    val content = item.content
    val sender = SenderKey.displayAddress(message.sender)
    val canTag = naming.canTag
    val payeeCase = naming.payeeCase
    val payeeTitle = naming.payeeTitle
    val senderName = naming.senderName
    val pickPicture = pictures.pickPicture
    val pickThisPicture = pictures.pickThisPicture
    val pictureKeys = pictures.pictureKeys
    val logoShown = pictures.logoShown
    val thisHasPicture = pictures.thisHasPicture
    val senderHasPicture = pictures.senderHasPicture
    val thisMessageKey = pictures.thisMessageKey
    val imageStore = LocalImageStore.current
    if (content !is MessageContent.Otp) {
        // A payment can be filed and named on its own, apart from everything else paid to the same receiver.
        if (payeeCase) {
            val autoPicture = if (logoShown) "Brand logo" else "Default"
            PayeeRulesGroup(
                item = item, payeeTitle = payeeTitle, pictureKeys = pictureKeys, autoPicture = autoPicture,
                onCategory = { onCategoryScope(item.categoryOwn) },
                onNickname = { onNameScope(item.nicknameOwn) },
                onPicture = if (pickPicture != null || pickThisPicture != null) ({ onPictureScope(thisHasPicture) }) else null
            )
        } else if (canTag && content is MessageContent.Transaction) {
            SettingsGroup("This transaction") {
                DetailRow("Category", if (item.categoryOwn) com.zyke.message.presentation.common.categoryText(item) else "Same as $title") { onCategoryScope(true) }
                DetailRow("Nickname", if (item.nicknameOwn) item.merchant.name else "None") { onNameScope(true) }
                if (pickThisPicture != null) {
                    DetailRow("Picture", if (thisHasPicture) "Your picture" else "Same as $title", onClick = pickThisPicture)
                    if (thisHasPicture) DetailRow("Remove picture", null) { imageStore?.removeChosen(thisMessageKey) }
                }
            }
        }
        if (content is MessageContent.Transaction) PaymentNotesGroup(item)
        // Without a payee read from the text, these rows are keyed by the sender: they rename and file everything it sends, statements
        // and alerts too, so the heading names the sender rather than whoever this one payment went to.
        val groupTitle = when {
            payeeCase -> "Sender: $senderName"
            content is MessageContent.Transaction -> "Everything from $senderName"
            else -> "About $title"
        }
        SettingsGroup(groupTitle) {
            if (canTag && !payeeCase) {
                DetailRow(
                    "Category",
                    when {
                        item.categoryOwn -> "Not set"
                        else -> com.zyke.message.presentation.common.categoryText(item) + if (item.categoryOverridden) "" else " · auto"
                    }
                ) { onCategoryScope(false) }
                DetailRow("Nickname", if (item.merchant.renamed && !item.nicknameOwn) item.merchant.name else "None") { onNameScope(false) }
                if (pickPicture != null) {
                    val pictureValue = when {
                        senderHasPicture -> "Your picture"
                        logoShown -> "Brand logo"
                        else -> "Default"
                    }
                    DetailRow("Picture", pictureValue, onClick = pickPicture)
                    RemovePictureRow(item, senderHasPicture)
                }
            }
            SwitchRow("Mute $sender", item.isMuted) { actions.onToggleMute(item.id) }
            if (!message.isRcs && !message.isEmail) MessageTextActions(message.body, item.id, canDelete && !message.isMms, actions)
        }
    }
}

/** Where this payment stands in the income and spending totals, and what can be changed about that. */
@Composable
internal fun DetailTotals(item: ClassifiedMessage, actions: FeedActions, onDismiss: () -> Unit) {
    val content = item.content
    var confirmDelete by remember { mutableStateOf(false) }
    val haptics = com.zyke.message.presentation.motion.rememberHaptics()
    if (content is MessageContent.Transaction) {
        // Where this payment stands in the income and spending totals.
        val ledger = com.zyke.message.presentation.common.rememberLedgerActions()
        val manual = com.zyke.message.domain.ledger.ManualEntries.isManual(item)
        SettingsGroup("In your totals") {
            Caption(
                com.zyke.message.domain.ledger.CountedReason.explain(item),
                maxLines = 3
            )
            if (item.setAside != com.zyke.message.domain.ledger.SetAside.TRANSFER) {
                SwitchRow("Leave out of totals", item.setAside == com.zyke.message.domain.ledger.SetAside.EXCLUDED) {
                    ledger.toggleExcluded(item.id)
                }
            }
            if (!manual && item.setAside != com.zyke.message.domain.ledger.SetAside.EXCLUDED) {
                if (item.setAside == com.zyke.message.domain.ledger.SetAside.TRANSFER) {
                    DetailRow("Not a transfer", null) { ledger.markTransfer(item, false) }
                } else {
                    DetailRow("This is a transfer between my accounts", null) { ledger.markTransfer(item, true) }
                }
            }
            if (!manual && item.setAside == null) {
                // A debit the app took for paying a credit card's bill, or may have: the person has the last word.
                val cardBill = item.cardBill
                if (com.zyke.message.domain.ledger.CardBillPayments.isCountedAsBillPayment(item)) {
                    DetailRow("This is not a card bill payment", null) { ledger.answerCardBill(listOf(item), false, false) }
                } else if (cardBill != null && cardBill.kind == com.zyke.message.domain.ledger.CardBillKind.SUSPECTED) {
                    Caption(cardBill.reason, maxLines = 2)
                    DetailRow("Yes, this paid my credit card bill", null) { ledger.answerCardBill(listOf(item), true, true) }
                }
            }
            if (!manual && item.setAside == null) { SamePaymentRows(item, ledger); OpenPaymentRow(item, actions.onOpenMessage) }
            if (item.setAside == com.zyke.message.domain.ledger.SetAside.TRANSFER) GoalLinkRow(item)
            if (manual) DetailRow("Delete this entry", null) { confirmDelete = true }
        }
        // Deleting a hand-made entry cannot be undone, so it asks first and the confirming tap is the firmer buzz.
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Delete this entry?") },
                text = { Text("It leaves your totals for good.") },
                confirmButton = {
                    AppButton("Delete", { haptics.reject(); confirmDelete = false; ledger.deleteEntry(item.id); onDismiss() }, style = ButtonStyle.TEXT)
                },
                dismissButton = { AppButton("Keep it", { confirmDelete = false }, style = ButtonStyle.TEXT) }
            )
        }
    } else if (item.samePayment != null) {
        // A gateway's confirmation the app linked to a bank debit: it says so, and the person can undo it.
        val ledger = com.zyke.message.presentation.common.rememberLedgerActions()
        SettingsGroup("In your totals") {
            Caption(com.zyke.message.domain.ledger.CountedReason.explain(item), maxLines = 3)
            SamePaymentRows(item, ledger)
            OpenPaymentRow(item, actions.onOpenMessage)
        }
    }
}

@Composable
internal fun DetailMessageGroup(item: ClassifiedMessage, isPinned: Boolean, isArchived: Boolean, actions: FeedActions, onDismiss: () -> Unit) {
    SettingsGroup("This message") {
        if (!isArchived) SwitchRow("Pinned", isPinned) { actions.onTogglePin(item.id) }
        DetailRow(if (isArchived) "Restore" else "Archive", null) {
            if (isArchived) actions.onUnarchive(item.id) else actions.onArchive(item.id)
            if (isArchived) onDismiss()
        }
    }
}
