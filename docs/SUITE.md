# Zyke suite: Message, Phone, Contacts, Calendar

Three apps, four launcher icons, one privacy promise. This page is the design of the suite and the contract between the people who
build its parts. It builds on [ARCHITECTURE_STANDARD.md](ARCHITECTURE_STANDARD.md) (layers, MVI, ports with `NoXxx` null
objects), [DESIGN.md](DESIGN.md) (how everything looks and moves), [PRIVACY.md](PRIVACY.md) and [SECURITY.md](SECURITY.md).
Nothing here overrules them.

> **Look and feel.** The three newer apps have their own visual identity, defined in [SUITE_DESIGN.md](SUITE_DESIGN.md) (per-app accent, pebble avatars, trays, Zyke Message's own bottom bar, large
> collapsing titles, soft keypad keys) with the shared components in `presentation/suite`. Where this page and SUITE_DESIGN.md disagree about how a screen looks, SUITE_DESIGN.md wins.

> **Four apps.** The suite ships as four apps built from the one `:app` module as Gradle product flavors and signed with one key:
> **Zyke Message** (`com.zyke.message`, the original id, so an installed copy updates in place), **Zyke Phone** (`com.zyke.phone`),
> **Zyke Contacts** (`com.zyke.contacts`) and **Zyke Calendar** (`com.zyke.calendar`). One package per app because a launcher puts a
> notification dot on every icon of the package that posted it: a missed call must mark Phone only, not Contacts. `SuitePackages` (`:domain`) says which app holds which. The main
> manifest declares everything; `src/<flavor>/AndroidManifest.xml` removes the components and permissions an app does not hold
> (`FlavorPolicyTest` checks that each component has exactly one owner). Each app works alone; one opens another only through its
> **link door** (section 5). CI tasks carry the flavor: `:app:testMessagesDebugUnitTest`, `:app:assembleDebug` builds all four.
> Not shared yet (phase 2): settings such as theme and Demo mode are per app, and the "Zyke suite" page in Messages shows and
> recolours only Messages' own icon (each app manages its own).

> **Status.** The foundation is in: the domain ports and models, the link type, the launcher aliases (all disabled), the
> placeholder activities, the navigator, the icon controller and the Settings page "Zyke suite". **No phone, contacts or
> calendar feature exists yet and no new permission is in the manifest.** Each feature adds its own permissions, code, tests and
> documentation together (section 10).

## 1. What the person gets

| App | Launcher label | What it is | Status |
|---|---|---|---|
| Messages | Zyke Message | Texts, bills, spending, the money screens (the app as it is today) | ready |
| Phone | Zyke Phone | Dial pad with a WhatsApp option, recents, favourites, call a number | ready |
| Contacts | Zyke Contacts | The phone's contacts, including those of the person's Google account; edit, groups, favourites, merge | ready (section 14) |
| Calendar | Zyke Calendar | The phone's calendars, including Google calendars; day, week, month; add and change events | planned |

They are installed together and talk to each other through one small vocabulary (section 5): a number in Messages offers Call,
WhatsApp and Save contact; a contact offers Call, Message, WhatsApp and Add event; a calendar event or birthday opens the contact;
a bill that falls due offers Add to calendar. Each app is an icon of its own with its own name in Recents; the person can hide any
icon (except Messages) in Settings, Zyke suite.

Rules that hold for every app:

- Everything stays on the phone. No account of ours, no server, no analytics, no network code in Phone, Contacts or Calendar.
- Each app asks for its permissions the first time **that app** is opened, after an explanation screen, never at first launch of
  Zyke Message, and never in a batch.
- Nothing starts by itself: a call, an edit, a delete or an intent leaves the app only because the person tapped.
- Every screen is built from the design system (tokens, `FintechCard`, the motion funnel, haptics, 320 dp, large font, true black).

## 2. Platform constraints, stated honestly

- **Google data comes from the system, not from Google.** We never talk to a Google API. The phone's contacts and calendar
  providers already hold what the person's Google account synced. We read and write the providers; Google's own sync adapter
  moves the changes to and from the cloud, on its schedule. A change may take minutes to reach other devices, and if the
  account's sync is off in Android settings it will not leave the phone. We cannot show "synced" with certainty; we show the
  account a contact or event lives in and let the person open the system account page.
- **No Google account on the phone, no Google data.** The apps then show device-only and SIM contacts and any local or
  other-account calendars, and offer "Add a Google account" which opens Android's own add-account screen
  (`Settings.ACTION_SYNC_SETTINGS`, the account list with its "Add account" button, falling back to `ACTION_SETTINGS`).
- **Writes need a writable target.** New contacts go to an account the person chose (default: first Google account, else the
  device); new events go to a calendar with write access. Read-only calendars (holidays, subscribed) are shown but never offered.
- **Calling.** `TelecomManager.placeCall` needs `CALL_PHONE`; without it we open the dial pad with the number filled in
  (`ACTION_DIAL`, no permission). A phone without telephony (a tablet, a Wear device) gets no Call button, only Message and
  WhatsApp. Dual-SIM choice is the system's.
- **Call log** is `CallLog.Calls` with `READ_CALL_LOG` / `WRITE_CALL_LOG`. Google Play restricts these (and the SMS ones the app
  already uses) to apps that are the default handler; like the existing SMS permissions, this suite targets builds that are
  installed directly. Not verified against any store policy; see section 11.
- **Default dialer is not phase 1** (section 4).
- **Launcher icons** are `<activity-alias>` components switched with `PackageManager.setComponentEnabledSetting` (section 7).
  Launchers refresh at their own pace and some drop or move an icon when it is toggled; we cannot control that.
- **Wear OS** does not get the suite apps.
- Demo mode shows none of the real data: the null repositories return empty lists, and the pages say so.

## 3. Google integration without Google keys

No OAuth, no API key, no Play services, no network permission, no `INTERNET` use by these apps.

