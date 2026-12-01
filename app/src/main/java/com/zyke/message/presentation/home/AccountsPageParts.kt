package com.zyke.message.presentation.home

import com.zyke.message.domain.tour.TourAnchor
import com.zyke.message.presentation.investments.investmentItems
import com.zyke.message.presentation.tour.tourAnchor
import androidx.lifecycle.repeatOnLifecycle
import com.zyke.message.presentation.common.UnderlineTabs
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.zyke.message.presentation.motion.CrossfadeContent
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.theme.Spacing
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.accounts.AccountSummary
import com.zyke.message.R
import com.zyke.message.domain.accounts.AccountsOverview
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import java.time.ZoneId
import com.zyke.message.presentation.common.DeckState
import com.zyke.message.presentation.motion.EnterGate
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.foundation.lazy.LazyListScope

/** The header's key while the first read is still going (a skeleton), apart from the four sub-tabs 0..3 (Overview, Accounts, Cards, Investments). */
private const val HEADER_LOADING = -1

/** The settings key that stands for the provident fund in "Check balance by SMS" (an account's own key stands for it). */
internal const val PF_CHECK = "pf"

/** The accounts of each sub-tab: bank accounts, provident funds and cards, each account once. */
internal class AccountLists(val banks: List<AccountSummary>, val funds: List<AccountSummary>, val cards: List<AccountSummary>) {
    /** How many provident funds Investments counts: the funds that are accounts, else the passbook's one. */
    fun fundCount(pf: com.zyke.message.domain.pf.ProvidentFund?): Int = if (funds.isNotEmpty()) funds.size else if (pf != null) 1 else 0

    companion object {
        fun of(overview: AccountsOverview) = AccountLists(
            banks = overview.accounts.filter { !it.isCard && !it.isProvidentFund }.distinctBy { it.key },
            funds = overview.accounts.filter { it.isProvidentFund }.distinctBy { it.key },
            cards = overview.accounts.filter { it.isCard }.distinctBy { it.key }
        )
    }
}

/** The two decks on this page: the cards, and the bank accounts. */
internal class AccountDecks(val cards: DeckState, val banks: DeckState)

/** What the accounts page has open: the sheet of one account (by key), the dues list. Kept across rotation. */
@Stable
internal class AccountDialogs(
    renaming: MutableState<String?>,
    leaving: MutableState<String?>,
    checking: MutableState<String?>,
    settings: MutableState<String?>,
    dues: MutableState<Boolean>
) {
    var renamingKey by renaming
    var leavingKey by leaving

    /** "Check balance by SMS": an account's key, or [PF_CHECK] for the provident fund. */
    var checkingKey by checking
    var settingsKey by settings
    var duesOpen by dues
}

@Composable
internal fun rememberAccountDialogs(): AccountDialogs {
    val renaming = rememberSaveable { mutableStateOf<String?>(null) }
    val leaving = rememberSaveable { mutableStateOf<String?>(null) }
    val checking = rememberSaveable { mutableStateOf<String?>(null) }
    val settings = rememberSaveable { mutableStateOf<String?>(null) }
    val dues = rememberSaveable { mutableStateOf(false) }
    return remember { AccountDialogs(renaming, leaving, checking, settings, dues) }
}

/**
 * Switching sub-tab: the body slides 24 dp along the shared axis while it fades in (the header crossfades by itself).
 * Put on each body item.
 */
@Composable
internal fun rememberTabSlide(tab: Int): Modifier {
    val motion = rememberMotion()
    var previousTab by remember { mutableStateOf(tab) }
    val slideDirection = remember(tab) { if (tab >= previousTab) 1f else -1f }
    val tabIn = remember(tab) { Animatable(if (previousTab != tab && !motion.reduced) 0f else 1f) }
    SideEffect { previousTab = tab }
    LaunchedEffect(tab) { if (tabIn.value < 1f) tabIn.animateTo(1f, motion.tween(Motion.TAB_MS, Motion.Standard)) }
    val slidePx = with(LocalDensity.current) { Motion.TAB_SLIDE_DP.dp.toPx() }
    return Modifier.graphicsLayer {
        val shown = tabIn.value
        alpha = shown
        translationX = (1f - shown) * slidePx * slideDirection
    }
}

