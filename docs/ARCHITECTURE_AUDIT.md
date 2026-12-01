# Architecture audit

Measured against [ARCHITECTURE_STANDARD.md](ARCHITECTURE_STANDARD.md) on commit `ccd73e9` (master, 2026-11-30). Numbers come from a
scanner that reads the sources as text (comments and string literals removed, git-tracked files only); the rules that are
checkable that way are now enforced by `ArchitectureTest` and `DomainPurityTest`, and their baselines are exactly the
counts below. The other measures (god files, page composables, tests) are one-off counts and will drift as the tree changes.

**Honest summary.** The domain layer is clean and well tested. The presentation layer follows the pattern in four places
(`messages`, `dashboard`, `home`, `settings`) and, around those, mostly does not: 54 files reach the dependency container from
inside composables, 74 of 106 page/sheet/screen composables carry business or I/O signals, and 20 of 24 feature packages
have no Contract or ViewModel. The full conversion is large (about 50,000 lines of presentation, 24 packages, 22 policy tests
keyed to file paths) and has to be done in phases; the last section proposes nine and says what "done" means.

## Size of the code

| | Files | Lines |
|---|---|---|
| `:domain` | 352 | 38,051 |
| `:app` presentation | 251 | 49,955 |
| `:app` data | 116 | 10,172 |
| `:app` notifications (entry points) | 33 | 3,350 |
| `:app` di / wear / application | 6 | 381 |

## (a) `:domain` purity

| Check | Files | Lines |
|---|---|---|
| `android.*` / `androidx.*` | 0 | 0 |
| `:app` packages (`data`, `di`, `presentation`, `notifications`, `wear`) | 0 | 0 |
| files, readers, writers, sockets (`java.io.File*`, `java.net`, `java.nio.file`), `javax.swing`, `java.awt` | 0 | 0 |
| `java.io` in-memory or marker types (tolerated by the standard) | 12 | 18 |

Of the 18 tolerated lines, 9 are `java.io.Serializable` on models (`FastTagEvent`, `ClassifiedMessage`, `SmsMessage`,
`Merchant`, `CustomCategory`, `CardBillDecisions`, `SamePaymentDecisions`, `EmailAlert`; 8 files), the rest are
`ByteArrayInput/OutputStream` and `IOException` in `email/Mime.kt`, `email/ImapWire.kt`, `backup/BackupContainer.kt`. A
`Serializable` marker on those domain types is used by the encrypted classification cache (Java serialization), not a Bundle; replacing it would invalidate every stored cache, so it is a documented exception (STANDARD, section 3), not a to-do. `domain/legal/OpenSourceNotices.kt`
mentions "androidx" in strings only (a licence list), which is not a dependency. Baseline: empty.

## (b) Presentation importing other layers

| Edge | Files | Code lines |
|---|---|---|
| `presentation -> data` | **50** | **144** |
| `presentation -> notifications` | 14 | 24 |
| `presentation -> di` | 1 | 1 |
| `presentation -> wear` | 1 | 1 |

What the 144 `data` references are: `data.diag.DevLog` 47 (logging), `data.demo.DemoMode` 28 and `DemoSwitch` 2 (demo flag), `data.perf.LiteRuntime`
11 and `LowEnd` 4 (device tier), `data.diag.LogShare` 8, the backup classes (`DriveAuthResult`, `PrefsBackup`, `BackupHub`) 7,
`maps.TileSource` 3, and one-off uses of `ImageStore`, `AiHub`, `PlaceCapturer`, `TrainService`, `MarketTicker`,
`RcsNotificationListener`, `SetupExport`. **29 of the 50 files import only `diag`, `perf` or `demo`**: three cross-cutting ports
(logger, app mode, device tier) would remove 29 baseline entries at once.

By feature (files / lines): settings 8/33, root (`MainActivity`, `AppRoot`, `LockScreen`, ...) 4/25, messages 4/15, backup 4/12,
places 5/11, home 4/11, common 5/9, dashboard 2/5, mvi 1/4 (`MviViewModel` calls `DevLog`), markets 3/4, 10 other packages 1-2 each.

`presentation -> notifications` is `LiveAlerts` 5, `TrainTrackingControl` 4, `FlightTrackingControl` 3, `BackfillService` 2, `ReminderAlarms` 2,
and one each of the schedulers, `SmsReceiver`, `CodeSharer`, `LiveUpdates`, `BalanceRequester`, `DaysAheadWidget`. The reverse
(`notifications -> presentation`, 13 files / 22 lines) is mainly `DisplayFormatters` (5) and the `*Requests` helpers
(`InvestmentRequests`, `TrainRequests`, `FlightRequests`, `MarketRequests`, `EntryRequests`): so presentation and notifications
depend on each other, a cycle the baseline records. Other upward edges: `data -> di` 5 files, `data -> notifications` 1 (4 lines),
`data -> presentation` 1, `wear -> presentation` 1.

## (c) Composables that reach the container (service locator)

**54 presentation files, 133 code lines** read `AppContainer` through `(LocalContext.current.applicationContext as ZykeMessagesApplication).container`
or the helper `Context.container`. They touch **70 distinct container members**; the most used are `settings` (23), `observeMessages` (19),
`watchlist` (18), `customCategories` (18), `nicknames` (17), `categoryOverrides` (15), `spendPlaces` (13), `demo` (13), `imageStore` (12).
Helpers such as `Context.trainService()`, `Context.flightService()`, `Context.marketTicker()`, `rememberGoalSavings()`,
`rememberLearnedTemplates()`, `rememberPaidBills()` and `rememberAi()` wrap the same lookup, so the real number of call sites is
larger than the line count.

| Feature | Files | Lines | | Feature | Files | Lines |
|---|---|---|---|---|---|---|
| settings | 10 | 25 | | markets | 3 | 7 |
| home | 10 | 25 | | ai | 3 | 6 |
| trains | 4 | 13 | | email | 3 | 6 |
| places | 4 | 9 | | investments | 2 | 5 |
| common | 4 | 9 | | backup | 2 | 4 |
| messages | 3 | 9 | | root, networth, plan, dashboard | 5 | 7 |
| flights | 2 | 8 | | | | |

`MainActivity` (the entry point) also reads it; it is exempt from the rule. The four ViewModels themselves are clean here.

## (d) Screens, pages and sheets without a Contract and ViewModel

