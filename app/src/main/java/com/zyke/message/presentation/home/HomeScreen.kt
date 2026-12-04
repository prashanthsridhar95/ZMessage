package com.zyke.message.presentation.home

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.R
import com.zyke.message.domain.home.QuickActions
import com.zyke.message.presentation.AppTab
import com.zyke.message.presentation.common.ErrorState
import com.zyke.message.presentation.common.LocalBarClearance
import com.zyke.message.presentation.common.PermissionGate
import com.zyke.message.presentation.home.HomeContract.Effect
import com.zyke.message.presentation.home.HomeContract.Intent
import com.zyke.message.presentation.home.HomeContract.State
import com.zyke.message.presentation.home.HomeSetupContract.Intent as SetupIntent
import com.zyke.message.presentation.messages.components.FeedActions
import com.zyke.message.presentation.messages.components.MessageListSkeleton
import com.zyke.message.presentation.motion.CrossfadeContent
import com.zyke.message.presentation.motion.EnterGate
import com.zyke.message.presentation.motion.rememberEnterGate
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    onNavigate: (AppTab) -> Unit,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
    page: HomePage = HomePage.HOME
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    val openLink = com.zyke.message.presentation.common.LocalOpenLink.current
    LaunchedEffect(viewModel) {
        // Demo mode reads no messages, so it needs no permission and never asks for it.
        val granted = com.zyke.message.domain.demo.AppDemo.active || ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED
        viewModel.onIntent(Intent.ScreenStarted(granted))
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is Effect.CopyToClipboard -> {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(effect.label, effect.text))
                    Toast.makeText(context, R.string.otp_copied, Toast.LENGTH_SHORT).show()
                }
                is Effect.OpenLink -> openLink(effect.url)
            }
        }
    }

    HomeScreen(state, viewModel::onIntent, onNavigate, onRequestPermission, modifier, page)
}

@Composable
fun HomeScreen(
    state: State,
    onIntent: (Intent) -> Unit,
    onNavigate: (AppTab) -> Unit,
    onRequestPermission: () -> Unit = {},
    modifier: Modifier = Modifier,
    page: HomePage = HomePage.HOME
) {
    // Remembers that the first entrance has played, across the loading states below, rotation and tab switches.
    val gate = rememberEnterGate()
    Column(modifier.fillMaxSize()) {
        val stage = when {
            state.permissionMissing -> 0
            state.hasError -> 1
            state.isLoading || !state.hasLoaded -> 2
            else -> 3
        }
        // The skeleton fades into the real content instead of being swapped for it.
        CrossfadeContent(stage, Modifier.fillMaxSize(), label = "home-stage") { shown ->
            when (shown) {
                0 -> PermissionGate(onGrant = onRequestPermission)
                1 -> ErrorState(
                    title = "Couldn't read your messages",
                    hint = "Check that SMS access is allowed, then try again.",
                    onRetry = { onIntent(Intent.Retry) }
                )
                2 -> MessageListSkeleton()
                else -> HomeContent(state, page, onIntent, onNavigate, gate)
            }
        }
    }
}

/** The three screens the shared home state feeds: the summary, the accounts, and what is due. */
enum class HomePage { HOME, ACCOUNTS, BILLS }

