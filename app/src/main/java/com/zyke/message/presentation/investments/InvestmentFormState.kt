package com.zyke.message.presentation.investments

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.zyke.message.domain.investments.Compounding
import com.zyke.message.domain.investments.Holding
import com.zyke.message.domain.investments.HoldingStatus
import com.zyke.message.domain.investments.InvestmentKind
import com.zyke.message.domain.investments.InvestmentMath
import com.zyke.message.domain.investments.Payout
import com.zyke.message.domain.investments.Terms
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * What the person has typed into the investment form so far. Each field is a saveable state, so the draft survives
 * rotation; the derived values and the [Holding] being built read from them.
 */
internal class InvestmentFormState(
    val kindName: MutableState<String>,
    val name: MutableState<String>,
    val institution: MutableState<String>,
    val investedText: MutableState<String>,
    val currentText: MutableState<String>,
    val asOfText: MutableState<String>,
    val startText: MutableState<String>,
    val notes: MutableState<String>,
    val receipt: MutableState<String>,
    val rateText: MutableState<String>,
    val compoundingName: MutableState<String>,
    val byDate: MutableState<Boolean>,
    val inYears: MutableState<Boolean>,
    val tenureText: MutableState<String>,
    val maturityText: MutableState<String>,
    val givenText: MutableState<String>,
    val payoutName: MutableState<String>,
    val leads: MutableState<String>,
    val installmentText: MutableState<String>,
    val dayText: MutableState<String>,
    val paidText: MutableState<String>,
    val rdReminder: MutableState<Boolean>
) {
    val kind: InvestmentKind get() = InvestmentKind.valueOf(kindName.value)
    val start: LocalDate? get() = runCatching { LocalDate.parse(startText.value) }.getOrNull()
    val maturity: LocalDate? get() = runCatching { LocalDate.parse(maturityText.value) }.getOrNull()
    val leadSet: Set<Int> get() = leads.value.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()

    fun asOf(today: LocalDate): LocalDate = runCatching { LocalDate.parse(asOfText.value) }.getOrNull() ?: today

    /** The holding the fields describe right now. */
    fun draft(initial: Holding?, today: LocalDate): Holding {
        val asOf = asOf(today)
        val tenureMonths = tenureText.value.toIntOrNull()?.let { if (inYears.value) it * 12 else it }
        return Holding(
            id = initial?.id ?: UUID.randomUUID().toString(), kind = kind,
            name = name.value.trim(), institution = institution.value.trim(),
            invested = if (kind == InvestmentKind.RECURRING_DEPOSIT) BigDecimal.ZERO
            else investedText.value.toBigDecimalOrNull() ?: BigDecimal.ZERO,
            currentValue = currentText.value.toBigDecimalOrNull(), valueAsOf = if (currentText.value.isBlank()) null else asOf,
            startDate = start, notes = notes.value.trim(), receiptNo = receipt.value.trim(),
            terms = if (!kind.isDeposit) Terms() else Terms(
                ratePercent = rateText.value.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                compounding = Compounding.valueOf(compoundingName.value),
                tenureMonths = if (byDate.value) null else tenureMonths,
                maturityDate = if (byDate.value) maturity else null,
                maturityAmountGiven = givenText.value.toBigDecimalOrNull(),
                payout = if (kind == InvestmentKind.FIXED_DEPOSIT) Payout.valueOf(payoutName.value) else Payout.CUMULATIVE,
                monthlyInstallment = installmentText.value.toBigDecimalOrNull(),
                installmentDay = dayText.value.toIntOrNull(),
                installmentsPaidOverride = paidText.value.toIntOrNull(),
                remindLeadDays = leadSet, installmentReminder = rdReminder.value
            ),
            status = initial?.status ?: HoldingStatus.ACTIVE,
            closedOn = initial?.closedOn, closedAmount = initial?.closedAmount,
            history = initial?.history.orEmpty(), renewedFrom = initial?.renewedFrom
        )
    }
}

/** Starts the form from [initial], or blank for a new holding of [startKind]. */
@Composable
internal fun rememberInvestmentFormState(initial: Holding?, startKind: InvestmentKind, today: LocalDate): InvestmentFormState {
    val t0 = initial?.terms ?: Terms()
    // Tenure is entered in months or years; or the maturity date is entered and the tenure is worked out.
    val startTenure = initial?.let { InvestmentMath.tenureMonths(it) }
    return InvestmentFormState(
        kindName = rememberSaveable { mutableStateOf((initial?.kind ?: startKind).name) },
        name = rememberSaveable { mutableStateOf(initial?.name.orEmpty()) },
        institution = rememberSaveable { mutableStateOf(initial?.institution.orEmpty()) },
        investedText = rememberSaveable { mutableStateOf(plain(initial?.invested?.takeIf { it.signum() > 0 })) },
        currentText = rememberSaveable { mutableStateOf(plain(initial?.currentValue)) },
        asOfText = rememberSaveable { mutableStateOf((initial?.valueAsOf ?: today).toString()) },
        startText = rememberSaveable {
            mutableStateOf((initial?.startDate ?: if ((initial?.kind ?: startKind).isDeposit) today else null)?.toString().orEmpty())
        },
        notes = rememberSaveable { mutableStateOf(initial?.notes.orEmpty()) },
        receipt = rememberSaveable { mutableStateOf(initial?.receiptNo.orEmpty()) },
        rateText = rememberSaveable { mutableStateOf(plain(initial?.terms?.ratePercent?.takeIf { it.signum() > 0 })) },
        compoundingName = rememberSaveable { mutableStateOf(t0.compounding.name) },
        byDate = rememberSaveable { mutableStateOf(initial != null && t0.tenureMonths == null && t0.maturityDate != null) },
        inYears = rememberSaveable { mutableStateOf(startTenure != null && startTenure % 12 == 0) },
        tenureText = rememberSaveable {
            mutableStateOf(startTenure?.let { if (it % 12 == 0) (it / 12).toString() else it.toString() } ?: if (initial == null) "12" else "")
        },
        maturityText = rememberSaveable { mutableStateOf(t0.maturityDate?.toString().orEmpty()) },
        givenText = rememberSaveable { mutableStateOf(plain(t0.maturityAmountGiven)) },
        payoutName = rememberSaveable { mutableStateOf(t0.payout.name) },
        leads = rememberSaveable { mutableStateOf(t0.remindLeadDays.sortedDescending().joinToString(",")) },
        installmentText = rememberSaveable { mutableStateOf(plain(t0.monthlyInstallment)) },
        dayText = rememberSaveable { mutableStateOf(t0.installmentDay?.toString().orEmpty()) },
        paidText = rememberSaveable { mutableStateOf(t0.installmentsPaidOverride?.toString().orEmpty()) },
        rdReminder = rememberSaveable { mutableStateOf(t0.installmentReminder) }
    )
}
