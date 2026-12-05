# Architecture standard

This is the rule book for code in `:domain` and `:app`: clean architecture (layers that point inward) with MVI in the
presentation layer. It builds on [ARCHITECTURE.md](ARCHITECTURE.md) (what the app is made of), [DESIGN.md](DESIGN.md) (how it
looks and moves) and [UNIFICATION.md](UNIFICATION.md) (one concept, one path). Nothing here overrules them; where they
describe a deliberate choice (manual DI in `AppContainer`, `NoXxx` null objects, pure builders in `:domain`, the `MviViewModel`
base class, "big content = page, small = sheet") this standard keeps it.

The suite of apps built on these rules (Phone, Contacts, Calendar beside Messages: ports, links, launcher icons, who owns which package) is
described in [SUITE.md](SUITE.md).

How far the code is from this standard today, and the plan to close the gap, is in [ARCHITECTURE_AUDIT.md](ARCHITECTURE_AUDIT.md).
The rules marked **(enforced)** are checked on every unit-test run by `ArchitectureTest` and `DomainPurityTest`; existing
violations are tracked in a baseline that can only shrink (see "Shrinking the baseline").

## 1. Layers and the dependency rule

```
            +-----------------------------------------------+
  entry     |  Activities, Application, receivers, services |   depend on domain + data, through the container;
  points    |  widgets, tiles (presentation/*Activity,      |   hold no business rule
            |  notifications/, wear/)                       |
            +--------------------+--------------------------+
                                 |
   presentation ----------------> domain <---------------- data
   (Compose + MVI)               (pure Kotlin)              (SMS provider, prefs, network, files)
                                    ^
                          di (AppContainer) wires data into domain interfaces
```

Source dependencies point inward only. `:domain` knows nothing about the others.

| Layer (package) | May import | Must not import |
|---|---|---|
| `:domain` (module) | Kotlin stdlib, `kotlinx.coroutines`, in-memory/marker `java.io` types (`ByteArray*Stream`, `InputStream`, `OutputStream`, `IOException`, `Serializable`) | `android.*`, `androidx.*`, any `:app` package, files, sockets, `java.net`, `java.nio.file`, `javax.swing`, `java.awt` **(enforced)** |
| `presentation` | `:domain`, `presentation.*`, Compose, `androidx.lifecycle` | `data.*`, `di.*`, `notifications.*`, `wear.*` **(enforced, baselined)** |
| `data` | `:domain`, Android, Room/prefs/network libraries | `presentation.*`, `notifications.*`, `di.*` **(enforced, baselined)** |
| `notifications` (entry points) | `:domain`, `data.*`, `di.*` (the container) | `presentation.*` **(enforced, baselined)** |
| `wear` | `:domain`, `data.*` | `presentation.*` **(enforced, baselined)** |
| `di` | everything it wires: `data.*`, `:domain`, `wear.*` | nothing imports it except entry points |

The allowed graph between top-level packages is acyclic and `ArchitectureTest` checks that no cycle is hidden in the real
imports (apart from the baselined violations). A rule is checked on code only: comments and string literals are removed first,
so a fully qualified name counts as an import.

What "presentation reaches data through domain interfaces" means in practice:

- A ViewModel receives **interfaces** from `:domain` (`SettingsRepository`, `ObserveMessagesUseCase`, ...) in its constructor,
  with a `NoXxx` null object as the default where a feature may be absent. A `Factory` class in the same file builds it from the
  container; the `Factory` is the one place that sees the container, and it is called from an entry point.
