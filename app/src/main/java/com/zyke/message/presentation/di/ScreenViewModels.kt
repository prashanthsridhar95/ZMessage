package com.zyke.message.presentation.di

import androidx.activity.ComponentActivity
import androidx.compose.runtime.ProvidedValue
import androidx.lifecycle.ViewModelProvider
import com.zyke.message.di.AppContainer
import com.zyke.message.presentation.goals.GoalSavingsViewModel
import com.zyke.message.domain.balance.AppBalanceSender
import com.zyke.message.presentation.home.BalanceCheckViewModel
import com.zyke.message.presentation.home.HomeSetupViewModel
import com.zyke.message.presentation.home.LocalBalanceCheck
import com.zyke.message.presentation.home.LocalHomeSetup
import com.zyke.message.presentation.goals.LocalGoalSavings
import com.zyke.message.presentation.ledger.LedgerViewModel
import com.zyke.message.presentation.ledger.LocalLedger
import com.zyke.message.presentation.networth.LocalWealth
import com.zyke.message.presentation.networth.WealthViewModel
import com.zyke.message.domain.sharing.AppCodeSharingSystem
import com.zyke.message.presentation.backup.AutoBackupViewModel
import com.zyke.message.presentation.backup.LocalAutoBackup
import com.zyke.message.presentation.backup.LocalRestore
import com.zyke.message.presentation.backup.LocalWelcomeBack
import com.zyke.message.presentation.backup.RestoreViewModel
import com.zyke.message.presentation.backup.WelcomeBackViewModel
import com.zyke.message.domain.mms.MmsPictureSource
import com.zyke.message.presentation.messages.components.LocalMmsPictures
import com.zyke.message.presentation.review.LocalYearReview
import com.zyke.message.presentation.review.YearReviewViewModel
import com.zyke.message.presentation.search.LocalSearch
import com.zyke.message.presentation.search.SearchViewModel
import com.zyke.message.presentation.settings.CodeSharingViewModel
import com.zyke.message.presentation.settings.DiagnosticsViewModel
import com.zyke.message.presentation.settings.LocalCodeSharing
import com.zyke.message.presentation.settings.LocalDiagnostics

/**
 * The composition root of the screen-level view models that more than one screen reads (what the person taught the app, goal
 * savings, Home's setup, net worth and investments): the one place in presentation, apart from the activities, that sees the container. [MainActivity] calls
 * [screenViewModels] once and provides [locals]; composables read the `LocalXxx` and never the container.
 */
class ScreenViewModels internal constructor(
    val ledger: LedgerViewModel,
    val goalSavings: GoalSavingsViewModel,
    val homeSetup: HomeSetupViewModel,
    val wealth: WealthViewModel,
    val diagnostics: DiagnosticsViewModel,
    val balanceCheck: BalanceCheckViewModel,
    val codeSharing: CodeSharingViewModel,
    val search: SearchViewModel,
    val yearReview: YearReviewViewModel,
    val autoBackup: AutoBackupViewModel,
    val restore: RestoreViewModel,
    val welcomeBack: WelcomeBackViewModel,
    val mmsPictures: MmsPictureSource
) {
    /** What the app shell provides to every composable. */
    val locals: Array<ProvidedValue<*>>
        get() = arrayOf(LocalLedger provides ledger, LocalGoalSavings provides goalSavings, LocalHomeSetup provides homeSetup, LocalWealth provides wealth, LocalDiagnostics provides diagnostics, LocalBalanceCheck provides balanceCheck, LocalCodeSharing provides codeSharing, LocalSearch provides search, LocalYearReview provides yearReview, LocalAutoBackup provides autoBackup, LocalRestore provides restore, LocalWelcomeBack provides welcomeBack, LocalMmsPictures provides mmsPictures)
}

/** Builds the view models for [activity] (kept across rotation, like `by viewModels`) from [container]. */
fun screenViewModels(activity: ComponentActivity, container: AppContainer): ScreenViewModels {
    fun <T : androidx.lifecycle.ViewModel> of(type: Class<T>, factory: ViewModelProvider.Factory): T = ViewModelProvider(activity, factory)[type]
    return ScreenViewModels(
        ledger = of(
            LedgerViewModel::class.java,
            LedgerViewModel.Factory(
                container.nicknames, container.categoryOverrides, container.customCategories, container.tokenRules, container.imageStore,
                container.logoList, container.paymentNotes, container.namingEdits, container.setAsides, container.manualEntries,
                container.cardBills, container.samePayments,
                inbox = { container.observeMessages() },
                calmInbox = { gap -> container.observeMessages.calm(gap) }
            )
        ),
        goalSavings = of(
            GoalSavingsViewModel::class.java,
            GoalSavingsViewModel.Factory(container.goals, container.goalContributions, container.goalSavings)
        ),
        homeSetup = of(
            HomeSetupViewModel::class.java,
            HomeSetupViewModel.Factory(
                container.homeLayout, container.triage, container.cardLimits, container.paidBills, container.learnedTemplates,
                container.watchlist, container.settings, container.balanceCheck
            )
        ),
        wealth = of(WealthViewModel::class.java, WealthViewModel.Factory(container.netWorth, container.loans, container.investments)),
        diagnostics = of(DiagnosticsViewModel::class.java, DiagnosticsViewModel.Factory(container.developerChecks)),
        balanceCheck = of(BalanceCheckViewModel::class.java, BalanceCheckViewModel.Factory(container.balanceCheck, AppBalanceSender)),
        codeSharing = of(
            CodeSharingViewModel::class.java,
            CodeSharingViewModel.Factory(container.codeSharing, container.settings, AppCodeSharingSystem) { container.smsRepository.refreshRecent() }
        ),
        search = of(SearchViewModel::class.java, SearchViewModel.Factory(container.recentSearches)),
        yearReview = of(YearReviewViewModel::class.java, YearReviewViewModel.Factory()),
        // The backup parts are built when a backup screen first asks, not at start.
        autoBackup = of(AutoBackupViewModel::class.java, AutoBackupViewModel.Factory { container.backupService }),
        restore = of(RestoreViewModel::class.java, RestoreViewModel.Factory { container.backupService }),
        welcomeBack = of(WelcomeBackViewModel::class.java, WelcomeBackViewModel.Factory { container.welcomeBackupService }),
        mmsPictures = container.mmsPictures
    )
}
