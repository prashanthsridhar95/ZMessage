package com.zyke.message.presentation.suite

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The reference screens of the suite design language (docs/SUITE_DESIGN.md, section 9) keep the fixes that were asked for: the keypad uses the screen
 * height, the month fills the screen with its events, the contact detail cannot clip its avatar and lists each number once with three distinct actions.
 */
class SuiteScreensPolicyTest {
    @Test
    fun theKeypadIsSuggestionsOnTopAndACompactPanelAtTheBottom() {
        val phone = Sources.presentation("phone")
        val tab = phone.body("fun DialPadTab")
        assertTrue("the suggestions take what the panel leaves, by weight", "SuggestionList(" in tab && "Modifier.weight(1f)" in tab && "KeypadPanel(" in tab)
        assertTrue("it starts open; hidden, a round Keypad button brings it back", "rememberSaveable { mutableStateOf(true) }" in tab && "SuiteFab(\"Show the keypad\"" in tab && "SuiteExpand(" in tab)
        val list = phone.body("fun SuggestionList")
        assertTrue("the number's actions are the first rows while typing, before the groups",
            list.indexOf("\"action-add\"") in 0 until list.indexOf("sections.forEach") && "Intent.SaveTyped" in list && "Intent.MessageTyped" in list &&
                "\"Send message\"" in list && "\"Add to contacts\"" in list)
        val panel = phone.body("fun KeypadPanel")
        assertTrue("a handle on the panel hides it, and nothing else does", "Handle(onHide)" in panel && "detectVerticalDragGestures" in phone.body("fun Handle"))
        assertTrue("the number row is always there", "DigitsRow(" in panel && "SuiteTicker(" in phone.body("fun DigitsRow"))
        assertTrue("Paste only while the clipboard holds text and nothing is typed", "pasteable && !typed" in phone.body("fun DigitsRow"))
        val files = phone.files.filter { it.name.startsWith("DialPad") || it.name.startsWith("Pad") }.joinToString("\n") { it.code }
        assertFalse("no scrolling row and no scrolling panel in the dialer", "horizontalScroll" in files || "verticalScroll" in files)
        val keys = phone.body("fun KeyGrid")
        assertTrue("keys are compact SuiteKey pills", "SuiteKey(" in keys && "compact = true" in keys)
        val calls = phone.body("fun CallRow")
        assertTrue("WhatsApp at the start, Call centred under the keys", "WhatsAppKey(" in calls && "Alignment.CenterStart" in calls && "\"Call\"" in calls && "CallHeight" in calls)
        assertTrue("two SIMs: a Call button each", "CallSims.several(state.sims)" in calls && "Intent.CallTypedOn(sim.id)" in calls)
        assertFalse("no giant pebbles, no chip row, no country chip", Regex("""FixedChrome|PadBody|ChipRow|CountryChip""").containsMatchIn(phone.code))
    }

    @Test
    fun phoneNavigationIsTheSharedBottomBarWithTheMissedCallBadge() {
        val screen = Sources.declaring("fun PhoneBar").code
        assertTrue("AppBottomBar(" in screen && "NavigationBar(" !in screen && "SuiteDock" !in screen)
        assertTrue("the missed-call count is the History item's badge", "badge = if (spec.tab == Tab.HISTORY) state.recents.badge" in screen)
    }