- Cross-cutting statics that live in `data` (`DevLog`, `DemoMode`/`DemoSwitch`, `LiteRuntime`, `LowEnd`) are reached through a port
  declared in `:domain`: `AppLog` (`DevLogger`) and `AppDeveloper` (`DeveloperOptions`) in `domain/diag`, `AppDemo` (`DemoModeState`)
  in `domain/demo`, `AppTier` (`DeviceTier`) in `domain/device`. Each file holds the interface, a `NoXxx` null object (what tests,
  previews and a process that has not installed anything see) and a small holder `object` (`AppLog`, ...) with `install(...)`;
  `ZykeMessagesApplication.installPorts()` installs the `data` adapters (`DevLogAdapter`, `DemoModeAdapter`, `DeviceTierAdapter`)
  first thing in `onCreate`. They are process-wide holders, like `DiagLog.sink`, because they are read from view models,
  composables and plain helpers alike, so a `CompositionLocal` would not reach them all. A call is `AppLog.d("tag") { ... }`,
  `AppDemo.active`, `AppTier.calmGapMs()`. New code uses these and never imports the `data` class. `LogShare` and `BlackBox`
  are deliberately independent of the app so they work when it crashes: screens reach "Share logs" through the `LogSharing` port
  (`AppLogSharing`, adapter `LogShareAdapter`, `LogShareResult.message` is the line to tell the person) and a step marker for the crash
  record through `AppLog.mark`; `BlackBox.install` stays in the `Application`. Only `ShareLogsActivity` (the launcher shortcut, which must work
  when the app cannot start) still names `LogShare`, and it is the one baselined line of its kind.
- Starting a service, scheduling an alarm or posting a notification from a screen is a **domain port** (`TripTracker`,
  `ReminderScheduler`, ...) whose implementation lives in `notifications` and is wired by `di`. Where the implementation needs a
  `Context` the port is installed by the `Application` like the ones above: `TripTrackingPort` for the flight and train notifications
  and `LiveUpdatesPort` for the phone's Live Updates pages (`AppTripTracking`), `PlacesSystem` for what the phone allows for spending
  places (`AppPlaces`).
- Feature services that a screen only asks questions of are **domain ports with a `NoXxx` null object** and a data implementation the
  container wires: the on-device AI (`AiService`, four small ports `AiModelStatus`, `AiUnderstanding`, `AiAsking`, `AiPhrasing`; `AiHub`
  implements them, `NoAiService` is the null object), the market prices (`MarketQuotes`, `MarketTicker`) and the map pictures
  (`MapTiles`/`MapTileProvider`, `TileSource`). What crosses a port is a domain value or plain bytes; a picture is the bytes of the image
  and the page decodes it for its canvas (`TileImageSource`), so `:domain` and the view models name no image class.
- Backup and restore are one port, `BackupService` (`domain/backup`: the settings and the record of the last runs as `BackupView`, running a
  backup, the PIN, restoring from this phone, Google Drive or a file; `NoBackupService` is the null object), implemented by `BackupHubService`
  over the `BackupHub` and reached through `container.backupService` when a backup screen first opens (`container.welcomeBackupService` for
  the Welcome step, which still works when the backup parts cannot be built). The value types (`BackupFailure`, `BackupMechanism`,
  `BackupTrigger`, `BackupView`, `ChosenFile`, `PreparedRestore`) are `:domain`; Google's sign-in and the file and folder pickers stay on the
  page, which answers the view model with an Intent (`SignInAnswered`, `FolderPicked`). The restore flow is a state machine in
  `RestoreViewModel`; the automatic-backup card is `AutoBackupViewModel`; the Welcome step is `WelcomeBackViewModel`.
- Pictures that screens draw cross as opaque values: the sender picture store is `SenderPictures<P>` (`:domain`, `P` is the picture type of
  whoever draws, the Android `Bitmap` in the app; `ImageStore` implements `SenderPictures<Bitmap>`, `LocalImageStore` carries it), so the
  synchronous in-memory lookups a list needs stay synchronous, and the pictures of a picture message are plain bytes through
  `MmsPictureSource` (`MmsPictureReader` in `data`; `ChatSourceUi` decodes them, shrunk as `MmsMessages` says).
