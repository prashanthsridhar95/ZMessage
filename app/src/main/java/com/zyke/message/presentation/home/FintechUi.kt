package com.zyke.message.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.repeatOnLifecycle
import com.zyke.message.domain.accounts.AccountSummary
import com.zyke.message.domain.accounts.AccountsOverview
import com.zyke.message.domain.tour.TourTab
import com.zyke.message.presentation.common.CardHeader
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.LocalBarClearance
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.motion.AnimatedAmount
import com.zyke.message.presentation.motion.rememberEnterGate
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.tour.TourScroll
import java.time.ZoneId

/** What the accounts hold in all, as the one big number on Home. */
@Composable
internal fun BalanceHero(overview: AccountsOverview, modifier: Modifier = Modifier, intro: Boolean = false, onOpen: () -> Unit) {
    // The one hero of Home: tinted with the accent, larger corners, the figure counts up when the screen first appears.
    FintechCard(modifier, onClick = onOpen, level = com.zyke.message.presentation.theme.Tonal.Hero) {
        com.zyke.message.presentation.common.CardHeader("Total balance")
        val total = overview.totalBalance
        if (total != null) {
            com.zyke.message.presentation.motion.AnimatedAmount(
                total,
                Modifier.padding(top = Spacing.xs),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                fit = true,
                fromZero = intro
            )
            Caption(
                DisplayFormatters.count(overview.countedBalances, "bank account", "bank accounts"),
                Modifier.padding(top = Spacing.xs),
                maxLines = 2
            )
        } else {
            Text("Your accounts", Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Caption("No balances yet", Modifier.padding(top = Spacing.xs))
        }
    }
}

/**
 * A running clock for screens that count down. It ticks once a second while the app is on screen, stops while it is
 * not, and reads the real time the instant the app comes back, so a countdown never shows the moment it was left at.
 * What the countdown is measured against is always the clock on the phone, so time passes whether or not it is drawn.
 */
@Composable
internal fun rememberNowMillis(): Long = rememberNowState().value

/**
 * The same clock as a [State], for a screen that should not recompose as a whole every second: read `.value` only
 * inside the small part that shows the countdown, or from a derivedStateOf that changes rarely.
 */
@Composable
internal fun rememberNowState(): androidx.compose.runtime.State<Long> {
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                now.longValue = System.currentTimeMillis()
                // Wake on the next second boundary, so the display changes exactly as the second does.
                kotlinx.coroutines.delay(1_000L - now.longValue % 1_000L)
            }
        }
    }
    return now
}

// ---- accounts

@Composable
internal fun AccountsPage(state: HomeContract.State, onIntent: (HomeContract.Intent) -> Unit) {
    val overview = state.accounts
    val lists = AccountLists.of(overview)
    var tab by rememberSaveable { mutableStateOf(0) }
    // Nothing to show yet and still reading: a still skeleton, then a crossfade to the real thing.
    val loading = state.isLoading && overview.accounts.isEmpty()
    // Each sub-tab's hero counts up once, the first time that sub-tab is shown, and is still on every later visit.
    val heroGates = listOf(rememberEnterGate(), rememberEnterGate(), rememberEnterGate(), rememberEnterGate())
    // The Overview body's cards rise in turn once, the first time it is shown; created above the loading state.
    val overviewGate = rememberEnterGate()
    val bodyIn = rememberTabSlide(tab)
    val decks = AccountDecks(
        com.zyke.message.presentation.common.rememberDeckState(),
        com.zyke.message.presentation.common.rememberDeckState()
    )
    val today = remember(state.now) { java.time.LocalDate.ofInstant(state.now, ZoneId.systemDefault()) }
    val invest = rememberAccountsInvestments(lists.funds, state.providentFund, today) { tab = 3 }
    // Net worth is never kept: not across rotation, not on returning to the tab, not after the app was away. Asked for each time.
    var showNetWorth by remember { mutableStateOf(false) }
    val dialogs = rememberAccountDialogs()
    NetWorthPageWhenOpen(showNetWorth, overview.accounts, state.messages, onBack = { showNetWorth = false })
    val netWorth = rememberNetWorthReveal(tab, loading, NET_WORTH_PULL_TIP in state.userState.dismissedAttention, onIntent)
    val models = AccountsTabModels(
        invest, rememberAccountsFront(state, lists, decks, tab, today),
        remember(overview, today) { com.zyke.message.domain.accounts.AccountsOverviewModel.build(overview, today) }, overviewGate, netWorth
    )
    val ctx = AccountsCtx(
        state, lists, tab, loading, today, bodyIn, onIntent,
        markPaid = rememberMarkPaid(onIntent), openSettings = com.zyke.message.presentation.common.LocalOpenSettings.current
    )

    val accountsList = androidx.compose.foundation.lazy.rememberLazyListState()
    TourScroll(TourTab.ACCOUNTS, accountsList)
    // The panel is a part of the header item, so it is gone once that item has scrolled away.
    LaunchedEffect(accountsList) {
        androidx.compose.runtime.snapshotFlow { accountsList.firstVisibleItemIndex }.collect { if (it >= 2) netWorth.hide() }
    }
    val pull = netWorth.pull
    Box(Modifier.fillMaxSize().clipToBounds().then(pull.modifier)) {
        if (tab == 0) NetWorthPullStrip(pull, Modifier.align(Alignment.TopCenter))
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.fillMaxSize().graphicsLayer { translationY = pull.stretchPx },
            state = accountsList,
            // No top padding: the header region starts at the top edge. The sides stay at the gutter; the region bleeds through them.
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = Spacing.lg, end = Spacing.lg, top = 0.dp,
                bottom = Spacing.lg + LocalBarClearance.current
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            item(key = "tabs") { AccountsTabs(ctx, models, onSelect = { tab = it }) }
            item(key = "header") { AccountsHeader(ctx, dialogs, models, decks, heroGates, onOpenNetWorthPage = { showNetWorth = true }) }
            accountsBodyItems(ctx, dialogs, models)
        }
    }
    AccountsDialogs(ctx, dialogs, models)
}

/** The short status on a card's face: when the bill is due, else what has been spent since the last one. */
internal fun cardFooter(account: AccountSummary, today: java.time.LocalDate): String? {
    if (!account.isCard) return null
    val due = account.dueDate
    val unbilled = account.unbilled?.takeIf { it.signum() > 0 }
    val dueAmount = account.dueAmount
    return when {
        account.billPaid && unbilled != null -> "${DisplayFormatters.rupees(unbilled)} unbilled"
        due != null && !due.isBefore(today) && dueAmount != null && dueAmount.signum() > 0 -> DisplayFormatters.dueLabel(due, today)
        unbilled != null -> "${DisplayFormatters.rupees(unbilled)} unbilled"
        else -> null
    }
}

