package com.zyke.message.presentation.settings

import com.zyke.message.domain.diagnostics.ParsingDiagnostics
import com.zyke.message.domain.dashboard.CategoryLimits
import com.zyke.message.domain.model.AppSettings
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.model.ThemeMode
import com.zyke.message.domain.model.UserCard
import com.zyke.message.domain.plan.MoneyPlan
import com.zyke.message.domain.plan.PlanItem
import com.zyke.message.domain.plan.SalaryPattern
import java.math.BigDecimal

object SettingsContract {

    data class State(
        val settings: AppSettings = AppSettings(),
        /** UPI Lite top-ups the RCS reader has caught from Google Pay; counted when the RCS section is shown. */
        val rcsTopUps: Int = 0,
        /** Null until the inbox has been read (or when SMS access is missing). */
        val diagnostics: ParsingDiagnostics? = null,
        val confirmingReset: Boolean = false,
        val cards: List<UserCard> = emptyList(),
        /** Categories with a daily and / or monthly limit, and where they stand today and this month. */
        val limits: List<CategoryLimits> = emptyList(),
        val dailyLimits: Map<MessageCategory, BigDecimal> = emptyMap(),
        val monthlyLimits: Map<MessageCategory, BigDecimal> = emptyMap(),
        /** Carry-over choices and money moved between budgets. */
        val budgetAdjustments: com.zyke.message.domain.dashboard.BudgetAdjustments = com.zyke.message.domain.dashboard.BudgetAdjustments(),
        /** The monthly budgets this cycle: what is assigned, moved, carried, spent, and what is not yet assigned. */
        val budgetStatus: com.zyke.message.domain.dashboard.BudgetStatus? = null,
        /** What the person has told the app about their month. */
        val plan: MoneyPlan = MoneyPlan(),
        /** The pay cycle now in force, from the person's choice. */
        val cycleRange: com.zyke.message.domain.dashboard.DateRange? = null,
        /** Every card and account the app knows: those found in the messages and those the person added. */
        val accounts: List<com.zyke.message.domain.accounts.AccountSummary> = emptyList(),
        /** What the plan leaves to spend in a month, once what is committed is taken out. */
        val spendable: BigDecimal? = null,
        /** Monthly limits worked out from the plan and from what has been spent, to set in one tap. */
        val limitSuggestions: List<com.zyke.message.domain.forecast.LimitSuggestion> = emptyList(),
        /** Credit card spending against the one limit set for all cards. */
        val cardSpend: com.zyke.message.domain.accounts.CardSpendLimitStatus? = null,
        /** The salary the messages show arriving each month, if there is one. It is used ahead of the entered amount. */
        val spottedSalary: SalaryPattern? = null,
        /** The WhatsApp dialer widget: the country its chip starts on (null: from the SIM and the phone's language), the app chosen when two are installed, and whether the launcher can be asked to pin the widget. */
        val dialerCountryIso: String? = null,
        val dialerApp: com.zyke.message.domain.dialer.WhatsAppApp? = null,
        val dialerCanPin: Boolean = false
    )