/** What the provident fund(s) hold, from messages: counted once in the Investments total, as net worth counts it. */
@Composable
internal fun rememberAccountsInvestments(
    funds: List<AccountSummary>,
    pf: com.zyke.message.domain.pf.ProvidentFund?,
    today: java.time.LocalDate,
    showTab: () -> Unit
): com.zyke.message.presentation.investments.InvestmentsModel {
    val pfTotal = remember(funds, pf) {
        val counted = funds.mapNotNull { it.balance }
        val fromPassbook = if (funds.isEmpty()) pf?.balance else null
        (counted + listOfNotNull(fromPassbook)).takeIf { it.isNotEmpty() }?.fold(java.math.BigDecimal.ZERO) { a, b -> a + b }
    }
    val invest = com.zyke.message.presentation.investments.rememberInvestmentsModel(pfTotal, today)
    com.zyke.message.presentation.investments.MigrateNetWorthEntries()
    com.zyke.message.presentation.investments.HandleInvestmentRequests(invest, showTab)
    return invest
}

/**
 * Net worth stays put-away until it is asked for: pull down at the top of Overview (or the button / TalkBack action). It is the only
 * way in to the Net worth page, so every way passes the same check: with amounts hidden, the screen lock comes first.
 * It is never kept: not across rotation, not on returning to the tab, not after the app was away. Asked for each time.
 */
@Stable
internal class NetWorthReveal(
    val request: () -> Unit,
    val pull: NetWorthPull,
    /** A pull cannot be done with a screen reader, and a stretch is not wanted with reduced motion: both get a plain button instead. */
    val pullAvailable: Boolean,
    private val pullTipSeen: Boolean,
    private val shownState: MutableState<Boolean>
) {
    val shown: Boolean get() = shownState.value

    fun hide() {
        shownState.value = false
    }

    /** The first-time hint under the Overview header. */
    val hint: NetWorthHint
        get() = when {
            shown -> NetWorthHint.NONE
            !pullAvailable -> NetWorthHint.BUTTON
            !pullTipSeen -> NetWorthHint.PULL
            else -> NetWorthHint.NONE
        }
}

@Composable
internal fun rememberNetWorthReveal(
    tab: Int,
    loading: Boolean,
    pullTipSeen: Boolean,
    onIntent: (HomeContract.Intent) -> Unit
): NetWorthReveal {
    val shownState = remember { mutableStateOf(false) }
    val reduceMotion = rememberMotion().reduced
    val screenReader = com.zyke.message.presentation.common.rememberScreenReaderOn()
    val privacy = com.zyke.message.presentation.common.LocalPrivacyMode.current
    val amountReveal = com.zyke.message.presentation.common.LocalAmountReveal.current
    val openNetWorth = {
        shownState.value = true
        if (!pullTipSeen) onIntent(HomeContract.Intent.DismissAttention(NET_WORTH_PULL_TIP, forever = true))
    }
    val requestNetWorth: () -> Unit = { if (privacy.hidden) amountReveal.requestReveal { openNetWorth() } else openNetWorth() }
    val pullAvailable = !reduceMotion && !screenReader
    val pull = rememberNetWorthPull(enabled = tab == 0 && !loading && !shownState.value && pullAvailable, onReveal = requestNetWorth)
    // Put away again: leaving the tab, scrolling it out of view, hiding amounts again, or the app going out of sight.
    LaunchedEffect(tab) { if (tab != 0) shownState.value = false }
    LaunchedEffect(privacy.hidden) { if (privacy.hidden) shownState.value = false }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            try { kotlinx.coroutines.awaitCancellation() } finally { shownState.value = false }
        }
    }
    return NetWorthReveal(requestNetWorth, pull, pullAvailable, pullTipSeen, shownState)
}