- Phone-side actions a screen asks for are ports too, with the adapter in `notifications` or `data` and installed by the `Application`:
  `BalanceSender` ("Check balance by SMS": `AppBalanceSender`, adapter `BalanceRequester.Adapter`), `CodeSharingSystem` (what the phone
  allows for passing codes on, the test sends: `AppCodeSharingSystem`, adapter `CodeSharer.Adapter`) and `DataEraser` ("Delete all my
  data": `AppDataEraser`, adapter `notifications.DataEraserAdapter`, which stops the alarms and services before `DataWipe` deletes the files). The developer checks are `DeveloperChecks` (`DevToolsChecks` in `di`, reached
  through `container.developerChecks`).
- The calls of Zyke Phone as the default phone app are two domain ports with null objects and one holder: `InCallRepository` (a `StateFlow<InCallSnapshot>` of every call and the sound; `NoInCallRepository`) and `CallController` (answer, reject, reject with a message, hang up, hold, mute, sound route, keypad tones, add call, merge, swap, split, silence, choose a SIM; `NoCallController`), installed together as `AppInCall` by the `Application` (`installPorts`). The adapter, `data/phone/incall/TelecomCallBridge`, is the only class that holds `android.telecom.Call` objects and is wired in by the `Application`, not the container, because the system's call service (`notifications/ZykeInCallService`, an entry point that imports `data` and `:domain`) has no container to read. Every entry and every command goes through `CallGuard` (try/catch, counts-only diagnostics). The made-up call of "Test the call screen" is `DemoInCall`, a pure `:domain` class that implements both ports; `InCallActivity` (an entry point) chooses between it and `AppInCall` by the intent's demo flag, and `DialerRole` (installed as the `AppDialerRole` holder by the `Application`, adapter `DialerRoleAdapter`) is the one place that reads the dialer role, so the Default phone app page needs no container in Phone or in Settings. The entry points name each other's screens by class name (`setClassName`), never by import.
- What an activity or a screen asks of the phone's side is a port too, with a `NoXxx` null object and a holder the `Application` installs:
  `SystemSchedules` (`AppSystemSchedules`: the digest, weekly, reminder and market-close alarms, the "Your day" widget, the reading service
  and the chat notification of an opened conversation; `BackgroundReading.needsService` is the rule for the service), `CodeAlertsSystem`
  (`AppCodeAlerts`: what the phone allows for code alerts, the receiver that follows the switches, the channels, the test alert;
  `LiveReceiverPolicy` says when the receiver is on) and `LogSharing`. The adapters are `SystemSchedulesAdapter`, `CodeAlertsAdapter`
  and `LogShareAdapter`. The words of an intent a notification, widget or tile sends to the app (`LaunchActions`) are in `:domain`, and
  `notifications.AppLaunch` names the main activity, so `notifications` imports no screen; `DisplayFormatters`/`FormatCache` live in
  `domain.format` (the presentation names are type aliases).
