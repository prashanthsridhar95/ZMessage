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
        assertTrue("it starts open and a floating Keypad button brings it back", "rememberSaveable { mutableStateOf(true) }" in tab && "SuiteFab(\"Keypad\"" in tab)
        val panel = phone.body("fun KeypadPanel")
        assertTrue("the number and its backspace show only while something is typed", "if (typed) {" in panel && "NumberDisplay(" in panel)
        assertTrue("the panel never scrolls: only the suggestions do", "verticalScroll" !in phone.files.single { it.name == "DialPadPanel.kt" }.code)
        val keys = phone.body("fun KeyGrid")
        assertTrue("keys are compact SuiteKey pills", "SuiteKey(" in keys && "compact = true" in keys)
        val calls = phone.body("fun CallRow")
        assertTrue("WhatsApp and Call side by side, both in words", "\"WhatsApp\"" in calls && "\"Call\"" in calls && "SuiteActionStyle.Secondary" in calls)
        assertTrue("the country chip and Paste, and the typed number's Message and Add to contacts", "CountryChip(" in phone.code && "\"Paste\"" in phone.code &&
            "Intent.MessageTyped" in phone.code && "Intent.SaveTyped" in phone.code)
        assertFalse("no giant pebbles and no scrolling pad any more", "FixedChrome" in phone.code || "PadBody" in phone.code)
    }

    @Test
    fun phoneNavigationIsTheSharedBottomBarWithTheMissedCallBadge() {
        val screen = Sources.declaring("fun PhoneBar").code
        assertTrue("AppBottomBar(" in screen && "NavigationBar(" !in screen && "SuiteDock" !in screen)
        assertTrue("the missed-call count is the Recents item's badge", "badge = if (spec.tab == Tab.RECENTS) state.recents.badge" in screen)
    }

    @Test
    fun theMonthFillsTheHeightWithEventLinesAndADayPanel() {
        val calendar = Sources.presentation("calendar").code
        assertTrue("the grid and the panel share the height by weight (the handle moves the split)", "weight(1f - panelShare)" in calendar && "weight(panelShare)" in calendar)
        assertTrue("rows share the grid by weight", Regex("""Row\(Modifier\.fillMaxWidth\(\)\.weight\(1f\)\)""").containsMatchIn(calendar))
        assertFalse("no fixed cell height any more", "CELL_HEIGHT" in calendar)
        assertTrue("event lines with a colour tick, and a +N for the rest", "CellLines(" in calendar && "\"+\${lines.size - shown.size}\"" in calendar)
        assertTrue("the panel lists the day's events and bills and has an Add", "fun DayPanel" in calendar && "Intent.NewEventTapped(state.selected)" in calendar)
        assertTrue("the swipe keeps its screen reader alternative", "CustomAccessibilityAction(\"Next month\")" in calendar)
        val screen = Sources.declaring("fun CalendarScreen").code
        assertTrue("the shared bottom bar switches the view", "CalendarBar(" in screen && "AppBottomBar(" in Sources.declaring("fun CalendarBar").code && "ViewMode.entries" in screen && "PillSwitch" !in screen)
        assertTrue("the large title is the suite's", "SuiteTopBar(" in screen)
    }

    @Test
    fun theContactDetailHasItsOwnHeaderInTheLayoutAndNoClippedAvatar() {
        val screen = Sources.declaring("fun ContactDetailScreen").code
        assertTrue("a full page with the animated way back", "AppFullPage(" in screen && "leave" in screen)
        val header = Sources.presentation("contacts").body("fun ContactHeader")
        assertTrue("the header owns the status bar inset", "statusBarsPadding()" in header)
        val hero = Sources.presentation("contacts").body("fun Hero")
        assertTrue("the avatar is inside a box whose height follows the scroll, not an offset", "clipToBounds()" in hero && "layout {" in hero && "ContactAvatar(" in hero)
        assertFalse("no negative offsets or paddings on the avatar", Regex("""offset\(|y = -""").containsMatchIn(hero))
        val page = Sources.presentation("contacts").body("fun DetailPage")
        assertTrue("the content starts below the header, scrolling under it", "Spacer(Modifier.height(top" in page && "verticalScroll(scroll)" in page)
    }

    @Test
    fun eachNumberIsShownOnceWithThreeDistinctLabelledActions() {
        val contacts = Sources.presentation("contacts")
        assertTrue("numbers are de-duplicated in the domain", "ContactPresentation.distinctPhones(" in contacts.body("fun NumbersTray"))
        val block = contacts.body("fun PhoneBlock")
        val chips = Regex("""SuiteActionChip\("(\w+)", SuiteIcons\.(\w+)""").findAll(block).map { it.groupValues[1] to it.groupValues[2] }.toList()
        assertEquals(listOf("Call" to "Call", "SMS" to "Sms", "WhatsApp" to "Chat"), chips)
        val sms = Sources.appText("src/main/res/drawable/ic_suite_sms_24.xml").substringAfter("pathData=\"").substringBefore("\"")
        val chat = Sources.appText("src/main/res/drawable/ic_suite_chat_call_24.xml").substringAfter("pathData=\"").substringBefore("\"")
        assertNotEquals("the SMS and the chat glyphs are different drawings", sms, chat)
        assertTrue("the chat glyph is generic: a labelled button, not a trademark", "WhatsApp" in block && "logo" !in chat.lowercase())
    }

    @Test
    fun otherAppsAccountsAreBehindADisclosure() {
        val row = Sources.presentation("contacts").body("fun SavedInRow")
        assertTrue("ContactPresentation.savedIn(" in row && "rememberSaveable" in row && "if (open)" in row)
        assertFalse("the raw list of accounts is gone", "contact.accounts.map { it.title }" in Sources.presentation("contacts").code)
    }

    @Test
    fun everySuiteActivityWrapsItsScreensInTheSuiteTheme() {
        val activity = Sources.declaring("class SuiteAppActivity").code
        assertTrue("SuiteTheme(app)" in activity && "ProvideResponsive(" in activity)
        val host = Sources.presentation("common").body("fun AppFullPage")
        assertTrue("entry.full = content" in host)
    }
}