@Composable
private fun HomeContent(state: State, page: HomePage, onIntent: (Intent) -> Unit, onNavigate: (AppTab) -> Unit, gate: EnterGate) {
    val today = LocalDate.ofInstant(state.now, ZoneId.systemDefault())
    val actions = rememberFeedActions(onIntent)

    HomeSheets(state, actions, onIntent, onNavigate)

    var marketsOpen by rememberSaveable { mutableStateOf(false) }
    // The market-close notification asks for the Market watch page.
    val marketRequested = com.zyke.message.presentation.markets.MarketRequests.pending.value
    androidx.compose.runtime.LaunchedEffect(marketRequested) {
        if (marketRequested) {
            marketsOpen = true
            com.zyke.message.presentation.markets.MarketRequests.pending.value = false
        }
    }
    var entryOpen by rememberSaveable { mutableStateOf(false) }
    var entryRequest by androidx.compose.runtime.remember { mutableStateOf<EntryRequest?>(null) }
    // Asked for from the widget, the quick-settings tile or "Share": open the sheet, pre-filled when there is something to fill.
    val incoming = EntryRequests.pending.value
    androidx.compose.runtime.LaunchedEffect(incoming) {
        if (incoming != null) {
            entryRequest = incoming
            entryOpen = true
            EntryRequests.pending.value = null
        }
    }
    var reviewOpen by rememberSaveable { mutableStateOf(false) }
    var affordOpen by rememberSaveable { mutableStateOf(false) }
    var customizeOpen by rememberSaveable { mutableStateOf(false) }
    val layout = rememberHomeLayout()
    // Home's deck: the triage page ("fresh" or "quiet", then the chosen stack or empty), the Auto cleared page and "Make it yours".
    var triageRoute by rememberSaveable { mutableStateOf<String?>(null) }
    var autoClearedOpen by rememberSaveable { mutableStateOf(false) }
    var deckSettingsOpen by rememberSaveable { mutableStateOf(false) }
    // The prices are asked for only while Home is in front, and only if the person switched the strip on.
    if (page == HomePage.HOME) com.zyke.message.presentation.markets.MarketPolling()

    // Home's quick actions: Add entry, and (with on-device AI on) Ask Zyke above it. They hide while the list scrolls down and come back on the way up.
    val summaryList = androidx.compose.foundation.lazy.rememberLazyListState()
    val askShown = com.zyke.message.presentation.ai.rememberAskHomeVisible()
    var actionsShown by rememberSaveable { mutableStateOf(true) }
    var askOpen by rememberSaveable { mutableStateOf(false) }
    val atTop by remember { derivedStateOf { summaryList.firstVisibleItemIndex == 0 && summaryList.firstVisibleItemScrollOffset == 0 } }
    val scrollWatch = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                actionsShown = QuickActions.shown(actionsShown, available.y, atTop)
                return Offset.Zero
            }
        }
    }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().nestedScroll(scrollWatch)) {
        when (page) {
            HomePage.HOME -> SummaryPage(state, today, layout, onIntent, onNavigate, gate, summaryList, QuickActions.reservedBottomDp(askShown).dp + LocalBarClearance.current, onOpenMarkets = { marketsOpen = true }, onOpenReview = { reviewOpen = true },
                onOpenTriage = { quiet, stack -> triageRoute = (if (quiet) "quiet:" else "fresh:") + (stack ?: "") },
                onOpenAutoCleared = { autoClearedOpen = true }, onDeckSettings = { deckSettingsOpen = true },
                onAfford = { affordOpen = true }, onCustomize = { customizeOpen = true })
            HomePage.BILLS -> BillsPage(state, today, onIntent, gate, onAfford = { affordOpen = true })
            HomePage.ACCOUNTS -> AccountsPage(state, onIntent)
        }
        // The quick actions: money that came in no message (Add entry), and a question about your money (Ask Zyke).
        if (page == HomePage.HOME) {
            HomeQuickActions(
                visible = actionsShown || atTop, extended = QuickActions.extended(atTop), askShown = askShown,
                onAdd = { entryOpen = true }, onAsk = { askOpen = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = LocalBarClearance.current)
            )
        }
    }
    if (askOpen && askShown) {
        com.zyke.message.presentation.ai.AskZykePage(
            state.messages, state.cycle,
            onOpenMessage = { onIntent(Intent.OpenMessage(it)) },
            onClose = { askOpen = false }
        )
    }

    if (entryOpen) {
        ManualEntrySheet(
            today,
            onSave = { onIntent(Intent.SaveManualEntry(it)); entryOpen = false; entryRequest = null },
            onDismiss = { entryOpen = false; entryRequest = null },
            initial = entryRequest,
            onAddTrip = { entryOpen = false; entryRequest = null; com.zyke.message.presentation.trains.TripRequests.chooseRequested.value = true }
        )
    }
    if (reviewOpen) ReviewPageHost(state, onIntent, onBack = { reviewOpen = false })

    triageRoute?.let { route ->
        TriageScreen(
            state, startQuiet = route.startsWith("quiet:"), startStack = route.substringAfter(':').takeIf { it.isNotEmpty() },
            onIntent = onIntent, onClose = { triageRoute = null }
        )
    }
    if (autoClearedOpen) AutoClearedHost(state, onIntent, onBack = { autoClearedOpen = false })
    if (deckSettingsOpen) HomeDeckSettingsPage { deckSettingsOpen = false }
    if (customizeOpen) HomeLayoutPage { customizeOpen = false }
    if (affordOpen) com.zyke.message.presentation.plan.AffordPage(state, onIntent) { affordOpen = false }

    if (marketsOpen) com.zyke.message.presentation.markets.MarketPage(onBack = { marketsOpen = false })
}

