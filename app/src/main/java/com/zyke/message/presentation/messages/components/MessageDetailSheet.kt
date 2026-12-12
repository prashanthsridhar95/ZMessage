package com.zyke.message.presentation.messages.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.categories.TransactionRules
import com.zyke.message.domain.conversation.SenderDisplay
import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MerchantLogo
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.domain.nickname.PictureSearchQuery
import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.LinkButton
import com.zyke.message.presentation.common.LocalImageStore
import com.zyke.message.presentation.common.rememberPicturePicker
import com.zyke.message.presentation.format.detailFacts
import com.zyke.message.presentation.format.displayName
import com.zyke.message.presentation.ledger.LocalLedger
import com.zyke.message.presentation.theme.Spacing

/**
 * One message, in full, in a bottom sheet. It reads top to bottom: who and when, what was understood, the one action
 * that matters, the original text, then two quiet lists of settings, one for the sender and one for this message,
 * each a row with its current value. Nothing here is a loose button; a row opens what it names.
 */
@Composable
internal fun MessageDetailSheet(
    item: ClassifiedMessage,
    isPinned: Boolean,
    isArchived: Boolean,
    inConversation: Boolean,
    actions: FeedActions,
    onMoreFromSender: () -> Unit,
    onDismiss: () -> Unit,
    /** Other messages that look like the same payment, offered for merging. */
    mergeCandidates: List<ClassifiedMessage> = emptyList(),
    /** The messages that repeat this payment (see PaymentGroups): the payment's row held them, here they are listed. */
    related: List<ClassifiedMessage> = emptyList(),
    /** Zyke is the default messaging app and this is a plain text, so it can be deleted from the phone. */
    canDelete: Boolean = false
) {
    val message = item.message
    val content = item.content
    val facts = item.detailFacts()
    val instrument = rememberInstrument(item)
    val senderLabel = com.zyke.message.presentation.common.rememberSenderLabel(message.sender, item.merchant.name.takeIf { item.merchant.renamed }, body = message.body)
    // The page is named as its header row is: nickname, then the verified or body-spelled name, then the title-cased id. A payment's
    // merchant is the payee, so only a message that is not a payment lets the sender's resolved name stand for a brand merchant.
    val sameAsSender = content !is MessageContent.Transaction && senderLabel.verified && SenderDisplay.sameBrand(item.merchant.name, senderLabel.name)
    val title = when {
        item.merchant.renamed -> item.merchant.displayName
        item.merchant.logo != MerchantLogo.PERSON -> if (sameAsSender) senderLabel.name else item.merchant.displayName
        senderLabel.verified -> senderLabel.name
        else -> SenderKey.displayAddress(message.sender)
    }
    val canTag = content !is MessageContent.Otp && CategoryKey.of(item) != null
    // A payment names who it was with. Its category, name and picture belong to that payee (a person or shop), not to the bank that sent the text.
    val payeeName = TransactionRules.payeeName(item)
    val payeeCase = canTag && content is MessageContent.Transaction && payeeName != null
    val payeeTitle = if (payeeCase) item.merchant.displayName else title
    val senderName = if (senderLabel.verified) senderLabel.name else SenderKey.displayAddress(message.sender)
    // Which of the two the open sheet is for: this one transaction, or the sender or receiver it is with.
    var categoryScope by remember { mutableStateOf<Boolean?>(null) }
    var nameScope by remember { mutableStateOf<Boolean?>(null) }
    var pictureScope by remember { mutableStateOf<Boolean?>(null) }
    // The picture search starts from the name the person sees (their nickname), never the raw sender or payee text; the name in the message is the second search.
    val taughtNow by LocalLedger.current.state.collectAsState()
    val nicknameMap = taughtNow.nicknames
    val payeeSearch = remember(item, nicknameMap) { PictureSearchQuery.forPayee(item, CategoryKey.of(item)?.let(nicknameMap::get)) }
    val thisSearch = remember(item) { PictureSearchQuery.of(item) }
    // The web address of a picture chosen for a payee is kept (with the payee's key, nothing else) for the logo list; a sender's is not.
    val pickPicture = CategoryKey.of(item)?.let { rememberPicturePicker(it, payeeSearch.primary, payeeSearch.alternative, logoName = if (payeeCase) it else null) }
    val imageStore = LocalImageStore.current
    val pictureKeys by (imageStore?.keysWithImage ?: kotlinx.coroutines.flow.MutableStateFlow(emptySet<String>())).collectAsState()
    val thisMessageKey = CategoryKey.messageKey(item.id)
    val senderHasPicture = CategoryKey.of(item)?.let { it in pictureKeys } == true
    val thisHasPicture = thisMessageKey in pictureKeys
    // The same chooser, for this one payment rather than everything from its sender or receiver.
    val pickThisPicture = if (canTag && content is MessageContent.Transaction) rememberPicturePicker(thisMessageKey, thisSearch.primary, thisSearch.alternative) else null
    val hiddenLogos by (imageStore?.hiddenLogos ?: kotlinx.coroutines.flow.MutableStateFlow(emptySet<String>())).collectAsState()
    // The brand logo is looked up by the nickname first, then by the name in the message; re-asked when a logo is turned off or on.
    val logoShown = remember(item.merchant.name, item.merchant.originalName, hiddenLogos) { imageStore?.showsLogo(item.merchant.name, item.merchant.originalName) == true }

    val naming = DetailNaming(canTag, payeeCase, payeeTitle, senderName)
    val pictures = DetailPictures(
        pickPicture, pickThisPicture, pictureKeys, logoShown, thisHasPicture, senderHasPicture, thisMessageKey
    )
    AdaptiveSheet(title, onDismiss, asPage = true) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            DetailHeader(item, title, senderLabel, isPinned, isArchived, pickPicture)

            // Call and WhatsApp when the sender is a phone number (Zyke Phone and the suite links; nothing for a name such as AX-HDFCBK).
            com.zyke.message.presentation.phone.SenderActionsRow(message.sender)
            SenderContactActions(message.sender)

            DetailFactsCard(facts, instrument)

            // Where the payment was made (only when the person has "Remember where I spend" and a place was saved).
            if (content is MessageContent.Transaction) com.zyke.message.presentation.places.SpendPlaceSection(item)

            DetailActions(item, actions)

            if (message.isMms) MmsPictures(item.id)
            if (message.isMms) MmsStructureShare(item.id)

            DetailSourceCard(item)

            // HDFC's "we are stopping UPI SMS alerts" notice: a one-time offer to read the email alerts that continue.
            com.zyke.message.presentation.email.EmailNoticeCard(message)

            // "Explain this message" in plain words, only when the person switched that on (On-device AI); never for a one-time code.
            com.zyke.message.presentation.ai.AiExplainRow(item)

            // The phone's own voice reads the message out (text-to-speech on this phone; nothing leaves it).
            com.zyke.message.presentation.messaging.ReadAloudButton(message.body)

            if (related.isNotEmpty()) {
                val relatedLedger = com.zyke.message.presentation.common.rememberLedgerActions()
                RelatedMessages(related, onOpen = actions.onOpenMessage, onNotTheSame = { relatedLedger.answerSamePayment(listOf(it), false, false) })
            }
            MergedMessages(item, actions.onUnmerge)
            MergeSuggestions(item, mergeCandidates, actions.onRequestMerge)

            // A login code: forward this sender's future codes to trusted people, switched here per person.
            if (content is MessageContent.Otp) CodeForwardingSection(item)

            if (content !is MessageContent.Otp) {
                DetailRules(
                    item, title, canDelete, actions, naming, pictures,
                    onCategoryScope = { categoryScope = it }, onNameScope = { nameScope = it }, onPictureScope = { pictureScope = it }
                )
            }

            DetailTotals(item, actions, onDismiss)

            DetailMessageGroup(item, isPinned, isArchived, actions, onDismiss)

            if (!inConversation) {
                LinkButton(if (payeeCase) "Edit sender rules for $senderName" else "More from $title", onMoreFromSender)
            }
        }
    }

    val namingLedger = com.zyke.message.presentation.common.rememberLedgerActions()
    // A payment with no payee read is filed and named by its sender, so the sender-wide sheets say the sender's name, not the merchant's.
    fun scopeName(forTransaction: Boolean) =
        if (!forTransaction && !payeeCase && content is MessageContent.Transaction) senderName else title
    categoryScope?.let { forTransaction ->
        CategorySheet(item, actions, forTransaction, namingLedger, payeeTitle.takeIf { payeeCase }, shownName = scopeName(forTransaction)) {
            categoryScope = null
        }
    }
    nameScope?.let { forTransaction ->
        NicknameSheet(item, scopeName(forTransaction), forTransaction, namingLedger, payeeTitle.takeIf { payeeCase }) { nameScope = null }
    }
    pictureScope?.let { onlyThis ->
        PictureScopeSheet(
            item = item, payeeTitle = payeeTitle, startOnlyThis = onlyThis, canPayee = pickPicture != null, canThis = pickThisPicture != null,
            onChoose = { thisOnly -> pictureScope = null; if (thisOnly) pickThisPicture?.invoke() else pickPicture?.invoke() },
            onDismiss = { pictureScope = null }
        )
    }
}

/** Which a new picture is for, before the picker opens: every payment to the payee, or this one. */
@Composable
private fun PictureScopeSheet(
    item: ClassifiedMessage, payeeTitle: String, startOnlyThis: Boolean, canPayee: Boolean, canThis: Boolean,
    onChoose: (onlyThis: Boolean) -> Unit, onDismiss: () -> Unit
) {
    val ledgerVm = LocalLedger.current
    val messages by remember(ledgerVm) { ledgerVm.messages() }.collectAsState(initial = emptyList())
    var onlyThis by rememberSaveable { mutableStateOf(startOnlyThis && canThis || !canPayee) }
    AdaptiveSheet("Picture for $payeeTitle", onDismiss) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            if (canPayee && canThis) ScopeChoice(payeeTitle, onlyThis, TransactionRules.othersWithSamePayee(item, messages).size) { onlyThis = it }
            AppButton("Choose a picture", { onChoose(onlyThis) }, Modifier.fillMaxWidth())
        }
    }
}
