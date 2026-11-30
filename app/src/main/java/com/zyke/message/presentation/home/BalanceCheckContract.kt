package com.zyke.message.presentation.home

import com.zyke.message.domain.balance.BalanceRequest
import com.zyke.message.domain.balance.EnquiryEdit
import com.zyke.message.domain.balance.EnquirySetup
import com.zyke.message.domain.balance.RefreshRun

/** "Check balance by SMS": the person's changes to the bank presets, the saved UAN, the last request per account. */
object BalanceCheckContract {
    data class State(
        val setup: EnquirySetup = EnquirySetup(),
        /** The UAN, digits only; empty when none is saved. */
        val uan: String = "",
        /** The last request per account or fund, by request key. */
        val requests: Map<String, BalanceRequest> = emptyMap(),
        /** Bank keys the person confirmed once with "Always send without asking". */
        val skipConfirm: Set<String> = emptySet(),
        /** What the last "Refresh balances before my digest" did for each account. */
        val refreshRun: RefreshRun? = null
    )

    sealed interface Intent {
        data class SetSkipConfirm(val key: String, val skip: Boolean) : Intent
        data class SaveEdit(val key: String, val edit: EnquiryEdit) : Intent
        data class ClearEdit(val key: String) : Intent
        data class SaveUan(val uan: String) : Intent

        /** A request was started from the system's own text composer, so the tile shows it as sent. */
        data class RecordRequest(val request: BalanceRequest) : Intent
    }

    sealed interface Effect
}