/** The card and the bank account in front of their decks: what the actions and the spend card below speak about. */
internal class AccountsFront(
    val card: AccountSummary?,
    val bank: AccountSummary?,
    /** The card's open bill, from the upcoming list: it has what "Mark as paid" stores. */
    val bill: com.zyke.message.domain.home.UpcomingItem?,
    val cardModel: CardTabModel?
)

@Composable
internal fun rememberAccountsFront(
    state: HomeContract.State,
    lists: AccountLists,
    decks: AccountDecks,
    tab: Int,
    today: java.time.LocalDate
): AccountsFront {
    val zone = remember { ZoneId.systemDefault() }
    val frontCard = lists.cards.getOrNull(com.zyke.message.domain.cards.DeckModel.clamp(decks.cards.currentPage, lists.cards.size))
    val frontBank = lists.banks.getOrNull(com.zyke.message.domain.cards.DeckModel.clamp(decks.banks.currentPage, lists.banks.size))
    // A bill that is open in the messages but gone from the upcoming list (and not paid in them) was marked as paid by hand.
    val frontBill = remember(state.upcoming, frontCard?.last4) {
        frontCard?.let { front ->
            state.upcoming.firstOrNull { item ->
                val content = item.message.content as? com.zyke.message.domain.model.MessageContent.CardBill
                item.kind == com.zyke.message.domain.home.UpcomingKind.CARD_BILL && content != null &&
                    content.accountNumber.filter { it.isDigit() }.takeLast(4) == front.last4
            }
        }
    }
    val cardModel = if (tab == 2 && frontCard != null) {
        val frontDue = frontCard.dueDate
        val handMarked = !state.isLoading && frontBill == null && !frontCard.billPaid && frontCard.billPartPaid == null && frontDue != null &&
            !frontDue.isBefore(today) && !frontDue.isAfter(today.plusDays(30))
        rememberCardTabModel(frontCard, state.messages, today, zone, frontBill, handMarked)
    } else null
    return AccountsFront(frontCard, frontBank, frontBill, cardModel)
}

/** What the page's lazy list is drawing and what it can do: state down, intents up. */
internal class AccountsCtx(
    val state: HomeContract.State,
    val lists: AccountLists,
    val tab: Int,
    val loading: Boolean,
    val today: java.time.LocalDate,
    /** The sub-tab switch's fade/slide, put on each body item. */
    val bodyIn: Modifier,
    val onIntent: (HomeContract.Intent) -> Unit,
    val markPaid: (com.zyke.message.domain.home.UpcomingItem) -> Unit,
    val openSettings: () -> Unit
) {
    /** The accounts of the sub-tab being shown (the header and decks of Overview and Investments have their own). */
    val shown: List<AccountSummary>
        get() = when (tab) {
            1 -> lists.banks
            2 -> lists.cards
            else -> emptyList()
        }
}

/** The models of the sub-tabs, built once above the loading state. */
internal class AccountsTabModels(
    val invest: com.zyke.message.presentation.investments.InvestmentsModel,
    val front: AccountsFront,
    val overview: com.zyke.message.domain.accounts.AccountsOverviewModel,
    val overviewGate: EnterGate,
    val netWorth: NetWorthReveal
)

/** The Net worth page, over the accounts, while it is open. It is the only door in: the panel (below) is the only way to it. */
@Composable
internal fun NetWorthPageWhenOpen(
    open: Boolean,
    accounts: List<AccountSummary>,
    messages: List<com.zyke.message.domain.model.ClassifiedMessage>,
    onBack: () -> Unit
) {
    if (open) com.zyke.message.presentation.networth.NetWorthPage(accounts, messages, onBack = onBack)
}