| | Contacts | Calendar |
|---|---|---|
| Source of truth | `ContactsContract` (Contacts, RawContacts, Data, Groups, Settings) | `CalendarContract` (Calendars, Events, Instances, Reminders, Attendees) |
| Read | `READ_CONTACTS` | `READ_CALENDAR` |
| Write | `WRITE_CONTACTS` (insert a RawContact in the chosen account, update the Data rows, delete, join via `AggregationExceptions`) | `WRITE_CALENDAR` (insert into a writable calendar, with `CALLER_IS_SYNCADAPTER` **not** set so the sync adapter sees the change as the user's) |
| Accounts | the `ACCOUNT_NAME` / `ACCOUNT_TYPE` columns of RawContacts and Groups; no `GET_ACCOUNTS` permission | the same columns of Calendars |
| Account kinds | `com.google` = Google, a type containing `sim` = SIM, none = on this phone | `com.google` = Google; others by name |
| Default for new items | `SuiteAccountPreferences.contactAccount()` (set in the app's own Settings) | `SuiteAccountPreferences.calendarId()`, via `EventDrafts.defaultCalendar` |
| Add a Google account | `SuiteNavigator.openAccountSettings()` | same |
| Live updates | a `ContentObserver` behind `observeContacts()` | a `ContentObserver` behind `observeEvents()` |

Photos come through the `ContactPhotoSource` port as bytes (like the image ports); the page decodes them.
Recurring events are read from `Instances` (already expanded); editing a series is limited to "this and all events" in phase 1.
Time zones: an all-day event is stored in UTC midnights, so `DeviceEvent.startDate` keeps its own date in every zone.

## 4. Phone

**Phase 1 (this plan): a dialer that is not the default dialer.**

- Dial pad (the WhatsApp dialer's pad and number rules, section 8), recents and per-number history from the call log, favourites
  from starred contacts, search over contacts and recents.
- Placing a call: `CallPlacer.place(number)`: `TelecomManager.placeCall` when `CALL_PHONE` is granted, `ACTION_DIAL` otherwise
  (`CallPlacerRules.capability`). The call itself, and the in-call screen, belong to the phone's default dialer.
- Each recents row offers Call, Message, WhatsApp, Add or Open contact, Delete (`WRITE_CALL_LOG`), Block number is **not** offered.
- Missed-call badge: `CallLogEntry.newMissed`, cleared by `markSeen()`.

**Phase 2: becoming the default phone app (`ROLE_DIALER`), opt-in. Built (see "Phone, phase 2 as built" below).** What the original scope asked for, and what is and is not in it:

- *Built.* An `InCallService` with its own in-call screen (answer, decline, decline with a message, silence, hang up, hold, mute, keypad tones, speaker and the sound-output chooser, add call, merge, swap, split from a conference, call waiting, the SIM choice for a phone that asks), the incoming call as a full-screen notification over the lock screen, the ongoing call as a call-style notification with Hang up, `ACTION_DIAL` handlers (already there) and the `ROLE_DIALER` request behind an explanation page.
- *Not built, on purpose.* Call screening (`CallScreeningService`), visual voicemail, `MANAGE_OWN_CALLS` and self-managed calls, video calls, RTT, Wi-Fi calling screens, a `ConnectionService`, a call-log writer for outcomes (the phone's telecom service writes the log itself).
- *Risks.* A bug can stop a person answering a call or placing an emergency call; that is a safety risk, not an annoyance. Every OEM routes audio, proximity and Bluetooth slightly differently; hardware tests across many phones are needed and have **not** been done. Play's policy is strict for default handlers. The role replaces the person's current phone app, which is a bigger step than the SMS role.
- *What keeps it safe.* It is opt-in on a page of its own, never requested by itself; one tap in Android's settings switches back; emergency calls are never gated; every callback of the call service is wrapped so a bug cannot crash it; with the role not held, none of it runs.

### Phone, as built (phase 1)

- **Screens** (`presentation/phone`): a bottom bar Home, Dialer, History (missed-call badge on History; see docs/SUITE_DESIGN.md for why). *Home*: a search field (contacts, calls, a typed number), Call back cards for missed calls, Favourites, Often called. *Dialer*, like a phone's own dialer: light **suggestion rows** on top (Suggested: favourites and often-called numbers; Recents: recent calls; tap calls, long press has the actions, the end glyph opens the
  contact), a compact **keypad panel** at the bottom (drag handle to hide it, the number row with backspace and, only when the clipboard holds text, Paste; pill keys, long press on 0 types a plus; a small **WhatsApp** and a
  big **Call**). While typing the list is Matching (T9 on names via `PhoneT9`, number matches via `ContactsReader.search`, recent calls with the digits, the digits in bold) under two action rows, Add to contacts and
  Send message. A call dials exactly what was typed (no country chip); WhatsApp adds the default country code (Zyke Message's setting, else SIM, network, locale) with `DialNumber`.
  *History*: filter chips (All, Missed, Outgoing, Incoming), rows that open in place to their actions and swipe to call or message; the call log grouped by day and by consecutive same-number same-outcome calls ("Asha (3)"), missed calls in the error tone **and** with their own icon and word, duration,
  the number's kind label, contact name and picture through `AppContacts`; tap calls, long press opens the actions (Call, WhatsApp, Message, Open contact or Add to contacts, History, Copy,
  Remove), Info opens the history sheet (all calls, actions, Delete with Undo); search; Clear with a confirmation. Home's Favourites are starred contacts, then the numbers called
  most (`FrequentNumbers`); its Call back cards come from `CallBacks`: a number's card shows while its newest call is a missed one (a later call either way settles it) from the last 3 days; the cross puts it away for good ("Dismissed", with Undo) and it returns **only if that number misses again later**. The dismissals are `DismissedCallBacks` (number key to the time of the newest dismissed miss, spellings of one number are one key, 60 days and 200 entries at most) kept by `CallBackDismissalStore` in the private file `zyke_phone_dismissed` (never backed up, wiped by Delete all my data). The History badge is not affected.
- **Calling**: `CallPlacerAdapter`: `TelecomManager.placeCall` with `CALL_PHONE`, else `ACTION_DIAL`. The first tap on Call without the permission shows an explanation sheet ("Allow" or "Not now");
  "Not now" is remembered (names only, never the answer) and the dial pad opens from then on. A phone without telephony gets no Call button.
- **Permissions** just in time: `READ_CALL_LOG` on the History tab (explanation card with Continue, Not now, or Open settings when refused for good), `CALL_PHONE` at the first Call, `WRITE_CALL_LOG`
  only at the first delete or clear. The badge clears without a write permission: the app records when History was last opened.
- **Door for other apps**: `PhoneDialActivity` (exported; only `ACTION_DIAL`, with or without `tel:`) validates the number with `SuiteLinks.dial` and opens `PhoneActivity` with it filled in. It never
  calls. Because Zyke Phone now answers `ACTION_DIAL`, the dial-pad fallback excludes its own component so a call can never loop back into it.
- **Links**: Phone sends `Message` (Zyke Message compose), `NewContact`, `Contact` and `WhatsApp`; receives `Dial`. Zyke Message's message details offer Call and WhatsApp on a sender that is a number
  (`SenderActionsRow`). Not wired (gaps): Save contact and the conversation header of Zyke Message; opening "the thread for a number" from Recents (the Message link opens compose to the number).
- **SIMs and blocking**: `READ_PHONE_STATE` lists the SIMs that can call (names only): two SIMs give the keypad a Call button each, and Settings, SIM for calls picks the one other calls use (`CallSims`). Block number (menus, history, contact page) adds the number to Android's own blocked list through `NumberBlockerAdapter` (`BlockedNumberContract`; only the default phone or SMS app may, else the phone's Blocked numbers page opens).
- **Not done / honest limits**: no swipe-to-call (long press and the "i" button cover it);
  `SuiteLauncher`'s WhatsApp link opens the first installed app, while the dial pad's own WhatsApp button asks and remembers when both are installed.
- **Phase 2 (default dialer)** is built as an opt-in: see the next section. The rest of phase 1 is unchanged and still works without it: with the role not held, `PhonePolicyTest` and `InCallPolicyTest` keep the call service unbound and the call screen unreachable.
  and `MANAGE_OWN_CALLS`, visual voicemail, an emergency-call review and a device matrix. Until then `PhonePolicyTest` keeps all of it out of the code.

### Phone, phase 2 as built (default phone app, opt-in)

**What the person sees.** Zyke Phone, "More" in the title bar of Home or History, or Settings, Zyke suite, Default phone app: the status, what changes, what may be given up (call screening, Call Assist and Hold for me, visual voicemail, spam protection, call recording, the Wi-Fi calling screens that belong to Google Phone), an equal pair "Make Zyke Phone my default" and "Not now", how to switch back (Android settings, Apps, Default apps, Phone app), a line that emergency calls always work, and "Test the call screen" (a made-up incoming call, labelled "Demo call: nothing is dialled", no telecom). The role dialog is shown only after the tap; the status is read again when the page comes back (`LifecycleEventEffect(ON_RESUME)`), never assumed; nothing nags and nothing is requested at start-up.

**Pieces** (one rule each, all in the architecture standard's layers):

| Layer | What |
|---|---|
| `:domain` `phone/incall` | `CallInfo` (state Dialing, Ringing, Active, Holding, Disconnecting, Disconnected(reason); direction; times; conference links; the can-flags the phone reports; the SIM choice), `CallAudioRoute` and `CallAudioState`, `InCallSnapshot`; the pure rules `InCallRules` (which call leads: a talking or dialling call, then a ringing one, then a held one; call waiting; conference as one call; which controls each state offers), `CallText` and `CallTimer` (names, status line, "Call ended 03:12", spoken sentences, reasons), `QuickReplies`, `Dtmf`, `AudioRoutes`, `EmergencyNumbers` (a label, never a gate), `InCallLinger` (an ended call stays on screen for 2.5 s), `InCallLaunchRules` (when the screen opens, which notifications exist), the ports `CallController` and `InCallRepository` with `NoCallController`/`NoInCallRepository`, the `AppInCall` holder, `DialerRole`, and `DemoInCall` (the made-up call) |
| `data/phone/incall` | `TelecomCallBridge` (the process-wide link: keeps the `android.telecom.Call` objects, maps them with `TelecomCallMapper`, carries out commands), `CallGuard` (every entry and command in try/catch, counts-only diagnostics), `DialerRoleAdapter` (reads `ROLE_DIALER`; before Android 10 the default-dialer package) |
| `notifications` | `ZykeInCallService` (the `InCallService`), `InCallNotifier` (the incoming call: a high-importance notification with a full-screen intent, Answer and Decline; the ongoing call: Hang up and a chronometer; the call style on Android 12 and later, with a plain fallback when Android refuses it), `InCallActionReceiver` (Decline and Hang up) |
| `presentation/phone/incall` | `InCallContract`/`InCallViewModel` (MVI), the stateless `InCallScreen` and its parts and panels, `InCallActivity`, `DefaultPhoneContract`/`DefaultPhoneViewModel`/`DefaultPhonePage`/`DefaultPhoneRequest` |

**Manifest.** `ZykeInCallService` (exported, `BIND_INCALL_SERVICE`, `android.telecom.IN_CALL_SERVICE_UI = true`, action `android.telecom.InCallService`), `InCallActivity` (not exported, no filter, `showWhenLocked`, `turnScreenOn`, its own task affinity, shown in Recents), `InCallActionReceiver` (not exported), and three normal permissions: `USE_FULL_SCREEN_INTENT`, `WAKE_LOCK` (the proximity screen-off only) and `VIBRATE` (the call cues). Role eligibility also needs an `ACTION_DIAL` handler with and without a `tel:` number: `PhoneDialActivity` has both. `MANAGE_OWN_CALLS`, `ANSWER_PHONE_CALLS` and `BLUETOOTH_CONNECT` are not declared (`READ_PHONE_STATE` is the Phone app's, for the SIM list) (`InCallPolicyTest`; `RECORD_AUDIO` belongs to recording only). The respond-via-message service stays as it was for other dialers; Zyke's own decline-with-message goes through `Call.reject(true, text)`.

**Screens** (mocks `phone-incall-*.png`, section 9 of SUITE_DESIGN.md). *Incoming:* a large pebble avatar, the name or the number or "Unknown", Silence and Message above, big Decline and Answer pebbles (tap, or swipe up on Answer), a quick-replies panel. *Ongoing and dialling:* the name, the number, the timer, a 3 by 2 grid (Mute, Keypad, sound output, Hold, Add call, Merge or Manage or Contacts), the held call with Swap, a wide End call. *Call waiting:* a tray above with Answer (the first call is put on hold by the phone) and Decline. *Ended:* "Call ended 03:12", then the screen closes. *Panels:* keypad (tones go to the call; typed digits are not kept after it closes), sound output (phone, speaker, Bluetooth, wired), quick replies, conference members with Split. A call that leaves the screen is kept alive by its notification (Return to call, Hang up).

**What is unsupported or limited, honestly.** No video, RTT, Wi-Fi calling extras, screening, visual voicemail, caller ID lookups beyond the phone's own and the contacts, conference creation beyond what the carrier offers, `Hold for me` or any assistant. Bluetooth devices are shown as "Bluetooth" (the device name needs a permission that is not asked for). A phone that asks which SIM to use for a call shows the SIMs if Android lets the app list them, else says to end the call and use the phone's own dial pad. The notification for an incoming call needs Android's notification permission: with it off, an incoming call may not show over the lock screen (the page warns and links to the setting). Proximity screen-off is done by Zyke itself (see "Call experience" below).

**Not verified (nothing here has run on a phone).** The role flow on each Android version; the incoming call over the lock screen across phone makers, and the Android 14 full-screen-intent allowance; audio routing with Bluetooth and wired headsets; hold, merge and swap on real carriers; DTMF tones; proximity screen-off; Doze and battery behaviour; the call-style notification on Android 14; the SIM choice on dual-SIM phones; and above all that an emergency call, a missed call and an incoming call during another call behave as on the phone's own app. Test plan: SUITE_DESIGN.md section 11.

### Call experience (dialling, slide to answer, haptics, proximity, short copy)

Feedback: "not the same UX as Google Phone while calling and dialling; I need swipe to answer like iPhone; need haptics; the display must turn off at my ear; the recording message is too long".

- **Calling at once.** `CallPlacerAdapter` opens `InCallActivity` (extra `EXTRA_DIALING`) the moment Zyke Phone, as the default dialer, places a call, before the phone reports it. The screen shows a stand-in "Calling..." call (`PendingDial`) with the name or number and End; the real call replaces it as soon as the phone reports one, and the screen closes by itself after 6 s if none comes. Ending the stand-in only closes the screen. An answered call keeps "Call ended 03:12" for 4 s (Call back, Message), others about 2.5 s, then the task is removed and the app that placed the call is back in front.
- **Layout (Google order, then better).** Name, number, state or timer on top, avatar under them (smaller on a short phone; the context lines go on a screen shorter than 620 dp so End is never pushed out), then two rows: Mute, Keypad, Sound; Add call, Hold, Record. A third row (Merge or Manage, Swap, Message) appears only with a second call or a conference. A big round-ended red End (176 by 72 dp) is centred at the bottom. The sound control opens the chooser (Phone, Speaker, Bluetooth, Wired) when more than two outputs exist.
- **Call screen layout** (`InCallParts.kt`, `InCallControls.kt`): with no photo of the caller, the accent washes down from the top and glows behind the caller (`callAmbience`). The picture sits on a soft accent disc with a fine ring (`RingedAvatar`); once connected the timer sits in a frosted capsule with an accent dot. Ringing: Message and Silence as two 56 dp frosted round buttons (`CallQuietButton`), then the two-way slide (`AnswerSlider.kt`, rules in `SlideRules.twoWay`/`outcome`): no track at rest, only the 68 dp accent button with chevrons either side, swaying left and right three times while the call rings, and "Slide right to answer, left to decline" under it. No track is ever drawn; dragging brings up only the end disc the button heads for (red hang-up left, accent phone right); three quarters of either half does it on release. TalkBack: one button (double tap answers) with Decline as its custom action. Silence becomes a dimmed "Silenced" once the ringer is quiet, whether by Zyke, a volume key or a watch (`InCallService.onSilenceRinger`) or the phone's silent mode (`InCallSnapshot.ringerSilenced`). Ongoing: six 72 dp frosted controls (no panel behind them), accent and a rounded square when on, then a 76 dp round red End call. A "Remind me" button is **not built** (it needs a reminder store).
- **In use versus locked.** The incoming notification is a call-style notification with a full-screen intent: Android shows it as a compact heads-up with Answer and Decline while the phone is in use, and opens the call screen over the lock screen when it is locked or the screen is off. The screen shows when locked and turns the screen on. A call answered on the lock screen stays behind it; only leaving the call screen for Message, Call back, Save contact, Add call or Contacts emits `Effect.Unlock`, which calls `requestDismissKeyguard`.
- **Return to call.** A green "Return to call 03:12" bar sits at the top of Zyke Phone while a call is live (`ReturnToCallBanner`); the ongoing call notification (call style, timer) reopens the call screen, and Android draws the green status-bar chip for it on versions that have one.
- **Haptics** (through the funnel, so the haptic setting and reduce-motion apply): a tick at each quarter, the middle and the answering point of the slide, a firm buzz on answer; a firm buzz on Decline and End; a light tick on every control toggle and every in-call keypad key. The other end picking up (a short double pulse), a call that ends, and a call that fails (busy, error, not allowed; a longer pulse) go through the phone's vibrator (`CallVibrator`, normal `VIBRATE` permission, off with haptics off or animations off). The ringing is never buzzed by Zyke: the phone's own ringer vibrates for it.
- **Proximity.** `ProximityRules.shouldTurnScreenOff(state, route, overlaysOpen)` is true only while a call is dialling or active, the sound is in the earpiece and no panel is open; ringing, held, speaker, Bluetooth, wired and an open keypad all let the screen stay on. `ProximityScreen` (data) holds a `PROXIMITY_SCREEN_OFF_WAKE_LOCK` after `isWakeLockLevelSupported`, with a 4 h safety limit, and releases it with `RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY` on every way out: call end, hold, route change, a panel opening, the service going down. The call service owns it, so it also works while the call screen is in the background. The call screen never sets keep-screen-on. `InCallPolicyTest` pins the lock level, the release flag and the exits.
- **Copy.** Recording: the explainer is two sentences ("Recording uses your microphone, so the other person is only heard on speaker. Laws vary: tell them you're recording."), buttons "Allow recording" and "Not now", the banner "Recording 00:12", the notification "Recording call / Using the microphone"; the law is said once. The Default phone app page, the ended and error lines were cut the same way. Policy pins were updated to the new words, not removed.
- **Unverified on a device**: the feel of the slide (threshold, spring, tick spacing), proximity behaviour per phone maker (some sensors ignore a lock taken by a non-system dialer, some need the release flag to avoid a flash), the heads-up versus full-screen rule on Android 14 and later (including the full-screen-intent allowance), the lock-screen dismissal prompt, the double pulse on motors of different quality, and the status-bar chip.
- **Test plan**: (1) dial from the keypad: the call screen is already up on "Calling..." with no keypad flash; end it and see the home app return in about 2 s. (2) Call yourself from another phone with the phone in use: compact banner with Answer and Decline; locked: full screen with the slide; drag slowly and feel three ticks, release at half and see it spring back, release past three quarters and feel the firm buzz. (3) On a call, hold the phone to your ear: the screen goes dark; take it away: it lights up without a flash; turn on speaker or Bluetooth, open the keypad, or hold the call: the screen stays on. (4) Press Home during a call: the green notification returns to it; open Zyke Phone: the Return to call bar. (5) Answer on the lock screen, tap Message: unlock prompt, then the thread. (6) Haptic setting off in Zyke or Android: no buzz at all. (7) TalkBack: the thumb reads "Answer the call from X" and answers on double tap.

### Voicemail, call states, and speech (as built)

- **Voicemail is the carrier's.** An app cannot answer a call, play a greeting or record the caller: entering the call's
  audio-processing state is a system API and the call-audio sources need `CAPTURE_AUDIO_OUTPUT`, which Android reserves for
  system components. So Zyke Phone's settings have a Voicemail tray: the voicemail number (the SIM's, or one typed in), "Send
  calls I miss to voicemail" (dials the standard `**004*<number>#` / `##004#` codes through the normal call path; the
  phone shows the carrier's reply), and Call voicemail. `VoicemailReceiver` takes Android's
  `ACTION_SHOW_VOICEMAIL_NOTIFICATION` (exported and unguarded like the missed-call one; only the count is read) and posts
  "New voicemail" with Call voicemail, which opens the dial pad with the number typed.
- **Call states.** On hold, call waiting and conference were already shown. Added: "They put you on hold" in place of the
  timer when the network sends `Connection.EVENT_CALL_REMOTELY_HELD` (not every carrier does), and a conference is titled
  "Conference call" with "N people" under it.
- **Speech in Zyke Message.** The reply box has "Type by voice" (the phone's speech-to-text screen, asked to work offline;
  Zyke Message needs no microphone permission). A message's details have "Read aloud" (the phone's text-to-speech).
  "Reply ideas" (On-device AI, off until switched on) offers up to three short replies over the reply box for an unanswered
  text from a person; `AiReplyGuard` drops any line with a link, a code word or a number the text does not have. A tap only
  fills the box.

### Transcribe a call (part of Zyke Phone as the default phone app)

**What it is.** A ringing call shows a third quiet button, **Transcribe**, next to Message and Silence, on Android 12 and later and never for an emergency number. A call going on, one you placed too, shows a **Transcribe** chip under the caller; a stopped transcript has **Start again**. The button shows even when the phone has no on-device recogniser ready: a tap then says what to install (Speech Services by Google, with the language downloaded for offline use) and leaves the call ringing. It is also on the incoming call's notification (when the call arrives as a banner because the phone is in use; it opens the call screen) and on the panel of a second call that waits (it holds the first). It answers the call on the speaker; the recogniser listens on the microphone, so it hears the caller the same way a recording does. The middle of the call screen becomes a frosted transcript: finished sentences, newest at the bottom, and the words still being heard dimmed under them, with **Stop** at the top. Read, then just talk (or Mute), or hang up with End call. The foot of the panel says plainly: "They can hear you. Written on this phone, gone after the call."

**Check and test it.** Phone, Settings, **Transcribe calls** shows three checks: Android 12 or later, an on-device speech recogniser found, and the microphone allowed. **Test transcription** listens on the microphone for 20 seconds and writes what it hears, live, the same way a call would (it asks for the microphone first if needed); it ends by itself, or with Stop test, and leaving the page ends it. Nothing is saved. **Speech settings** opens Android's voice input settings, where the offline language is managed.

**Rules, pinned by `RecordingPolicyTest`.** Only `SpeechRecognizer.createOnDeviceSpeechRecognizer` is used, never a recogniser that may send sound to a server; a phone without one is told so. The microphone permission is asked first (the call keeps ringing meanwhile; a "no" leaves it ringing with a line saying why). Nothing is written anywhere: the words live in memory and are cleared when the call screen closes. Logs name only the kind of failure. An emergency number is refused on the screen and in the transcriber.

**Pieces.** `:domain` `phone/screening`: `CallTranscript`, `TranscribeStatus` (with the words for each refusal), `TranscriptRules`, port `CallTranscriber`, `NoCallTranscriber`, `DemoCallTranscriber`, the `AppTranscriber` holder. `data/phone/screening/SpeechCallTranscriber` restarts the recogniser after every pause until stopped. On the screen: `InCallViewModel` (`AnswerAndTranscribe` answers through the same answer path, puts the sound on the speaker and starts listening once the call talks), `TranscriptParts.kt`.

**Unverified on most phones.** Which phones let the recogniser hear the microphone during a call, and how well it hears the speaker. On many phones Mute also silences the microphone for the recogniser, so the transcript may pause while muted.

### Spam and scam signs on a call

**What it does.** Under the caller's name a banner says "Likely scam", "Likely spam" or "Be careful", with the reason. It updates live as the call is transcribed. The incoming call notification starts with the network's label too, so a watch or the lock screen shows it.

**Where the signs come from, all on the phone** (`CallRiskRules`, `:domain` `phone/screening/CallRisk.kt`):
- *The network.* The name it sends (CNAP) when the operator labels the caller ("Suspected Spam", "Scam Likely", "Spam Risk", "Telemarketer") gives spam or scam. A failed caller-ID verification (`Call.Details.callerNumberVerificationStatus`, Android 11 and later, on networks that verify) gives "Be careful". A saved contact is never flagged by the network's label.
- *The words.* While a call is transcribed, what the caller says is scored against the patterns of the common phone scams: a one-time code, a PIN or card details, a remote-access app asked for; a "digital arrest", police, customs or a court; an account about to be blocked; a seized parcel; a prize; money to send; a refund to process. Sales pitches are scored too: loans, credit cards, insurance, investments, recorded calls. A bank's own warning ("never share your OTP") is not counted. The strongest sign is the reason shown. A saved contact can be flagged by their words, since a known number can be faked.

The louder of the two wins. Tests: `CallRiskTest`.

### Call recording (opt-in, part of Zyke Phone as the default phone app)

**What it is, honestly.** A "Record" control on the call screen, an automatic mode, and a Recordings screen. Android does not let an ordinary app capture the other person's voice from the call itself, so Zyke records with the **microphone**: it hears you, and the other person only as far as the speaker lets their voice into the microphone (turn the speaker on). The recorder tries the call's own audio source first (`AudioSource.VOICE_CALL`; it needs a privilege almost no ordinary app has, and a phone that does allow it makes the recording "Both sides") and falls back to `AudioSource.MIC` on any failure; the source that worked is stored with the recording and shown as a badge, "Both sides" or "Your side". `VOICE_COMMUNICATION` is deliberately not used: its echo cancellation would remove the speaker's sound from the recording.

**Both sides.** "Record both sides (uses the speaker)" (Call recording settings, on by default): when a recording starts with only the microphone, the call moves from the earpiece to the speaker once, so the other person is recorded too; headphones and Bluetooth are left alone, and going back to the earpiece is respected. Android keeps the call's own audio from ordinary apps on most phones (Pixels included), so the speaker is the one way to record both voices there.

**In History.** A call that was recorded says **Recorded** on its History row (the recording is matched to the call by number and time). Opening the row shows the recording under its actions: play or pause, a seek bar, its length and which voices it holds ("Both sides" or "Your side"), and **All recordings** for that number. **Transcribe** writes down what the recording says with the phone's on-device speech recogniser reading the file (Android 13 and later; never the microphone, never a server; if the recogniser does not read the file it is stopped and the phone is said to be unable). The words are saved beside the recording as `<id>.txt`, shown with **Show words**, and deleted with the recording.

**Rules, enforced in code and pinned by `RecordingPolicyTest`.** Nothing is recorded before the person has accepted the one-time explainer (`RecordingCopy`, `CONSENT_VERSION`; a change of the words asks again) and granted the microphone permission, which is asked only from the explainer's button. An emergency call is never recorded: `RecordingRules` refuses it, the `RecordingCoordinator` refuses it before it reaches a recorder, and `MediaCallRecorder` and `DemoCallRecorder` refuse it again (three levels). Only the coordinator starts a recording (a tap on Record, or the automatic mode: Off, Unknown numbers, Everyone, Only selected numbers, never without consent and the permission). The call service follows the calls through `AppRecording.coordinator` (start for the automatic mode, stop when the call ends); the demo call screen drives the same coordinator over pretend parts. No network, no analytics; the log holds counts and the source kind only.

**Storage.** `filesDir/recordings/<id>.m4a` (AAC in MPEG-4, mono, 64 kbit/s) and `<id>.json` (number, name, start, duration, source, title, note). App-private, excluded from the backup rules in both XML files (and the backup takes one file only anyway), never offered by the backup screens, deleted by "Delete all my data" (`DataWipe` clears `filesDir`) and by the retention the person chose (never, 7, 30, 90 days; swept when a call ends, when Recordings opens and when the setting changes). Sharing copies one file into `cacheDir/shared_recordings` for the file provider; "Save copy" writes to a place chosen in the system's file picker.

**Pieces.** `:domain` `phone/recording`: `RecordingModel` (source, auto mode, retention, settings, `CallRecording`, status), `RecordingRules`, `RecordingCoordinator`, ports `RecordingsRepository` (list/observe, rename, note, delete, retention, audio path, share, export), `CallRecorder` (start/stop/status), `RecordingSettingsStore`, `RecordingAccess`, `RecordingPlayer`, null objects, in-memory and demo implementations, the `AppRecording` and `AppRecordingPlayers` holders (installed by the `Application`; in Demo mode every part answers from memory with made-up recordings and no audio). `data/phone/recording`: `RecordingStorage`, `FileRecordingsRepository`, `MediaCallRecorder` (MediaRecorder), `RecordingPrefs`/`MicrophoneAccess`, `MediaPlayerRecordingPlayer`. `notifications`: `CallRecordingService` (foreground service of type `microphone`, notification "Recording a call" with Stop, not exported, started only by the recorder) and `ServiceRecordingHost`. `presentation/phone/recording`: `RecordingsActivity`/`RecordingsScreen` (search, rows with source badge, playback bar with seek bar and speed, Undo delete, rename, share, save copy), `RecordingSettingsPage` (Settings, Zyke suite, Call recording; search entries "phone.recording*"), `RecordingPermission`.

**Hook for Phone's History ("Recorded" filter).** `AppRecording.recordings.observe()` is the port (a `Flow<List<CallRecording>>`; `RecordingsRepository.observeFor(number)` gives one number's), and `RecordingsActivity.intent(context, number)` opens the Recordings screen for all calls or for one number. History needs no other change.

**Not verified (nothing here has run on a phone).** What `MIC` captures during a call on each phone maker's Android (several silence the microphone while a call is active, or route it through the call's own audio path); whether `VOICE_CALL` ever succeeds for an ordinary default dialer (it is expected to fail almost everywhere, and a phone that starts it but records silence would be mislabelled "Both sides"); whether Android 12 to 14 let the call service start the microphone foreground service from the background for the automatic mode (the rule for while-in-use types needs the app to count as visible or exempt; a refusal is reported as "Android did not let Zyke start recording from here" and nothing is recorded; a tap on Record from the call screen is the reliable path); the notification and the Stop action on each Android version; battery behaviour. The bars of the seek bar are decoration (derived from the recording's id), not the loudness of the audio. "Call back" opens Phone's dial pad with the number filled in (one more tap), it does not dial by itself.

## 5. Cross-app actions: `SuiteLink`

A pure sealed type in `:domain` (`domain/suite/SuiteLink.kt`). Any screen, notification or widget builds one with `SuiteLinks`
(which normalises and validates) and hands it to the `SuiteNavigator` port. The result is one of three routes, decided by pure code
(`SuiteRouting.route(link, readyApps)`):

| Link | Owner | If the owner is ready | If not ready (fallback) |
|---|---|---|---|
| `Dial(number)` | Phone | `PhoneActivity`, dial pad filled in | the system dial pad `ACTION_DIAL tel:` |
| `Message(number)` | Messages | `ComposeActivity` (`sms:` data) | the same |
| `WhatsApp(digits)` | WhatsApp | the `wa.me` chat through `WhatsAppLauncher` | the same |
| `Contact(Id` or `LookupKey)` | Contacts | `ContactsActivity`, detail screen | system `ACTION_VIEW` on the contact URI (lookup key URIs resolve either way) |
| `NewContact(number?, name?)` | Contacts | `ContactsActivity`, editor prefilled | system `ACTION_INSERT` on `Contacts.CONTENT_URI` with `PHONE` / `NAME` extras |
| `Event(id)` | Calendar | `CalendarActivity`, event detail | system `ACTION_VIEW` on `Events.CONTENT_URI/id` |
| `NewEvent(startMillis?, title?, note?)` | Calendar | `CalendarActivity`, editor prefilled | system `ACTION_INSERT` on `Events.CONTENT_URI` with `beginTime`, `title`, `description` |
| `Day(date)` | Calendar | `CalendarActivity`, that day | system `ACTION_VIEW` on `content://com.android.calendar/time/<millis>` |

`SuiteLinks.encode` / `decode` turn a link into a kind plus string extras and back; `decode` validates again, because intents come
from other code. `SuiteLinks.senderActions(address, defaultCountryCode)` gives Messages what a sender offers (each action null when
the sender is a name such as `AX-HDFCBK`, not a number).

**`SuiteLauncher`** (`presentation/suite/SuiteLauncher.kt`) implements `SuiteNavigator`, is installed by the `Application` as
`AppSuiteNavigator` (the holder every screen and activity reads), and does only this: ask `SuiteRouting`, then build an **explicit**
intent to the owner activity with the encoded extras (`SuiteIntents.intentFor`) or the system fallback intent, add
`FLAG_ACTIVITY_NEW_TASK` (each app has its own task), start it, and return a `SuiteOpenResult`. A refused or missing target is
`UNAVAILABLE`, never a crash. Nothing in a link is logged. Receiving side: an activity calls `SuiteIntents.linkOf(intent)`, which
decodes and validates and gives null for anything bad.

**Between the four apps.** When the owner lives in another Zyke app (`SuitePackages.of(app)` is not this package), `SuiteLauncher`
starts that app's **link door**, `presentation/suite/SuiteLinkActivity`, by explicit component (`SuiteIntents.doorIntent`): the suite
app's id plus the same encoded link. The door is the only exported activity the apps exchange. It is guarded by
`com.zyke.permission.SUITE_LINK`, declared by all three with `protectionLevel="signature"`, so Android grants it only to an app
signed with the same key and no other app can start the door. The door has no screen and no intent filter: it refuses an app id it
does not hold, decodes and validates the link again, opens its own activity and finishes. When the other Zyke app is not installed
the door does not resolve and the link falls back to the phone's own app (the right-hand column above; a message falls back to
`ACTION_SENDTO smsto:`). The manifests' `<queries>` name the three packages so the door is visible on Android 11 and later.