- A feature's view model reaches the screens through a `CompositionLocal` that `MainActivity` provides (`LocalDefaultSms`,
  `LocalFlights`, `LocalTrains`, `LocalEmail`, `LocalMarkets`, `LocalMarketList`, `LocalPlaces`, `LocalAi`, `LocalAskChat`): `presentation/di/ShellViewModels.kt` builds it
  from the container on first use (kept across rotation by the activity's store, like `by viewModels`), and the composables that need it read the local. The view models that several screens share are built together
  in `presentation/di/ScreenViewModels.kt`, the composition root that `MainActivity` calls once (`screenViewModels(this, container)`) and
  whose `locals` it provides: `LocalLedger` (what the person taught the app: names, categories, word rules, pictures, notes, the logo list;
  it also shows every Undo and the "also file these?" offers through `LedgerOffersHost`), `LocalGoalSavings`, `LocalHomeSetup`,
  `LocalWealth` (net worth, loans, investments), `LocalDiagnostics`, `LocalBalanceCheck`, `LocalCodeSharing`, `LocalSearch`, `LocalYearReview`,
  `LocalAutoBackup`, `LocalRestore`, `LocalWelcomeBack` (and `LocalMmsPictures`, a port rather than a view model). A file under
  `presentation/di/` is the one place besides the activities that may name the container (the ratchet exempts it from
  `presentation-no-container` and from `edge:presentation->di`). That is the one way a composable gets a view model today; a
  screen that is a page of its own and has one parent takes it as a `Route` parameter, as `MessagesRoute` does.

### 1.1 Domain

- Pure Kotlin. No Android class, no I/O of its own, no clock or randomness read from a static: take `Clock`/`ZoneId`/a `now`
  parameter (this is already how the builders are tested).
- **Repositories are interfaces** in `domain.repository` (or the feature package) with an in-memory/inert `NoXxx` null object
  beside them. Implementations are `XxxRepositoryImpl` in `data.repository`.
- **Business operations are use cases**: a rule or decision, or a sequence that reads and writes repositories, is a domain
  class. Pure functions of values stay what they are today, an `object` in the feature package (`FeedBuilder`, `CardSpend`,
  `CodeSharing`). Anything that coordinates repositories or ports is a `XxxUseCase` (`operator fun invoke`, `suspend` or
  returning `Flow`) under `domain/usecase/`. `ObserveMessagesUseCase` is the model.
- Parsing, formatting that is part of a rule (what a notification says, how an amount is masked), classification and
  decisions are domain. Only the last step, drawing or posting the string, is Android.
- Public API is tested: every public class or object in `:domain` has a test that names it, apart from plain data holders and
  repository interfaces.
- One file, one concern; a domain file over about 400 lines or with more than a handful of top-level types is a split candidate.

### 1.2 Data

- Implements `:domain` interfaces and maps platform data to domain models. It may use Android freely.
- It does not decide: it stores, fetches and converts. A branch that chooses between business outcomes belongs in a use case
  or a domain object that the implementation calls.
- It never imports `presentation`, `notifications` or `di`.

### 1.3 Entry points (`*Activity`, `Application`, receivers, services, widgets, tiles)

An entry point has three jobs: take the framework event, get its dependencies from the container **once, at the top**, and hand
the work to a domain use case; then turn the result into the Android thing (a notification, a widget update, a result code).
Rules and decisions ("is this code worth sharing", "is it time to send the digest", "which market closed") are domain and
tested there. The text a notification says is composed in `:domain` (a `NotificationText`-style object returning a plain
value) and only posted by the entry point: `DigestNotificationText`, `WeeklyNotificationText`, `LiveAlertText` (code, card bill, reminder),
`LoadProgressText`, `CloseSummaryText`, `HeadsUp`. The rules of passing a code on are the `ShareCodes` use case behind the `CodeTextSender`
port; `CodeSharer` only holds the SIM, the sent and delivered reports and the notification after a failure.

## 2. Presentation: MVI

One pattern for every screen, page and sheet that has state or does more than draw its arguments.

```
XxxContract.kt   object XxxContract { data class State(...); sealed interface Intent; sealed interface Effect }
XxxViewModel.kt  class XxxViewModel(deps...) : MviViewModel<State, Intent, Effect>(State()) { class Factory(...) }
XxxScreen.kt     @Composable fun XxxRoute(viewModel)   // thin stateful host
                 @Composable fun XxxScreen(state, onIntent, modifier)   // stateless, previewable
```

- **State** is one immutable `data class`. It holds everything the screen draws, including derived data (computed off the main
  thread with `startDeriving`, from pure builders in `:domain`), flags such as `isLoading`, `hasError`, and the open
  sheet/dialog. It contains no `Context`, no callbacks and no mutable collections.
- **Intent** is a `sealed interface` of user and lifecycle events (`Tapped`, `QueryChanged`, `Started`), named for what
  happened, not for what to do. Every state change goes through `onIntent`.
- **Effect** is a `sealed interface` of one-shot events that must not be replayed (toast, share sheet, navigate, permission
  request). They travel on `Channel(BUFFERED)` and are collected once in the `Route`.
- **ViewModel** extends `MviViewModel` (`StateFlow<State>`, `onIntent`, `effects: Flow<Effect>`), holds no Android type
  (`Context`, `Resources`, `SharedPreferences`, `Application` are forbidden **(enforced)**), depends on `:domain` interfaces
  only (no `*RepositoryImpl` **(enforced)**), takes its dispatcher/clock as constructor parameters so tests pass a test dispatcher.
  A ViewModel file has a `XxxContract.kt` beside it **(enforced)**.
- **Reducers are pure.** The step "state + event = new state" and every calculation behind it is a function of values, so it is
  unit-tested on the JVM without Android. Put it in the Contract file (as `fun State.reduce(...)`) or in `:domain` when it is
  business logic; the ViewModel only calls it and launches the I/O around it.
- **Composables**: `XxxScreen(state, onIntent)` is stateless. A composable must not
  - read `AppContainer`, `ZykeMessagesApplication` or a repository, directly or through a `LocalContext...container` helper
    **(enforced, baselined)**,
  - launch business work (`rememberCoroutineScope` is for UI work such as scrolling and animations, never for repository or
    network calls),
  - hold business state in `remember { mutableStateOf }`.

  What may be `remember`ed is UI-local transient state: focus, scroll and pager positions, animation progress, expanded/collapsed
  toggles that nothing else needs, and the draft text of a field that has not been submitted yet.
- **Pages and sheets** follow the existing rule (`AppPage` for big content, `AdaptiveSheet` for small). A page or sheet that
  edits or fetches something has its own Contract and ViewModel, or is fed by its parent's State and Intents when it only shows
  a slice of it. A form that only collects input and returns it through `onSave(value)` may stay a stateless composable with
  local draft state.
- The shared pieces (`common/`, `motion/`, `theme/`, `format/`) are stateless and own no business state.

### Reference implementation

`presentation/messages` is the model to copy: `MessagesContract` (immutable `State`, sealed `Intent` and `Effect`),
`MessagesViewModel` (interfaces with `NoXxx` defaults, an injectable `deriveContext`, a `Factory`, 22 behavioural tests in
`MessagesViewModelTest`), `MessagesRoute` collecting `state` with `collectAsStateWithLifecycle` and `effects` once, and
`MessagesScreen` as the stateless drawing. `dashboard` is the second reference. (`MessageDetailSheet` and `GoalLinkRow` read
what the person taught the app from `LocalLedger` and `LocalGoalSavings`, not the container.)

### File layout per feature

```
presentation/<feature>/
    <Feature>Contract.kt        State / Intent / Effect (+ pure reducers)
    <Feature>ViewModel.kt       (+ its Factory)
    <Feature>Screen.kt          Route + Screen
    components/                 stateless pieces used only here
    <Page|Sheet>.kt             one file per page or sheet, each with its own contract if it has state
```

Names: `XxxContract`, `XxxViewModel`, `XxxRoute`, `XxxScreen`/`XxxPage`/`XxxSheet`; intents are past-tense events; effects are
imperative one-shots (`ShowUndo`, `OpenLink`). A file stays under about 600 lines and a composable under about 150; beyond that
split by section.

### Writing a policy test (read sources through `Sources`, never a path)

A policy test asserts an invariant of the code (privacy, motion, layering), not of a file, so it must keep passing when a god file is split.
`app/src/test/.../testsupport/Sources.kt` is the only way to read the sources; `PolicyTestPathsTest` fails when a test writes a `dir/File.kt`
or `src/main/java` literal.

| You mean | Write |
|---|---|
| everything in a package (any depth) | `Sources.presentation("home")`, `Sources.data("ai")`, `Sources.main("notifications")`, `Sources.domain("email")` |
| one feature across layers | `Sources.feature("ai")` (presentation, data, notifications, di and domain packages of that name) |
| one layer or the whole app | `Sources.layer("notifications")`, `Sources.allMain()`, `Sources.allDomain()`, `Sources.everything()` |
| the file that holds a symbol | `Sources.declaring("fun HomeScreen")` (also `class`, `object`, `interface`, `val`); fails on none or two files |
| a component's own file plus the siblings it may be split into | `Sources.around("fun MessageDetailSheet")` (the files in that package directory) |
| one declaration's body | `Sources.body("class Foo")` or `set.body("fun foo")` (balanced braces), to say "inside class X" rather than "inside file Y" |
| a scope list (the screens a rule covers) | `Sources.declaringAll("fun A", "class B")`, one symbol per file |
| manifest, gradle, docs, resources | `Sources.appText("src/main/AndroidManifest.xml")`, `Sources.appFile(...)`, `Sources.text("docs/PRIVACY.md")` |

A `SourceSet` has `.files`, `.text` (all files joined), `.code` (comments stripped), `"x" in set`, `.filesWith(...)`, `.declaring(...)`,
`.under("sub")` and `+`. Every file has `.path` (relative to the repository, for messages and exemptions), `.name`, `.text`, `.code`.

Rules of thumb:

- A positive claim ("the feature has X") reads the package or feature set: it survives a split of any file inside it.
- A negative claim ("no file contains Y") also reads a package or the whole app, and is stricter, never looser, than a file.
- A claim about one component's anatomy ("`HomeDeck` tilts by 8 degrees") reads the file of its main symbol with `declaring`; if the
  component is split, the test names the new file's symbol too, or reads the package.
- An allow-list or a scope list names symbols (`"fun movingBorder" to "why"`), not paths; compare files by `.path` after resolving them.
- A rule that counts something per file (for example decorative icons) counts per feature package.
- Roots come from `Sources.repoRoot()` and `Sources.appRoot()` (found from `settings.gradle.kts`, so the working directory does not matter);
  never `File("../x")` or `listOf(".", "app")`.
- Do not skip a rule when a file is missing (`if (file.exists())`): `Sources` fails loudly on a missing package, symbol or file.
- Keep helpers small (detekt applies to test code): complexity, nesting and return count are checked, line length is not.

## 3. Dependency injection

`di/AppContainer` is the composition root: manual wiring, lazy, one instance in the `Application` (a demo container for Demo
mode). That stays. The rules around it:

- Only entry points and `*ViewModel.Factory` construction read the container. Screens receive what they need as ViewModel
  constructor parameters or as State.
- New dependencies are added as a `domain` interface + `data` implementation + one `by lazy` line; nothing in `presentation`
  or `notifications` constructs an `Impl`.
- The container is a thin composition (under 120 lines). What it holds is wired by one module per feature in `di/`
  (`SettingsModule`, `MoneyModule`, `MessagingModule`, `LogosModule`, `BackupModule`, `MarketsModule`, `PlacesModule`, `AiModule`,
  `EmailModule`, `TripsModule`, `InboxModule`). Each file has a public `XxxParts` interface (the members, with their domain types and a
  comment) and an `internal class XxxModule(context, demo, ...) : XxxParts` whose members are `by lazy`. `AppContainer` implements every
  `Parts` interface by delegation to the module held by `Modules` (which says which module needs which, through lambdas for what is
  needed later), so `container.settings`, `container.cards`, ... are unchanged. A new dependency is one line in the interface and one
  `override val ... by lazy` in the module; a new feature group is a new module, a `Parts` interface and a line in `Modules` and in the
  container's header. Every store is built from the module's `context` (a `DemoContext` in Demo mode) and the `if (demo)` choices stay
  where they were; the wiring policy tests read all of `di/` through `diWiring()`.
- `java.io.Serializable` is the one deliberate exception among the framework-flavoured types in `:domain`: `SmsMessage`,
  `ClassifiedMessage` and the types it holds (`Merchant`, `MessageContent`, `CustomCategory`, ...) are written to the encrypted on-device
  classification cache with Java serialization (`data/cache/EncryptedClassificationCache`), not to a Bundle. Replacing the marker would
  change the stored format and drop every user's cache on update, so it stays; the rule allows the marker only (no `File*`, streams to
  disk or `java.net`) and `DomainPurityTest` lists `Serializable` in its allowed set. A new domain type is not made `Serializable`
  unless it joins `ClassifiedMessage`; anything else that must be kept gets an explicit codec in `data`.