    sealed interface Intent {
        /** Starts reading the inbox for diagnostics, if SMS access is granted. */
        data class ScreenStarted(val permissionGranted: Boolean) : Intent
        data class SetScreenProtection(val enabled: Boolean) : Intent
        data class SetThemeMode(val mode: ThemeMode) : Intent
        data class SetCustomAccent(val argb: Long) : Intent
        data class SetAppIcon(val icon: com.zyke.message.domain.model.AppIconChoice) : Intent
        data class SetHapticFeedback(val enabled: Boolean) : Intent
        data class SetPerformanceMode(val mode: com.zyke.message.domain.model.PerformanceMode) : Intent
        data class SetAccent(val accent: com.zyke.message.domain.model.AccentColor) : Intent
        data class SetHideAmounts(val enabled: Boolean) : Intent
        data class SetAuthForAmounts(val enabled: Boolean) : Intent
        data class SetRevealDuration(val duration: com.zyke.message.domain.privacy.RevealDuration) : Intent
        data class SetFetchLogos(val enabled: Boolean) : Intent
        data class SetAppLock(val enabled: Boolean) : Intent
        data class SetMorningDigest(val enabled: Boolean) : Intent
        data class SetRefreshBalances(val enabled: Boolean) : Intent
        data class SetLiveAlerts(val enabled: Boolean) : Intent
        data class SetWeeklySummary(val enabled: Boolean) : Intent
        data class SetHeadsUp(val enabled: Boolean) : Intent
        data class SetLowBalanceFloor(val text: String) : Intent
        data class SaveCard(val card: UserCard) : Intent
        data class DeleteCard(val id: String) : Intent
        /** Sets (or, for a blank value, clears) the daily and monthly limit of a category. */
        data class SetLimits(
            val category: MessageCategory,
            val daily: String,
            val monthly: String,
            /** Null leaves the carry-over choice as it is. */
            val carry: com.zyke.message.domain.dashboard.CarryOver? = null
        ) : Intent
        /** Moves part of what is left of one budget to another, this cycle. */
        data class MoveBudget(val from: MessageCategory, val to: MessageCategory, val amount: String) : Intent
        /** Takes back the last move of this cycle. */
        data object UndoBudgetMove : Intent
        data class RemoveLimits(val category: MessageCategory) : Intent
        /** The most to spend on credit cards in a month, all cards together; blank clears it. */
        data class SetCardLimit(val amount: String) : Intent
        /** The usual monthly salary and the day it arrives; a blank amount clears it. */
        data class SetSalary(val amount: String, val day: String) : Intent
        data class SetSavingsGoal(val amount: String) : Intent
        /** Where the month starts; [day] is only used for the day-of-month choice. */
        data class SetCycle(val mode: com.zyke.message.domain.cycle.CycleMode, val day: String) : Intent
        data class SavePlanItem(val item: PlanItem) : Intent
        data class DeletePlanItem(val id: String) : Intent
        data object AskReset : Intent
        data object CancelReset : Intent
        data object ConfirmReset : Intent
        data object ShareDiagnostics : Intent
        /** Stops reading the phone's messages and listening for new ones, or starts again. */
        data class SetReadingPaused(val paused: Boolean) : Intent

        /** Carry on reading: the pause is lifted and what arrived meanwhile is looked at. */
        data object ResumeReading : Intent

        /** Posts a made-up code alert, so the person can see for themselves that one would arrive. */
        data object SendTestCodeAlert : Intent

        /** The RCS section was shown: count what the reader has caught. */
        data object RcsShown : Intent
        /** The transactions read so far, as a spreadsheet. */
        data object ExportTransactions : Intent
        /** The person's own setup (plan, limits, cards, goals, reminders, events, entries), as a file. */
        data object ExportSetup : Intent

        /** "Delete all my data" was confirmed: everything the app kept is erased and the app closes. */
        data object DeleteEverything : Intent
        /** The logo list (shop names and the web addresses of the pictures chosen from the web), as a file to hand on. */
        data object ExportLogoList : Intent
        /** The country the WhatsApp dialer widget's chip starts on. */
        data class SetDialerCountry(val iso: String) : Intent
        /** Asks again which WhatsApp app to open when both are installed. */
        data object ForgetDialerApp : Intent
        /** Asks the launcher to add the WhatsApp dialer widget to the home screen. */
        data object PinDialerWidget : Intent
    }

    sealed interface Effect {
        /** Write [text] to a file named [fileName] and offer it to the apps that can receive it. */
        data class ShareReport(val fileName: String, val text: String) : Effect
        data class ShowMessage(val text: String) : Effect

        /** Everything was erased: close the app at once, so nothing still in memory writes itself back. */
        data object CloseApp : Effect
        /** A file made from the person's own data, to offer to whichever app they pick. */
        data class ShareData(val fileName: String, val text: String, val mimeType: String, val subject: String) : Effect
    }
}