24 feature packages under `presentation/`. **Four have a Contract and a ViewModel** (`messages`, `dashboard`, `home`, `settings`); the other **20 rows of the table below** (19 packages
and the root screens) have neither. Of those, `motion`, `theme`, `format` and `mvi` are pure UI helpers and are fine; the other 16
(`ai, backup, common, demo, email, flights, investments, markets, networth, places, plan, review, search, tour, trains` and the root)
contain screens, pages or sheets with state.

Inside the four, the ViewModel covers the main screen; the pages and sheets opened from it mostly do not use it:
`home` has 39 page/sheet/screen composables and 27 of them have signals of logic in the composable (container, `data.*`,
`rememberCoroutineScope`, `launch`, `withContext`, `Dispatchers`, `LaunchedEffect`), `settings` 8 of 13, `messages` 6 of 9.

| Feature | Files | Lines | @Composable | Contract | ViewModel | Files reaching container (lines) | Files importing data.* (lines) | Page/sheet/screen composables (with logic signals) | mutableStateOf | rememberCoroutineScope |
|---|---|---|---|---|---|---|---|---|---|---|
| home | 39 | 12700 | 241 | yes | yes | 10 (25) | 4 (11) | 39 (27) | 189 | 24 |
| common | 55 | 6050 | 160 | - | - | 4 (9) | 5 (9) | 10 (5) | 67 | 8 |
| settings | 23 | 5241 | 62 | yes | yes | 10 (25) | 8 (33) | 13 (8) | 119 | 12 |
| messages | 29 | 5142 | 87 | yes | yes | 3 (9) | 4 (15) | 9 (6) | 28 | 12 |
| dashboard | 15 | 4656 | 92 | yes | yes | 1 (1) | 2 (5) | 7 (2) | 16 | 0 |
| ai | 10 | 1789 | 42 | - | - | 3 (6) | 2 (2) | 2 (2) | 32 | 7 |
| markets | 5 | 1612 | 37 | - | - | 3 (7) | 3 (4) | 2 (2) | 21 | 6 |
| places | 6 | 1340 | 15 | - | - | 4 (9) | 5 (11) | 4 (4) | 23 | 6 |
| (root) | 7 | 1339 | 11 | - | - | 1 (1) | 4 (25) | 1 (0) | 12 | 0 |
| investments | 6 | 1236 | 27 | - | - | 2 (5) | 0 (0) | 4 (3) | 40 | 2 |
| trains | 6 | 1211 | 25 | - | - | 4 (13) | 1 (2) | 3 (3) | 16 | 5 |
| tour | 7 | 1178 | 15 | - | - | 0 (0) | 1 (2) | 0 (0) | 22 | 0 |
| flights | 5 | 1177 | 28 | - | - | 2 (8) | 1 (2) | 2 (2) | 16 | 5 |
| backup | 4 | 852 | 6 | - | - | 2 (4) | 4 (12) | 1 (1) | 20 | 7 |
| motion | 11 | 745 | 24 | - | - | 0 (0) | 0 (0) | 0 (0) | 7 | 0 |
| search | 2 | 729 | 13 | - | - | 0 (0) | 1 (2) | 2 (2) | 10 | 0 |
| review | 2 | 694 | 14 | - | - | 0 (0) | 1 (1) | 1 (1) | 2 | 0 |
| theme | 5 | 542 | 20 | - | - | 0 (0) | 0 (0) | 0 (0) | 0 | 0 |
| networth | 1 | 479 | 10 | - | - | 1 (3) | 0 (0) | 4 (4) | 19 | 3 |
| email | 3 | 460 | 6 | - | - | 3 (6) | 2 (2) | 0 (0) | 12 | 3 |
| format | 6 | 392 | 0 | - | - | 0 (0) | 0 (0) | 0 (0) | 0 | 0 |
| mvi | 2 | 139 | 0 | - | yes | 0 (0) | 1 (4) | 0 (0) | 0 | 0 |
| plan | 1 | 133 | 2 | - | - | 1 (2) | 0 (0) | 1 (1) | 3 | 2 |
| demo | 1 | 119 | 4 | - | - | 0 (0) | 1 (2) | 1 (1) | 3 | 0 |
| **total** | **251** | **49,955** | **941** | **4** | **5** | **54 (133)** | **50 (144)** | **106 (74)** | **677** | **102** |

("Logic signals" = the file touches the container, `data.*`, `rememberCoroutineScope`, `launch`, `withContext`, `Dispatchers` or
`LaunchedEffect`; `LaunchedEffect` alone is often legitimate UI work, so 74 is an upper bound. `mutableStateOf` counts every
use, including draft text fields.)

**God files (over 600 lines): 12 of 251, two over 1,000.** `settings/SettingsScreen.kt` 1,075, `dashboard/components/DashboardSections.kt` 1,070,
`settings/CodeSharingUi.kt` 932, `home/HomeScreen.kt` 892, `messages/components/MessageDetailSheet.kt` 925, `home/FintechUi.kt` 893,
`MainActivity.kt` 803, `home/HomeViewModel.kt` 727, `search/SearchPage.kt` 703, `home/TriageScreen.kt` 667, `markets/MarketUi.kt` 641,
`home/SubscriptionsPage.kt` 640.

**God composables:** 811 composable functions; 52 are over 100 lines, **23 over 150, 5 over 300**: `CodeSharingContent` 610 lines,
`MessageDetailSheet` 314, `GroupContent` (settings) 307, `AutoBackupCard` 303, `AccountsPage` 303, `ReviewPage` 281, `BillsPage` 266,
`SummaryPage` 259, `DashboardList` 248.

`MainActivity` (803 lines) also does the job of a composition root for presentation: it builds the four ViewModel factories
from the container, owns navigation and 30 lines of `data.*`/`notifications.*` calls.

## (e) ViewModels

Four feature ViewModels (`Messages` 301 lines, `Dashboard` 336, `Settings` 353, `Home` 727) plus the `MviViewModel` base.

| Check | Result |
|---|---|
| uses `Context`, `Resources`, `SharedPreferences`, `Application` | 0 (clean) |
| holds a `*RepositoryImpl` or data source instead of an interface | 0 (clean) |
| imports `data.*` | 5 of 5 including the base (`DevLog`, `LiteRuntime`), cross-cutting only |
| has a Contract file | 4 of 4 |
| has behavioural tests | 4 of 4 (43 tests: Messages 22, Dashboard 12, Home 5, Settings 4) |
| size | `HomeViewModel` 727 lines with 33 coroutine launches: too much in one class; it is the ViewModel of the whole Home tab with its many sub-pages |

