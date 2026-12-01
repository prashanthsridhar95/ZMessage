package com.zyke.message.presentation.investments

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.cards.CardCatalog
import com.zyke.message.domain.investments.Compounding
import com.zyke.message.domain.investments.Holding
import com.zyke.message.domain.investments.HoldingCheck
import com.zyke.message.domain.investments.InvestmentKind
import com.zyke.message.domain.investments.InvestmentMath
import com.zyke.message.domain.investments.Payout
import com.zyke.message.domain.investments.Terms
import com.zyke.message.presentation.common.ChipOption
import com.zyke.message.presentation.common.Chips
import com.zyke.message.presentation.common.DateField
import com.zyke.message.presentation.common.DayOfMonthField
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.FormGroup
import com.zyke.message.presentation.common.FormSheet
import com.zyke.message.presentation.common.PickField
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.format.FormatCache
import com.zyke.message.presentation.home.FintechPreviewCard
import com.zyke.message.presentation.messages.components.Caption
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

internal fun plain(v: BigDecimal?): String = v?.stripTrailingZeros()?.toPlainString().orEmpty()

private fun day(date: LocalDate): String = FormatCache.pattern("d MMM yyyy", Locale.getDefault()).format(date)

private val AMOUNT_CHARS = { text: String -> text.filter { it.isDigit() || it == '.' } }

/** An amount in rupees with an inline error. */
@Composable
internal fun MoneyField(label: String, value: String, onChange: (String) -> Unit, error: String? = null, supporting: String? = null) {
    FormField(
        label, value, { onChange(AMOUNT_CHARS(it)) },
        prefix = "₹", keyboardType = KeyboardType.Decimal, large = true, supporting = supporting, error = error
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, supporting: String? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
            if (supporting != null) Caption(supporting, maxLines = 3)
        }
        Switch(checked, null)
    }
}

/**
 * Adds or edits an investment. The fields follow the kind: a deposit asks for its terms and shows what it will be worth, a
 * fund, share or gold holding asks what is invested and what it is worth now. [initial] null means a new one of [startKind].
 * [renewal] makes the sheet read as a renewal (the draft is a new holding).
 */
@Composable
internal fun InvestmentFormSheet(
    initial: Holding?,
    startKind: InvestmentKind,
    institutions: List<String>,
    today: LocalDate,
    onSave: (Holding) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    renewal: Boolean = false
) {
    val s = rememberInvestmentFormState(initial, startKind, today)
    val kind = s.kind
    val asOf = s.asOf(today)
    val draft = s.draft(initial, today)
    val errors = HoldingCheck.validate(draft, today)
    val valid = errors.isEmpty()

    FormSheet(
        title = when {
            renewal -> "Renew ${initial?.name.orEmpty()}"
            initial == null -> "Add investment"
            else -> "Edit ${initial.name}"
        },
        onDismiss = onDismiss,
        primaryLabel = when {
            renewal -> "Renew"
            initial == null -> "Add"
            else -> "Save changes"
        },
        primaryEnabled = valid,
        hint = errors.values.firstOrNull() ?: "Fill in the details",
        onPrimary = {
            var out = draft
            val entered = draft.currentValue
            if (!kind.isDeposit && entered != null) {
                val changed = initial == null || initial.currentValue != entered || initial.valueAsOf != draft.valueAsOf
                if (changed) out = InvestmentMath.withValue(draft, entered, asOf)
            }
            onSave(out)
        },
        secondaryLabel = if (onDelete != null) "Delete" else null,
        onSecondary = onDelete,
        asPage = false
    ) {
        KindAndNameFields(s, initial, renewal, institutions, errors)
        if (kind.isDeposit) DepositFields(s, errors, draft, today) else HoldingValueFields(s, errors, today)
        NotesFields(s)
    }
}