## 4. Tests

| Kind | Where | What it proves |
|---|---|---|
| Domain behaviour | `domain/src/test` | rules, parsers, builders, use cases; fast, no Android |
| ViewModel / reducer behaviour | `app/src/test` | intent in, state and effects out (test dispatcher, fake repositories) |
| Policy tests (text scans) | `app/src/test` | an invariant of the source (privacy, motion, sheets, **layering**) |
| Instrumented | `app/src/androidTest` | the few things only a device can show |

New logic gets a behavioural test; a policy test is for an invariant, not for logic. Layering is enforced by
`ArchitectureTest` (app) and `DomainPurityTest` (domain).

## 5. The ratchet

`app/src/test/.../ArchitectureTest.kt` and `domain/src/test/.../DomainPurityTest.kt` scan the sources as text (comments and
string literals removed). They enforce, for every file:

| Rule id | Rule |
|---|---|
| `domain-no-android`, `domain-no-app`, `domain-no-ui`, `domain-no-java-io` | `:domain` purity (section 1) |
| `edge:presentation->data` / `->di` / `->notifications` / `->wear` | presentation imports no other app layer |
| `presentation-no-container` | no `AppContainer`, `ZykeMessagesApplication` or `.container` in presentation (Activities are entry points and exempt, and so is `presentation/di/`, the composition root of the screen view models) |
| `viewmodel-no-android-context` | a ViewModel declares no `Context`, `Resources`, `SharedPreferences`, `Application` |
| `viewmodel-no-impl` | a ViewModel names no `*RepositoryImpl` or `SmsDataSource` |
| `edge:notifications->presentation` | entry points do not use UI code |
| `edge:data->presentation` / `->notifications` / `->di`, `edge:wear->presentation` | the data layer and watch bridge do not reach up |
| layering cycle | no import cycle between `presentation`, `data`, `notifications`, `di`, `wear` outside the baseline |
| ViewModel has a Contract | `XxxViewModel.kt` has `XxxContract.kt` beside it |