Security: the three activities are **not exported**, so no other app can send a link; the launcher aliases are the only exported
entries and they open each app's home. Numbers are normalised with the same rules the dialer uses.

## 6. Permissions

Listed in `domain/suite/SuitePermissions.kt` (`SuitePermission`, `SuitePermissions.needed(app)`); not yet in the manifest.

| Permission | App | Why | Asked |
|---|---|---|---|
| `READ_CONTACTS` | Contacts (and names for Phone, Messages later) | show contacts, resolve a number to a name | first open of Contacts |
| `WRITE_CONTACTS` | Contacts | save, edit, delete, merge | the first time the person saves or edits |
| `READ_CALENDAR` | Calendar | show events and calendars | first open of Calendar |
| `WRITE_CALENDAR` | Calendar | add and change events | the first time the person saves an event |
| `CALL_PHONE` | Phone | place the call at once | the first time the person taps Call; without it the dial pad opens |
| `READ_CALL_LOG` | Phone | recents and per-number history | first open of Phone |
| `WRITE_CALL_LOG` | Phone | delete or clear entries | the first time the person deletes |
| `READ_PHONE_STATE` | Phone | list the SIMs that can call (a Call button per SIM, the SIM for calls) | with the other phone permissions (one dialog) |

Deliberately **not** requested: `GET_ACCOUNTS` (account names come from the providers' columns; `SuitePermission.deliberatelyNotRequested`
says so and `SuitePolicyTest` keeps it out). The four apps add no network
code and do not use the existing `INTERNET` permission (`SuitePolicyTest` scans their packages); nothing background or foreground-service related.