/** The sub-tabs' switch, with how many each holds. */
@Composable
internal fun AccountsTabs(ctx: AccountsCtx, models: AccountsTabModels, onSelect: (Int) -> Unit) {
    val lists = ctx.lists
    UnderlineTabs(
        modifier = Modifier.tourAnchor(TourAnchor.ACCOUNTS_TABS),
        labels = listOf("Overview", "Accounts", "Cards", "Investments"),
        counts = listOf(null, lists.banks.size, lists.cards.size, models.invest.summary.count + lists.fundCount(ctx.state.providentFund)),
        selectedIndex = ctx.tab,
        onSelect = onSelect,
        showDivider = false
    )
}

/**
 * The header region follows the tab: the total and a deck of bank accounts; the deck of cards; what is invested. It is
 * one item, so its content crossfades (and its height eases) when the sub-tab changes, instead of the list being rebuilt.
 */
@Composable
internal fun AccountsHeader(
    ctx: AccountsCtx,
    dialogs: AccountDialogs,
    models: AccountsTabModels,
    decks: AccountDecks,
    heroGates: List<EnterGate>,
    onOpenNetWorthPage: () -> Unit
) {
    val state = ctx.state
    Column(Modifier.fillMaxWidth()) {
        // Net worth: only here, only when asked for. It opens above the hero and closes with Hide.
        if (ctx.tab == 0 && !ctx.loading) {
            com.zyke.message.presentation.motion.AppearVisibility(models.netWorth.shown) {
                Column(Modifier.padding(bottom = Spacing.lg)) {
                    com.zyke.message.presentation.networth.NetWorthPanel(
                        state.accounts.accounts, state.messages, onOpen = onOpenNetWorthPage, onHide = { models.netWorth.hide() }
                    )
                }
            }
        }
        com.zyke.message.presentation.common.HeaderRegion {
            CrossfadeContent(if (ctx.loading) HEADER_LOADING else ctx.tab, label = "accounts header") { which ->
                Column(Modifier.fillMaxWidth()) {
                    AccountsHeaderContent(which, ctx, dialogs, models, decks, heroGates)
                }
            }
        }
    }
}

/** The header region's content for one sub-tab (or the skeleton while the first read is going). */
@Composable
private fun AccountsHeaderContent(
    which: Int,
    ctx: AccountsCtx,
    dialogs: AccountDialogs,
    models: AccountsTabModels,
    decks: AccountDecks,
    heroGates: List<EnterGate>
) {
    val state = ctx.state
    val lists = ctx.lists
    val onIntent = ctx.onIntent
    // One anchor for the deck, shared by the two sub-tabs that have one: during the header crossfade both can exist for a
    // moment, and the registry lets only the registered one clear or report it.
    val deckAnchor = Modifier.tourAnchor(TourAnchor.ACCOUNTS_DECK)
    val requestNetWorth = models.netWorth.request
    when (which) {
        HEADER_LOADING -> HeaderSkeleton()
        0 -> OverviewHeaderContent(
            models.overview, entering = heroGates[0].heroEntering(), onShowNetWorth = requestNetWorth,
            modifier = Modifier.tourAnchor(TourAnchor.ACCOUNTS_OVERVIEW)
        )
        2 -> CardsHeaderContent(
            lists.cards, decks.cards, ctx.today,
            onOpen = { onIntent(HomeContract.Intent.OpenAccount(it.key)) },
            onRename = { dialogs.renamingKey = it.key }, onLeaveOut = { dialogs.leavingKey = it.key },
            deckModifier = deckAnchor
        )
        3 -> InvestmentsHeaderContent(
            models.invest.summary, lists.fundCount(state.providentFund),
            entering = heroGates[3].heroEntering()
        )
        else -> BanksHeaderContent(
            state.accounts, lists.banks, decks.banks, ctx.today,
            onOpen = { onIntent(HomeContract.Intent.OpenAccount(it.key)) },
            onRename = { dialogs.renamingKey = it.key }, onLeaveOut = { dialogs.leavingKey = it.key },
            onCheckBalance = { dialogs.checkingKey = it.key }, onBalanceSettings = { dialogs.settingsKey = it.key },
            entering = heroGates[1].heroEntering(),
            deckModifier = deckAnchor
        )
    }
}