So the existing ViewModels meet the standard; the gap is how few exist. `HomeViewModel` is the one to split by sub-screen.

## (f) Business logic in notifications, receivers, services and data classes

The entry points are better than average (rules such as `CodeSharing.review`, `PlaceCapture.decide`, `MarketCloseSummary` are domain),
but orchestration, wording and gating decisions still sit in them. Examples read in the code:

- `SmsReceiver.onReceive` (67 lines): the gate "alerts or sharing or places, and reading not paused", the order of live alert, code
  sharing, heads-up and place capture, nickname application. This is a use case (`HandleLiveMessage`) with the receiver reduced to
  extracting the SMS and calling `goAsync`.
- `CodeSharer.handle` (`CodeSharer.kt`, 282 lines, 29 branches): the whole send flow, permission fallbacks, history and seen-log entries.
- `LiveAlerts.postCode` / `postBill`, `DigestReceiver.line` / `boldTitle`, `WeeklyReceiver`, `MarketCloseReceiver` (day key, "already sent today"),
  `TripNotifier`: the text of the notification (`"From $from$forPayment . tap to copy"`, spacing a 6-digit code, joining title, amount and
  detail, masking amounts) is composed inline. Wording belongs in a domain `NotificationText` object, tested.
- `TripTrackingService.countFailures` / `noticeFor`, `TrainTrackingService`, `FlightTrackingService`: failure counting and notice selection
  are decisions kept as service state.
- `data/ai/AiHub.kt` (29 branches), `data/trains/TrainService.kt` (27), `data/flights/FlightService.kt` (14), `data/images/ImageStore.kt` (23),
  `data/markets/MarketTicker.kt` (18): provider calls mixed with policy (when to ask, what to keep, how to diagnose); parsers
  (`IndianRailApiParser`) are already domain.

Counts (heuristic: `if`/`when` branches per file, which includes legitimate Android plumbing): the 33 files in `notifications/` hold 3,350 lines,
`data/` 10,172 lines in 116 files. Largest by branches: `CodeSharer` 29, `AiHub` 29, `TrainService` 27, `ImageStore` 23, `TripTrackingService` 22,
`MarketTicker` 18, `DevLog` 18, `DaysAheadWidget` 17, `LiveAlerts` 16. Every `notifications/` entry point reads the container
(`SmsReceiver`, services, widgets: 41 lines of `data.*` and 10 of `di.*` references) which is allowed for entry points but means each hand-wires its own use.

## (g) Domain classes

- 352 files, 38,051 lines, 54 repository interfaces and 55 `NoXxx` null objects: the repository convention is followed.
- **Only 4 files in `domain/usecase/`** (`ObserveMessagesUseCase`, `ProgressiveInbox`, `CategoryOnlyMemo`, `LoadProgress`). Business operations
  that read and write repositories are not use cases today; they live in ViewModels (`MessageActions`, `HomeViewModel`) and composables
  (writes to `container.*` in sheets). The pure rule objects in feature packages (`FeedBuilder`, `CardSpend`, `CodeSharing`) are fine.
- 6 files over 400 lines, 2 over 600: `classification/GenericTransactionParser.kt` 769, `ledger/SamePayment.kt` 653. Files with many top-level
  types: `email/EmailAlert.kt` (12 types), `feed/Feed.kt` (12), `dashboard/Dashboard.kt` (11), `insights/SubscriptionOverview.kt` (11),
  `ai/AiServices.kt` and `ai/AiAsk.kt` (10 each), `diagnostics/InboxAudit.kt` (10).
- **Untested public API:** 35 of 352 files declare types that no domain test names. 21 are repository interfaces (nothing to test);
  the 14 others are `util/FastDecimal`, `plan/SalaryTiming` (122 lines), `usecase/ProgressiveInbox` (256), `classification/NoticeParser` (111),
  `classification/PromoDetector`, `ledger/InternalMoves`, `home/DebitPayments`, `accounts/CardSpendLimit`, `accounts/AccountActivity`,
  `dashboard/CardBills`, `feed/OtpPolicy`, `demo/DemoDataset` and two new `messaging/` files (tests in progress). Some may be covered indirectly; the check is by name.
- `java.io.Serializable` on 9 model types (see (a)).

## (h) Dependency injection

`di/AppContainer.kt`: 227 lines, **72 `by lazy` members, 52 `*Impl(...)` constructions, 71 `data.*` references, 70 distinct members used by
presentation**, all wired by hand in one class, plus `DemoSeeder` (41 lines). It switches between the real and the demo wiring with an
inline `if (demo)`. Manual DI is a deliberate choice (no framework, no reflection, easy to audit for privacy), so the proposal is to keep it
and split the one class into small modules (`SmsModule`, `PlanModule`, `TripModule`, ...) held by the container, not to adopt Hilt.
Presentation's 70 uses show the container is currently the public API of the data layer; the standard narrows it to entry points and
`Factory` classes.

## (i) Test shape

| | Files | `@Test` |
|---|---|---|
| `:domain` tests | 196 (+ `DomainPurityTest`) | 2,030 |
| `:app` source-scanning policy tests (read `.kt` text) | 36 | 316 |
| `:app` behavioural tests | 8 (4 ViewModel tests, formatters, accessibility text, detail facts, in-memory prefs) | 64 |
| instrumented | 1 (`ExampleInstrumentedTest`) | 1 |

Domain is covered by behaviour (2 domain tests scan source text, apart from the new purity test). **In `:app`, 316 of 380 tests (83%) are
policy tests**: they assert that strings appear in files, which is useful for privacy and motion invariants but proves no behaviour and
is brittle to refactoring: 22 of the 36 reference god files by path (82 references to `SettingsScreen.kt`, `FintechUi.kt`, `CodeSharingUi.kt`,
`MessageDetailSheet.kt`, `HomeScreen.kt`, `MainActivity.kt`, ...), so moving code out of those files will break them. The biggest: `MotionPolicyTest` 91
path literals, `DemoPolicyTest` 54, `AccessibilityPolicyTest` 48, `EmailPolicyTest` 36. Only the four ViewModels are tested behaviourally; the 70+ page
and sheet composables with logic are not testable without a ViewModel.

CI: `ci.yml` (pull requests and pushes to `main`) runs `:domain:test`, `detekt`, `:app:testDebugUnitTest`, lint and `assembleDebug`.
`build.yml`, which is what runs on a push to `master`, runs `:domain:test` and `:app:assembleDebug` only, and skips `docs/**`, so
**app unit tests, including `ArchitectureTest`, do not run on pushes to master**. Proposed edit (not applied here): add to the `build.yml` job
after "Domain tests"

