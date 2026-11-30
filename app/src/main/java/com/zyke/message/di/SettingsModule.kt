package com.zyke.message.di

import android.content.Context
import com.zyke.message.data.repository.CategoryOverrideRepositoryImpl
import com.zyke.message.data.repository.MutedSenderRepositoryImpl
import com.zyke.message.data.repository.NicknameRepositoryImpl
import com.zyke.message.data.repository.PaymentNotesRepositoryImpl
import com.zyke.message.data.repository.SettingsRepositoryImpl
import com.zyke.message.data.repository.UserMessageStateRepositoryImpl
import com.zyke.message.data.repository.MergeRepositoryImpl
import com.zyke.message.data.repository.ReminderRepositoryImpl
import com.zyke.message.domain.repository.CategoryOverrideRepository
import com.zyke.message.domain.repository.MergeRepository
import com.zyke.message.domain.repository.MutedSenderRepository
import com.zyke.message.domain.repository.NicknameRepository
import com.zyke.message.domain.repository.PaymentNotesRepository
import com.zyke.message.domain.repository.ReminderRepository
import com.zyke.message.domain.repository.SettingsRepository
import com.zyke.message.domain.repository.UserMessageStateRepository

/** What the person set up about the app and how it reads and names their texts. */
interface SettingsParts {
    val settings: SettingsRepository
    val tourSeen: com.zyke.message.domain.tour.TourSeenRepository
    val userMessageState: UserMessageStateRepository
    val categoryOverrides: CategoryOverrideRepository
    val tokenRules: com.zyke.message.domain.repository.TokenRuleRepository
    val mutedSenders: MutedSenderRepository
    val nicknames: NicknameRepository
    val paymentNotes: PaymentNotesRepository
    val learnedTemplates: com.zyke.message.domain.repository.LearnedTemplateRepository
    val merges: MergeRepository
    val customCategories: com.zyke.message.domain.repository.CustomCategoryRepository
    val namingEdits: com.zyke.message.domain.nickname.NamingEdits
    val reminders: ReminderRepository
    val planActions: com.zyke.message.domain.repository.PlanActionRepository
    val calendarEvents: com.zyke.message.domain.repository.CalendarEventRepository
    val insightsFilter: com.zyke.message.domain.repository.InsightsFilterRepository
    val recentSearches: com.zyke.message.domain.search.RecentSearchStore
    val hiddenAccounts: com.zyke.message.domain.repository.HiddenAccountRepository
    val accountOverrides: com.zyke.message.domain.accounts.AccountOverrideRepository
    val dailyBudgetOverride: com.zyke.message.domain.budget.DailyBudgetOverrideRepository
    val triage: com.zyke.message.domain.triage.TriageRepository
    val homeLayout: com.zyke.message.domain.home.HomeLayoutRepository
    /** Who login codes are passed on to. Nothing in Demo mode: nothing is stored, nothing can be sent. */
    val codeSharing: com.zyke.message.domain.sharing.CodeSharingRepository
}

internal class SettingsModule(private val context: Context, private val demo: Boolean) : SettingsParts {
    override val settings: SettingsRepository by lazy { SettingsRepositoryImpl(context) }
    override val tourSeen: com.zyke.message.domain.tour.TourSeenRepository by lazy { com.zyke.message.data.repository.TourSeenRepositoryImpl(context) }
    override val userMessageState: UserMessageStateRepository by lazy { UserMessageStateRepositoryImpl(context) }
    override val categoryOverrides: CategoryOverrideRepository by lazy { CategoryOverrideRepositoryImpl(context) }
    override val tokenRules: com.zyke.message.domain.repository.TokenRuleRepository by lazy { com.zyke.message.data.repository.TokenRuleRepositoryImpl(context) }
    override val mutedSenders: MutedSenderRepository by lazy { MutedSenderRepositoryImpl(context) }
    override val nicknames: NicknameRepository by lazy { NicknameRepositoryImpl(context) }
    override val paymentNotes: PaymentNotesRepository by lazy { PaymentNotesRepositoryImpl(context) }
    override val learnedTemplates: com.zyke.message.domain.repository.LearnedTemplateRepository by lazy { com.zyke.message.data.repository.LearnedTemplateRepositoryImpl(context) }
    override val merges: MergeRepository by lazy { MergeRepositoryImpl(context) }
    override val customCategories: com.zyke.message.domain.repository.CustomCategoryRepository by lazy { com.zyke.message.data.repository.CustomCategoryRepositoryImpl(context) }
    /** The one way a payment or payee is given a name and / or a category, so every screen does it alike. */
    override val namingEdits: com.zyke.message.domain.nickname.NamingEdits by lazy { com.zyke.message.domain.nickname.NamingEdits(nicknames, categoryOverrides, customCategories) }
    override val reminders: ReminderRepository by lazy { ReminderRepositoryImpl(context) }
    override val planActions: com.zyke.message.domain.repository.PlanActionRepository by lazy { com.zyke.message.data.repository.PlanActionRepositoryImpl(context) }
    override val calendarEvents: com.zyke.message.domain.repository.CalendarEventRepository by lazy { com.zyke.message.data.repository.CalendarEventRepositoryImpl(context) }
    override val insightsFilter: com.zyke.message.domain.repository.InsightsFilterRepository by lazy { com.zyke.message.data.repository.InsightsFilterRepositoryImpl(context) }
    override val recentSearches: com.zyke.message.domain.search.RecentSearchStore by lazy { com.zyke.message.data.repository.RecentSearchStoreImpl(context) }
    override val hiddenAccounts: com.zyke.message.domain.repository.HiddenAccountRepository by lazy { com.zyke.message.data.repository.HiddenAccountRepositoryImpl(context) }
    override val accountOverrides: com.zyke.message.domain.accounts.AccountOverrideRepository by lazy { com.zyke.message.data.repository.AccountOverrideRepositoryImpl(context) }
    override val dailyBudgetOverride: com.zyke.message.domain.budget.DailyBudgetOverrideRepository by lazy { com.zyke.message.data.repository.DailyBudgetOverrideRepositoryImpl(context) }
    /** The order and modes of Home's stacks of cards, and the cards restored from Auto cleared (prefs `triage_prefs`; in memory in the demo). */
    override val triage: com.zyke.message.domain.triage.TriageRepository by lazy { com.zyke.message.data.repository.TriageRepositoryImpl(context) }
    /** Which optional parts of Home are shown (prefs `home_layout`, in backups; in memory in the demo because `context` is the demo context). */
    override val homeLayout: com.zyke.message.domain.home.HomeLayoutRepository by lazy { com.zyke.message.data.repository.HomeLayoutRepositoryImpl(context) }
    override val codeSharing: com.zyke.message.domain.sharing.CodeSharingRepository by lazy { if (demo) com.zyke.message.domain.sharing.NoCodeSharing else com.zyke.message.data.repository.CodeSharingRepositoryImpl(context) }
}