Flow per app (the same for all three): app opens, `SuitePermissions.overall(app, states)`; if the essential permissions are not
granted, show the explanation screen (`SuitePermissionCopy.forApp(app)`: title, one sentence, a bullet per permission, the privacy
line, "Continue" / "Not now"); only "Continue" shows the system dialog (one dialog per `PermissionGroup`). If permanently denied,
the screen offers "Open settings" instead. A denied app is still useful: the Phone dials through `ACTION_DIAL`, Contacts and
Calendar show an empty state that says why and how to allow it. Write permissions are asked at the first write, not at open.
`PermissionState` is `GRANTED`, `DENIED`, `PERMANENTLY_DENIED`, `NOT_NEEDED`; `SuitePermissions.resolve(granted, asked, showRationale)`
is the one rule from the system's answers to a state.

**Privacy statement** (what Settings and the explanation screens say): "Everything stays on this phone. Zyke has no server and sends
nothing anywhere." The four apps read and write the phone's own providers; whatever Google syncs is Google's own sync of the
person's own account, started by Android, not by Zyke.

## 7. Launcher icons

- Each new app has an `<activity-alias>` with `MAIN` + `LAUNCHER`, `android:enabled="false"`, its own label (string resources) and
  its own adaptive icon (`ic_launcher_phone`, `ic_launcher_contacts`, `ic_launcher_calendar`: background, foreground and
  monochrome layers, vector drawables, tinted green, purple and orange from the existing icon palette). The alias targets the
  app's real activity.