```yaml
      - name: App unit tests (includes ArchitectureTest)
        run: ./gradlew :app:testDebugUnitTest --stacktrace
```

or add `master` to `push.branches` in `ci.yml`.

## Top 25 offenders (presentation files)

Score = 3 x container lines + 2 x (data + notifications import lines) + 2 x `rememberCoroutineScope` + launches/IO calls + 0.2 x `mutableStateOf` +
(lines over 600) / 50. ViewModels are excluded (launching is their job). Entry-point `MainActivity` is included for size and wiring.

| # | File | Lines | Container refs | data/notif imports | rememberCoroutineScope | launch/IO | mutableStateOf | Score |
|---|---|---|---|---|---|---|---|---|
| 1 | `presentation/MainActivity.kt` | 803 | 2 | 30 | 0 | 30 | 8 | 101.7 |
| 2 | `presentation/settings/SettingsScreen.kt` | 1075 | 5 | 23 | 1 | 7 | 15 | 82.5 |
| 3 | `presentation/settings/CodeSharingUi.kt` | 932 | 3 | 3 | 2 | 12 | 23 | 42.2 |
| 4 | `presentation/messages/components/MessageDetailSheet.kt` | 925 | 5 | 4 | 2 | 1 | 14 | 37.3 |
| 5 | `presentation/home/BalanceCheckUi.kt` | 553 | 5 | 2 | 3 | 10 | 11 | 37.2 |
| 6 | `presentation/backup/RestoreFlow.kt` | 272 | 0 | 6 | 2 | 17 | 5 | 34.0 |
| 7 | `presentation/backup/AutoBackupCard.kt` | 443 | 0 | 3 | 3 | 17 | 11 | 31.2 |
| 8 | `presentation/flights/ManualFlightUi.kt` | 370 | 5 | 1 | 3 | 3 | 9 | 27.8 |
| 9 | `presentation/trains/ManualTrainUi.kt` | 342 | 5 | 1 | 3 | 3 | 7 | 27.4 |
| 10 | `presentation/places/PlaceWhere.kt` | 200 | 3 | 5 | 2 | 1 | 0 | 24.0 |
| 11 | `presentation/places/SpendMapPage.kt` | 388 | 2 | 2 | 2 | 7 | 13 | 23.6 |
| 12 | `presentation/networth/NetWorthPages.kt` | 479 | 3 | 0 | 3 | 2 | 19 | 20.8 |
| 13 | `presentation/trains/TrainUi.kt` | 463 | 3 | 3 | 2 | 1 | 3 | 20.6 |
| 14 | `presentation/flights/FlightUi.kt` | 417 | 3 | 3 | 2 | 1 | 2 | 20.4 |
| 15 | `presentation/home/HomeScreen.kt` | 892 | 0 | 1 | 3 | 3 | 17 | 20.2 |
| 16 | `presentation/backup/WelcomeBack.kt` | 115 | 2 | 2 | 2 | 5 | 4 | 19.8 |
| 17 | `presentation/messages/components/ChatSourceUi.kt` | 149 | 0 | 5 | 2 | 5 | 0 | 19.0 |
| 18 | `presentation/common/LedgerActions.kt` | 174 | 2 | 4 | 2 | 1 | 0 | 19.0 |
| 19 | `presentation/places/PlacesSettings.kt` | 270 | 2 | 4 | 0 | 3 | 6 | 18.2 |
| 20 | `presentation/email/EmailSettings.kt` | 299 | 2 | 1 | 3 | 2 | 10 | 18.0 |
| 21 | `presentation/investments/InvestmentsTab.kt` | 388 | 3 | 0 | 2 | 3 | 9 | 17.8 |
| 22 | `presentation/markets/MarketUi.kt` | 641 | 2 | 2 | 2 | 2 | 3 | 17.4 |
| 23 | `presentation/settings/LiveStatusChecks.kt` | 110 | 2 | 2 | 2 | 2 | 5 | 17.0 |
| 24 | `presentation/settings/InboxAuditCard.kt` | 94 | 2 | 2 | 2 | 1 | 4 | 15.8 |
| 25 | `presentation/home/TriageScreen.kt` | 667 | 0 | 0 | 3 | 7 | 7 | 15.7 |

Outside presentation, the worst by logic-in-the-wrong-layer are `notifications/CodeSharer.kt`, `notifications/SmsReceiver.kt`,
`notifications/LiveAlerts.kt`, `notifications/TripTrackingService.kt`, `data/ai/AiHub.kt`, `data/trains/TrainService.kt`,
`data/flights/FlightService.kt` and `di/AppContainer.kt`.

## Phased plan

**Progress.** Phase 1 is done: `AppLog`/`AppDeveloper` (`DevLog`), `AppDemo` (`DemoMode`, `DemoSwitch`) and `AppTier` (`LiteRuntime`, `LowEnd`)
are `:domain` ports with data adapters, and no presentation file imports those helpers. `presentation -> data` went from 50 files / 144 lines to
26 files / 52 lines; the whole baseline from 336 lines in 141 entries to 244 in 117. Left from the same family and deferred on purpose:
`LogShare` (8 lines; needs a `Context` and must work when the app cannot start) and `BlackBox` (`TourController`).