Violations that existed when the rules were added are listed in `app/src/test/resources/architecture_baseline.txt` (and
`domain/src/test/resources/domain_purity_baseline.txt`, empty today) as `rule|path|count`, where count is the number of code
lines that break the rule. The tests fail when

1. a file has more violations of a rule than its line allows, or has one with no line (a **new** violation), or
2. a baselined file has no violation any more, or no longer exists (the line is **stale**).

A file that still violates but less than before passes. There is no way to add to the baseline short of editing the file by
hand in a reviewed change; do not.

### Shrinking the baseline

After fixing violations (for example giving a screen a ViewModel so its composables stop reading the container), run

```
ARCHITECTURE_BASELINE_UPDATE=1 ./gradlew :app:cleanTestMessagesDebugUnitTest :app:testMessagesDebugUnitTest --tests '*ArchitectureTest'
DOMAIN_BASELINE_UPDATE=1       ./gradlew :domain:cleanTest :domain:test --tests '*DomainPurityTest'
```

and commit the changed baseline file with the fix. An update run lowers counts and deletes finished lines; it fails (and
writes nothing new) if it finds a violation that is not baselined. Deleting a baselined file or moving it also needs the line
removed or renamed in the same commit. The target is an empty baseline.

Where the tests run: `ci.yml` runs `:domain:test` and `:app:testMessagesDebugUnitTest` on pull requests and on pushes to `main`;
the `build.yml` that runs on pushes to `master` runs `:domain:test`, `:app:testMessagesDebugUnitTest` (so `ArchitectureTest` and the policy
tests) and `:app:assembleDebug`. Both architecture tests are therefore checked on every push.