@Composable
private fun KindAndNameFields(
    s: InvestmentFormState,
    initial: Holding?,
    renewal: Boolean,
    institutions: List<String>,
    errors: Map<String, String>
) {
    var kindName by s.kindName
    var name by s.name
    var institution by s.institution
    val kind = s.kind
    if (initial == null || renewal) {
        FormGroup("What is it?") {
            val kinds = InvestmentKind.entries
            Chips(kinds.map { ChipOption(it.label, it == kind) }, onSelect = { kindName = kinds[it].name })
        }
    }
    FormField(
        "Name", name, { name = it }, error = errors.shown("name", name),
        placeholder = when (kind) {
            InvestmentKind.FIXED_DEPOSIT -> "Society FD, Bank FD 2026"
            InvestmentKind.RECURRING_DEPOSIT -> "Monthly RD"
            InvestmentKind.MUTUAL_FUND -> "Index fund, Parag Parikh Flexi Cap"
            InvestmentKind.STOCKS -> "Zerodha holdings"
            InvestmentKind.GOLD -> "Gold coins, Sovereign gold bond"
            else -> "What you call it"
        },
        capitalization = KeyboardCapitalization.Sentences
    )
    FormField(
        if (kind.isDeposit) "Bank or fund society" else "Institution or fund house (optional)", institution, { institution = it },
        suggestions = (institutions + CardCatalog.banks).distinct(), capitalization = KeyboardCapitalization.Words,
        placeholder = if (kind.isDeposit) "Where you put the money" else "AMC, broker or shop"
    )
}

@Composable
private fun DepositFields(s: InvestmentFormState, errors: Map<String, String>, draft: Holding, today: LocalDate) {
    var investedText by s.investedText
    var startText by s.startText
    var rateText by s.rateText
    var compoundingName by s.compoundingName
    var byDate by s.byDate
    var inYears by s.inYears
    var tenureText by s.tenureText
    var maturityText by s.maturityText
    var givenText by s.givenText
    var payoutName by s.payoutName
    var leads by s.leads
    var installmentText by s.installmentText
    var dayText by s.dayText
    var paidText by s.paidText
    var rdReminder by s.rdReminder
    val kind = s.kind
    val start = s.start
    val maturity = s.maturity
    val leadSet = s.leadSet
    if (kind == InvestmentKind.RECURRING_DEPOSIT) {
        MoneyField("Monthly installment", installmentText, { installmentText = it }, errors.shown("installment", installmentText))
        DayOfMonthField("Installment day of the month", dayText, { dayText = it }, supporting = "Leave unset to use the start date's day")
    } else {
        MoneyField("Amount invested", investedText, { investedText = it }, errors.shown("invested", investedText))
    }
    DateField("Start date", start, { startText = it?.toString().orEmpty() }, presets = listOf("Today" to today), supporting = errors["startDate"])
    FormField(
        "Interest rate a year (%)", rateText, { rateText = it.filter { c -> c.isDigit() || c == '.' } }, placeholder = "7.25",
        keyboardType = KeyboardType.Decimal, error = errors.shown("rate", rateText)
    )
    PickField(
        "Interest is added", Compounding.entries.map { it.label }, Compounding.valueOf(compoundingName).label,
        onPick = { picked -> Compounding.entries.firstOrNull { it.label == picked }?.let { compoundingName = it.name } },
        supporting = "Banks usually compound every quarter"
    )
    FormGroup("How long?") {
        Chips(listOf(ChipOption("Tenure", !byDate), ChipOption("Maturity date", byDate)), onSelect = { byDate = it == 1 })
        if (byDate) {
            DateField("Maturity date", maturity, { maturityText = it?.toString().orEmpty() }, supporting = errors["maturity"] ?: errors["tenure"])
        } else {
            Chips(listOf(ChipOption("Months", !inYears), ChipOption("Years", inYears)), onSelect = { inYears = it == 1 })
            FormField(
                if (inYears) "Tenure (years)" else "Tenure (months)", tenureText, { tenureText = it.filter { c -> c.isDigit() } },
                keyboardType = KeyboardType.Number, error = errors.shown("tenure", tenureText)
            )
        }
    }
    MoneyField(
        "Maturity amount as per receipt (optional)", givenText, { givenText = it }, errors.shown("maturityGiven", givenText),
        supporting = "Fund societies often have their own terms: enter the amount from your receipt to use it"
    )
    if (kind == InvestmentKind.FIXED_DEPOSIT) {
        FormGroup("Interest") {
            Chips(
                Payout.entries.map { ChipOption(it.label, it.name == payoutName) },
                onSelect = { payoutName = Payout.entries[it].name }
            )
        }
    }
    FormGroup("Remind me before it matures") {
        val options = Terms.LEAD_OPTIONS
        Chips(
            options.map { ChipOption(if (it == 0) "On the day" else "$it days before", it in leadSet) },
            onSelect = { i ->
                val lead = options[i]
                leads = (if (lead in leadSet) leadSet - lead else leadSet + lead).sortedDescending().joinToString(",")
            }
        )
        Caption("A reminder at 9:00 on each of these days", maxLines = 2)
    }
    if (kind == InvestmentKind.RECURRING_DEPOSIT) {
        SwitchRow("Remind me of each installment", rdReminder, { rdReminder = it }, "Two days before the installment day")
        FormField(
            "Installments already paid (optional)", paidText, { paidText = it.filter { c -> c.isDigit() } },
            keyboardType = KeyboardType.Number, supporting = "Counted from the start date unless you enter it"
        )
    }
    DepositPreview(draft, today)
}

