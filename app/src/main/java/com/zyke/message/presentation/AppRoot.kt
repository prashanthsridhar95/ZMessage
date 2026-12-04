package com.zyke.message.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.tour.TourAnchor
import com.zyke.message.presentation.common.AppBottomBar
import com.zyke.message.presentation.common.BarHost
import com.zyke.message.presentation.common.BottomBarItem
import com.zyke.message.presentation.common.LinkSheet
import com.zyke.message.presentation.common.LocalAppSnackbar
import com.zyke.message.presentation.common.LocalOpenLink
import com.zyke.message.presentation.common.LocalOpenSettings
import com.zyke.message.presentation.common.LocalSheetHost
import com.zyke.message.presentation.common.MinimisedLink
import com.zyke.message.presentation.common.SheetHost
import com.zyke.message.presentation.common.SheetHostLayer
import com.zyke.message.presentation.common.WebSession
import com.zyke.message.presentation.common.isWebLink
import com.zyke.message.presentation.common.openExternally
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.tour.isHomePage
import com.zyke.message.presentation.tour.navAnchor
import com.zyke.message.presentation.tour.toApp
import com.zyke.message.presentation.tour.toTour
import com.zyke.message.presentation.tour.tourAnchor


/** Five places, money first: how things stand, the accounts, the insights, what is due, and the messages behind it all. */
enum class AppTab(val label: String, val icon: Int, val outline: Int) {
    HOME("Home", R.drawable.baseline_home_24, R.drawable.ic_nav_home_outline),
    ACCOUNTS("Accounts", R.drawable.ic_accounts_24, R.drawable.ic_nav_accounts_outline),
    MONEY("Insights", R.drawable.ic_insights_24, R.drawable.ic_nav_insights_outline),
    BILLS("Bills", R.drawable.baseline_receipt_24, R.drawable.ic_nav_bills_outline),
    INBOX("Messages", R.drawable.baseline_message_24, R.drawable.ic_nav_messages_outline)
}

/** The tab the app opens on, and the one Back returns to before leaving. */
val StartTab = AppTab.HOME

/**
 * Tab shell. The app opens on Home. Each tab keeps its scroll position while another is showing,
 * and Back from any other tab returns to Home before leaving the app, so the way out is always
 * the same.
 */