/** The body under the header: the skeleton while the first read is going, else the sub-tab's own items. */
internal fun LazyListScope.accountsBodyItems(ctx: AccountsCtx, dialogs: AccountDialogs, models: AccountsTabModels) {
    when {
        ctx.loading -> item(key = "body-loading") { BodySkeleton(ctx.bodyIn) }
        ctx.tab == 0 -> overviewTabItems(ctx, dialogs, models)
        ctx.tab == 3 -> investmentsTabItems(ctx, dialogs, models)
        ctx.shown.isEmpty() -> emptyTabItem(ctx)
    }
    val front = models.front
    val cardModel = front.cardModel
    if (ctx.tab == 2 && cardModel != null) {
        cardBodyItems(
            cardModel,
            onPay = { link -> ctx.onIntent(HomeContract.Intent.OpenLink(link)) },
            onMarkPaid = { front.bill?.let { ctx.markPaid(it) } },
            onOpen = { ctx.onIntent(HomeContract.Intent.OpenAccount(cardModel.card.key)) },
            onEditCards = ctx.openSettings,
            itemModifier = ctx.bodyIn
        )
    } else if (ctx.tab == 1 && !ctx.loading) {
        val frontBank = front.bank
        if (frontBank != null) bankBodyItems(
            frontBank, ctx.state.messages, ctx.today, ZoneId.systemDefault(),
            onOpen = { ctx.onIntent(HomeContract.Intent.OpenAccount(frontBank.key)) },
            onSetBalance = { dialogs.renamingKey = frontBank.key },
            onCheckBalance = { dialogs.checkingKey = frontBank.key },
            itemModifier = ctx.bodyIn
        )
    }
}

private fun LazyListScope.overviewTabItems(ctx: AccountsCtx, dialogs: AccountDialogs, models: AccountsTabModels) {
    val requestNetWorth = models.netWorth.request
    overviewBodyItems(
        models.overview, ctx.today, models.overviewGate,
        hint = models.netWorth.hint,
        onShowNetWorth = requestNetWorth, onOpenDues = { dialogs.duesOpen = true },
        itemModifier = ctx.bodyIn
    )
}

private fun LazyListScope.investmentsTabItems(ctx: AccountsCtx, dialogs: AccountDialogs, models: AccountsTabModels) {
    val pf = ctx.state.providentFund
    val funds = ctx.lists.funds
    val onIntent = ctx.onIntent
    val bodyIn = ctx.bodyIn
    val checkPf = { dialogs.checkingKey = PF_CHECK }
    val pfActions = if (pf != null || funds.isNotEmpty()) {
        listOf(com.zyke.message.presentation.common.ActionSpec("Check PF balance", R.drawable.baseline_message_24, checkPf))
    } else emptyList()
    investmentItems(models.invest, pfActions, bodyIn) {
        if (pf != null && funds.isEmpty()) {
            item(key = "pf") { PfTile(pf, checkPf, bodyIn) { onIntent(HomeContract.Intent.OpenMessage(pf.latest.messageId)) } }
        }
        funds.forEachIndexed { index, fund ->
            // One "Check PF balance" for the fund, on the first tile.
            item(key = fund.key) {
                FundTile(fund, pf, if (index == 0) checkPf else null, bodyIn) { onIntent(HomeContract.Intent.OpenAccount(fund.key)) }
            }
        }
    }
}

/** What Accounts or Cards says when there is nothing to show yet. */
private fun LazyListScope.emptyTabItem(ctx: AccountsCtx) {
    item(key = "empty-${ctx.tab}") {
        if (ctx.tab == 1) {
            com.zyke.message.presentation.common.EmptyState(
                "No accounts yet", "They appear when your bank texts you a balance.",
                ctx.bodyIn, icon = R.drawable.ic_accounts_24
            )
        } else {
            com.zyke.message.presentation.common.EmptyState(
                "No cards yet", "They appear when your bank texts you about a card.",
                ctx.bodyIn, icon = R.drawable.ic_card_24, actionLabel = "Add a card", onAction = ctx.openSettings
            )
        }
    }
}