    @Test
    fun theMonthFillsTheHeightWithEventLinesAndTheDayOpensInASheet() {
        val calendar = Sources.presentation("calendar").code
        assertFalse("no panel parked under the grid", "weight(share)" in calendar || "fun DayPanel" in calendar)
        assertTrue("rows share the grid by weight", Regex("""Row\(Modifier\.fillMaxWidth\(\)\.weight\(1f\)\)""").containsMatchIn(calendar))
        assertFalse("no fixed cell height any more", "CELL_HEIGHT" in calendar)
        assertTrue("event lines with a colour tick, and a +N for the rest", "CellLines(" in calendar && "\"+\${plan.more} more\"" in calendar)
        assertTrue("the day sheet lists the day's events and bills and has an Add", "fun DaySheet" in calendar && "Intent.NewEventTapped(state.selected)" in calendar)
        assertTrue("the swipe keeps its screen reader alternative", "CustomAccessibilityAction(\"Next month\")" in calendar)
        val screen = Sources.declaring("fun CalendarScreen").code
        assertTrue("the shared bottom bar switches the view", "CalendarBar(" in screen && "AppBottomBar(" in Sources.declaring("fun CalendarBar").code && "ViewMode.entries" in screen && "PillSwitch" !in screen)
        assertTrue("one compact header row: the period, then today, search and calendars", "fun Header" in screen && "TodayButton(" in screen)
        assertFalse("no large collapsing title over the grid", "SuiteTopBar(" in screen)
    }

    @Test
    fun theContactDetailScrollsItsHeroUnderAPinnedBarAndNoClippedAvatar() {
        val screen = Sources.declaring("fun ContactDetailScreen").code
        assertTrue("a full page with the animated way back", "AppFullPage(" in screen && "leave" in screen)
        val contacts = Sources.presentation("contacts")
        val bar = contacts.body("fun DetailBar")
        assertTrue("the bar owns the status bar inset and turns into the wash as the page scrolls", "statusBarsPadding()" in bar && "drawBehind" in bar)
        val hero = contacts.body("fun DetailHero")
        assertTrue("the hero is part of the scrolling content with the avatar in its layout", "statusBarsPadding()" in hero && "ContactAvatar(" in hero)
        assertTrue("parallax is read while drawing", "graphicsLayer {" in hero && "scroll.value" in hero)
        assertFalse("no negative offsets or paddings on the avatar", Regex("""offset\(|y = -""").containsMatchIn(hero))
        val page = contacts.body("fun DetailPage")
        assertTrue("the hero and the content scroll as one column", "verticalScroll(scroll)" in page && "DetailHero(" in page)
    }

    @Test
    fun eachNumberIsShownOnceWithDistinctLabelledActions() {
        val contacts = Sources.presentation("contacts")
        assertTrue("numbers are de-duplicated in the domain", "ContactPresentation.distinctPhones(" in contacts.body("fun NumbersTray"))
        val row = contacts.body("fun NumberRow")
        assertTrue("a tap calls and SMS and chat are two labelled glyph buttons", "CallTapped" in row && "SuiteIcons.Sms" in row && "SuiteIcons.Chat" in row)
        val sms = Sources.appText("src/main/res/drawable/ic_suite_sms_24.xml").substringAfter("pathData=\"").substringBefore("\"")
        val chat = Sources.appText("src/main/res/drawable/ic_suite_chat_call_24.xml").substringAfter("pathData=\"").substringBefore("\"")
        assertNotEquals("the SMS and the chat glyphs are different drawings", sms, chat)
        assertTrue("the chat glyph is generic: a labelled button, not a trademark", "WhatsApp" in row && "logo" !in chat.lowercase())
    }

    @Test
    fun otherAppsAccountsAreChipsAndNotARawList() {
        val row = Sources.presentation("contacts").body("fun SavedInRow")
        assertTrue("ContactPresentation.savedIn(" in row && "FlowRow(" in row && "Linked from" in row)
        assertFalse("the raw list of accounts is gone", "contact.accounts.map { it.title }" in Sources.presentation("contacts").code)
    }

    @Test
    fun everySuiteActivityWrapsItsScreensInTheSuiteTheme() {
        val activity = Sources.declaring("class SuiteAppActivity").code
        assertTrue("SuiteTheme(app, accent)" in activity && "ProvideResponsive(" in activity)
        val host = Sources.presentation("common").body("fun AppFullPage")
        assertTrue("entry.full = content" in host)
    }
}
