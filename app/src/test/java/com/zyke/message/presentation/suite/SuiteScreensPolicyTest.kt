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
    fun theKeypadIsAnchoredToTheBottomAndTakesTheRemainingHeightByWeight() {
        val phone = Sources.presentation("phone").code
        val pad = Sources.presentation("phone").body("fun KeyPad")
        assertTrue("keys are SuiteKey pebbles", "SuiteKey(" in pad)
        assertTrue("the rows and the pad share the height by weight", pad.count { it == '\n' } > 0 && Regex("""weight\(1f\)""").findAll(pad).count() >= 2)
        assertTrue("the pad takes the rest of the column", "keysModifier" in Sources.presentation("phone").body("fun PadBody"))
        assertTrue("it scrolls only when the keys would fall under 48 dp", "scrolls" in phone && "LeastKey" in phone)
        assertFalse("no fixed chrome estimate any more", "FixedChrome" in phone)
        assertTrue("the bold pair and the slim row", "SuiteActionPair(" in phone && "SlimRow(" in phone)
        assertTrue("the number display and the country chip of the dialer are shared", "NumberDisplay(" in phone && "CountryChip(" in phone)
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