### File size and public-type coverage

Two more ratchets work like the baselines above, with the scanner and the baseline in `domain/src/test` (they run with `:domain:test`):

- `SourceSizeTest` (**enforced**): no Kotlin file under `domain/src/main` or `app/src/main` over 600 lines and no block-bodied
  `@Composable` function over 150 lines. Offenders that existed when the rule was added are in `source_size_baseline.txt` as `file|lines` and
  `file#Composable|lines`; a baselined entry may not grow, a new offender fails, and a line whose file or composable is now within the
  limit must be deleted. Tighten with `SOURCE_SIZE_BASELINE_UPDATE=1 ./gradlew :domain:cleanTest :domain:test --tests '*SourceSizeTest'`.
  Splitting the baselined files and composables is phase 8.
- `DomainCoverageTest` (**enforced**): every `:domain` file that declares a public concrete type (class, object, enum; not an interface, not
  a `NoXxx` null object) and has at least one function is covered: some domain test names one of its types. Files without a function (data
  only) are exempt. `domain_coverage_baseline.txt` lists the exceptions; it is empty and may only shrink.

## 6. Static analysis (detekt and lint)

`ci.yml` runs `./gradlew detekt` (every module) and `:app:lintMessagesDebug` on pull requests and on pushes to `main` and `master`.
Configuration is `config/detekt/detekt.yml` (defaults plus the deviations below, each commented there); legacy findings are
accepted in `domain/detekt-baseline.xml` and `app/detekt-baseline.xml`, wired in the root `build.gradle.kts`.