@Composable
fun AppRoot(
    inboxBadge: Int,
    /** The person's accounts, so a payment row can say whether its number is a credit card, a debit card or a bank account. */
    paymentInstruments: com.zyke.message.domain.accounts.PaymentInstruments.Lookup = com.zyke.message.domain.accounts.PaymentInstruments.Lookup.EMPTY,
    toolbar: @Composable (tab: AppTab, openSettings: () -> Unit) -> Unit,
    /** Settings is a bottom sheet over whatever tab is showing; it is only composed while open. */
    settings: @Composable (onDismiss: () -> Unit) -> Unit,
    /** A line shown under the toolbar on every tab, e.g. while older messages are still being read. */
    topNote: @Composable () -> Unit = {},
    /** The search page, over whatever tab is showing; it is only composed while open. [navigate] changes tab. */
    search: @Composable (onDismiss: () -> Unit, navigate: (AppTab) -> Unit) -> Unit = { _, _ -> },
    /** Opens one message's sheet on Home, for a page (such as Tags) that lists payments. */
    onOpenMessage: (Long) -> Unit = {},
    onOpenSubscriptions: () -> Unit = {},
    /** The guided tour, drawn above everything but the snackbar; null where there is none. */
    tour: com.zyke.message.presentation.tour.TourController? = null,
    /** How the tour opens Home's own pages (Calendar, Goals, Reminders). */
    tourHome: com.zyke.message.presentation.tour.TourHomeNav? = null,
    content: @Composable (tab: AppTab, modifier: Modifier, navigate: (AppTab) -> Unit) -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(StartTab) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val web = remember { WebSession(context) }
    androidx.compose.runtime.DisposableEffect(web) { onDispose { web.close() } }
    val stateHolder = rememberSaveableStateHolder()
    val motion = rememberMotion()
    val slidePx = with(androidx.compose.ui.platform.LocalDensity.current) { Motion.TAB_SLIDE_DP.dp.roundToPx() }

    BackHandler(enabled = tab != StartTab) { tab = StartTab }

    // A deposit's reminder (or a row on Home) asks for Investments: show the Accounts tab, which then opens the holding.
    val investmentRequest = com.zyke.message.presentation.investments.InvestmentRequests.pending.value
    androidx.compose.runtime.LaunchedEffect(investmentRequest) {
        if (investmentRequest != null) { showSettings = false; showSearch = false; tab = AppTab.ACCOUNTS }
    }

    val sheetHost = remember { SheetHost() }
    val pageHost = remember { com.zyke.message.presentation.common.PageHost() }
    val snackbar = remember { SnackbarHostState() }

    val tourRegistry = remember { com.zyke.message.presentation.tour.TourRegistry() }
    val tourNavigator = remember(tourHome) {
        object : com.zyke.message.presentation.tour.TourNavigator {
            private var shown: com.zyke.message.domain.tour.TourPage? = null
            override fun currentTab() = tab.toTour()
            override fun showTab(target: com.zyke.message.domain.tour.TourTab) { tab = target.toApp() }
            override fun open(page: com.zyke.message.domain.tour.TourPage?) {
                val old = shown
                shown = page
                if (old != null && old != page && old.isHomePage) tourHome?.close(old)
                showSearch = page == com.zyke.message.domain.tour.TourPage.SEARCH
                val inSettings = page?.isSettings == true
                showSettings = inSettings
                com.zyke.message.presentation.tour.TourSettingsRequest.active = inSettings
                com.zyke.message.presentation.tour.TourSettingsRequest.group = page?.settingsGroup
                if (page != null && page.isHomePage && page != old) tourHome?.open(page)
            }
        }
    }
    androidx.compose.runtime.DisposableEffect(tour, tourNavigator) {
        tour?.attach(tourNavigator)
        onDispose {
            tour?.detach(tourNavigator)
            com.zyke.message.presentation.tour.TourSettingsRequest.active = false
        }
    }

    val taught by com.zyke.message.presentation.ledger.LocalLedger.current.state.collectAsState()
    val customCategories = taught.customCategories
    CompositionLocalProvider(
        com.zyke.message.presentation.common.LocalCustomCategories provides customCategories.categories,
        com.zyke.message.presentation.messages.components.LocalPaymentInstruments provides paymentInstruments,
        LocalSheetHost provides sheetHost,
        com.zyke.message.presentation.common.LocalPageHost provides pageHost,
        LocalAppSnackbar provides snackbar,
        com.zyke.message.presentation.tour.LocalTourRegistry provides tourRegistry,
        com.zyke.message.presentation.tour.LocalTourActive provides (tour?.isRunning == true),
        com.zyke.message.presentation.tour.LocalTour provides tour,
        LocalOpenSettings provides { showSettings = true },
        com.zyke.message.presentation.common.LocalOpenSearch provides { showSearch = true },
        com.zyke.message.presentation.common.LocalOpenSubscriptions provides { showSettings = false; showSearch = false; tab = AppTab.HOME; onOpenSubscriptions() },
        com.zyke.message.presentation.common.LocalOpenMessage provides { id -> showSettings = false; showSearch = false; tab = AppTab.HOME; onOpenMessage(id) },
        LocalOpenLink provides { url -> if (isWebLink(url)) web.open(url) else openExternally(context, url) }
    ) {
    com.zyke.message.presentation.ledger.LedgerOffersHost()
    // A notch or punch-hole on the side (landscape) must not sit on top of the screens: pad the whole app by it.
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))) {
    Scaffold(
        // The Zyke toolbar handles the status bar and the floating bottom bar the navigation bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { toolbar(tab) { showSettings = true } }
    ) { padding ->
        Column(Modifier.padding(padding)) {
        // Demo mode: a slim, always-visible line saying what is shown is made up, with the way out.
        if (com.zyke.message.domain.demo.AppDemo.active) com.zyke.message.presentation.demo.DemoBanner()
        topNote()
        // The bar floats over the tabs with nothing behind it, as Instagram's does: each tab runs to the bottom of the screen and pads
        // its end by LocalBarClearance so its last row can scroll clear of the pill.
        BarHost(
            { MessageBottomBar(tab, inboxBadge, { tab = it }, Modifier.tourAnchor(TourAnchor.NAV_BAR)) },
            Modifier.weight(1f)
        ) {
        // Tabs move on a shared horizontal axis the way you moved along the bar: the new one slides in a short
        // way (24 dp at most) while it fades in, the old one slides out and fades. Instant when motion is reduced.
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                if (motion.reduced) return@AnimatedContent EnterTransition.None togetherWith ExitTransition.None
                val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (fadeIn(motion.tween(Motion.TAB_MS, delayMs = Motion.INSTANT_MS)) +
                    slideInHorizontally(motion.tween(Motion.TAB_MS, Motion.Standard)) { direction * slidePx })
                    .togetherWith(
                        fadeOut(motion.exit(Motion.INSTANT_MS)) +
                            slideOutHorizontally(motion.exit(Motion.TAB_MS)) { -direction * slidePx }
                    )
            },
            label = "tab"
        ) { shown ->
            stateHolder.SaveableStateProvider(shown.name) {
                content(shown, Modifier) { tab = it }
            }
        }
        }
        }
        // Settings, search and the spending map are whole pages over the tab and its bar; they stop at the system navigation bar.
        FullPage(showSettings) { settings { showSettings = false } }
        FullPage(showSearch) { search({ showSearch = false }) { tab = it } }
        FullPage(com.zyke.message.presentation.places.SpendMapRequests.open.value != null) {
            com.zyke.message.presentation.places.SpendMapHost()
        }
        if (web.isOpen && !web.minimised) LinkSheet(web)
    }
    // Drawn after the screens, so over them; the minimised page and the snackbar are drawn after the sheets, so over those.
    // Pages go over the screens; the sheets opened from a page, then the web button and the snackbar, go over those.
    com.zyke.message.presentation.common.PageHostLayer(pageHost)
    SheetHostLayer(sheetHost)
    if (web.isOpen && web.minimised) MinimisedLink(web, Modifier.statusBarsPadding().navigationBarsPadding())
    if (tour != null) com.zyke.message.presentation.tour.TourHost(tour, tourRegistry)
    com.zyke.message.presentation.common.PrivateSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = SNACKBAR_LIFT))
    }
    }
}

private val SNACKBAR_LIFT = 80.dp

/** A page over the whole app while [shown]: on the page's own background down to the bottom of the screen, its content clear of the navigation bar. */
@Composable
private fun FullPage(shown: Boolean, content: @Composable () -> Unit) {
    if (!shown) return
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding()) { content() }
}

/** Zyke Message's bar: its five places on the shared [AppBottomBar], with the tour's anchors and the unread count on Messages. */
@Composable
private fun MessageBottomBar(selected: AppTab, inboxBadge: Int, onSelect: (AppTab) -> Unit, modifier: Modifier = Modifier) {
    val items = AppTab.entries.map { BottomBarItem(it.label, it.icon, it.outline, if (it == AppTab.INBOX) inboxBadge else 0) }
    AppBottomBar(
        items, selected.ordinal, { onSelect(AppTab.entries[it]) }, modifier,
        itemModifier = { Modifier.tourAnchor(navAnchor(AppTab.entries[it])) }
    )
}
