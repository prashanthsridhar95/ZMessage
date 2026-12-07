# Zyke suite design language

The design of Zyke Phone, Zyke Contacts and Zyke Calendar (and, later, a shared look for anything Message adds in the same style). It sits on
[DESIGN.md](DESIGN.md) (tokens, motion funnel, haptics, 320 dp, large font, true black) and [SUITE.md](SUITE.md) (what the apps do). It does not
replace them: it says what makes the three apps **Zyke** and not a copy of Google's Phone, Contacts and Calendar or a generic Material app.

> **Status.** The shared components (`presentation/suite`) and the palette (`presentation/theme/SuitePalette.kt`) are built and tested
> (`SuiteDesignPolicyTest`). The reference screens are done: **Phone keypad** (suggestions on top, compact keypad below), **Calendar month** and **Contact detail** (section 9). Every other screen
> still has to be rolled onto the language, one app at a time (section 10). The mocks in `docs/design/suite/` are the target: match them.

## 1. Why a language, and what was wrong

The first versions of the three apps reused the money app's cards and the Material bottom bar, and it showed: a keypad of giant keys that filled the whole screen, a keypad floating mid-screen with
dead space above and below, a month grid that was a small block of dots over an empty page, a contact photo clipped under the top bar, the same
number twice, two identical chat icons, raw account names, heavy cards and one blue for everything. The person's verdict: it looks like a clone
of Google's apps, and the layout is bad. A later round asked for two more things: the three apps' bottom navigation must be Zyke Message's own bar (the floating pill is gone), and the keypad must be like Google's dialer (suggestions above, a compact keypad below) instead of giant keys. The language below fixes all of it: **every screen fills the height it is given, one thing leads, the rest is quiet**,
and the look (pebbles, trays, Zyke Message's own bottom bar, warm paper, per-app accent, a large collapsing title) is recognisably ours.

## 2. Principles

1. **Use the whole screen.** Anchor the primary control to the bottom (above the bottom bar), give the middle to weights, never leave a third of the page empty
   (an empty page gets an illustration and one action, section 8). Below a minimum height the page scrolls; it never squashes a 48 dp target.
2. **One lead, one action.** A screen has one thing it is about (the number being dialled, the month, the person) and one bold primary action.
3. **Quiet surfaces, no outlines.** Depth comes from tone (paper, tray, wash), never from a shadow or blur (`LowEndPolicyTest`) and never from a heavy outline.
   True black adds a hairline edge because a faint tint no longer shows there.
4. **Each app has a colour, used as a wash.** The accent is the launcher icon's colour; it fills the primary action, today and the selected item,
   and tints headers, trays and secondary buttons. It is never the colour of every word.
5. **Show what is, hide the noise.** De-duplicate (the same number written two ways is one number), summarise (raw account names are behind a
   "Saved in" disclosure), and label every glyph (SMS and WhatsApp have different silhouettes **and** words).
6. **Calm and fast.** Motion explains a change, once, through the Motion funnel; nothing loops. Haptics follow the setting.
7. **Everyone can use it.** 48 dp targets, labels on every control, 4.5:1 text, 320 dp wide, text up to 1.3 in the chrome and beyond in content, light, dark, true black.

## 3. Colour

Colours are tokens (`SuiteColors`, read through `SuiteTheme.colors`). A screen never writes a literal colour (`ThemeHygieneTest`, `SuiteDesignPolicyTest`).
The accents come from the launcher icons' backgrounds (`ic_launcher_*_background.xml`); the paper and ink are the Zyke widget palette.

| App | `SuiteApps` | Light accent | Dark / dock accent | Source |
|---|---|---|---|---|
| Phone | `PHONE` | `#1B6D3A` green | `#86D8A0` | the Phone launcher background |
| Contacts | `CONTACTS` | `#6650A4` violet | `#CFBCFF` | the Contacts launcher background |
| Calendar | `CALENDAR` | `#B8590A` amber | `#FFB77C` | the Calendar launcher background |
| Message | `MESSAGES` | `#1F63A4` Zyke blue | `#9FCAFF` | `zyke_accent` |

Per app and mode (light / dark / true black) the palette gives: `accent` and `onAccent` (filled things), `accentInk` (accent as text on paper, tray or wash),
`wash` and `washStrong` (the accent as a tint), `paper`, `ink`, `muted`, `tray`, `hairline`, `key` and `keyTop` (the two ends of a key's tone), and the dark set (`dock`, `dockInk`, `dockAccent`, `dockOnAccent`: dark in every mode; the Material inverse colours of the snackbar come from it). `danger` is for missed calls and deletes.

- **Paper and ink.** Light: paper `#FBF8F1`, ink `#1D1A14`. Dark: paper `#15120D`, ink `#F4EEE2`. True black: paper `#000000`. Warm, never cold grey.
- **Washes.** A tray is the accent at about 7 % over paper (10 % in dark, 13 % in black), a wash 12 to 19 %, a strong wash 20 to 30 %.
- **Contrast** (`SuiteDesignPolicyTest`): every text pair at least 4.5:1 in every app and mode (ink, muted, accent ink on paper, tray, wash and strong wash; label on accent;
  dock ink on dock; danger on tray); accent on paper and dock accent on dock at least 3:1.
- **`SuiteTheme(app) { ... }`** also overrides the Material scheme (primary = accent, background and surface = paper, secondary = accent ink, container levels = trays and washes,
  outline variant = hairline) and the content colour. Screens that still use Material or `common` components therefore follow the app's accent and paper before they are
  rewritten. **The suite apps ignore the accent chosen in Settings for Zyke Message**: each app keeps its own colour so the three are told apart at a glance.
- **One theme for the whole suite.** Every activity (Messages, Phone, Contacts, Calendar, the call screen, Recordings, the dialer sheet) wraps its content in `ZykeAppTheme(settings)` (`presentation/theme/ZykeAppTheme.kt`). It resolves the saved `ThemeMode` (System, Day, Night, True black; default System) against `isSystemInDarkTheme()` with the pure `ResolvedTheme.of(mode, systemDark)` in `:domain` (`ResolvedThemeTest`), draws the Zyke theme with the saved accent, and sets the status and navigation bar icon colours from the resolved theme, not the phone's. The activities do not set `configChanges` for `uiMode`, so switching the phone's dark theme recreates every open activity (also from Recents) and the new theme shows at once. The window background before the first frame comes from `@color/window_background` (`values` and `values-night`), then `SuiteTheme` repaints it with the app's paper. The one Appearance setting lives in Zyke Message, Settings, Appearance; Settings, Zyke suite has an Appearance card that opens it. `ThemeFollowsSystemPolicyTest` pins all of this: no screen picks dark or light itself.
- **Avatar tints.** Eight pairs of fill and letters, light and dark (`SuitePalette.tint(index)`), chosen by `ContactPresentation.tintIndex(name)` so a person is always the same colour.
- **Event colours** come from the calendar provider and are drawn as a left tick and a wash of the event colour; text on them uses the existing `inkOn` rule.

## 4. Shape, depth and spacing

- **The pebble** (`PebbleShape`): a superellipse of exponent 3.5. Avatars, keypad keys, date badges and the today marker are pebbles. Trays are rounded rectangles (24 dp, `Radius.card`);
  buttons, chips and the FAB are full pills.
- **Trays** (`SuiteTray`): the section card, accent-tinted, no outline, a small spaced title and under it the **ledger line**, a 1 dp hairline. Rows inside separate with `SuiteLedger(inset = 20.dp)`.
- **Gutters and gaps** (`SuiteMetrics`): 20 dp side gutter, 16 dp between blocks, 12 dp between rows of chips, 8 dp between keys, 48 dp least target, 56 dp for the big buttons.
  The bottom bar floats over the page the way Instagram's does (`BarHost`): no band behind the pill, the screen runs to the bottom and scrolls under it. Scrolling content pads its bottom with `suiteBottomInset()` (`SuiteMetrics.contentBottom`, 20 dp, plus `LocalBarClearance`, the room the pill and the navigation bar take), and a list under a floating button adds `SuiteMetrics.fabClearance`.
- **No shadows, no blur.** A floating thing (the FAB) is a solid pill; on true black it has the hairline edge.

## 5. Typography

Plus Jakarta Sans only (regular, medium, bold). `SuiteType` names the roles; a screen never picks a size or family.

| Role | Style | Use |
|---|---|---|
| `display` | headline large, bold (32 sp) | the large title; it shrinks to 62 % when the page scrolls |
| `headline` | headline small, bold (24 sp) | a name on a detail page, an empty state's title |
| `number` | headline medium, bold, tabular figures | the dialled number, a time column |
| `label` | label large, bold (14 sp) | a small button or chip label |
| `title` | title medium (16 sp) | a row's title, a button label, a chip label |
| `body` | body large | running text |
| `caption` | body small | the quiet line under a title, in `muted` |
| `overline` | label small, bold, 1.2 sp spaced, capitals | tray titles, list section headers, key letters |

Text never wraps in a button, chip, tab or title (it shrinks with `FitText` or ends in an ellipsis); long names and addresses wrap in rows (up to six lines) and the page scrolls.

## 6. Iconography

Rounded Material glyphs, filled, on a 24 dp grid, one tint (the content colour or the accent ink), 24 dp in rows and bars, 20 dp in chips, 16 dp inline. `SuiteIcons` lists them.
Added for the suite: `ic_suite_sms_24` (a square bubble with three dots), `ic_suite_chat_call_24` (a round bubble with a handset: a **generic** chat glyph, it is not any messenger's logo;
the button says "WhatsApp" in words), and the calendar views `ic_suite_month_24`, `ic_suite_week_24`, `ic_suite_day_24`, `ic_suite_agenda_24`.
**Rule:** two actions never share a glyph. SMS and chat have different silhouettes and a text label wherever there is room.
Icons are decoration (`SuiteIcon`, one `contentDescription = null` for the whole suite); the control around them carries the label (`SuiteGlyphButton`, `SuiteActionButton`, the bar's labels).

## 7. Motion and haptics

Everything goes through the Motion funnel (`rememberMotion`: `tween`, `snappy`, `gentle`, instant when reduced or in lite mode); the suite has no raw `tween(` or `spring(` and nothing loops
(`SuiteDesignPolicyTest`). The rules:

- A press dips the control (`pressFeedback`, 0.96) and a key shows a thin accent ring; release springs back (snappy).
- The bottom bar's selected item fills its glyph in over the outline (`Motion.STANDARD_MS`), as in Zyke Message.
- The large title shrinks with the scroll position, read while drawing (no recomposition).
- The timing scale (`Motion`): micro 90 to 120 ms (a press, a tick, an item leaving), standard 180 to 200 ms (a tab change, a page, an item entering), emphasized 300 ms (a hero settling). A press dips to 0.96 in a quick spring. Every animation can be interrupted; nothing waits for another to finish.
- A page or sheet moves 200 ms; a list item enters once (`enterOnce`); the month does not animate cell by cell.
- A tap on a key, chip or primary button ticks; a long press buzzes; a destructive confirm uses the firmer buzz (`rememberHaptics`).

### 7a. The shared motion kit (`presentation/suite/SuiteMotion.kt`)

One file, so Phone, Contacts and Calendar move the same way. **Reuse these; do not write a second version.** Every helper asks `rememberMotion()` for its specs (instant under reduced motion or Lite), nothing loops,
the entrance plays once.

| Symbol | What it does |
|---|---|
| `rememberSuiteEntrance()` and `Modifier.suiteEnter(gate, index)` | the staggered one-shot list entrance (`enterOnce`): fade and a 12 dp rise, 30 ms apart, only the first eight, never again on scroll or when the person returns to the tab |
| `Modifier.suitePress(source, scale)` | the press dip (0.96) of a key, row or button; pass the click's interaction source |
| `SuiteTabSwap(targetState, order, keepAlive) { }` (`SuiteTabs.kt`) | the tab host: a place that was shown stays composed (the last three, two for Calendar), so a change back is a 180 ms fade with a 12 dp shared-axis shift and no rebuild; the old place fades in 90 ms, is inert and hidden from a screen reader meanwhile; only opacity and a small shift animate, never the size of the content |
| `SuiteExpand(visible) { }` | a panel that grows from its top edge with a soft spring and closes faster: the keypad panel, a row's actions |
| `Modifier.suitePop(trigger)` | a small pop (25 % to 100 %) when `trigger` changes: a badge whose count went up; nothing on the first showing |
| `SuiteTicker(text, style, color)` | text whose new or changed characters rise 10 dp into place: the dialled number; nothing on the first showing |

### 7b. Icon sizes (`SuiteIconPolicyTest`)

The three launcher glyphs share one optical size with the Zyke Message mark: each is drawn inside the 66 dp safe zone of the 108 dp canvas (21 to 87), 36 to 44 units on its longer side, centred, and the same drawable is the themed (monochrome) layer. The Contacts glyph used to fill 46 units and looked oversize beside the others; it is now 40, the Calendar 40 and the Phone 38 (it was 34). Every glyph the suite draws in its UI (`SuiteIcons`) is a 24 dp vector on a 24 unit grid and is sized at the call site (24 dp in the bars and buttons, 20 to 24 dp in rows). `docs/design/suite/launcher-icons.png` shows the four icons side by side.

### 7c. Speed (`SuitePerformancePolicyTest`)

- **Tabs stay composed.** `SuiteTabSwap` (`SuiteTabs.kt`) keeps the last three places (two for Calendar's four views) composed, so Home, Dialer and History, or Contacts, Favourites and Groups, or Month, Week, Day and Agenda come back as a 180 ms fade and a 12 dp shift, with their scroll position, typed text and decoded photos intact. A place out of sight is inert, hidden from a screen reader and has its focus dropped. Only opacity (without an offscreen layer) and a small shift animate: never the size of the content, never a crossfade of a whole lazy list.
- **One photo cache.** `rememberSuitePhoto` decodes a contact's picture once, off the main thread, down to the pixel size of its pebble (`inSampleSize`), and keeps up to 12 MB of them in an `LruCache` sized in bytes, keyed by contact, thumbnail or full, and size. Phone, Contacts and Calendar share it; the initials show until a picture is ready, and one already cached is there on the first frame.
- **Work out of the composition.** Sections of the address book are built in `Dispatchers.Default`; the month's layers are grouped once per state (they were grouped once per day cell); a day cell builds its lines once per change; the dial suggestions stop at the first screenful of matches.
- **Pinned.** Lazy items have keys, nothing sorts or groups in a composable without `remember`, no app decodes bitmaps itself, and the domain models are stable through `compose_compiler_config.txt`.

Not measurable here: frame times and jank on a device. The likely hot spots left are the week and day grid on a very full calendar (every block of every visible day is composed), a very long call log in the Dialer suggestions (filtered in `remember` on the main thread), and the first composition of a place that has not been shown yet.

### 7d. Haptics (`SuiteHapticsPolicyTest`)

Everything goes through the `Haptics` funnel: `tick()` for a selection, a switch, a snap (thinned to one per 45 ms by `HapticRate`, so a finger sliding over the alphabet rail never buzzes), `confirm()` for a primary action or a drop (never thinned), `longPress()` and `reject()` for a long press and a destructive confirm. The bottom bar ticks when the place changes; the glyph buttons, floating button, action buttons and chips tick; the switch rows of Calendar and of the suite page tick; a month day ticks and a long press buzzes; the day panel handle ticks at its stops; the time grid ticks on every 15 minute step of a create, move or resize and confirms the drop; the keypad, the alphabet rail, the call swipes and the long presses of Phone and Contacts already did. A test fails when a file adds a touch target without one of the helpers.

### 7e. Words (`SuiteCopyPolicyTest`)

Titles of 40 characters or fewer with no full stop; bodies of 100 or fewer and two sentences at most; no filler ("seamlessly", "effortlessly", "simply", "please"). Say what is there or what to do, once: "Missed calls show here.", not a sentence that repeats the title.

## 8. Components (`presentation/suite`, package `com.zyke.message.presentation.suite`)

Stateless, MVI-agnostic, no previews needed. **This API is stable: stage-2 agents use it as is; ask before changing a signature.** All text goes through `common.Text`.

| Symbol | Signature (abridged) | What it is |
|---|---|---|
| `SuiteTheme` | `SuiteTheme(app: SuiteApps) { }` and `SuiteTheme.colors` | provides the app's tokens, the Material override and the ink. Already wrapped around every suite activity by `SuiteAppActivity` |
| `SuiteColors` | data class in `theme/SuitePalette.kt` | the tokens of section 3; `SuitePalette.colors(app, dark, black)`, `SuitePalette.tint(i)` |
| `SuiteMetrics` | object | `gutter` 20, `blockGap` 16, `target` 48, `tallRow` 64, `contentBottom` 20, `fabGap` 16, `fabClearance` 88 |
| `SuiteType` | object | the text roles of section 5 |
| `PebbleShape` / `pebblePath(size)` | `Shape` / `Path` | the superellipse, for clipping and drawing |
| `SuiteIcons` | object | the drawable ids of the set |
| `SuiteIcon` | `SuiteIcon(res, modifier, tint = LocalContentColor, size = 24.dp)` | a decorative glyph |
| `SuiteGlyphButton` | `SuiteGlyphButton(res, description, onClick, modifier, tint, dot = false)` | a 48 dp round button holding one glyph; `description` is spoken; `dot` shows an accent dot (filters on) |
| `SuiteAvatar` | `SuiteAvatar(name: String?, modifier, size = 44.dp, photo: ImageBitmap? = null)` | the pebble avatar: photo, else initials on a deterministic tint, else a person glyph for a blank name. The caller loads the photo |
| `AppBottomBar` (`presentation/common`) | `AppBottomBar(items: List<BottomBarItem>, selected: Int, onSelect: (Int) -> Unit, modifier, itemModifier)` with `BottomBarItem(label, icon, outline = icon, badge = 0)` | **Zyke Message's own bottom bar**, shared: a full-width Material navigation bar under a hairline, the indicator pill, one-line labels that shrink, the outline-to-filled glyph, the count badge. Messages, Phone, Contacts and Calendar all use it; inside `SuiteTheme` the indicator and the selected ink are the app's accent. Put it under the content in a `Column` (the content takes `weight(1f)`); it clears the system bar itself. Up to five places |
| `SuiteTopBar` | `SuiteTopBar(title, collapse: () -> Float, modifier, subtitle: String? = null, onBack: (() -> Unit)? = null, actions: RowScope.() -> Unit = {})` | the large collapsing title (32 sp to a 56 dp bar). Adds the status bar inset; floats over the content |
| `rememberSuiteCollapse` | `rememberSuiteCollapse(state: ScrollState / LazyListState, subtitle = false): () -> Float` | the collapse fraction for the title bar |
| `suiteTopInset` | `suiteTopInset(subtitle = false): Dp` | the top padding the content needs under the floating bar |
| `suiteBottomInset` | `suiteBottomInset(): Dp` | `SuiteMetrics.contentBottom` (20 dp) plus `LocalBarClearance`: the room under the last row of scrolling content, so it scrolls clear of the floating bar |
| `SuiteTray` | `SuiteTray(modifier, title: String? = null) { rows }` | the section card with its ledger line |
| `SuiteLedger` | `SuiteLedger(modifier, inset = 0.dp)` | the hairline |
| `SuiteActionButton` | `SuiteActionButton(label, onClick, modifier, icon: Int? = null, style = SuiteActionStyle.Primary, enabled = true, description = label)` | the pill button: `Primary` (accent), `Secondary` (strong wash), `Quiet` (words only) |
| `SuiteActionPair` | `SuiteActionPair(primary: SuiteAction, secondary: SuiteAction, modifier)` with `SuiteAction(label, onClick, icon, enabled, description)` | two equal-width bold buttons that stack on a narrow phone or at large text (Call and WhatsApp) |
| `SuiteKey` | `SuiteKey(digit, letters, spoken, onClick, modifier, onLongClick, longClickLabel, showLetters, compact = false)` | a keypad key that fills its cell, with tonal depth and an accent ring on press; `compact` makes it a pill with a smaller digit (Phone's keypad) |
| `SuiteChip` | `SuiteChip(label, selected, onClick, modifier, icon, badge = 0, description = label)` | a single-choice filter chip, 36 dp pill in a 48 dp target |
| `SuiteOnPhoto` | `SuiteOnPhoto(app) { ... }` | the suite's dark colours for content over a full-screen photo under `PhotoScrim` (the call screen: the caller's picture across the full width at its own height, melting into a softened, mirrored copy that darkens down to the controls; drawn with `PhotoScrim.dark`, no blur effect) |
| `SuiteActionChip` | `SuiteActionChip(label, icon, onClick, modifier, description = label)` | a small action pill for a row in a tray (Call, SMS, WhatsApp under a number); a button, not a choice |
| `SuiteEmptyState` | `SuiteEmptyState(title, body, art: SuiteArt, modifier, actionLabel, onAction)` | the empty page with a vector illustration (`Dial`, `People`, `Calendar`, `Search`, `Calls`) |
| `SuiteFab` | `SuiteFab(label, icon, onClick, modifier, expanded = true)` and `Modifier.aboveBar()` | the accent floating action button and its placement over the floating bottom bar (`fabGap` above it, at the gutter) |

How a screen is put together:

```kotlin
// SuiteTheme is already applied by the activity.
Column(Modifier.fillMaxSize()) {
  Box(Modifier.weight(1f)) {
    val list = rememberLazyListState()
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(
            top = suiteTopInset(subtitle = true), bottom = suiteBottomInset(),
            start = SuiteMetrics.gutter, end = SuiteMetrics.gutter
        ),
        verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)
    ) { /* trays, rows */ }
    SuiteTopBar("Contacts", rememberSuiteCollapse(list, subtitle = true), subtitle = "1,248 people") { /* actions */ }
  }
  AppBottomBar(items, selected, onSelect)   // Zyke Message's bar; the screen above it never scrolls behind it
}
```

## 9. The screens (mocks in `docs/design/suite/`, generated by `mocks.py`)

Every mock shows light and dark at 360 dp and 320 dp (left to right: 360 light, 360 dark, 320 light, 320 dark). Re-run `python3 mocks.py` in `docs/design/suite` (needs Google Chrome and Pillow) after changing the palette or a layout.

![phone-keypad-empty](design/suite/phone-keypad-empty.png)

![phone-keypad-typed](design/suite/phone-keypad-typed.png)

![phone-home](design/suite/phone-home.png)

![phone-history](design/suite/phone-history.png)

![contacts-list](design/suite/contacts-list.png)

![contacts-detail](design/suite/contacts-detail.png)

![contacts-detail-scrolled](design/suite/contacts-detail-scrolled.png)

![contacts-search](design/suite/contacts-search.png)

![contacts-favourites](design/suite/contacts-favourites.png)

![contacts-editor](design/suite/contacts-editor.png)

![contacts-duplicates](design/suite/contacts-duplicates.png)

![calendar-month](design/suite/calendar-month.png)

![calendar-week](design/suite/calendar-week.png)

![calendar-day](design/suite/calendar-day.png)

![calendar-agenda](design/suite/calendar-agenda.png)

![calendar-detail](design/suite/calendar-detail.png)

![calendar-form](design/suite/calendar-form.png)


### Phone

- **Keypad** (`phone-keypad-empty.png`, `phone-keypad-clipboard.png`, `phone-keypad-typed.png`, `phone-keypad-hidden.png`), laid out like a phone's own dialer, with Zyke's tokens: the **suggestions on top**, the
  **keypad at the bottom**, a big Call. The top part is a scrolling list of **light rows** (no cards: a hairline between rows, 64 dp, a pebble avatar, the name over the number, a glyph at the end that opens the
  contact or, for a number that is nobody's, adds it). Headings: **Suggested** (the favourites, then the often-called numbers) and **Recents** (the recent calls), a number once and a person once (`PadSuggestions`). A row
  that has a name reads name over number; a number that is nobody's reads the number over "Unknown" or when it was last called, never the number twice. **Tap calls**, long press opens the actions, nothing fills the pad.
  Typing turns the list into **Matching** (the contacts the dial pad's own T9 / number match picked, then the recent calls whose number holds the digits) with the typed digits in bold, and the number's actions are its
  **first rows**: "Add to contacts" and "Send message" (full-width light rows with a wash glyph). Nothing found is a small empty state.
  The bottom part is the **compact keypad panel** (`KeypadPanel`: a tray with rounded top corners, as tall as it needs, so the list gets the rest): a **drag handle** (tap or swipe down hides the panel; nothing else does),
  the **number row** (always there: "Enter number" in muted text or the number in large tabular digits that shrink to fit; backspace at the end, held it clears; **Paste** at the start, only while the clipboard holds
  plain text and nothing is typed, decided from the clipboard's description so no "pasted from clipboard" notice appears, the text is read once, on the tap, and "No phone number on the clipboard" is the answer when
  there is none), twelve **pill keys** in three columns (`SuiteKey(compact = true)`: 56 dp, 48 dp on a phone shorter than 700 dp, the strong wash as fill, letters 11 sp, 0 held types a plus), and the **Call** row:
  a small labelled **WhatsApp** pill and the big filled **Call**. There is **no country code** in the dialer: a call dials exactly what was typed, a number without a code is the network's to resolve. WhatsApp needs an
  international number, so a number typed without a plus gets the default country code (Zyke Message's setting, else the SIM's, the network's, the locale's country) silently; the first time, a message says which code
  was used and where to change it. Hidden, the suggestions fill the screen and a round **Keypad** button (56 dp, the dial glyph, spoken as "Show the keypad") floats bottom-end above the bar. No row scrolls sideways,
  and only the suggestions scroll, never the keys. Bottom bar: the same as Zyke Message's (see below).

![phone-keypad-clipboard](design/suite/phone-keypad-clipboard.png)

![phone-keypad-hidden](design/suite/phone-keypad-hidden.png)
- **Home** (`phone-home.png`), the people hub. Large collapsing "Phone" title with the count of people to call back; a **persistent pill search field** under it (pinned while the page scrolls) that searches
  **contacts, call history and a typed number**; typing replaces the page below the field with trays of results (Contacts, Recent calls, Number), so there is no Search tab. Without a query: **Call back** (a tray: people
  whose newest call in the log is a missed one in the last three days, in the danger tone with the glyph and the word, "3 missed" when they rang more than once; one tap on the row or the call glyph rings back, the cross puts
  the card away for this visit; a later call from either side settles it by itself: `CallBacks`), **Favourites** (the starred people as a tile grid of big pebbles: one tap calls, long press has the actions),
  **Often called** (a tray, with the favourites left out). Without the call-log permission a quiet tray explains and sends to History, which asks. Nothing starred and nothing called is `SuiteEmptyState(People)`.
- **Dialer** (the keypad above): the landing tab when the app is opened for a `tel:` number or a bare dial request (`PhoneDialActivity`), otherwise Home.
- **History** (`phone-history.png`): large title with "N calls, M missed"; a **sticky chip row** (All, Missed with its count, Outgoing, Incoming; it scrolls sideways at 320 dp instead of squeezing; a Recorded chip is reserved for the
  recordings feature and is not drawn until its port exists); one tray per day (Today, Yesterday), entering once; rows of avatar, name (missed in danger with the missed glyph and the word), direction glyph, kind, time,
  duration, a count chip for a run of calls, a call glyph at the end. **A tap opens the row in place** (`SuiteExpand`) to Call, WhatsApp, Message, Save (a number that is nobody's), Info (the number's history sheet) and
  Delete (with Undo); long press keeps the menu. **Swipe right to call, left to message** (a tick at the line, the action's name behind the row; the row always springs back; the same actions are in the open row, which is what a
  screen reader uses). The title bar has Search (an inline field), Clear history and More. Empty, per-filter empty, loading and permission states are full pages.
- Bottom bar: **Home, Dialer, History** (a count badge on History while there are new missed calls; the badge pops when the count goes up).

### Why Home, Dialer, History (the decision)

The old bar had four places and two of them did the same job: Favourites and Search were both "find someone and ring them", and Search was an empty page until you typed. Google's Phone has the same split (Favourites, Recents,
Contacts, Keypad) and a search that hides in the title. The three places here each have one job and one answer to "where do I go?":

- **Home answers "who do I want to reach?"** with no typing: the people who rang and were not answered (the most urgent thing a phone knows), the people who matter (favourites) and the people you actually call (frequent). The
  search field sits at the top of the same page, so finding someone is a tap and a word, and a typed number is a result like any other. A separate Search tab cost a tap and an empty screen for what is now the same screen.
- **Dialer answers "I have a number in my head."** It stays a tab of its own, the one place where the keypad is the page, and it is the landing tab for anything that arrives with a number (a `tel:` link, a bare dial).
- **History answers "what happened?"** with filters, search and per-call actions in place.

Zyke-only context rows (for example "Bill due: tap to call your bank") are not on Home: they need the Messages data and a permission-free way to read a payee's number, which the Phone app does not have, so they are left for a later cross-app link.
Birthdays and events are not on Home either: the Contacts port gives no dates and the Calendar port is another app's.

- **Call screen, overhauled** (the paragraph below is the original; this is what changed): the avatar has a **bounded ring** (three pulses when a call starts ringing or dialling, then still; `rememberBoundedPulse` in the motion package, instant under reduce-motion); the state line reads **Calling... / Incoming call / 03:12** with tabular digits (a changed digit rises into place); under the name sit organisation and number label, place and **Last spoke 2 days ago** (from the call log) and a **Related message** chip to the latest text from this number in Zyke Message (no new permission). Incoming has a **slide to answer** pill (see the call-experience paragraph below) and a round Decline. Ongoing has a **3 by 3 grid**: Mute, Keypad, Sound; Hold, Add call, **Record** (red when on, with a dot, a live timer and a polite announcement); Merge or Manage or Contacts, Swap, Message; a toggle morphs its fill. The ended state shows how long the call lasted, a saved recording, **Call back, Message, Save contact** (for a number that is nobody's) and Always record this number. Panels rise with a slide and phases crossfade. Recording is explained once, in two sentences, before anything is recorded. Mocks: `phone-incall-*.png` (regenerated by `mocks_incall.py`).
- **Call screen** (phase 2, opt-in default phone app; `phone-incall-incoming.png`, `phone-incall-ongoing.png`, `phone-incall-audio.png`, `phone-incall-keypad.png`, `phone-incall-waiting.png`, generated by `mocks_incall.py`): no bottom bar, the whole screen is the call. One lead: a large **pebble avatar** (144 dp, 96 dp on a short phone), the name in `display`, the number under it in `body`, and the state in `number` in the accent ink (the running timer once answered; a plain "Emergency call" label above the avatar for the common emergency numbers, informational only). **Incoming:** Silence and Message as 64 dp wash pebbles, then the two **80 dp pebbles**, Decline (the error tone) and Answer (the accent; a tap or an upward swipe), and a quiet hint. **Ongoing and dialling:** a `SuiteTray` with the 3 by 2 control grid (a control that is on is the accent pebble, one the call cannot use is dimmed in place so nothing shifts), the held call as a tray row with Swap, and the wide End call pill (the error tone, 64 dp). **Panels** (keypad, sound output, quick replies, conference) rise from the bottom as paper trays over a scrim, with a Close; they scroll at large text. **Call waiting** is a tray at the top with Answer and Decline. A made-up call (Test the call screen) carries a "Demo call: nothing is dialled" badge. The screen scrolls below its fold at 320 dp and at large text, announces state changes through a polite live region (the timer is spoken as words and not announced every second), and every control carries a description that names the call it acts on. Colours are the suite's tokens, with Material's error pair for Decline and End call (a literal colour is never written).

- **Call experience pass** (feedback: Google Phone parity while dialling and calling, iPhone slide to answer, haptics, proximity, shorter recording copy). *Order:* name (`display`), number, state or timer, then the avatar; 144 dp on a tall phone, 96 dp, 72 dp on a short one, where the context lines also go so End always shows. *Controls:* two rows (Mute, Keypad, Sound; Add call, Hold, Record), a third only for a second call or a conference, and a **176 by 72 dp round-ended red End** centred at the bottom (thumb zone). *Incoming:* Silence and Message above, then a **72 dp round red Decline** at the left and the **slide to answer** pill filling the rest (56 dp thumb, 8 dp inset, 72 dp track, label in `label` weight beside the thumb; a highlight sweeps the label twice, then rests; 75 percent answers). *Dialling:* "Calling..." at once with the controls shown but dimmed. *In use:* a compact banner with Decline (red) and Answer (green), never full screen. *Return to call:* a green bar under the status bar in Zyke Phone with the running time. Haptics: detents at 25, 50 and 75 percent of the slide, firm on answer, decline and End, light on every toggle and key. Mocks: `phone-incall-incoming`, `-dialing`, `-ongoing`, `-headsup`, `phone-return-to-call` (and the others regenerated), all from `mocks_incall.py`.

![phone-incall-dialing](design/suite/phone-incall-dialing.png)

![phone-incall-headsup](design/suite/phone-incall-headsup.png)

![phone-return-to-call](design/suite/phone-return-to-call.png)

![phone-incall-incoming](design/suite/phone-incall-incoming.png)

![phone-incall-ongoing](design/suite/phone-incall-ongoing.png)

![phone-incall-audio](design/suite/phone-incall-audio.png)

![phone-incall-keypad](design/suite/phone-incall-keypad.png)

![phone-incall-waiting](design/suite/phone-incall-waiting.png)

### Contacts

- **List** (`contacts-list.png`): large title with "N people"; the menu (Find duplicates, Settings) at the end; a pill **search** field that lives in the list; the **account switcher** (a chip row: All accounts, Google, On this phone,
  SIM, Other); a **Favourites** strip (pebbles with first names); then A to Z, each letter a small wash pebble badge that sticks, its people as a stack of rows that reads as one tray but stays lazy; the alphabet rail at the end;
  the **New contact** button (`SuiteFab`, a pill that shrinks to its glyph on scroll) above the bar, never over a row (the list ends clear of it). Bar: Contacts, Favourites, Groups. A large address book stays smooth: the sections are computed off the main thread
  (`produceState` + `Dispatchers.Default`), rows have stable keys (the contact id; `f`/`c` prefixes in search so a favourite in both groups cannot clash) and nothing is composed that is not on screen.
  There is no "Your card" tray: Zyke has no port for the device owner's profile, so it is not drawn.
- **Search** (`contacts-search.png`): typing replaces the A to Z in the same list (the cursor stays); the bar and the button step aside and the list uses the full height above the keyboard; results are grouped, Favourites first, then
  Contacts, each a stack of rows; nothing found is `SuiteEmptyState(Search)`.
- **Favourites** (`contacts-favourites.png`): large title and count; tiles (big pebble, name, number) two to a row, three on a wide screen, equal height; empty is `SuiteEmptyState`.
- **Groups**: a stack of rows (a wash pebble with the label glyph, name, "N contacts", chevron); opening one gives it the title (with Back) and lists its members A to Z.
- **Editor** (`contacts-editor.png`): a full page with the large title and Back; a pebble photo tray (Add or Change photo); a tray per section (Name, Phone, Email, More with the birthday and notes, and for a new contact "Save to"
  as account chips); each field is a tray row with its label above (`EditorField`), a number or address has its kind as single-choice chips and a Remove; **Save and Cancel are one equal pair pinned above the keyboard**.
  Leaving with unsaved changes asks first. Removing a photo is not offered: the contacts port has no way to clear one.
- **Duplicates** (`contacts-duplicates.png`): per group a merge card: the reason as the tray title, **Before** (the cards as they are), **After** (one contact, every number and email kept) and the bold pair Join and Keep separate.
- **Settings**: trays of chips (sort by, show names as, where new contacts are saved), the sync note with the way to add a Google account, and Import and Export as an equal pair.
- **Permission gate**: `SuiteEmptyState(People)`, a tray of what the app reads and writes, one bold button and the privacy line; centred when it fits, scrolls when it does not.
- **Detail** (`contacts-detail.png`, `contacts-detail-scrolled.png`; the overhaul): the **hero scrolls with the page** (a wash block under the status bar with a 112 dp pebble photo or initials, the name in `headline`, the organisation) and
  moves with parallax (the photo goes at 0.45 of the scroll speed, shrinks by a third and fades; the text trails it) under a **pinned 56 dp bar** (Back, the name fading in, a star that pops when toggled, Edit, More with Share and
  Delete) that is clear over the hero and turns into the hero's wash with a hairline once it is gone. The hero's range grows with the text size, so a large font never clips the name. Then **five equal pebble quick actions** with
  words under them (Call in the accent, Message, WhatsApp, Email, Share; one that cannot work, like Email with no address, stays in place dimmed and says why; 56 dp pebbles, 48 dp at 320 dp; each press dips and ticks). Then trays on
  **one icon column**: 20 dp gutters, a 24 dp icon column, words from 64 dp, rows 64 dp (56 without a caption), ledger lines inset to the words, the icon shown on the first row of a same-kind list only. **Phone**: each number once
  (`ContactPresentation.distinctPhones`), the kind and "Default", tap to call, **long press to copy** (with a confirmation snackbar), and two glyph buttons at the end, SMS (square bubble with dots) and WhatsApp (round bubble with a
  handset), never the same glyph. **Email**, **Address** (tap or the directions glyph opens the map, long press copies), **Dates** (the date, "Birthday, turns 34", and a pill "in 12 days" within a month), **About** (websites open in
  the browser, notes), **Messages** (the last three texts with this person's numbers from Zyke Message's own inbox through `MessagePreviewSource`, an unread dot, "Open conversation"; a Zyke-only extra that needs no new permission),
  **Reminders and events** (upcoming events of the phone's calendar that name the person, `ContactEvents.related`; a tap opens the event), **Recent calls** (call log, missed in danger, a call-back glyph) and **Saved in** (account chips,
  "Linked from 2 accounts", the sync note and the way to add a Google account). Delete is a quiet danger text at the end and asks first; Undo follows. The trays enter once, staggered (`suiteEnter`). Not built: relationships (the
  contacts reader does not read them), a video-call action and a per-contact ringtone (no suitable system intent).
- **List additions**: the alphabet rail shows a **floating letter bubble beside the finger** and ticks per letter; search matches are **highlighted** in the name and the number; rows **swipe** (right calls, left messages; the row
  springs back, a tick fires and the action opens the dialer or the composer); the search pill, chips, favourites strip and the first rows enter once, staggered. The editor and Duplicates enter the same way.

### Calendar

- **Month** (`calendar-month.png`): a two-line title (the month large, the year in accent under it) with Today (a pebble with today's date), Search and Calendars at the end; weekday capitals; a **horizontal pager of month grids** (spring, parallax on the day panel) taking all the height above the panel; each day cell is the date and **tinted chips** (a wash of the event's colour with a tick, up to as many as fit, then "+N more"; compact density shrinks them); a long press on a day makes an event. The **day panel** (a rounded-top tray) snaps to peek, half or full by its handle and lists the selected day (time, colour tick, title, calendar), bills, renewals and trips from Zyke Message; empty is one calm line.
- **Week** (`calendar-week.png`): title with the range and the week number; weekday letters with date pebbles (today accent); an all-day row that opens; the hour grid with event blocks (wash of the event colour, left tick, as much text as the height allows), the now line, pinch to zoom the hours, **long press and drag on empty time for a ghost block in 15 minute steps** (shown in the mock), long press to move, bottom edge to stretch; FAB.
- **Day** (`calendar-day.png`): title "Tue 1 Dec"; all-day chips; the hour grid with wide event blocks (title, calendar); the now line; FAB.
- **Agenda** (`calendar-agenda.png`): each day a date pebble badge (today in accent) beside a tray of that day's events; FAB.

## 10. Rolling the language through the rest (stage 2: one agent per app)

Keep the shared components' API as in section 8. Per screen: wrap nothing (the activity already applies `SuiteTheme`), use `SuiteTopBar` or a `SuiteGlyphButton` row instead of the old header, `SuiteTray` instead of `FintechCard`,
`SuiteAvatar` instead of the private avatars (`PhoneAvatar`, `ContactAvatar`), `SuiteChip` instead of the filter chips, `SuiteActionButton` / `SuiteActionPair` instead of `AppButton` for the one or two lead actions,
`SuiteEmptyState` instead of `EmptyState`, and `AppBottomBar` (Zyke Message's own bar) for the places. Pages pushed with `AppPage` keep their transition, back handling and sheet host (they already take the app's accent and paper through the Material
override); give them a `SuiteTray` body and the pair of actions. Checklist before a push: the screen fills the height at 320 x 640 and 411 x 890; light, dark, black; text at 1.3 and 2.0; every control has a description; no literal colour;
Motion only through the funnel; detekt-clean (lines at most 140, no unused parameters); `SourceSizeTest` baseline stays empty; a policy test pins what the screen must keep.

| App | Screens left (after the reference ones) |
|---|---|
| Phone | Done (overhaul): Home (search, Call back, Favourites, Often called), Dialer (centred ticking number, T9 highlight, spring panel), History (sticky chips, expanding and swiping rows, Undo), the call-log gate, history and actions sheets, explanation sheets, empty states. Left: the country picker (shared `CountryPickerSheet`), speed dial on a held digit, the Recorded chip |
| Contacts | done (stage 2): list, search, Favourites, Groups, editor, duplicates, settings, permission gate, detail polish; mocks in `mocks_contacts.py` |
| Calendar | Done in stage 2: Week, Day (long press makes an event), Agenda (date pebbles, tray per day), month (draggable day panel), event detail, event editor, search, settings, sheets, FAB collapse. Left: the permission gate (still `OnboardingHero`) |

## 11. What is not verified

Nothing here has been run on a device: CI compiles and unit-tests it and the mocks are renders of the intended design, not screenshots. Open points: the pebble's feel at 1.0 versus 1.3 font; the contact photo clip (the cause of
the previous clipping could not be reproduced without a device: the new header places the avatar inside the layout); whether the 52 dp keys at 320 x 640 feel cramped with the bar; haptic strengths; true black edges on an OLED.

### Call screen: safe test plan (nothing about it has been run on a phone)

Use a second phone to call, and keep the phone's own phone app (Google Phone) installed. Zyke Phone is never the default until the person says so; switching back is Android settings, Apps, Default apps, Phone app.

1. **Before choosing the role:** Zyke Phone, More, Default phone app, "Test the call screen": the made-up incoming call opens, Answer, Mute, Keypad, the sound chooser, Add call (a made-up waiting caller), Swap, Merge, End call all work and the screen closes by itself. Check light, dark, true black, 320 dp width and the largest font.
2. **Make Zyke Phone the default** on a spare phone or at a quiet time. Read the status back on the page. Call the phone from the second phone: it rings, the notification appears, Answer works from the screen and from the notification, then End. Repeat with the screen off and locked (the call must come over the lock screen), with the phone in use (a heads-up notification), and with notifications for Zyke Phone switched off (the page must warn).
3. **During a call:** speaker, a Bluetooth headset, a wired headset (the output list matches the phone), hold and resume, mute (the other phone must hear nothing), keypad tones on a number that answers with tones (a bank's phone menu), the proximity sensor (the screen must go dark at the ear and come back), the timer after 10 minutes, a call while another app is full screen.
4. **Two calls:** call waiting (Answer holds the first), Swap, Merge on a carrier that offers it, Split, and hang up each in turn.
5. **Emergency:** never test by dialling a real emergency number. Check instead that the keypad passes digits unchanged (`EmergencyPassThroughTest`) and that Google Phone is one tap away. If the phone offers a test number, use that. If anything about calling feels wrong, switch back to the other phone app first and ask questions afterwards.
6. **Decline with a message** goes through the phone's own mechanism and needs the phone's messaging app to accept it: check the text arrives on the second phone.
7. **Dual SIM:** place a call from Zyke Phone with the phone set to "ask every time" for calls: the SIM choice must appear on the call screen.
8. **Revert:** Android settings, Apps, Default apps, Phone app, choose the other app; confirm calls ring in it and that Zyke Phone's page says it is not the default.

