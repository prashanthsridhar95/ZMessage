package com.zyke.message.presentation.messages.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.categories.RuleSource
import com.zyke.message.domain.categories.TransactionRules
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.nickname.label
import com.zyke.message.presentation.common.CardHeader
import com.zyke.message.presentation.common.Choice
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.FormGroup
import com.zyke.message.presentation.common.LocalImageStore
import com.zyke.message.presentation.common.SegmentedChoice
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.fullWidthClickable
import com.zyke.message.presentation.ledger.LedgerContract.Intent
import com.zyke.message.presentation.ledger.LocalLedger
import com.zyke.message.presentation.theme.Spacing

/**
 * What the person can say about a text the app linked to another message as the same payment (a gateway's or a merchant's
 * confirmation of a bank debit): that it is, when the app was only unsure, or that it is a payment of its own.
 */
@Composable
internal fun SamePaymentRows(item: ClassifiedMessage, ledger: com.zyke.message.presentation.common.LedgerActions) {
    val same = item.samePayment ?: return
    if (same.kind == com.zyke.message.domain.ledger.SamePaymentKind.SUSPECTED) {
        Caption(same.reason, maxLines = 2)
        DetailRow("Yes, same payment", null) { ledger.answerSamePayment(listOf(item), true, false) }
    }
    DetailRow("This is a separate payment", null) { ledger.answerSamePayment(listOf(item), false, false) }
}

/** A message that sits inside another payment's row: a way back to that payment. */
@Composable
internal fun OpenPaymentRow(item: ClassifiedMessage, onOpen: (Long) -> Unit) {
    val same = item.samePayment?.takeIf { it.kind == com.zyke.message.domain.ledger.SamePaymentKind.CERTAIN } ?: return
    DetailRow("Open the ${same.primaryLabel}", null) { onOpen(same.primaryId) }
}

/** A titled card of rows, for settings that belong together. */
@Composable
internal fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        CardHeader(title, Modifier.padding(start = Spacing.xs))
        FintechCard(content = content)
    }
}

/** A setting: its name on the left, its current value and a chevron on the right; a tap opens it. */
@Composable
internal fun DetailRow(label: String, value: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().fullWidthClickable(role = Role.Button, onClickLabel = label, onClick = onClick).padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        if (value != null) {
            Spacer(Modifier.width(Spacing.md))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = mutedColor(), maxLines = 1)
        }
        Text("\u203A", Modifier.padding(start = Spacing.sm), color = mutedColor())
    }
}

/** A setting that is on or off, switched in place. */
@Composable
internal fun SwitchRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    val tick = com.zyke.message.presentation.common.rememberTick()
    // Shown at once on a tap; follows the real value again whenever that arrives or changes.
    var shown by remember(checked) { mutableStateOf(checked) }
    Row(
        Modifier.fillMaxWidth().fullWidthClickable(role = Role.Switch, onClickLabel = label, onClick = { tick(); shown = !shown; onToggle() }).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        Switch(checked = shown, onCheckedChange = null)
    }
}


/** "Apply to: All payments / Only this one", with how many other payments the first one changes. */
@Composable
internal fun ScopeChoice(payee: String, onlyThis: Boolean, others: Int, onChange: (Boolean) -> Unit) {
    FormGroup("Apply to") {
        SegmentedChoice(listOf(Choice(false, "All payments"), Choice(true, "Only this one")), onlyThis, onChange)
        Caption(
            if (onlyThis) "Other payments to $payee are not changed" else (TransactionRules.alsoChanges(others)?.let { "$it to $payee" } ?: "This is the only payment to $payee so far"),
            maxLines = 2
        )
    }
}

/** A setting with its current value on the right and, under it, where that value comes from. */
@Composable
internal fun SourceRow(label: String, value: String, source: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().fullWidthClickable(role = Role.Button, onClickLabel = label, onClick = onClick).padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = mutedColor(), maxLines = 1, textAlign = TextAlign.End)
            Caption(source, textAlign = TextAlign.End)
        }
        Text("\u203A", Modifier.padding(start = Spacing.sm), color = mutedColor())
    }
}

/**
 * The rules for the person or shop a payment was with: category, name and picture, each showing what is in effect and
 * where it comes from (this payment alone, the payee's rule, or automatic). A row opens the picker, which asks whether
 * the choice is for all payments to the payee or only this one; "Reset" takes the rule at its source away, with Undo.
 * The sender's own rules (the bank) are a separate thing, reached from "Edit sender rules".
 */
