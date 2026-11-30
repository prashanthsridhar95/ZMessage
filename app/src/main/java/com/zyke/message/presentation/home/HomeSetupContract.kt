package com.zyke.message.presentation.home

import com.zyke.message.domain.balance.RefreshRun
import com.zyke.message.domain.home.HomeLayout
import com.zyke.message.domain.home.PaidBill
import com.zyke.message.domain.triage.TriageSettings
import com.zyke.message.domain.teach.LearnedTemplate
import java.math.BigDecimal

/**
 * The person's own choices and small lists that shape Home and its pages: which parts of Home are shown, how the deck is ordered,
 * each card's monthly limit, the bills marked as paid by hand, and the message formats the person taught the app. Home's own state
 * ([HomeContract]) is what is computed from the inbox; this is what the person set.
 */
object HomeSetupContract {
    data class State(
        val layout: HomeLayout = HomeLayout.CALM,
        /** Market watch is switched on in Settings (the market strip needs it). */
        val marketWatchOn: Boolean = false,
        val triage: TriageSettings = TriageSettings(),
        /** The monthly spending limit of each card, by card key. */
        val cardLimits: Map<String, Long> = emptyMap(),
        val paidBills: List<PaidBill> = emptyList(),
        val taughtFormats: List<LearnedTemplate> = emptyList(),
        /** The lowest balance the person wants to stay above, for "Can I afford it?". */
        val lowBalanceFloor: BigDecimal? = null,
        /** What the last "refresh balances before my digest" did, per account. */
        val balanceRefresh: RefreshRun? = null
    )

    sealed interface Intent {
        data class SaveLayout(val layout: HomeLayout) : Intent
        data class SaveTriage(val settings: TriageSettings) : Intent
        data class SetCardLimit(val cardKey: String, val limit: Long) : Intent
        data class ClearCardLimit(val cardKey: String) : Intent
        data class RecordPaidBill(val bill: PaidBill) : Intent
        data class RemovePaidBill(val key: String) : Intent

        /** Teaches a format at [index] (last by default); a format with the same id is replaced. */
        data class AddTaughtFormat(val template: LearnedTemplate, val index: Int = Int.MAX_VALUE) : Intent
        data class RemoveTaughtFormat(val id: String) : Intent
    }

    sealed interface Effect
}
