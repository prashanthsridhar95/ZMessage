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
    fun everyTabButTheKeypadWearsTheLargeCollapsingTitle() {
        val frame = set.declaring("fun PhoneFrame").code
        assertTrue("SuiteTopBar(" in frame && "rememberSuiteCollapse(" in frame)
        for (tab in listOf("fun RecentsTab", "fun FavouritesTab", "fun SearchTab")) {
            assertTrue("$tab uses the frame", "PhoneFrame(" in set.declaring(tab).code)
        }
    }

    @Test
    fun recentsHasDayTraysAStickyFilterRowAndMissedInTheDangerToneWithAGlyphAndTheWord() {
        val recents = set.declaring("fun RecentsList").code
        assertTrue("stickyHeader(" in recents && "SuiteChip(\"All\"" in recents && "SuiteChip(" in recents && "\"Missed\"" in recents)
        assertTrue("a tray per day", "DayTray(" in recents && "SuiteTray(" in set.declaring("fun DayTray").code)
        val row = set.declaring("fun PhonePersonRow").code
        assertTrue("missed rows use the danger tone", "colors.danger" in row && "spec.missed" in row)
        assertTrue("with its own glyph and the word", "ic_phone_missed_24" in phone && "CallFormat.typeLabel(latest.type)" in phone)
        assertTrue("a call button at the end of the row", "PhoneCallButton(" in set.declaring("fun CallRecentRow").code)
        assertTrue("long press opens the menu", "Intent.Menu(target)" in set.declaring("fun CallRecentRow").code)
        assertTrue("search and clear are in the title bar", "Intent.AskClear" in set.declaring("fun RecentsTab").code)
    }

    @Test
    fun favouritesIsAPebbleGridWithAFrequentList() {
        val screen = set.declaring("fun FavouritesTab").code
        assertTrue("FavouriteGrid(" in screen && "\"Often called\"" in screen && "SuiteEmptyState(" in screen)
        val tile = set.declaring("fun FavouriteTile").code
        assertTrue("PhoneAvatar(" in tile && "Intent.Call(number)" in tile)
    }

    @Test
    fun searchGroupsResultsInTraysAndFillsTheHeight() {
        val search = set.files.single { it.name == "PhoneSearch.kt" }.code
        for (title in listOf("\"Contacts\"", "\"Recent calls\"", "\"Number\"")) assertTrue("tray $title", "title = $title" in search)
        assertTrue("the field is pinned", "stickyHeader(" in search && "PhoneSearchField(" in search)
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