@Composable
internal fun PayeeRulesGroup(
    item: ClassifiedMessage,
    payeeTitle: String,
    pictureKeys: Set<String>,
    autoPicture: String,
    onCategory: () -> Unit,
    onNickname: () -> Unit,
    onPicture: (() -> Unit)?
) {
    val ledgerVm = LocalLedger.current
    val taught by ledgerVm.state.collectAsState()
    val overrides = taught.overrides
    val messages by remember(ledgerVm) { ledgerVm.messages() }.collectAsState(initial = emptyList())
    val others = remember(messages, item.id, item.merchant.name) { TransactionRules.othersWithSamePayee(item, messages).size }
    val categorySource = TransactionRules.categorySource(item, overrides)
    val nameSource = TransactionRules.nicknameSource(item)
    val pictureSource = TransactionRules.pictureSource(item, pictureKeys)
    // The keys a rule at [source] may be kept under: this payment's own, or the payee's.
    fun keysFor(source: RuleSource): List<String> =
        if (source == RuleSource.THIS_TRANSACTION) listOf(CategoryKey.messageKey(item.id)) else listOfNotNull(CategoryKey.of(item))

    SettingsGroup(payeeTitle) {
        if (others > 0) Caption("$others other ${if (others == 1) "payment" else "payments"} with this payee", Modifier.padding(top = Spacing.sm), maxLines = 1)
        SourceRow("Category", com.zyke.message.presentation.common.categoryText(item), TransactionRules.sourceText(categorySource, payeeTitle), onCategory)
        if (categorySource == RuleSource.THIS_TRANSACTION || categorySource == RuleSource.PAYEE) {
            DetailRow("Reset category to automatic", null) {
                ledgerVm.onIntent(Intent.Clear(keysFor(categorySource), names = false, categories = true, undoText = "Category back to automatic"))
            }
        }
        SourceRow(
            "Nickname", if (nameSource == RuleSource.AUTOMATIC) "None" else item.merchant.name,
            if (nameSource == RuleSource.AUTOMATIC) "Shown as in the message" else TransactionRules.sourceText(nameSource, payeeTitle), onNickname
        )
        if (nameSource == RuleSource.THIS_TRANSACTION || nameSource == RuleSource.PAYEE) {
            DetailRow("Reset nickname", null) {
                ledgerVm.onIntent(Intent.Clear(keysFor(nameSource), names = true, categories = false, undoText = "Nickname removed"))
            }
        }
        if (onPicture != null) {
            SourceRow(
                "Picture", if (pictureSource == RuleSource.AUTOMATIC) autoPicture else "Your picture",
                TransactionRules.sourceText(pictureSource, payeeTitle), onPicture
            )
            if (pictureSource == RuleSource.THIS_TRANSACTION || pictureSource == RuleSource.PAYEE) {
                DetailRow("Reset picture", null) { keysFor(pictureSource).forEach { ledgerVm.onIntent(Intent.RemovePicture(it)) } }
            } else {
                RemovePictureRow(item, false)
            }
        }
        // The original wording stays visible when a nickname replaces it.
        if (nameSource != RuleSource.AUTOMATIC) {
            TransactionRules.payeeName(item)?.let { Caption("In the message: $it", Modifier.padding(bottom = Spacing.sm), maxLines = 1) }
        }
    }
}

/**
 * Takes a picture away from this sender: the one chosen, or a brand logo that turns out to be wrong. A hidden logo
 * can be brought back from the same row.
 */
@Composable
internal fun RemovePictureRow(item: ClassifiedMessage, hasOwnPicture: Boolean) {
    val store = LocalImageStore.current ?: return
    val key = CategoryKey.of(item) ?: return
    val hidden by store.hiddenLogos.collectAsState()
    // The logo is found by the nickname first, then by the name in the message; turning it off covers both.
    val name = item.merchant.name
    val original = item.merchant.originalName
    when {
        hasOwnPicture -> DetailRow("Remove picture", null) { store.removeChosen(key) }
        store.showsLogo(name, original) -> DetailRow("This logo is wrong", null) { store.hideLogo(name, original) }
        store.logoTurnedOff(name, original) && hidden.isNotEmpty() -> DetailRow("Show the logo again", null) { store.showLogo(name, original) }
    }
}
