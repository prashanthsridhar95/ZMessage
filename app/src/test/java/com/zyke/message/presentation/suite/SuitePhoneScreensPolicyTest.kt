package com.zyke.message.presentation.suite

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Zyke Phone's remaining screens were rolled onto the suite language (docs/SUITE_DESIGN.md, section 10): the large title and the dock, trays per day,
 * a sticky filter row, a pebble grid, trays of results, suite explanations and sheets, and nothing of the old cards, buttons and empty states.
 */
class SuitePhoneScreensPolicyTest {
    private val set get() = Sources.presentation("phone")

    /** Zyke Phone's own screens: the sender actions row is Zyke Message's (it sits in the message details) and keeps its look. */
    private val phone get() = set.files.filter { it.name != "SenderActionsRow.kt" }.joinToString("\n") { it.code }

    @Test
    fun noOldComponentsAreLeftInPhone() {
        assertFalse("no FintechCard", "FintechCard" in phone)
        assertFalse("no AppButton", Regex("""\bAppButton\(""").containsMatchIn(phone))
        assertFalse("no old EmptyState", Regex("""(?<![A-Za-z])EmptyState\(""").containsMatchIn(phone))
        assertFalse("no Material navigation bar", "NavigationBar(" in phone)
    }

    @Test
    fun everyTabButTheDialerWearsTheLargeCollapsingTitle() {
        val frame = set.declaring("fun PhoneFrame").code
        assertTrue("SuiteTopBar(" in frame && "rememberSuiteCollapse(" in frame)
        for (tab in listOf("fun HomeTab", "fun HistoryTab")) {
            assertTrue("$tab uses the frame", "PhoneFrame(" in set.declaring(tab).code)
        }
    }

    @Test
    fun thereAreThreeTabsAndNoSearchTab() {
        val contract = set.files.single { it.name == "PhoneContract.kt" }.code
        assertTrue("Home, Dialer and History", "enum class Tab { HOME, DIALER, HISTORY }" in contract)
        assertFalse("the Search tab is gone: Home's field replaces it", Regex("""SearchTab|FavouritesTab|RecentsTab|Tab\.SEARCH|Tab\.FAVOURITES""").containsMatchIn(phone))
        val screen = set.declaring("fun PhoneScreen").code
        assertTrue("the tabs slide into each other", "SuiteTabSwap(" in screen && "HomeTab(" in screen && "HistoryTab(" in screen)
    }

    @Test
    fun historyHasDayTraysAStickyFilterRowAndMissedInTheDangerToneWithAGlyphAndTheWord() {
        val history = set.declaring("fun HistoryList").code
        assertTrue("stickyHeader(" in history && "FilterChips(" in history && "suiteEnter(" in set.declaring("fun HistoryDay").code)
        val chips = set.declaring("fun FilterChips").code
        assertTrue("one chip per filter, Missed with its count", "CallFilter.entries" in chips && "SuiteChip(" in chips && "badge = missed" in chips)
        assertTrue("a tray per day", "DayTray(" in set.declaring("fun HistoryDay").code && "SuiteTray(" in set.declaring("fun DayTray").code)
        val row = set.declaring("fun PhonePersonRow").code
        assertTrue("missed rows use the danger tone", "colors.danger" in row && "spec.missed" in row)
        assertTrue("with its own glyph and the word", "ic_phone_missed_24" in phone && "CallFormat.typeLabel(latest.type)" in phone)
        assertTrue("a call button at the end of the row", "PhoneCallButton(" in set.declaring("fun CallRecentRow").code)
        assertTrue("long press opens the menu", "Intent.Menu(target)" in set.declaring("fun CallRecentRow").code)
        assertTrue("clear is in the title bar", "Intent.AskClear" in set.declaring("fun HistoryTab").code)
    }

    @Test
    fun aHistoryRowOpensInPlaceAndSwipesToCallOrMessage() {
        val row = set.declaring("fun HistoryRow").code
        assertTrue("it opens in place", "SuiteExpand(expanded)" in row && "RowActions(" in row && "SwipeToContact(" in row)
        val actions = set.declaring("fun RowActions").code
        for (action in listOf("\"WhatsApp\"", "\"Message\"", "\"Save\"", "\"Contact\"", "\"History\"", "\"Delete\"")) {
            assertTrue("$action is an action of an open row", action in actions)
        }
        assertTrue("one row of equal columns, never wrapping", "Modifier.weight(1f)" in actions && "FlowRow(" !in actions)
        val swipe = set.declaring("fun SwipeToContact").code
        assertTrue("the swipe ticks at its line and always springs back", "haptics.tick()" in swipe && "confirmValueChange" in swipe)
        assertTrue("delete keeps its Undo", "Intent.Delete(group.ids)" in actions)
    }

    @Test
    fun homeIsThePeopleHubWithItsOwnSearchCallBacksAndFavourites() {
        val home = set.files.single { it.name == "PhoneHome.kt" }.code
        assertTrue("the field is pinned and searches in place", "stickyHeader(" in home && "PhoneSearchField(" in home && "searchResults(" in home)
        assertTrue("Call back with one tap and a dismiss", "\"Call back\"" in home && "Intent.DismissCallBack(" in home && "Intent.Call(callBack.number)" in home)
        assertTrue("favourites and often called", "FavouriteGrid(" in home && "\"Often called\"" in home && "SuiteEmptyState(" in home)
        val tile = set.declaring("fun FavouriteTile").code
        assertTrue("PhoneAvatar(" in tile && "Intent.Call(number)" in tile)
    }

    @Test
    fun homeSearchGroupsResultsInTrays() {
        val search = set.files.single { it.name == "PhoneHomeSearch.kt" }.code
        for (title in listOf("\"Contacts\"", "\"Recent calls\"", "\"Number\"")) assertTrue("tray $title", "title = $title" in search)
    }

    @Test
    fun explanationsAndSheetsUseTheSuiteButtons() {
        assertTrue("SuiteActionButton(" in set.declaring("fun CallLogGate").code && "SuiteEmptyState(" in set.declaring("fun CallLogGate").code)
        val sheets = set.files.single { it.name == "PhoneSheets.kt" }.code
        assertTrue("SuiteActionPair(" in sheets && "SuiteTray(" in sheets)
        assertTrue("SMS and chat have different glyphs", "SuiteIcons.Sms" in sheets && "SuiteIcons.Chat" in sheets)
    }

    @Test
    fun theKeypadKeysStayAtLeast48dpAndOnlyTheSuggestionsScroll() {
        val panel = set.files.single { it.name == "DialPadPanel.kt" }.code
        val tab = set.files.single { it.name == "DialPadTab.kt" }.code
        val tall = Regex("""TallKey = (\d+)\.dp""").find(tab)!!.groupValues[1].toInt()
        assertTrue("a key is 56 dp tall, 48 dp (the least target) on a short phone, and grows with the text",
            tall >= 56 && "ShortKey = SuiteMetrics.target" in tab && "heightIn(min = keyHeight)" in panel)
        assertTrue("a row is as tall as its tallest key", "IntrinsicSize.Min" in panel)
        val row = set.declaring("fun SuggestionRow").code
        assertTrue("the suggestions are a lazy list; tap calls, long press has the actions, the end glyph opens the contact", "LazyColumn(" in set.declaring("fun SuggestionList").code &&
            "Intent.Call(row.number)" in row && "Intent.Menu(target)" in row && "Intent.OpenContact(contact)" in row && "UseNumber" !in set.files.joinToString { it.code })
        assertTrue("backspace held clears; 0 held types a plus", "Intent.Clear" in panel && "Intent.Plus" in panel)
    }
}