- The three activities (`PhoneActivity`, `ContactsActivity`, `CalendarActivity`) are not exported, have no intent filter and
  each has its **own task affinity** (`com.zyke.message.phone`, `.contacts`, `.calendar`), so each shows as its own app in Recents and
  `finish()` of one never pulls another forward. They stay enabled whatever the icon does, so links keep working when an icon is hidden.
- **Ready** means `SuiteApps.<APP>.ready = true`, the one flag a feature flips when it ships. A not-ready app shows "Coming soon" in
  Settings, its icon cannot be switched on and no link is routed to it.
- `SuiteIcons` (domain port; adapter `data/suite/SuiteIconsAdapter`; holder `AppSuiteIcons`) reads and writes the alias's component
  setting with `DONT_KILL_APP`. The rules are pure (`SuiteIconRules`): a hidden icon is an explicit `DISABLED`; a ready app whose alias was never
  touched (`MANIFEST_DEFAULT`) is switched to `ENABLED` at app start (`reconcile`), which is "default ON when ready"; a person's
  hide survives updates because it is the explicit state.
- Settings, Zyke suite (section 9) lists the four apps with a Show-icon switch (disabled and explained for apps not ready), an
  Open button, an explanation and an "Open phone account settings" button. Zyke Message's icon colour stays in Appearance and is
  not hideable.