Phase 3 is done for `flights`, `trains`, `email`, `places` and the market watch settings, and deferred for the rest (see below); the baseline went
from 244 lines in 117 entries to **187 in 90**. New in `presentation`: `FlightsViewModel`, `TrainsViewModel`, `EmailViewModel`, `MarketsViewModel`
and `PlacesViewModel` (each with a Contract and a behavioural test), provided by `MainActivity` through a `CompositionLocal` (`LocalFlights`,
`LocalTrains`, `LocalEmail`, `LocalMarkets`, `LocalPlaces`), the way `LocalDefaultSms` already was; the composables read the local and never the
container. New in `:domain`: the live-status ports `FlightLiveSource` and `TrainLiveSource` (the `FlightService`/`TrainService` of the data layer
implement them; `FlightLive` and `TrainLiveState` moved with them), `TripTrackingPort` and `LiveUpdatesPort` (the trip notification and the
phone's Live Updates pages, `AppTripTracking`) and `PlacesSystem` (what the phone allows for places, the text receiver, place names, `AppPlaces`);
the adapters are in `notifications` and the `Application` installs them. Rules that were in composables are now tested domain functions:
`ManualFlights.fromForm`, `ManualTrains.fromForm`, `WatchlistEdits`.

Phase 3b closed the three things phase 3 deferred; the baseline went from 187 lines in 90 entries (the start of phase 3b) by a further 19 lines in
13 entries of its own (the phase-4 work on messages, settings, home and common is counted in its own paragraph):

- **`ai`** (container 6 lines, `data` 2 before): the `:domain` ports `AiModelStatus` (the model, the switches, the settings page's actions),
  `AiUnderstanding` (unclear messages, category ideas, the review-pile batch), `AiAsking` (Ask Zyke) and `AiPhrasing` (month, name, explain, why,
  unusual, digest line), joined as `AiService`, with a `NoAiService` null object; `AiHub` of the data layer implements them. `AiViewModel` fronts
  every surface (the think blocks, the month card, the clean-name and explain rows, the Understand sheet, category ideas, the review-pile check, the
  quiet digest preparation, the whole settings page including "Try it"), and `AskChatViewModel` holds the Ask Zyke chat in memory only (never
  stored; Demo mode holds made-up examples and never calls the model). Both are provided by `MainActivity` (`LocalAi`, `LocalAskChat`); what the
  surfaces read from the rest of the app (messages, the review queue, the digest facts) comes in through `AiInputs`, built in the activity.
  `presentation/ai` has no baseline line left. `AiViewModelTest` (20 tests), `AskChatViewModelTest` (10) and `AiServiceTest` in `:domain`; the
  two AI policy tests keep every rule (ML Kit in one file, nothing in notifications or the SMS receiver, off by default, no logging) and
  their pinned text now points at the view model and contract files.
- **`markets`, the price list** (container 4, `data` 4 before): the `:domain` port `MarketQuotes` (state, settings, refresh, name search, chart
  history, typed-ticker check; `MarketState`, `SearchOutcome` and `HistoryOutcome` moved to `:domain`, with `NoMarketQuotes`), implemented by
  the data layer's `MarketTicker`. `MarketListViewModel` owns the refresh (one at a time), the add-a-share search with its pause (a newer
  keystroke stops the old request), the check of a typed ticker (an effect) and the stock sheet's chart (period, retry, the day's figures kept
  across periods); `MarketUi`, `StockSearchUi` and `StockSheet` are stateless over it (`LocalMarketList`). `MarketListViewModelTest` (12) and
  `MarketQuotesTest`.
- **`places`, the map tiles** (`data.maps.TileSource` in three files, 3 lines before): the `:domain` port `MapTiles` hands out a picture as the
  bytes of the image (a PNG) and `MapTileProvider` opens one source per map page; `TileSource` implements it (it still keeps the disk copy, the
  two-at-a-time gate and the only fetcher, and checks that the bytes decode and are of sensible size). `presentation` decodes them into an
  `ImageBitmap` in `TileImageSource` (`LocalMapTiles`); the offline blank grid, the attribution and the opt-in "Map pictures" switch are
  unchanged, and `LocationPolicyTest` now pins that the data layer builds the source only through the provider and that no file of
  `presentation/places` names `data.maps`. The image decode in `TileImageSource` is Android code and is not unit tested on the JVM.

Phase 4 (container out of the big areas) is done for the container rule: `presentation-no-container` has **no entry left** (it was 54 files). The
baseline went from 187 lines in 90 entries to **72 in 38** (the AI, market and map work of phase 3b is in its own paragraph above). What moved:

- **`LedgerViewModel`** (`presentation/ledger`; 12 tests): the person's names, category choices, own categories, word rules, picture keys, payment
  notes and the web logo list, with the Intents that change them (`Clear` with its Undo, `AssignCustom`, `SetWordRule`, `ForgetWordRule`,
  `CopyPicture`, `RecordLogo`, `SaveCategory`, `AddTag`, ...). The message detail sheet, the rules, tags and categories sections, bulk edit, merge, group,
  the picture picker, the logo list and the code-sharing sender picker read it through `LocalLedger`. The "also file the others alike?" suggestion that
  lived in a composable (`LearningOffers`) is the domain function `FilingOffers.detect` (tested) run by the view model, and every Undo and every offer is
  an `Effect.Offer` shown once by `LedgerOffersHost` in the app shell. `NamingEdits.clear` (a rule forgotten, a category or nickname reset, with the
  receipt its Undo needs) and `SenderImageRepository.copyChosen/removeChosen` are new in `:domain`.