/** What a feed row can ask of Home: each action is one intent. */
@Composable
private fun rememberFeedActions(onIntent: (Intent) -> Unit): FeedActions {
    return remember(onIntent) {
        FeedActions.None.copy(
            onCopyOtp = { id, code -> onIntent(Intent.CopyOtp(id, code)) },
            onDismissAttention = { onIntent(Intent.DismissAttention(it)) },
            onMarkPaid = { onIntent(Intent.DismissAttention(it, forever = true)) },
            onOpenLink = { onIntent(Intent.OpenLink(it)) },
            onOpenMessage = { onIntent(Intent.OpenMessage(it)) },
            onTogglePin = { onIntent(Intent.TogglePin(it)) },
            onArchive = { onIntent(Intent.Archive(it)) },
            onUnarchive = { onIntent(Intent.Unarchive(it)) },
            onSetCategory = { id, category -> onIntent(Intent.SetCategory(id, category)) },
            onSetMessageCategory = { id, category -> onIntent(Intent.SetMessageCategory(id, category)) },
            onToggleMute = { onIntent(Intent.ToggleMute(it)) },
            onSplit = { onIntent(Intent.StartSplit(it)) }
        )
    }
}

/** The review page: transfers to link, subscriptions to confirm, duplicates to merge, overdue bills, and the formats taught. */
@Composable
private fun ReviewPageHost(state: State, onIntent: (Intent) -> Unit, onBack: () -> Unit) {
    val ledger = com.zyke.message.presentation.common.rememberLedgerActions()
    val setup = LocalHomeSetup.current
    val setupState by setup.state.collectAsState()
    val templates = setupState.taughtFormats
    val taught = remember(templates, state.messages) {
        val counts = state.messages.groupingBy { it.learnedTemplateId }.eachCount()
        templates.map { TaughtFormat(it, counts[it.id] ?: 0) }
    }
    ReviewPage(
        review = state.review,
        onLink = { debit, credit ->
            onIntent(Intent.LinkTransfer(debit, credit))
            ledger.withUndo("Marked as a transfer") { ledger.unlinkTransfer(debit, credit) }
        },
        onNotTransfer = { key ->
            onIntent(Intent.DismissTransfer(key))
            ledger.withUndo("Not a transfer") { ledger.restoreSuggestion(key) }
        },
        onOpen = { onIntent(Intent.OpenMessage(it)) },
        onStillUsing = { onIntent(Intent.RestoreSubscription(it.key)) },
        onBack = onBack,
        onMerge = { primary, duplicate -> onIntent(Intent.MergeDuplicates(primary, duplicate)) },
        onUnmerge = { onIntent(Intent.UnmergeDuplicate(it)) },
        onMarkPaid = { bill ->
            onIntent(Intent.DismissAttention(bill.markedPaidKey, forever = true))
            onIntent(Intent.DismissAttention(bill.attentionKey, forever = true))
        },
        onUndoPaid = { bill ->
            onIntent(Intent.RestoreAttention(bill.markedPaidKey))
            onIntent(Intent.RestoreAttention(bill.attentionKey))
        },
        onTeach = { setup.onIntent(SetupIntent.AddTaughtFormat(it)) },
        taught = taught,
        onDeleteTaught = { format ->
            val index = templates.indexOfFirst { it.id == format.template.id }
            setup.onIntent(SetupIntent.RemoveTaughtFormat(format.template.id))
            ledger.withUndo("Taught format deleted") { setup.onIntent(SetupIntent.AddTaughtFormat(format.template, index)) }
        }
    )
}

/** What the deck cleared on its own, with a way to restore each card. */
@Composable
private fun AutoClearedHost(state: State, onIntent: (Intent) -> Unit, onBack: () -> Unit) {
    val ledger = com.zyke.message.presentation.common.rememberLedgerActions()
    val shown = remember(state.deck, state.triageHidden) { state.shownDeck }
    AutoClearedPage(
        cards = shown.autoCleared,
        onRestore = { card ->
            onIntent(Intent.TriageRestore(card.messageId))
            ledger.withUndo("Restored \u00b7 ${card.headline}") { onIntent(Intent.TriageUnrestore(card.messageId)) }
        },
        onOpen = { onIntent(Intent.PeekMessage(it.messageId)) },
        onBack = onBack
    )
}