- Demo mode does not change real icons (as `AppIconSwitcher`).

## 8. Existing features link in

- **`DialerSheetActivity` and the WhatsApp widget** keep working unchanged. The Phone app's dial pad reuses `DialNumber` (typing,
  grouping, country code, plausibility), `CallingCodes`, `WhatsAppApp` choice and `DialerPreferences` (the chosen country is the
  default country for `SuiteLinks.whatsApp`), and `WhatsAppLauncher` for the chat. One number logic, three entrances.
- **Messages** gets, on a sender number (message detail and the conversation header), "Call", "WhatsApp" and "Save contact" from
  `SuiteLinks.senderActions(...)` through `AppSuiteNavigator.open(link)`. `ComposeActivity` remains the `sms:` entry; Message links
  open it.
- **Bills due** offer "Add to calendar" as a `NewEvent(startMillis, title, note)` link (the person edits and saves in Calendar).
  The existing in-app money calendar (`domain/calendar/Calendar.kt`, `CalendarEvent`) stays as it is; the device types are
  `DeviceEvent` / `CalendarInfo` so the two never clash. Later, `CalendarBuilder` entries can be shown on Zyke Calendar's day view.
- **Spending / ledger** can later link a payment to a contact (a UPI payee, a phone number) via `ContactsReader.findByNumber`.
- **Future, not built:** contact names feed sender display (`SenderDisplay` and the nickname resolution) so a number shows the saved
  name; a contact's birthday appears as an all-day event; a call from a number shows its recent messages. Each needs
  `READ_CONTACTS` in Messages, which is a new, separately explained permission; listed here so nobody adds it quietly.

## 9. Navigation and design

Each app is a normal single-activity Compose app on the shared theme (`Theme.ZykeMessage`, tokens, true black, dynamic accent).

| App | Navigation | Screens |
|---|---|---|
| Phone | bottom bar: Favourites, Recents, Dial pad (Contacts opens Zyke Contacts) | dial pad, recents list, number history sheet |
| Contacts | bottom bar: Contacts, Favourites, Groups; search in the header; FAB-less "Add" in the toolbar | list with A-Z sections, detail, editor, groups, merge suggestions, settings (default account) |
| Calendar | bottom bar: Day, Week, Month (a rail from 600 dp wide); "Add" in the toolbar | agenda/day, week, month, event detail, editor, calendars list (show/hide, colour) |

Follow [DESIGN.md](DESIGN.md): `AppPage` for big content and `AdaptiveSheet` for small, `FintechCard` rows, one hero per screen, all motion
through `rememberMotion()`, `rememberHaptics()`, 320 dp without clipping, large font without truncated actions, true black, TalkBack
labels on every icon button and a `contentDescription` that says the action ("Call Asha"), 48 dp touch targets, no color-only
state. Empty states say why they are empty and how to fix it (permission, account). A shared component list to build (once, in
`presentation/common/suite/`, stateless, owned by the first feature that needs each):

`SuitePermissionGate` (the explanation screen above), `SuiteAppBar`, `SuiteBottomBar` / rail, `ContactAvatar` (photo bytes or
initials on a stable tint), `ContactRow`, `SectionedList` (A-Z with a fast scroller), `NumberRow` (number + kind + Call / Message /
WhatsApp actions), `AccountChip` (Google, SIM, device), `DayStrip`, `EventChip`, `TimePickerSheet`, `ConfirmDeleteDialog`
(the existing one), `AccountsEmptyState` ("Add a Google account"). Placeholders until then: `presentation/suite/SuitePlaceholder`.

## 10. Phases and work packages

**Phase 0 (this foundation, done).** `domain/suite`, `domain/phone`, `domain/contacts`, `domain/calendar` (device types), manifest aliases
and activities (disabled), launcher icons, `SuiteLauncher`, `SuiteIcons`, Settings, Zyke suite, `SuitePolicyTest`, this page.

