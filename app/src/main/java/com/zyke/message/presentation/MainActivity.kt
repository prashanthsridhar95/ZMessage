package com.zyke.message.presentation

import com.zyke.message.presentation.common.ReadingNote
import kotlinx.coroutines.flow.first
import com.zyke.message.domain.scheduling.AppSystemSchedules
import com.zyke.message.domain.scheduling.BackgroundReading
import android.Manifest
import android.app.KeyguardManager
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import com.zyke.message.domain.device.AppCodeAlerts
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.CompositionLocalProvider
import com.zyke.message.presentation.common.LocalImageStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.domain.model.ThemeMode
import com.zyke.message.presentation.dashboard.DashboardContract
import com.zyke.message.presentation.dashboard.DashboardRoute
import com.zyke.message.presentation.home.HomeContract
import com.zyke.message.presentation.home.HomePage
import com.zyke.message.presentation.home.HomeRoute
import com.zyke.message.presentation.messages.MessagesContract
import com.zyke.message.presentation.messages.MessagesRoute
import com.zyke.message.presentation.settings.SettingsRoute
import com.zyke.message.presentation.theme.ZykeMessageTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val container get() = (application as ZykeMessagesApplication).container

    /** The view models more than one screen reads (what the person taught the app, goal savings); see presentation/di. */
    private val screens by lazy { com.zyke.message.presentation.di.screenViewModels(this, container) }

    /** The shell's own view models (tabs, settings, messaging, feature pages); built on first use from the container, see presentation/di. */
    private val shell by lazy { com.zyke.message.presentation.di.ShellViewModels(this, container) }

    /** One permission prompt for the whole app; every tab is told the answer. */
    private val smsPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        com.zyke.message.domain.diag.AppLog.d("permission") { "SMS permission result: granted=$granted" }
        shell.messages.onIntent(MessagesContract.Intent.PermissionResult(granted))
        if (granted) {
            // Anything that tried to read before the permission was granted found nothing: ask for a full look now.
            runCatching { container.smsRepository.refresh() }
            shell.home.onIntent(HomeContract.Intent.ScreenStarted(true))
            shell.dashboard.onIntent(DashboardContract.Intent.ScreenStarted(true))
        }
        askNextPermission()
    }

    // ---- Google sign-in for the optional Drive backup: Google's own screen, then a short-lived access token.

    private var pendingSignIn: ((String?) -> Unit)? = null

    private val driveConsent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val callback = pendingSignIn
        pendingSignIn = null
        val token = if (result.resultCode == RESULT_OK) container.backup.driveAuth?.tokenFromResult(result.data) else null
        callback?.invoke(token)
    }

    private fun requestDriveToken(onToken: (String?) -> Unit) {
        val auth = container.backup.driveAuth
        if (auth == null) { onToken(null); return }
        lifecycleScope.launch {
            when (val answer = auth.authorize()) {
                is com.zyke.message.data.backup.DriveAuthResult.Token -> onToken(answer.value)
                is com.zyke.message.data.backup.DriveAuthResult.NeedsUser -> {
                    pendingSignIn = onToken
                    driveConsent.launch(androidx.activity.result.IntentSenderRequest.Builder(answer.request.intentSender).build())
                }
                is com.zyke.message.data.backup.DriveAuthResult.Failed -> onToken(null)
            }
        }
    }

    private val backupHost by lazy { com.zyke.message.presentation.backup.BackupHost(::requestDriveToken) }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { askNextPermission() }

    // ---- asking for what the app needs, once each time it is opened

    private var permissionStage = -1
    private val showAccessPrompt = mutableStateOf(false)
    private val showSmsExplainer = mutableStateOf(false)
    /** The spending places offer, while it is on screen; NONE otherwise. */
    private val placesPrompt = mutableStateOf(com.zyke.message.domain.places.PlacesPromptKind.NONE)

    /** The email alerts offer, while it is on screen; NONE otherwise. Queued behind the places offer: only one is ever visible. */
    private val emailPrompt = mutableStateOf(com.zyke.message.domain.email.EmailPromptKind.NONE)

    private fun emailPromptKind(): com.zyke.message.domain.email.EmailPromptKind = com.zyke.message.domain.email.EmailPrompt.kind(
        settings = container.emailAlerts.state.value.settings,
        demo = com.zyke.message.domain.demo.AppDemo.active,
        fresh = container.tourSeen.state.value.installKind == com.zyke.message.domain.tour.TourInstallKind.FRESH,
        blocked = false
    )

    private fun placesPromptKind(): com.zyke.message.domain.places.PlacesPromptKind = com.zyke.message.domain.places.PlacesPrompt.kind(
        settings = container.spendPlaces.state.value.settings,
        demo = com.zyke.message.domain.demo.AppDemo.active,
        fresh = container.tourSeen.state.value.installKind == com.zyke.message.domain.tour.TourInstallKind.FRESH,
        blocked = false
    )
    /** True once the SMS explainer and the other permission steps are over (answered or dismissed): the tour invitation waits for it. */
    private val permissionsSettled = mutableStateOf(false)

    private val tourController by lazy { com.zyke.message.presentation.tour.TourController(container.tourSeen) }

    /** Home's own pages are opened and closed through its view-model, like the shortcuts do. */
    private val tourHome = object : com.zyke.message.presentation.tour.TourHomeNav {
        override fun open(page: com.zyke.message.domain.tour.TourPage) {
            val intent = when (page) {
                com.zyke.message.domain.tour.TourPage.CALENDAR -> HomeContract.Intent.OpenAgenda
                com.zyke.message.domain.tour.TourPage.GOALS -> HomeContract.Intent.OpenGoals
                com.zyke.message.domain.tour.TourPage.REMINDERS -> HomeContract.Intent.OpenReminders
                else -> null
            }
            if (intent != null) shell.home.onIntent(intent)
        }
        override fun close(page: com.zyke.message.domain.tour.TourPage) {
            val intent = when (page) {
                com.zyke.message.domain.tour.TourPage.CALENDAR -> HomeContract.Intent.CloseAgenda
                com.zyke.message.domain.tour.TourPage.GOALS -> HomeContract.Intent.CloseGoals
                com.zyke.message.domain.tour.TourPage.REMINDERS -> HomeContract.Intent.CloseReminders
                else -> null
            }
            if (intent != null) shell.home.onIntent(intent)
        }
    }

    /**
     * On opening, whatever has not been allowed is asked for, one at a time: SMS access, then permission to show
     * notifications, then notification access (which Android only lets the person grant on its own settings page, so
     * it is explained first). Something already allowed is skipped, and it is asked only once per opening.
     */
    private fun startPermissionFlow() {
        if (permissionStage != -1) return
        // Demo mode reads no messages, notifications or anything else of the phone's: nothing is asked for.
        if (com.zyke.message.domain.demo.AppDemo.active) {
            permissionStage = LAST_STAGE + 1
            permissionsSettled.value = true
            return
        }
        permissionStage = 0
        askNextPermission()
    }

    private fun askNextPermission() {
        // Only while the opening flow is running, so a prompt from a button elsewhere does not start it.
        if (permissionStage < 0 || permissionStage > LAST_STAGE) return
        when (permissionStage++) {
            // Why, in plain words, before the phone's own prompt appears.
            0 -> if (!has(Manifest.permission.READ_SMS)) showSmsExplainer.value = true else askNextPermission()
            1 -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && !has(Manifest.permission.POST_NOTIFICATIONS)) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                askNextPermission()
            }
            2 -> if (!hasNotificationAccess()) showAccessPrompt.value = true else askNextPermission()
            // Last: the one-time offer of spending places (onboarding on a fresh install, "New" after an update). Never in demo mode.
            3 -> {
                val kind = placesPromptKind()
                if (kind != com.zyke.message.domain.places.PlacesPromptKind.NONE) placesPrompt.value = kind else askNextPermission()
            }
            // After places has been answered: the one-time offer of email alerts (onboarding on a fresh install, "New" after an update). Never in demo mode.
            4 -> {
                val kind = emailPromptKind()
                if (kind != com.zyke.message.domain.email.EmailPromptKind.NONE) emailPrompt.value = kind else permissionsSettled.value = true
            }
        }
    }

    private fun has(permission: String) =
        androidx.core.content.ContextCompat.checkSelfPermission(this, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun hasNotificationAccess() =
        androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        com.zyke.message.presentation.home.EntryRequests.fromIntent(intent)?.let { com.zyke.message.presentation.home.EntryRequests.pending.value = it }
        com.zyke.message.presentation.investments.InvestmentRequests.fromIntent(intent)
        com.zyke.message.presentation.flights.FlightRequests.fromIntent(intent)
        com.zyke.message.presentation.trains.TrainRequests.fromIntent(intent)
        com.zyke.message.presentation.markets.MarketRequests.fromIntent(intent)
        com.zyke.message.presentation.messages.MessageRequests.fromIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Opened by the quick-add widget, the quick-settings tile or "Share": the entry sheet follows on Home.
        if (savedInstanceState == null) com.zyke.message.presentation.home.EntryRequests.fromIntent(intent)?.let { com.zyke.message.presentation.home.EntryRequests.pending.value = it }
        if (savedInstanceState == null) com.zyke.message.presentation.investments.InvestmentRequests.fromIntent(intent)
        if (savedInstanceState == null) com.zyke.message.presentation.flights.FlightRequests.fromIntent(intent)
        if (savedInstanceState == null) com.zyke.message.presentation.trains.TrainRequests.fromIntent(intent)
        if (savedInstanceState == null) com.zyke.message.presentation.markets.MarketRequests.fromIntent(intent)
        if (savedInstanceState == null) com.zyke.message.presentation.messages.MessageRequests.fromIntent(intent)
        applyScreenProtection(container.settings.settings.value.screenProtection)
        // After a restore the saved icon colour may differ from the enabled launcher alias: put them in step, off the main thread.
        val savedIcon = container.settings.settings.value.appIcon
        val appContext = applicationContext
        Thread({ com.zyke.message.presentation.settings.AppIconSwitcher.reconcile(appContext, savedIcon) }, "app-icon-reconcile").start()
        observeScreenProtection()
        // The receiver that hears new texts follows the saved switch, even after a restore or an update.
        // It is also wanted while "Share codes with trusted people" is on.
        Thread({ runCatching { AppCodeAlerts.refreshReceiver(); AppCodeAlerts.ensureChannels() } }, "live-alerts-reconcile").start()
        // Places older than the keep-for setting, and those of deleted messages, are dropped once per start.
        container.startPlaceRetention(lifecycleScope)
        com.zyke.message.presentation.di.startShellEffects(this, container, shell)
        // Locked from the very first frame, so the inbox never flashes before the lock screen.
        lockedState.value = container.settings.settings.value.appLock &&
            getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

        // The install time rides along with the version, so it is plain which build is on the phone.
        val versionName by lazy { runCatching {
            val info = packageManager.getPackageInfo(packageName, 0)
            val installed = java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm")
                .format(java.time.Instant.ofEpochMilli(info.lastUpdateTime).atZone(java.time.ZoneId.systemDefault()))
            "${info.versionName} (installed $installed)"
        }.getOrNull().orEmpty() }

        // Lite mode (see LiteMode): known before the first screen is built, and followed when the choice or the detection changes.
        com.zyke.message.domain.device.AppTier.applyLite(
            com.zyke.message.domain.model.LiteMode.resolve(container.settings.settings.value.performanceMode, com.zyke.message.domain.device.AppTier.lowEndDetected.value)
        )
        lifecycleScope.launch {
            kotlinx.coroutines.flow.combine(container.settings.settings.map { it.performanceMode }, com.zyke.message.domain.device.AppTier.lowEndDetected) { mode, detected ->
                com.zyke.message.domain.model.LiteMode.resolve(mode, detected)
            }.distinctUntilChanged().collect { com.zyke.message.domain.device.AppTier.applyLite(it) }
        }

        setContent {
            val appSettings by container.settings.settings.collectAsStateWithLifecycle()
            val lowEnd by com.zyke.message.domain.device.AppTier.lowEndDetected.collectAsStateWithLifecycle()
            val lite = com.zyke.message.domain.model.LiteMode.resolve(appSettings.performanceMode, lowEnd)
            // The developer's pretend phone counts only while developer options are on.
            val developer by com.zyke.message.domain.diag.AppDeveloper.developerMode.collectAsStateWithLifecycle()
            val pretend by com.zyke.message.domain.diag.AppDeveloper.deviceProfile.collectAsStateWithLifecycle()
            val profile = if (developer) pretend else com.zyke.message.domain.device.DeviceProfile.OFF
            val darkTheme = when (appSettings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK, ThemeMode.BLACK -> true
            }
            // The bar icons follow the app's theme, not the phone's: a Day theme on a dark phone needs dark icons.
            val view = LocalView.current
            SideEffect {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            val amountsRevealed by amountReveal.revealed.collectAsStateWithLifecycle()
            CompositionLocalProvider(
                com.zyke.message.presentation.common.LocalLite provides lite,
                com.zyke.message.presentation.motion.LocalHapticsEnabled provides appSettings.hapticFeedback,
                LocalImageStore provides container.imageStore,
                com.zyke.message.presentation.backup.LocalBackupHost provides backupHost,
                com.zyke.message.presentation.backup.LocalBackupHub provides { container.backup },
                com.zyke.message.presentation.messaging.LocalDefaultSms provides shell.defaultSms,
                com.zyke.message.presentation.flights.LocalFlights provides shell.flights,
                com.zyke.message.presentation.trains.LocalTrains provides shell.trains,
                com.zyke.message.presentation.email.LocalEmail provides shell.email,
                com.zyke.message.presentation.places.LocalPlaces provides shell.places,
                com.zyke.message.presentation.places.LocalMapTiles provides container.mapTiles,
                com.zyke.message.presentation.markets.LocalMarkets provides shell.markets,
                com.zyke.message.presentation.markets.LocalMarketList provides shell.marketList,
                com.zyke.message.presentation.ai.LocalAi provides shell.ai,
                com.zyke.message.presentation.ai.LocalAskChat provides shell.askChat,
                *screens.locals,
                com.zyke.message.presentation.common.LocalAmountReveal provides amountReveal,
                // Hidden = the setting is on and no reveal window is open. The eye turns hiding on at once, and shows
                // amounts (after the screen lock) only for a window; leaving hiding off for good is a setting.
                com.zyke.message.presentation.common.LocalPrivacyMode provides remember(appSettings.hideAmounts, amountsRevealed) {
                    com.zyke.message.presentation.common.PrivacyState(
                        hidden = appSettings.hideAmounts && !amountsRevealed,
                        enabled = appSettings.hideAmounts,
                        toggle = {
                            when {
                                !container.settings.settings.value.hideAmounts -> container.settings.setHideAmounts(true)
                                amountReveal.revealed.value -> amountReveal.hideNow()
                                else -> amountReveal.requestReveal()
                            }
                        }
                    )
                }
            ) {
            ZykeMessageTheme(darkTheme = darkTheme, trueBlack = appSettings.themeMode == ThemeMode.BLACK, accent = appSettings.accent, customAccent = appSettings.customAccent) {
            com.zyke.message.presentation.common.SimulatedDevice(
                profile = profile,
                onReset = { com.zyke.message.domain.diag.AppDeveloper.setDeviceProfile(com.zyke.message.domain.device.DeviceProfile.OFF) }
            ) {
            com.zyke.message.presentation.common.ProvideResponsive(isLowEnd = lowEnd) {
                val locked by lockedState
                // Behind the lock screen nothing is asked; once it is open, the permissions are.
                var welcomePending by remember { mutableStateOf(container.welcomeStillPending()) }
                androidx.compose.runtime.LaunchedEffect(locked, welcomePending) { if (!locked && !welcomePending) startPermissionFlow() }
                if (showSmsExplainer.value && !locked) {
                    SmsExplainer(
                        onContinue = {
                            showSmsExplainer.value = false
                            smsPermission.launch(Manifest.permission.READ_SMS)
                        },
                        onLater = {
                            showSmsExplainer.value = false
                            askNextPermission()
                        }
                    )
                }
                if (showAccessPrompt.value && !locked) {
                    NotificationAccessPrompt(
                        onOpenSettings = {
                            showAccessPrompt.value = false
                            runCatching {
                                startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            }
                            askNextPermission()
                        },
                        onLater = { showAccessPrompt.value = false; askNextPermission() }
                    )
                }
                val placesKind = placesPrompt.value
                if (placesKind != com.zyke.message.domain.places.PlacesPromptKind.NONE && !locked && !welcomePending) {
                    com.zyke.message.presentation.places.PlacesPromptHost(
                        kind = placesKind,
                        onDone = {
                            placesPrompt.value = com.zyke.message.domain.places.PlacesPromptKind.NONE
                            askNextPermission()
                        }
                    )
                }
                val emailKind = emailPrompt.value
                if (emailKind != com.zyke.message.domain.email.EmailPromptKind.NONE && placesKind == com.zyke.message.domain.places.PlacesPromptKind.NONE && !locked && !welcomePending) {
                    com.zyke.message.presentation.email.EmailPromptHost(
                        kind = emailKind,
                        onDone = {
                            emailPrompt.value = com.zyke.message.domain.email.EmailPromptKind.NONE
                            permissionsSettled.value = true
                        }
                    )
                }
                if (welcomePending) {
                    com.zyke.message.presentation.backup.WelcomeBack(onFinished = { welcomePending = false })
                } else if (locked) {
                    LockScreen(onUnlock = ::requestUnlock)
                } else {
                // Only the few fields the shell shows are watched, and the flows are built once: watching a whole screen
                // state here would redraw the toolbar and the bottom bar on every change to the lists beneath them.
                val unread by remember { shell.home.state.map { it.unreadCount }.distinctUntilChanged() }
                    .collectAsStateWithLifecycle(0)
                val inbox by remember {
                    shell.messages.state.map { it.toToolbarState() }.distinctUntilChanged()
                }.collectAsStateWithLifecycle(InboxToolbarState())
                val money by remember {
                    shell.dashboard.state
                        .map { MoneyToolbarState(it.dashboard != null && !it.permissionMissing && !it.hasError, it.activeFilterCount) }
                        .distinctUntilChanged()
                }.collectAsStateWithLifecycle(MoneyToolbarState())

                val toolbarCallbacks = remember {
                    ToolbarCallbacks(
                        onToggleSearch = { shell.messages.onIntent(MessagesContract.Intent.ToggleSearch) },
                        onQueryChange = { shell.messages.onIntent(MessagesContract.Intent.SetQuery(it)) },
                        onInboxFilters = { shell.messages.onIntent(MessagesContract.Intent.OpenFilters) },
                        onMoneyFilters = { shell.dashboard.onIntent(DashboardContract.Intent.OpenFilters) }
                    )
                }

                // After Welcome and the permission steps: the tour invitation (fresh installs), or a tour left half-way.
                com.zyke.message.presentation.tour.TourLaunch(tourController, permissionsSettled.value)
                // Prepares the morning digest's opening line while the app is open, when the person switched that on (On-device AI).
                com.zyke.message.presentation.ai.AiDigestPrep()
                // The person's accounts, so every payment row can say whether its number is a credit card, a debit card or a bank account.
                val paymentAccounts by remember { shell.home.state.map { it.accounts.accounts }.distinctUntilChanged() }
                    .collectAsStateWithLifecycle(emptyList())
                val paymentInstruments = remember(paymentAccounts) { com.zyke.message.domain.accounts.PaymentInstruments.Lookup.of(paymentAccounts) }
                AppRoot(
                    inboxBadge = unread,
                    paymentInstruments = paymentInstruments,
                    // Collected inside the note, so the progress ticking while the inbox is read redraws only the note.
                    topNote = {
                        val reading by container.observeMessages.progress.collectAsStateWithLifecycle()
                        ReadingNote(reading)
                    },
                    toolbar = { tab, openSettings ->
                        AppToolbar(
                            tab = tab,
                            inbox = inbox,
                            money = money,
                            callbacks = toolbarCallbacks,
                            onOpenSettings = openSettings
                        )
                    },
                    settings = { onDismiss ->
                        SettingsRoute(shell.settings, versionName, onDismiss)
                    },
                    tour = tourController,
                    tourHome = tourHome,
                    onOpenMessage = { shell.home.onIntent(HomeContract.Intent.OpenMessage(it)) },
                    onOpenSubscriptions = { shell.home.onIntent(HomeContract.Intent.OpenSubscriptions) },
                    search = { onDismiss, navigate ->
                        val openSettings = com.zyke.message.presentation.common.LocalOpenSettings.current
                        com.zyke.message.presentation.search.SearchRoute(
                            home = shell.home.state,
                            watchlist = container.watchlist,
                            onOpen = { hit ->
                                val kind = hit.kind
                                // Tabs and Home's own pages are reached by dismissing the search and then asking for them.
                                fun home(intent: HomeContract.Intent?) {
                                    onDismiss()
                                    navigate(AppTab.HOME)
                                    if (intent != null) shell.home.onIntent(intent)
                                }
                                when (kind) {
                                    com.zyke.message.domain.search.SearchKind.MESSAGE,
                                    com.zyke.message.domain.search.SearchKind.HAND_MADE,
                                    com.zyke.message.domain.search.SearchKind.TAG ->
                                        hit.messageId?.let { home(HomeContract.Intent.OpenMessage(it)) }
                                    com.zyke.message.domain.search.SearchKind.ACCOUNT -> home(HomeContract.Intent.OpenAccount(hit.id))
                                    com.zyke.message.domain.search.SearchKind.GOAL -> home(HomeContract.Intent.OpenGoals)
                                    com.zyke.message.domain.search.SearchKind.REMINDER -> home(HomeContract.Intent.OpenReminders)
                                    com.zyke.message.domain.search.SearchKind.EVENT -> home(HomeContract.Intent.OpenAgenda)
                                    com.zyke.message.domain.search.SearchKind.STOCK -> Unit
                                    // A setting: Settings opens on the page that holds it.
                                    com.zyke.message.domain.search.SearchKind.SETTING -> {
                                        val page = com.zyke.message.domain.settings.SettingsIndex.all.firstOrNull { it.id == hit.id }?.page
                                        onDismiss()
                                        com.zyke.message.presentation.settings.SettingsDeepLink.pending = page?.name
                                        openSettings()
                                    }
                                    com.zyke.message.domain.search.SearchKind.PAGE -> when (hit.id) {
                                        com.zyke.message.domain.search.SearchPages.ACCOUNTS -> { onDismiss(); navigate(AppTab.ACCOUNTS) }
                                        com.zyke.message.domain.search.SearchPages.INVESTMENTS -> {
                                            onDismiss()
                                            com.zyke.message.presentation.investments.InvestmentRequests.pending.value = com.zyke.message.presentation.investments.InvestmentRequest(null)
                                        }
                                        com.zyke.message.domain.search.SearchPages.BILLS -> { onDismiss(); navigate(AppTab.BILLS) }
                                        com.zyke.message.domain.search.SearchPages.INSIGHTS -> { onDismiss(); navigate(AppTab.MONEY) }
                                        com.zyke.message.domain.search.SearchPages.MESSAGES -> { onDismiss(); navigate(AppTab.INBOX) }
                                        com.zyke.message.domain.search.SearchPages.SETTINGS -> { onDismiss(); openSettings() }
                                        com.zyke.message.domain.search.SearchPages.CALENDAR -> home(HomeContract.Intent.OpenCalendar)
                                        com.zyke.message.domain.search.SearchPages.GOALS -> home(HomeContract.Intent.OpenGoals)
                                        com.zyke.message.domain.search.SearchPages.REMINDERS -> home(HomeContract.Intent.OpenReminders)
                                        com.zyke.message.domain.search.SearchPages.SUBSCRIPTIONS -> home(HomeContract.Intent.OpenSubscriptions)
                                    }
                                }
                            },
                            onDismiss = onDismiss
                        )
                    }
                ) { tab, modifier, navigate ->
                    // A message notification was tapped: the Messages tab shows that conversation.
                    val requestedThread = com.zyke.message.presentation.messages.MessageRequests.pendingThreadKey.value
                    androidx.compose.runtime.LaunchedEffect(requestedThread) { if (requestedThread != null) navigate(AppTab.INBOX) }
                    when (tab) {
                        AppTab.HOME -> HomeRoute(
                            viewModel = shell.home,
                            onNavigate = navigate,
                            onRequestPermission = { smsPermission.launch(Manifest.permission.READ_SMS) },
                            modifier = modifier
                        )
                        AppTab.MONEY -> DashboardRoute(
                            viewModel = shell.dashboard,
                            onRequestPermission = { smsPermission.launch(Manifest.permission.READ_SMS) },
                            modifier = modifier
                        )
                        AppTab.BILLS -> HomeRoute(
                            viewModel = shell.home,
                            onNavigate = navigate,
                            onRequestPermission = { smsPermission.launch(Manifest.permission.READ_SMS) },
                            modifier = modifier,
                            page = HomePage.BILLS
                        )
                        AppTab.ACCOUNTS -> HomeRoute(
                            viewModel = shell.home,
                            onNavigate = navigate,
                            onRequestPermission = { smsPermission.launch(Manifest.permission.READ_SMS) },
                            modifier = modifier,
                            page = HomePage.ACCOUNTS
                        )
                        AppTab.INBOX -> MessagesRoute(shell.messages, shell.composer, modifier)
                    }
                }
                }
            }
            }
            }
            }
        }
    }

    // ---- app lock

    private val lockedState = mutableStateOf(false)
    private var leftAt = 0L
    private var authenticating = false

    /** Hidden amounts: shown for a short window once the phone's own lock screen has been passed. Nothing is stored. */
    private val amountReveal: com.zyke.message.presentation.common.TimedAmountReveal by lazy {
        com.zyke.message.presentation.common.TimedAmountReveal(
            scope = lifecycleScope,
            clock = SystemClock::elapsedRealtime,
            authRequired = { container.settings.settings.value.authForAmounts },
            windowMillis = { container.settings.settings.value.revealDuration.millis },
            screenLockExists = { getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true },
            authenticate = ::authenticateForAmounts
        )
    }
    private var amountsResult: ((Boolean) -> Unit)? = null

    private val amountsCredential = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        authenticating = false
        amountsResult?.invoke(result.resultCode == RESULT_OK)
        amountsResult = null
    }

    // The system's own credential screen needs no library and no permission; the newer prompt would need one.
    @Suppress("DEPRECATION")
    private fun authenticateForAmounts(onResult: (Boolean) -> Unit) {
        val intent = getSystemService(KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent("Show amounts", "Confirm it is you to see your money figures")
        if (intent == null) { onResult(false); return }
        amountsResult = onResult
        authenticating = true
        amountsCredential.launch(intent)
    }

    private val credential = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        authenticating = false
        if (result.resultCode == RESULT_OK) lockedState.value = false
    }

    /** The phone's own fingerprint / face / PIN screen. It needs no library and no permission. */
    @Suppress("DEPRECATION")
    private fun requestUnlock() {
        val keyguard = getSystemService(KeyguardManager::class.java)
        val intent = keyguard?.createConfirmDeviceCredentialIntent("Unlock Zyke", null)
        if (intent == null) {
            lockedState.value = false
            return
        }
        authenticating = true
        credential.launch(intent)
    }

    private fun lockIfAway() {
        val lockOn = container.settings.settings.value.appLock
        if (!lockOn || authenticating) return
        val away = SystemClock.elapsedRealtime() - leftAt
        if (leftAt == 0L || away > LOCK_AFTER_MS) {
            lockedState.value = true
            requestUnlock()
        }
    }

    override fun onStart() {
        super.onStart()
        com.zyke.message.domain.diag.AppLog.d("lifecycle") { "MainActivity started (SMS permission=${has(Manifest.permission.READ_SMS)}, notification access=${hasNotificationAccess()}, paused=${container.settings.settings.value.readingPaused})" }
        lockIfAway()
        // Whatever was deleted or read in the messaging app while this app was away shows up now. A fresh start already
        // reads everything, and a very large inbox is not read again for a quick switch between apps.
        if (leftAt != 0L && SystemClock.elapsedRealtime() - leftAt > REFRESH_AFTER_MS) container.smsRepository.refreshRecent()
        keepReadingInBackground()
        // After an update the phone can leave the notification reader unconnected until it is asked to reconnect.
        if (!com.zyke.message.domain.demo.AppDemo.active && hasNotificationAccess()) {
            runCatching { container.requestNotificationReaderRebind() }
        }
        // Alarms and the widget do not need to be ready for the first frame.
        val current = container.settings.settings.value
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            AppSystemSchedules.setMorningDigest(current.morningDigest)
            AppSystemSchedules.setWeeklySummary(current.weeklySummary)
            AppSystemSchedules.refreshDaysAheadWidget()
            // Backups: queue what is missing, and refresh the Auto Backup file if its time has passed (no network needed).
            runCatching {
                container.backup.scheduler.ensureScheduled()
                container.backup.runner.runOfflineIfDue()
            }
            // Bank alert emails, only if the person switched them on and connected a mailbox, and only when their chosen gap has passed
            // (never in Demo mode, where there is no mail source). One pass, off the main thread; no timer and no service.
            if (!com.zyke.message.domain.demo.AppDemo.active) runCatching { container.emailSync.syncIfDue() }
        }
    }

    /** A very large inbox takes a while to read; a notification keeps the work alive if the app is left meanwhile. */
    private fun keepReadingInBackground() {
        lifecycleScope.launch {
            val progress = container.observeMessages.progress
            // Wait for the first look at the inbox, then see whether there is a lot still to read.
            val seen = progress.first { it.monthsTotal > 0 || !it.isDone }
            // The first full read of an inbox has to finish even if the app is left, so it gets a service whatever its size;
            // so does a large inbox, and a visit with a lot of new messages waiting.
            if (BackgroundReading.needsService(seen)) {
                runCatching { AppSystemSchedules.startBackgroundReading() }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        com.zyke.message.domain.diag.AppLog.d("lifecycle") { "MainActivity stopped" }
        // Leaving the app hides the amounts again at once, unless the person chose to keep them shown until they hide them.
        if (!container.settings.settings.value.revealDuration.staysAfterLeaving) amountReveal.hideNow()
        leftAt = SystemClock.elapsedRealtime()
    }

    private fun observeScreenProtection() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.settings.settings.collect { applyScreenProtection(it.screenProtection) }
            }
        }
    }

    /** FLAG_SECURE blocks screenshots, screen recording and the recent-apps thumbnail. */
    private fun applyScreenProtection(enabled: Boolean) {
        if (enabled) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

/** Away this long, coming back reads the messaging app's inbox again (deletions, read marks). */
private const val REFRESH_AFTER_MS = 15_000L

/** How long away from the app before it asks to be unlocked again. */
private const val LOCK_AFTER_MS = 30_000L

/** Buttons are only offered once the screen underneath has something to filter or search. */
private fun MessagesContract.State.toToolbarState() = InboxToolbarState(
    buttonsVisible = permission == MessagesContract.PermissionStatus.GRANTED && !isLoading && !hasError,
    searching = isSearching,
    query = query,
    filterCount = filter.extraCount
)

private const val LAST_STAGE = 4