- **`GoalSavingsViewModel`** (replaces `rememberGoalSavings`), **`HomeSetupViewModel`** (Home layout, deck order, card limits, bills marked paid,
  taught formats, balance floor and refresh result; replaces `rememberHomeLayout`, `rememberPaidBills`, `rememberLearnedTemplates`),
  **`WealthViewModel`** (net-worth entries, loans, investments; the holding commands stay the repository's own because each returns its Undo token),
  **`DiagnosticsViewModel`** (developer checks, inbox audit, live status test, through the `DeveloperChecks` port), **`BalanceCheckViewModel`**
  (through the `BalanceSender` port) and **`CodeSharingViewModel`** (through `CodeSharingSystem`). Settings' group summaries read the Markets, Places,
  Flights, Trains, AI and Email view models; resuming reading, the test code alert, the RCS count and "Delete all my data" (`DataEraser`, then an
  effect that closes the app) are `SettingsViewModel` intents. The activity's export extras come from `container.setupExport()`.
- **`HomeViewModel`** went from 726 to 447 lines: its 230-line derivation (the deck, the Today card, the cards tab, plan ahead, subscriptions and the
  review queue) is `HomeDerivation`, a pure function of the state with its own memo. The intents and the repository follow-ups stay in the view model.
- The developer text shares (live status reply, inbox audit, message structure) use `ReportSharing`; `LogShare` keeps only the log bundle, which must
  work when the app cannot start.

Deferred, with the reason:

- **`backup`** and the pictures were deferred here and are done in phase 7 (below).
- **`MainActivity`** (14 lines) and the three `notifications` imports (`ReadingNote`, `CodeSharingUi`, `SettingsScreen`) belonged to phases 5 and 6, done
  (see the paragraph before this list); `LogShare` in `SettingsScreen` and `BlackBox` in `TourController` are the deliberately independent crash helpers, now behind ports.

Phase 7 (pages that hold state) is done where a page owns business state, and the two phase-4 deferrals are closed; the baseline went from 23 lines
in 13 entries (after phases 4-6 by the other agent) to **7 in 5** (all of them the crash helpers `BlackBox`/`LogShare`, `MainActivity`'s Drive sign-in
result and two `data -> di` edges of the developer checks; phases 5 and 6 closed all but `MainActivity`'s import and `ShareLogsActivity`, so the baseline ends at **2 in 2**):

- **Search** (`SearchContract`, `SearchViewModel`, `LocalSearch`; 15 tests): query, scope, "see all" groups, recent searches, the debounced search off the main
  thread (a newer keystroke cancels the older one, the skeleton only after a slow search), the five stages, the tag shortcut and the Ask row's hit. The grouping of
  the list into rows is the pure `State.items()`; `SearchPage` only draws. The page asks for a fresh start each time it opens (`Intent.Opened`).
- **Year in review** (`YearReviewContract`, `YearReviewViewModel`, `LocalYearReview`; 7 tests): the chosen year, the years that have data and the review
  worked out off the main thread (the earlier year stays on show until the next is ready); the share is an `Effect` the page answers by drawing the PNG.
- **Backup and restore** (13 baseline lines before, none now): see the port in the standard. `BackupFailure`, `BackupMechanism`, `BackupTrigger`, `BackupView` and
  friends moved to `:domain` (`BackupModels.kt`), with `BackupService` and a null object; `RestoreViewModel` (13 tests) is the restore state machine
  (Working, Choosing, EnterPin, Confirm, Restored, Failed: a wrong PIN stays on the sheet, an existing setup is never replaced without the confirmation);
  `AutoBackupViewModel` (16 tests) owns the places, schedule, PIN gate (`Then`: what to carry on with once a PIN exists), the sign-in and folder answers and the
  manual export of `BackupCard`; `WelcomeBackViewModel` (3 tests) the Welcome step. The PIN text and the picker launchers stay in the composables.
- **Pictures** (5 baseline lines before, none now): `SenderPictures<P>` and `MmsPictureSource`, see the standard. This deliberately differs from the map tiles for the
  sender pictures: a list draws many avatars and looks each up in memory at composition time (`peekChosen`, `peekLogo`), so the port hands out the opaque
  picture type of the drawing layer instead of bytes that would be decoded on every frame; picture messages (loaded once when a message opens) do cross as bytes.
  A picture over 10 MB in a picture message is no longer shown (the old reader streamed it down while decoding).
- Policy tests updated on purpose, no rule dropped: `SettingsSearchOnboardingPolicyTest` (the stage enum and the slow-search delay now live in the search contract and
  view model), `PicturePolicyTest` (the picker passes the address as text), `MmsRichPolicyTest` (the size cap in the reader, the shrinking decode in `ChatSourceUi`,
  `MmsPictureReader` as the one caller), `DemoPolicyTest` is unchanged (the new adapters are not named `*Impl`).
- **Deferred, with reasons.** The Bills, Subscriptions, Calendar, Budgets, Goals, Triage, Accounts, Cards, Loans, Investments and Net worth pages are fed by
  `HomeViewModel`, `HomeSetupViewModel`, `GoalSavingsViewModel` and `WealthViewModel` already; what is left in their composables is UI state (the "settling" beat
  of a bill marked paid, expanded flags, the paid group, snackbar scopes) or derivations that read the Home state and call the pure `BillsMath`-style domain
  functions in `remember`. Moving those into a second view model would only duplicate Home's state; the useful step is phase 8 (splitting those god files) and
  moving the `remember`ed derivations of `BillsPage` into `HomeDerivation`. `SpendMapPage`'s viewport clustering is tied to the map controller's pixel size and
  stays with the page. `TourController` reaches the independent crash recorder through `AppLog.mark` (phase 6). `yearToReview` (the Insights entry card) still runs in
  `DashboardList` and belongs with the dashboard view model.

Phase 2 (path-independent policy tests) is done. `testsupport/Sources.kt` (with `SourceText.kt` and its own `SourcesTest`) gives package, feature,
layer and symbol access plus body slicing and one repository root; every policy test in `:app` that reads `.kt` text (the 36 scanning tests, including the 22 keyed to god-file paths) was moved onto it, and `ArchitectureTest`'s roots and `DiSources` use it too, and `PolicyTestPathsTest` is
the ratchet that stops a new test from naming a source path (baseline: `PerformancePolicyTest`, 2 package-directory checks). What changed in the
rules: nothing was dropped or loosened. Scope lists and allow-lists that named files now name a symbol each (`"fun movingBorder"`), per-file counts
(decorative icons) count per feature package, `if (file.exists())` guards that silently skipped a rule when a file moved now fail loudly, and
the obsolete `TrainProbe` files check became "no file of that name anywhere". A rule about one component's anatomy reads the file that declares its
main symbol, so a move or rename keeps it valid; splitting that file still means adding the new file's symbol (or reading the package) in the test.
How it was checked: a scratch copy of the tree with seven god files (`FintechUi`, `HomeScreen`, `MessageDetailSheet`, `SettingsScreen`, `CodeSharingUi`, `DashboardSections`, `HeaderRegion`) each cut in two at a top-level declaration, and the policy tests run against it. The first run failed 6 assertions that read the second half of a split file by that file's symbol; they were moved to `Sources.around(...)`, `Sources.body(...)` or the symbol of the moved declaration, and the second run passed (the one other failure was the scratch copy lacking `wear/build.gradle.kts`).

Phases 5 and 6 (entry point, notifications and receivers) are done; the baseline went from 72 lines in 38 entries to **2 in 2** together with phase 7's
work on the backup, search and picture pages (phases 5 and 6 on their own: 72 -> 50 -> 43 -> 30 -> 23 over four pushes, the rest of the drop is phase 7).
The two lines left are entry-point glue kept on purpose and explained in the baseline header: `MainActivity` imports `data.backup.DriveAuthResult` (the Google
sign-in it launches as an activity result) and `ShareLogsActivity` calls `LogShare` directly (the launcher shortcut has to work when the app cannot start).
What moved:

- **`notifications` imports no screen** (was 14 files, 24 lines). `DisplayFormatters`/`FormatCache` moved to `domain.format` (the `presentation.format` names
  are type aliases, so no screen changed); `domain.launch.LaunchActions` holds the actions and extras of the intents a notification, widget or tile sends to
  the app (the `FlightRequests`/`TrainRequests`/`MarketRequests`/`EntryRequests`/`InvestmentRequests` objects of presentation read the same constants);
  `notifications.AppLaunch` builds the main-activity intent by class name, the way `WhatsAppDialerWidget` already named its sheet.
- **`presentation` imports no `notifications` class** (was 13 lines): `CodeAlertsSystem` (`AppCodeAlerts`: facts, receiver, channels, test alert) with the
  tested `LiveReceiverPolicy` (when the receiver must be on; `LiveAlerts.wanted` and `IncomingTexts` use it), `LoadProgressText` (the reading note),
  `LogSharing` (`AppLogSharing`, adapter `LogShareAdapter`; `AppLog.mark` carries the tour's crash-record marker so `TourController` no longer names `BlackBox`),
  and the `SystemSchedules` port (digest, weekly, reminder and market-close alarms, the "Your day" widget, the reading service, the chat notification;
  `BackgroundReading.needsService` is the rule for the service).
- **`MainActivity` (897 -> about 650 lines)** builds no view model and names no notification, widget, scheduler, `PlaceRetention` or watch class: `presentation/di/ShellViewModels`
  builds the shell's fourteen view models lazily (same store, same factories), `startShellEffects` keeps the alarm, widget and watch follow-ups, `PermissionPrompts.kt`
  holds the two permission dialogs, the container has `startPlaceRetention` and `requestNotificationReaderRebind`, and Home's watch snapshot moved next to `HomeContract`
  so `wear` no longer imports presentation. It keeps what is an activity's: edge-to-edge, the permission and credential launchers, the Drive sign-in result, intent
  routing, the app lock and `setContent` with the shell.
- **What a notification says is domain**: `DigestNotificationText`, `WeeklyNotificationText`, `LiveAlertText` (code alert, card-bill alert, timed reminder),
  `MarketCloseSummary.marketOf`, each with unit tests; the receivers and notifiers only draw the strings after `NotificationPrivacy` masked them.
- **Sharing codes is a use case**: `ShareCodes` (domain) holds the one path a live text and a test code take (review, permission, send, note in "Recent codes seen")
  behind the `CodeTextSender` port, with `ShareCodesTest` over fakes; `CodeSharer` keeps the demo doors, the SIM choice, the sent/delivered reports and the notification
  after a failure. `CodeSharingPolicyTest` and `DemoPolicyTest` keep every rule and now point at the domain file.
- **Cycles**: `data` imports no `notifications` or `presentation` (`DataEraserAdapter` stops the alarms before `DataWipe` deletes the files, `DemoSwitch` is given its
  restart function by the `Application`) and no `di` (`PlaceCapturer` and `SetupExport` take the repositories they read; `DevTools` and `InboxAuditRunner`, which are
  container-shaped, moved to `di`). The real import graph is `presentation -> di` (the composition root), `notifications -> data, di`, `di -> data, wear`: acyclic.

Deferred from phases 5 and 6, with the reason:

- The receivers still read their settings from the container once at the top (`IncomingTexts`, `DigestReceiver`, `WeeklyReceiver`, `MarketCloseReceiver`) and
  `DigestNotifier`/`WeeklyNotifier` still assemble their inputs (`DailyDigest.build`, `WeeklySummary.build`) in the notification class. Moving them into `GetDigest`/`GetWeekly`
  use cases needs the permission checks (`READ_SMS`, `POST_NOTIFICATIONS`) behind a port first; the text and the rules are domain already.
- `HeadsUpNotifier`, `MessageNotifier` and `BalanceRefresher` were read and found to hold no wording or rule of their own beyond what `HeadsUps`, `PlaceholderTexts` and
  `BalanceRefresh` (domain) already decide. `DaysAheadWidget` formats two header strings with `DisplayFormatters`, which is domain now.
- `MainActivity`'s search-result routing (a 40-line `when` in the `SearchRoute` call) and the lock/credential flow stay until phase 7 finishes `search`; the lock flow is
  activity code (it launches system credential screens for a result).

Each phase is meant for one agent in one bounded session, ends with a green CI and a smaller baseline (run the baseline update
command from the standard in the same commit), and leaves the app working. Sizes are rough (files touched / lines moved).

| Phase | Scope | Size | Baseline effect | Risk / policy tests to update |
|---|---|---|---|---|
| **1. Cross-cutting ports** | Domain ports `AppLog`, `AppMode` (demo), `DeviceTier` (lite/low-end) with data implementations; replace `DevLog`, `DemoMode`, `LiteRuntime`, `LowEnd` references in presentation (CompositionLocal for composables, constructor parameter for ViewModels, the `MviViewModel` base). | ~30 files, ~300 lines | -29 files of `edge:presentation->data` (of 50) | Low. `DemoPolicyTest`, `LowEndPolicyTest`, `PerformancePolicyTest` may read call text such as `DemoMode.active`; update the strings. |
| **2. Path-independent policy tests (done, see Progress)** | A test helper `PresentationSources.feature("settings")` that concatenates every file in a package; repoint the 22 path-keyed policy tests to it, so later splits do not break them. | 22 test files | none | Low; do before phase 5. Keep each assertion's meaning. |
| **3. Container out of the small features** | ViewModel + Contract + Factory for `flights`, `trains`, `markets`, `places`, `email`, `ai` (and the Manual flight/train forms); composables take state and intents; delete `Context.flightService()`-style helpers. Wire the factories in one `ViewModelFactories` (see phase 5). | ~35 files, ~2,500 lines | -25 files of `presentation-no-container`, -about 8 of `->data` | Medium. Behaviour must not change; each new ViewModel gets a test with fakes. `FlightTrackingPolicyTest`, `TrainTrackingPolicyTest`, `AiPolicyTest`, `AiExtrasPolicyTest`, `LocationPolicyTest`, `EmailPolicyTest`, `MarketWatchPolicyTest`. |
| **4. Container out of messages, settings, home, common** | Move the container reads in `MessageDetailSheet`, `GoalLinkRow`, `SettingsScreen` sections, `CodeSharingUi`, `BalanceCheckUi`, `CardsTab`, `MergeUi`, `TeachUi`, `LedgerActions`, `GoalSavingsAccess` etc. into the existing ViewModels (new Intents/State) or into per-page state holders; `rememberXxx()` helpers go away. Split `HomeViewModel` by sub-screen (Overview, Accounts, Bills, Calendar, Plan) while at it. | ~30 files, ~3,500 lines | -29 files of `presentation-no-container` (that baseline reaches 0), `edge:presentation->di` | Medium-high: biggest behavioural surface. `HomeViewModelTest`, `SettingsViewModelTest`, `AccountsPolicyTest`, `BalanceCheckPolicyTest`, `CodeSharingPolicyTest`, `NicknamePolicyTest`. |
| **5. Entry point and navigation (done)** | Slim `MainActivity` (803 lines): `ViewModelFactories` object/class in `di` or `presentation/AppRoot`, navigation to `AppRoot`, permission and intent handling to small hosts; remove its 30 `data.*`/`notifications.*` lines via the ports of phases 1 and 6. | ~6 files, ~800 lines | -4 `->data` | Medium. `MotionPolicyTest`, `ManifestPolicyTest`, `TourPolicyTest` mention `MainActivity.kt`. |
| **6. Notifications behind ports; logic into use cases (done, see Progress)** | Domain ports `TripTracker`, `ReminderScheduler`, `LiveAlertPoster`... implemented in `notifications`, so presentation stops importing it (14 files) and notifications stop importing `presentation` (13 files; move `DisplayFormatters` and `*Requests` helpers to `:domain` formatters or a shared `format` package that both may import). Extract use cases `HandleLiveMessage`, `ShareCodes`, `ComposeDigest`, `ComposeWeekly`, `NotificationText`; receivers become thin. | ~45 files, ~2,500 lines | -14 `->notifications`, -13 `notifications->presentation` | Medium. Add domain tests for every extracted rule; `BalanceCheckPolicyTest`, `LiveStatusCheckPolicyTest`, `CodeSharingPolicyTest`. |
| **7. Contracts for pages that hold state** | Contract + ViewModel for `search`, `review` (Year), `networth`, `investments`, `backup` (restore, auto-backup, welcome), `tour`, and the stateful pages inside `home` (Bills, Subscriptions, Calendar, Budgets, Goals) so every page with business state has one. | ~40 files, ~4,000 lines (can be two sessions) | none (new code must pass) | Medium. `SettingsSearchOnboardingPolicyTest`, `TourPolicyTest`, `HomeDeckPolicyTest`. |
| **8. Split god files and god composables** | The 12 files over 600 lines and the 23 composables over 150 lines: `SettingsScreen`, `DashboardSections`, `CodeSharingUi`, `HomeScreen`, `MessageDetailSheet`, `FintechUi`, `SearchPage`, `TriageScreen`, `MarketUi`, `SubscriptionsPage`; one section per file. Pure moves, no behaviour change. Add an enforced `file-size` rule (max 600 lines, baseline the rest). | ~12 files split into ~40, ~9,000 lines moved | file-size baseline | Low logic risk, high churn; do after phase 2 so policy tests survive. |
| **9. Data and domain hygiene; DI modules** | `data -> di/notifications/presentation` edges (7 files); move decisions out of `AiHub`, `TrainService`, `FlightService`, `ImageStore`; split `AppContainer` into modules; replace `Serializable` on domain models; split the two domain files over 600 lines and the many-type files; add tests for the 16 untested public files; add the `build.yml` test step. | ~40 files | -7 data edges; domain cleanup | Low-medium. |

Order rationale: phase 1 is the cheapest large drop in the baseline and unblocks ViewModels and `MviViewModel` from `data`; phase 2 protects the
later refactors from path-keyed tests; phases 3-4 remove the service locator, the finding with the most call sites, small features first so the pattern is
proven before the risky big screens; phase 5 makes the composition root explicit; phase 6 is the layering cycle; phases 7-9 are structure and size.
Phases 3 and 6 can run in parallel agents if they touch different files (they share `Factory` registration in phase 5).

### What "done" means (measurable)

1. `architecture_baseline.txt` and `domain_purity_baseline.txt` contain no entries, and `ArchitectureTest` and `DomainPurityTest` pass.
2. Every package under `presentation/` that has state or business actions has a `*Contract.kt` and a `*ViewModel.kt`; the pure-UI packages
   (`common`, `motion`, `theme`, `format`) contain no `container`, `launch` of repository calls or business `mutableStateOf`.
3. No presentation file over 600 lines and no composable over 150 lines (enforced by a `file-size` rule with an empty baseline).
4. Every ViewModel and every reducer has a behavioural test; every public type in `:domain/usecase` and every extracted receiver rule has one.
5. `notifications/` and `wear/` contain no `if`/`when` that chooses a business outcome: only Android calls and use-case calls (review check: each
   entry point file under 150 lines).
6. `AppContainer` under 120 lines (modules hold the rest); `:domain` has no untested public type (`DomainCoverageTest`) and uses `Serializable` only for the cached classification types.
7. CI runs `:domain:test`, `:app:testDebugUnitTest`, detekt and lint on every push to `master` and every pull request.

The baseline today is 2 code lines in 2 file/rule entries (it was 336 in 141 before phase 1, 244 in 117 before phase 3, 187 in 90 before phase 4, 72 in 38 before phase 5 and 7 in 5 before the end of phases 5 and 6). Phases 1-6 together should take it to about 20 entries (the remaining `->data` imports, the
`data -> up` edges and the watch bridge); phases 7-9 are what bring it to zero and make the
size rules true. Expect this to be several sessions of work; the ratchet means each one is measurable and nothing regresses meanwhile.

### Phase 9 progress (data and domain hygiene)

- `AppContainer` is 75 lines (was 269; 72 `by lazy` members and ~100 public members now live in eleven modules under `di/`, each a `Parts`
  interface plus an `internal` module class, see STANDARD section 3). Same member names, lazy semantics and demo rules; the policy
  tests that pinned container text read all of `di/` (`diWiring()`), and `SmsDefaultPolicyTest` now expects `MessagingModule.kt` to be the
  one file that names the outbox.
- Domain test coverage: the audit's untested public files now have behavioural tests (`AccountActivityTest`, `NoticeAndPromoTest`,
  `PortsTest`, `DebitPaymentsAndMovesTest`, `ProgressiveInboxDirectTest`, `NoMarketQuotesTest`); `DomainCoverageTest` keeps it that way with an
  empty baseline. Untested public files: 14 -> 0 (null objects and interfaces are exempt by rule).
- `SourceSizeTest` baselines 12 files over 600 lines and 23 composables over 150 (35 entries, of which 2 are domain files); phase 8 shrinks it.
- `Serializable` stays, documented (see above). Deferred: the `data -> di/notifications/presentation` edges and moving decisions out of
  `AiHub`, `TrainService`, `FlightService`, `ImageStore` (each needs its own ViewModel/port work and test pass, out of scope for this push series);
  splitting the two domain files over 600 lines (`GenericTransactionParser`, `SamePayment`) belongs with phase 8.
