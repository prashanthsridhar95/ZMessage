package com.zyke.message.presentation.home

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.input.KeyboardType
import com.zyke.message.domain.balance.BalanceEnquiry
import com.zyke.message.domain.balance.EnquiryPlan
import com.zyke.message.domain.balance.RequestPhase
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ChipOption
import com.zyke.message.presentation.common.Chips
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle

/** The footer buttons for each state of the sheet: sent, editing, settings only, ready to send, or nothing to send. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CheckBalanceFooter(
    plan: EnquiryPlan,
    settingsOnly: Boolean,
    justSent: Boolean,
    editorOpen: Boolean,
    canSave: Boolean,
    phase: RequestPhase,
    waitLeft: Long,
    onDismiss: () -> Unit,
    onTryAgain: () -> Unit,
    onCancelEdit: () -> Unit,
    onSave: () -> Unit,
    onSend: (EnquiryPlan.Ready) -> Unit
) {
    when {
        justSent && plan is EnquiryPlan.Ready -> ResponsiveRow(Modifier.fillMaxWidth(), spacing = Spacing.md) {
            val again = phase == RequestPhase.FAILED || phase == RequestPhase.NO_REPLY
            AppButton("Close", onDismiss, Modifier.cell(), style = if (again) ButtonStyle.OUTLINE else ButtonStyle.PRIMARY)
            if (again) AppButton("Try again", onTryAgain, Modifier.cell(), enabled = waitLeft == 0L)
        }
        editorOpen -> ResponsiveRow(Modifier.fillMaxWidth(), spacing = Spacing.md) {
            AppButton("Cancel", onCancelEdit, Modifier.cell(), style = ButtonStyle.OUTLINE)
            AppButton("Save", onSave, Modifier.cell(), enabled = canSave)
        }
        settingsOnly -> AppButton("Done", onDismiss, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
        plan is EnquiryPlan.Ready -> ResponsiveRow(Modifier.fillMaxWidth(), spacing = Spacing.md) {
            AppButton("Cancel", onDismiss, Modifier.cell(), style = ButtonStyle.OUTLINE)
            AppButton("Send", { onSend(plan) }, Modifier.cell(), enabled = waitLeft == 0L)
        }
        else -> AppButton("Close", onDismiss, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
    }
}

/** The number and the words to send, editable, with the other numbers listed for the bank. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BalanceEditor(
    plan: EnquiryPlan,
    service: com.zyke.message.domain.balance.EnquiryService?,
    shownNumber: String,
    shownText: String,
    numberDraft: String?,
    textDraft: String?,
    onNumber: (String) -> Unit,
    onText: (String) -> Unit,
    onGoBack: () -> Unit
) {
    if (plan is EnquiryPlan.Unsupported) {
        FintechCard {
            RowTitle("No number set for ${plan.bankLabel}", color = MaterialTheme.colorScheme.onSurface)
            Caption(
                "Zyke has no balance-check number for this bank. If your bank answers a text, add its number and the words to send. " +
                    "It will ask you before it sends.",
                Modifier.padding(top = Spacing.xs), maxLines = 6
            )
        }
    }
    FormField(
        "Number", shownNumber, onNumber, placeholder = "e.g. 7308080808", keyboardType = KeyboardType.Phone,
        error = numberDraft?.let { BalanceEnquiry.numberProblem(it) }
    )
    FormField(
        "Words to send", shownText, onText, placeholder = "e.g. BAL {last4}",
        supporting = "{last4} becomes the account's last 4 digits. Never type a PIN or password.",
        error = textDraft?.let { BalanceEnquiry.templateProblem(it) }
    )
    val alternatives = (service?.otherNumbers.orEmpty().map { "Number $it" to { onNumber(it) } } +
        service?.otherTexts.orEmpty().map { "Words $it" to { onText(it) } })
    if (alternatives.isNotEmpty()) {
        Caption("Also listed for this bank", maxLines = 1)
        Chips(alternatives.map { ChipOption(it.first, false) }, { alternatives[it].second() })
    }
    if (service?.isEdited == true) {
        AppButton("Go back to the listed number", onGoBack, Modifier.fillMaxWidth(), style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
    }
}