**Phase 1, three agents in parallel**, each in its own packages (no shared file except the ones named in the checklist):

| Package | Phone | Contacts | Calendar |
|---|---|---|---|
| `presentation/` | `presentation/phone` | `presentation/contacts` | `presentation/calendar` |
| `domain/` | `domain/phone` (add use cases) | `domain/contacts` | `domain/calendar` (new files beside `DeviceCalendar.kt`) |
| `data/` | `data/phone` | `data/contacts` | `data/calendar` |
| `di/` | `PhoneModule.kt` | `ContactsModule.kt` | `CalendarModule.kt` |
| Existing activity | `PhoneActivity` | `ContactsActivity` | `CalendarActivity` |

Each package owner:

1. implements its repository/port in `data/<x>` over the provider (`CallLogRepository` + `CallPlacer`; `ContactsRepository` +
   `ContactPhotoSource`; `CalendarRepository`), with `NoXxx` in Demo mode; adds a `XxxParts` interface and `XxxModule` in `di/`, one
   line in `Modules` and `AppContainer` (the standard, section 3);
2. builds the screens as `XxxContract` / `XxxViewModel` / `XxxScreen` + `Route`, replacing `SuitePlaceholder` in its activity
   and reading `SuiteIntents.linkOf(intent)` for its links;
3. adds its permissions to the manifest **together with** a `ManifestPolicyTest` line, a `LegalText.permissions` entry, a `docs/PRIVACY.md`
   entry (move it from "Planned") and the `SuitePolicyTest` expectation; bumps `LegalInfo.TEXT_VERSION`;
