package com.zyke.message.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zyke.message.domain.search.SearchHit
import com.zyke.message.domain.search.SearchKind
import com.zyke.message.domain.search.SearchPages
import com.zyke.message.domain.settings.SettingsIndex
import com.zyke.message.presentation.dashboard.DashboardRoute
import com.zyke.message.presentation.dashboard.DashboardViewModel
import com.zyke.message.presentation.home.HomeContract
import com.zyke.message.presentation.home.HomePage
import com.zyke.message.presentation.home.HomeRoute
import com.zyke.message.presentation.home.HomeViewModel
import com.zyke.message.presentation.investments.InvestmentRequest
import com.zyke.message.presentation.investments.InvestmentRequests
import com.zyke.message.presentation.messages.MessagesRoute
import com.zyke.message.presentation.messages.MessagesViewModel
import com.zyke.message.presentation.messaging.ComposerViewModel
import com.zyke.message.presentation.settings.SettingsDeepLink

/**
 * Where a search result goes: tabs and Home's own pages are reached by dismissing the search and then asking for them; a
 * setting opens Settings on the page that holds it.
 */
internal fun openSearchHit(
    hit: SearchHit,
    onHomeIntent: (HomeContract.Intent) -> Unit,
    onDismiss: () -> Unit,
    navigate: (AppTab) -> Unit,
    openSettings: () -> Unit
) {
    fun home(intent: HomeContract.Intent?) {
        onDismiss()
        navigate(AppTab.HOME)
        if (intent != null) onHomeIntent(intent)
    }
    when (hit.kind) {
        SearchKind.MESSAGE, SearchKind.HAND_MADE, SearchKind.TAG -> hit.messageId?.let { home(HomeContract.Intent.OpenMessage(it)) }
        SearchKind.ACCOUNT -> home(HomeContract.Intent.OpenAccount(hit.id))
        SearchKind.GOAL -> home(HomeContract.Intent.OpenGoals)
        SearchKind.REMINDER -> home(HomeContract.Intent.OpenReminders)
        SearchKind.EVENT -> home(HomeContract.Intent.OpenAgenda)
        SearchKind.STOCK -> Unit
        // A setting: Settings opens on the page that holds it.
        SearchKind.SETTING -> {
            val page = SettingsIndex.all.firstOrNull { it.id == hit.id }?.page
            onDismiss()
            SettingsDeepLink.pending = page?.name
            openSettings()
        }
        SearchKind.PAGE -> openSearchPage(hit.id, ::home, onDismiss, navigate, openSettings)
    }
}

private fun openSearchPage(
    id: String,
    home: (HomeContract.Intent?) -> Unit,
    onDismiss: () -> Unit,
    navigate: (AppTab) -> Unit,
    openSettings: () -> Unit
) {
    when (id) {
        SearchPages.ACCOUNTS -> { onDismiss(); navigate(AppTab.ACCOUNTS) }
        SearchPages.INVESTMENTS -> {
            onDismiss()
            InvestmentRequests.pending.value = InvestmentRequest(null)
        }
        SearchPages.BILLS -> { onDismiss(); navigate(AppTab.BILLS) }
        SearchPages.INSIGHTS -> { onDismiss(); navigate(AppTab.MONEY) }
        SearchPages.MESSAGES -> { onDismiss(); navigate(AppTab.INBOX) }
        SearchPages.SETTINGS -> { onDismiss(); openSettings() }
        SearchPages.CALENDAR -> home(HomeContract.Intent.OpenCalendar)
        SearchPages.GOALS -> home(HomeContract.Intent.OpenGoals)
        SearchPages.REMINDERS -> home(HomeContract.Intent.OpenReminders)
        SearchPages.SUBSCRIPTIONS -> home(HomeContract.Intent.OpenSubscriptions)
    }
}

/** The page of the shell that [tab] names; every tab but Messages and Money is one of Home's pages. */
@Composable
internal fun ShellTab(
    tab: AppTab,
    modifier: Modifier,
    navigate: (AppTab) -> Unit,
    home: HomeViewModel,
    dashboard: DashboardViewModel,
    messages: MessagesViewModel,
    composer: ComposerViewModel,
    onRequestPermission: () -> Unit
) {
    when (tab) {
        AppTab.HOME -> HomeRoute(viewModel = home, onNavigate = navigate, onRequestPermission = onRequestPermission, modifier = modifier)
        AppTab.MONEY -> DashboardRoute(viewModel = dashboard, onRequestPermission = onRequestPermission, modifier = modifier)
        AppTab.BILLS -> HomeRoute(
            viewModel = home, onNavigate = navigate, onRequestPermission = onRequestPermission, modifier = modifier, page = HomePage.BILLS
        )
        AppTab.ACCOUNTS -> HomeRoute(
            viewModel = home, onNavigate = navigate, onRequestPermission = onRequestPermission,
            modifier = modifier, page = HomePage.ACCOUNTS
        )
        AppTab.INBOX -> MessagesRoute(messages, composer, modifier)
    }
}