@Composable
private fun HoldingValueFields(s: InvestmentFormState, errors: Map<String, String>, today: LocalDate) {
    var investedText by s.investedText
    var currentText by s.currentText
    var asOfText by s.asOfText
    var startText by s.startText
    val start = s.start
    val asOf = s.asOf(today)
    MoneyField("Amount invested", investedText, { investedText = it }, errors.shown("invested", investedText))
    MoneyField(
        "Current value", currentText, { currentText = it }, errors.shown("currentValue", currentText),
        supporting = "What it is worth today"
    )
    DateField("Value as of", asOf, { asOfText = (it ?: today).toString() }, presets = listOf("Today" to today))
    DateField(
        "Started on (optional)", start, { startText = it?.toString().orEmpty() }, clearable = true,
        supporting = "With a date, the yearly growth rate is shown"
    )
}

@Composable
private fun NotesFields(s: InvestmentFormState) {
    var notes by s.notes
    var receipt by s.receipt
    val kind = s.kind
    FormField("Receipt or certificate number (optional)", receipt, { receipt = it }, capitalization = KeyboardCapitalization.Characters)
    FormField(
        "Notes (optional)", notes, { notes = it }, capitalization = KeyboardCapitalization.Sentences, singleLine = false,
        placeholder = if (kind.isDeposit) "Nominee, folio, branch" else "Units, NAV, folio"
    )
}

private fun Map<String, String>.shown(field: String, text: String): String? = this[field]?.takeIf { text.isNotBlank() }

/** "Matures on 12 Mar 2027 · ₹1,07,186 · interest ₹7,186 · 128 days to go", live as the terms are typed. */
@Composable
private fun DepositPreview(h: Holding, today: LocalDate) {
    val maturity = InvestmentMath.maturityDate(h)
    val value = InvestmentMath.maturityValue(h)
    if (maturity == null) return
    val days = InvestmentMath.daysToMaturity(h, today) ?: 0
    val interest = InvestmentMath.interestAtMaturity(h)
    val given = h.terms.maturityAmountGiven != null && h.terms.payout == Payout.CUMULATIVE || (h.kind == InvestmentKind.RECURRING_DEPOSIT && h.terms.maturityAmountGiven != null)
    val text = buildString {
        append("Matures on ${day(maturity)}")
        if (h.kind == InvestmentKind.RECURRING_DEPOSIT) {
            if (value != null) append(" · maturity ${money(value)}")
            InvestmentMath.totalDeposit(h)?.let { append(" · total deposited ${money(it)}") }
        } else {
            if (value != null) append(" · ${money(value)}")
        }
        if (interest != null && interest.signum() > 0) append(" · interest ${money(interest)}")
        append(
            when {
                days > 1 -> " · $days days to go"
                days == 1L -> " · tomorrow"
                days == 0L -> " · today"
                else -> " · ${-days} days ago"
            }
        )
    }
    FintechPreviewCard(text, if (given) "From your receipt" else "Estimated from the rate and tenure")
}