4. builds the permission explanation screen from `SuitePermissionCopy` and `SuitePermissions`;
5. adds its settings entries (the app's own default-account setting) to the index;
6. when it is finished flips `ready` to true for its app in `SuiteApps` (and the `SuitePolicyTest` expectation), so the icon
   appears at the next start and links start routing to it;
7. extends the tests: domain behaviour, view model, policy.

Shared files and who may touch them: `SuiteApps`, `SuiteLink`, `SuiteLinks`, `SuiteRouting` are the contract: **add**, do not change
meaning; a new link kind needs a line in `SuiteLinks.encode/decode`, in `SuiteRouting.owner`, in `SuiteLauncher`'s fallback
and in the table in section 5, in one change. The manifest, `ManifestPolicyTest`, `LegalText` and `PRIVACY.md` are touched by all three:
rebase before every push and make small commits.

**Phase 2.** Cross-links: Messages' sender actions, "Add to calendar" for bills, contact names in sender display, birthdays as events,
widgets (favourites, next event). **Phase 3 (maybe).** The default phone app (section 4).

## 11. Not verified, and why

- Alias behaviour on real launchers (icon appears/disappears, position, flicker, a launcher that closes the app) and the effect of
  `setComponentEnabledSetting` with `DONT_KILL_APP` per OEM: needs devices.
- Recents separation by `taskAffinity` on real devices and on Android 15's task grouping.
- Whether Google Play accepts `READ_CALL_LOG` / `WRITE_CALL_LOG` / `READ_SMS` for this app: policy, not code.
- The behaviour of the providers' sync (how soon Google syncs a write), multi-account edge cases, SIM contacts that are read-only.
- `TelecomManager.placeCall` on dual-SIM phones and on devices with work profiles.

## 12. The interfaces (reference)

`:domain`, package `com.zyke.message.domain`:

- `suite/SuiteApps` (enum: `MESSAGES`, `PHONE`, `CONTACTS`, `CALENDAR`; `id`, `label`, `tagline`, `aliasName`, `ready`; `fromId`, `readyApps`)
- `suite/SuiteLink` (+ `ContactRef`), `suite/SuiteLinks` (builders, `encode`, `decode`, `senderActions`, `normalizeNumber`, `numberKey`, `sameNumber`),
  `suite/SuiteRouting` (`owner`, `route`), `suite/SuiteRoute`
- `suite/SuiteNavigator` (`open`, `openApp`, `openAccountSettings`), `NoSuiteNavigator`, `AppSuiteNavigator`, `SuiteOpenResult`
- `suite/SuiteIcons` (`state`, `setShown`, `reconcile`), `NoSuiteIcons`, `AppSuiteIcons`, `SuiteIconRules`, `SuiteIconState`, `IconComponentState`
- `suite/SuitePermission`, `PermissionGroup`, `PermissionState`, `SuitePermissionStates`, `SuitePermissions`, `SuitePermissionCopy`
- `suite/SuiteAccountPreferences`, `NoSuiteAccountPreferences`, `InMemorySuiteAccountPreferences`
- `phone/CallLogRepository`, `CallLogEntry`, `CallType`, `phone/CallPlacer`, `CallCapability`, `PlaceCallResult`, `CallPlacerRules`
- `contacts/ContactsRepository` (= `ContactsReader` + `ContactsWriter`), `Contact`, `ContactSummary`, `ContactPhone`, `ContactEmail`, `ContactAccount`,
  `ContactGroup`, `ContactDraft`, `ContactDrafts`, `ContactSaveResult`, `ContactPhotoSource`, `MergeSuggestions`, `PartialDate`
- `calendar/CalendarRepository`, `CalendarInfo`, `DeviceEvent`, `EventDraft`, `EventDrafts`, `EventReminder`, `EventAttendee`, `EventSaveResult`

- `suite/SuiteCopy` (the words of Settings, Zyke suite), `settings/SettingsPageId.SUITE` and three `suite.*` search entries

`:app`: `presentation/suite/SuiteLauncher` (the `SuiteNavigator`), `SuiteIntents` (`intentFor`, `linkOf`), `SuiteSystemIntents` (the fallbacks),
`SuiteAppActivity` (the shell of the three activities: theme, `link`, `open fun Content(link)` to override), `SuitePlaceholder`,
`SuiteContract` / `SuiteViewModel` / `SuitePage` (`SuiteSettingsContent` makes the view model from the `AppSuiteIcons` and `AppSuiteNavigator` holders, so it needs no container and no `LocalXxx`), `data/suite/SuiteIconsAdapter` (the
`SuiteIcons`). `ZykeMessagesApplication.installPorts()` installs the launcher and the adapter; `MainActivity` calls `AppSuiteIcons.reconcile()`
on a background thread at start.

How a feature takes over its activity: in `presentation/<app>/<App>Activity.kt` add
`@Composable override fun Content(link: SuiteLink?) { ... }` (the link is `Dial`, `Contact`, `Day`, ... or null for the home screen), build its
view models in a `presentation/di`-style factory the activity calls once, and flip `SuiteApps.<APP>.ready` in the same change as its permissions.

## 13. Progress: Zyke Calendar

Shipped (the Calendar agent's work, `presentation/calendar`, `domain/calendar`, `data/calendar`, `di/CalendarModule`):

- **Views.** Month (dots under each day, up to three calendar colours and a "+", the chosen day's list below, week numbers on request), Week and Day (a time grid with
  overlapping events side by side by `EventLayout`, an all-day row, a line at the current time), Agenda (a list of days that reads more days as the end comes near).
  A switcher, a Today button, sideways swipes (with TalkBack custom actions), search (title, place, notes, guests), a Calendars sheet (show or hide by account, Zyke Calendar only) and settings
  (default calendar, week start, default reminder, week numbers, declined events).
- **Event page and form.** Time range with an honest time-zone note, repeat summary, location with "Open in maps" (`geo:`), calendar and account, reminders, guests, notes; Call and
  WhatsApp for a number in the title, place or notes (`SuiteLink.Dial`, `SuiteLink.WhatsApp`); "Open contact" for a birthday (found by name through the contacts port, else Zyke Contacts opens).
  The form has quick add ("Lunch tomorrow 1pm", `QuickAdd`), all-day, start and end, repeat (none, daily, weekly, monthly, yearly, and a custom builder for interval, weekdays, day of month or
  "second Tuesday", and an end), reminders, a calendar chooser (default: the Google account's main one), location and notes. Delete is confirmed; a repeating event asks this, this and following, or all
  (provider exception row, or the series' `UNTIL`); a single delete has Undo. Editing a series changes all of it (this-only edits are not offered).
- **Money layer.** "Bills and payments" (Calendars sheet, off until switched on) draws bills, auto-debits and regular payments from `CalendarBuilder` as read-only lines; Hide amounts removes every
  amount. A card bill's sheet in Zyke Message has "Add to calendar" (`SuiteLink.NewEvent`, no amount in the note).
- **Links in.** `SuiteLink.Event`, `NewEvent`, `Day` open the app; `CalendarIntentActivity` (exported, no screen) takes the standard VIEW, INSERT and EDIT calendar intents, validates them with
  `CalendarIntents` and hands a link to the private `CalendarActivity`. **Links out.** Call, WhatsApp, Contact, account settings, Zyke Message.
- **Permissions.** READ_CALENDAR on the first open, after the explanation page (a "don't ask again" turns the button into Open settings); WRITE_CALENDAR at the first save, delete or undo,
  after an explanation sheet. Demo mode uses `DemoCalendarRepository` and never reads the provider.
- **Not built / known gaps.** This-only and this-and-following *edits* of a series; attendee editing and invitations; event colours and conference links; widgets; Day and Event links
  from a notification; Zyke Message's own events and reminders are not on the overlay (only bills, auto-debits and regular payments); no settings-search entries for Calendar yet.

### Calendar overhaul (suite review, "not above noob standards")

What changed, and what was decided not to be built (so nobody wonders):

- **Month.** A pager (3600 months, a spring from the funnel when Today or a day in another month is chosen) instead of a hard cut; tinted chips per event (calendar or event colour,
  `MonthCellPlan` decides how many fit and writes "+N more"); the week-number option and today's circle stay; the grid fills the height and **tapping a day opens it in a sheet** (`DaySheet`:
  its events, bills and an Add; nothing is parked under the grid); a **long press on a day** makes an event there. The three months around the chosen one are read (`CalendarGrid.loadRange`) so a swipe shows filled pages.
- **Week, 3-day style and Day** (`TimeGridView`, `TimeGridBlocks`, `TimeGridGestures`, math in `TimeGridMath`). Two fingers change the hour height (36 to 150 dp, remembered); the grid opens scrolled to just before now;
  **long press and drag on empty time** makes a block in 15 minute steps with a live ghost and the time written on it; **long press an event** to move it (across days too); **drag its bottom edge** to stretch it. Every
  change is one `Intent.EventRescheduled`, written through `CalendarRepository.move` with Undo in the snackbar. Repeating events and read-only calendars are not dragged (open them to edit). The all-day row opens with "+N more".
  Blocks say as much as their height allows (title; title and time; title, time and place). The now line grows in once.
- **Agenda.** Sticky month headers, endless in both directions (the list reads 30 more days at either end; `AgendaReachedStart`), Today scrolls to the day.
- **Event page.** One **Join** button for a Meet, Zoom, Teams, Webex or Jitsi link in the place or notes (`Conferencing`, https only); **Going? Yes, Maybe, No** writes the answer to the guest list
  (`CalendarRepository.setSelfStatus`, only when the person is a guest); reminders are chips you tap to remove or add; Copy and Open in maps; **Share** (an .ics file through the system share sheet,
  `IcsExport`, the app's existing FileProvider cache folder) and **Duplicate**.
- **Form.** The words understood become chips ("Lunch tomorrow 1pm at Cafe" fills the title, day, time and place; a capitalised place after "at" or "in" is the location, `QuickAdd`); busy or free,
  visibility, an event colour (eleven that Google Calendar also offers), guests for a new event (invited by the account's sync adapter when saved).
- **Layers from Zyke Message** (Calendars sheet, each off by default): Bills and payments, **Subscriptions and EMIs** (the plan's regular payments) and **Trips** (flights and trains from `MessagesTripsPlan` over the
  trip stores; read only; tapping opens a sheet with Open Zyke Message, since there is no trip link yet). Hide amounts is respected.
- **Settings.** New event length, density (compact chips), 12 or 24 hour clock (`ClockChoice`), plus the existing week start, default calendar and reminder.
- **Widget.** `CalendarAgendaWidget`: the next four events; tap opens today in Zyke Calendar; nothing in Demo mode; reads the provider only while it redraws.
- **Motion.** Shared-axis view switch (`SuiteTabSwap`), the month spring and parallax, the day sheet spring, press-scale on event blocks, the drag ghost (tone and outline, no shadow), tick haptics at the start of a drag,
  chips that open with `SuiteExpand`, the now line's one-shot growth. All instant under reduce motion.
- **Decided not to build.** *Event notifications from Zyke Calendar* (an `EVENT_REMINDER` receiver): when Google Calendar is installed it already alarms for the same reminders, so a second receiver would
  double every notification; it is left to the calendar app that owns the alarms. *Birthdays from Contacts*: the contacts port gives no dates without a new permission in Calendar (and Google's own Birthdays
  calendar is already a calendar in the sheet). *Goals and tasks*: out of scope. *Attachments*, *conferencing add*: out of scope.
- **Unverified on a device.** Gesture conflicts (long-press drag against the vertical scroll and the sideways swipe, pinch against scroll) were reasoned about, not tried; the provider's behaviour when moving an event of a Google
  calendar, answering an invitation by writing the guest row, and writing an event colour (Google maps colours to its palette keys) is as documented, not observed; the time grid with hundreds of events per day uses
  `EventLayout` per visible day only but has not been measured; the widget on real launchers.

## 14. Progress: Zyke Contacts

Shipped (`SuiteApps.CONTACTS.ready = true`, `READ_CONTACTS` and `WRITE_CONTACTS` in the manifest, `LegalText`, `docs/PRIVACY.md`).

- **For the other apps.** `domain/contacts/ContactHolders.kt`: `AppContacts` (a `ContactsReader`: `findByNumber`, `findByNumbers` for a whole call log,
  `search`, `get`, `observeContacts`) and `AppContactPhotos` (a `ContactPhotoSource`) are installed by the `Application`; without READ_CONTACTS or in Demo
  mode they answer empty. `container.contacts` is the full repository (read and write) for screens that edit.
- **Data (`data/contacts`).** `ContactsProviderReader` (Contacts, Data, RawContacts, Groups, Settings tables; a `ContentObserver` behind the lists; accounts from the
  providers' own columns, no `GET_ACCOUNTS`), `ContactsProviderWriter` (one batch per create or edit, deletes the rows the editor owns and rewrites them; never touches
  rows it does not show; joins with `AggregationExceptions`; photo and group membership), `ContactPhotoAdapter`, `ContactFilesAdapter` (vCard through the system file
  picker), `ContactsSettingsStore`. Pure rules (initials and tints, sections, default account, vCard 3.0, duplicates, undo draft) are in `:domain`.
- **Screens (`presentation/contacts`).** Gate with the explanation, A-Z list with sticky headers and a fast scroller, search, account filter chips, Favourites and Groups
  tabs, contact page (quick actions through `SuiteLink`, recent calls from `CallLogRepository`, link to messages, accounts and the sync note), editor (several numbers and
  emails with types, name parts, organisation, birthday, notes, photo from the system picker, account chooser), Delete with confirmation and Undo, Find duplicates and Join,
  Settings (sort, name format, default account, vCard import and export).
- **Links.** Messages: the sender detail offers "Save contact" (`SuiteLink.NewContact`) or "Open contact" (`SuiteLink.Contact`). Contacts opens `Dial`, `Message` and
  `WhatsApp` for a number; it is opened by `Contact` and `NewContact`. An edit of a contact that is the union of several raw contacts rewrites the editable rows on the first
  one (and removes those rows from the others): a known simplification.
- **Gaps.** No T9 number matching; group membership has a port method (`setGroupMember`) but no editor UI yet; "recent messages" is a link that opens the compose screen for
  the number, not a thread preview; WhatsApp needs a country code on the number; a contact photo is shown at 720 px at most. Choosing one opens `PhotoCropper`: a square frame to pinch and drag (Android keeps contact photos square; the math is `PhotoCrop` in `:domain`), and "On a call", the call screen's own drawing (`CallPhotoBackdrop`) on a scaled-down phone, with the round list picture.