/** Everything the accounts page opens over itself: investments, the dues, balance checks, edit and leave-out. */
@Composable
internal fun AccountsDialogs(ctx: AccountsCtx, dialogs: AccountDialogs, models: AccountsTabModels) {
    com.zyke.message.presentation.investments.InvestmentsDialogs(models.invest)

    if (dialogs.duesOpen) {
        CardDuesSheet(
            models.overview.dues, ctx.today,
            onOpenCard = { key -> dialogs.duesOpen = false; ctx.onIntent(HomeContract.Intent.OpenAccount(key)) },
            onDismiss = { dialogs.duesOpen = false }
        )
    }
    CheckBalanceDialogs(ctx, dialogs)
    val overview = ctx.state.accounts
    dialogs.renamingKey?.let { key ->
        val target = overview.accounts.firstOrNull { it.key == key }
        if (target == null) dialogs.renamingKey = null else {
            EditAccountSheet(
                target,
                onSave = { name, bank, kind, balance, network ->
                    ctx.onIntent(HomeContract.Intent.EditAccount(key, name, bank, kind, balance, network))
                    dialogs.renamingKey = null
                },
                onDismiss = { dialogs.renamingKey = null }
            )
        }
    }
    dialogs.leavingKey?.let { key ->
        val target = overview.accounts.firstOrNull { it.key == key }
        if (target == null) dialogs.leavingKey = null else LeaveOutDialog(target, dialogs, ctx.onIntent)
    }
}

/** "Check balance by SMS" for an account or the provident fund, and the sheet for an account's balance settings. */
@Composable
private fun CheckBalanceDialogs(ctx: AccountsCtx, dialogs: AccountDialogs) {
    val overview = ctx.state.accounts
    val pf = ctx.state.providentFund
    val funds = ctx.lists.funds
    dialogs.checkingKey?.let { key ->
        val account = overview.accounts.firstOrNull { it.key == key }
        if (key == PF_CHECK) {
            CheckBalanceSheet(
                BalanceTarget(com.zyke.message.domain.balance.BalanceEnquiry.PF_REQUEST_KEY, com.zyke.message.domain.model.BankName.OTHERS, "EPFO", "", isProvidentFund = true),
                maxOf(pf?.balanceAt ?: 0L, funds.maxOfOrNull { it.balanceAt } ?: 0L),
                onDismiss = { dialogs.checkingKey = null }
            )
        } else if (account == null) dialogs.checkingKey = null else {
            CheckBalanceSheet(
                BalanceTarget(account.key, account.bankName, account.bankLabel, account.last4, isProvidentFund = false),
                account.balanceAt,
                onDismiss = { dialogs.checkingKey = null }
            )
        }
    }
    dialogs.settingsKey?.let { key ->
        val account = overview.accounts.firstOrNull { it.key == key }
        if (account == null) dialogs.settingsKey = null else {
            CheckBalanceSheet(
                BalanceTarget(account.key, account.bankName, account.bankLabel, account.last4, isProvidentFund = false),
                account.balanceAt, onDismiss = { dialogs.settingsKey = null }, settingsOnly = true
            )
        }
    }
}

/** Asks before an account is left out of the totals. */
@Composable
private fun LeaveOutDialog(target: AccountSummary, dialogs: AccountDialogs, onIntent: (HomeContract.Intent) -> Unit) {
    val haptics = rememberHaptics()
    AlertDialog(
        onDismissRequest = { dialogs.leavingKey = null },
        title = { Text("Leave out ${target.title}?") },
        text = { Text("It will be left out of your accounts and totals. Its messages stay in your inbox.") },
        confirmButton = {
            AppButton(
                "Leave out",
                { haptics.reject(); dialogs.leavingKey = null; onIntent(HomeContract.Intent.RemoveAccount(target.key)) },
                style = ButtonStyle.TEXT, size = ButtonSize.COMPACT
            )
        },
        dismissButton = { AppButton("Cancel", { dialogs.leavingKey = null }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT) }
    )
}