**Baseline policy: baselines only shrink.** Any finding that is not in a baseline fails CI (`maxIssues: 0`). Never add to a
baseline to make a build pass; fix the code, or (for a justified, repeated pattern) change the rule in `detekt.yml` in a
reviewed change that states why. After fixing findings, regenerate and commit the smaller file together with the fix:

```
./gradlew :domain:detektBaseline :app:detektBaseline
```

and check in the diff that lines were only removed. Baseline ids contain the file name and the code, so editing a baselined
line makes it a "new" finding: that is the ratchet pushing the touched code to comply.

| Rule | Setting | Why |
|---|---|---|
| `MaxLineLength` | 140, comments, raw strings, package/imports excluded; regex tables and tests excluded | 140 fits a review pane; wrapping a regex table or URL hurts readability |
| `MagicNumber` | common small numbers, properties, constants, companion properties, named arguments, enums, ranges, annotations, extension functions ignored; `presentation/` and tests excluded | a named value is the cure; dp/sp/alpha values are the design system |
| `LongMethod` (80), `LongParameterList` (8/10), `CyclomaticComplexMethod` (20), `TooManyFunctions` | `ignoreAnnotated: Composable` | a layout tree reads top to bottom; Composables branch on state to pick what to draw |
| `FunctionNaming` | ignores `@Composable` | Composables are PascalCase |
| `ReturnCount` | max 4, guard clauses excluded | early returns are the readable form of validation |
| `TooGenericExceptionCaught` | only `_` and `ignore*` / `expected*` names | parsers on untrusted SMS text must not crash the app; name the variable to say so |

Lint: `:app:lintMessagesDebug` runs with `abortOnError = false` (see `app/build.gradle.kts`), so it reports but cannot fail CI today;
flip it once the report is clean (or add `lint-baseline.xml` via `:app:updateLintBaseline` first).

