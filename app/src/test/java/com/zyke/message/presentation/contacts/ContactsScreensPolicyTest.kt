package com.zyke.message.presentation.contacts

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Zyke Contacts on the suite design language (docs/SUITE_DESIGN.md, sections 9 and 10): every screen of the app uses the shared components, the list stays
 * fast for a large address book, and the old Material and card look does not creep back.
 */
class ContactsScreensPolicyTest {
    private val contacts = Sources.presentation("contacts")

    @Test
    fun noScreenUsesTheOldCardsButtonsFieldsOrNavigationBar() {
        val code = contacts.code
        listOf("FintechCard", "AppButton(", "NavigationBar(", "FormField(", "PickField(", "SegmentedChoice(", "FormGroup(", "OnboardingHero(", "AppPage(")
            .forEach { assertFalse("$it belongs to the old look", it in code) }
        assertFalse("colours come from SuiteTheme, not the Material scheme", "MaterialTheme.colorScheme" in code)
        assertFalse("no raw colour literals", Regex("""Color\(0x""").containsMatchIn(code))
    }

    @Test
    fun theHomeIsTheLargeTitleTheSharedBottomBarAndTheNewContactButton() {
        val home = contacts.body("fun HomeBody")
        assertTrue("the shared bottom bar switches Contacts, Favourites and Groups", "AppBottomBar(" in home && "barItems" in contacts.code)
        assertTrue("the large collapsing title follows the active list", "rememberSuiteCollapse(active" in home)
        assertTrue("a floating new-contact button that shrinks on scroll", "SuiteFab(" in contacts.body("fun NewContactButton") && "expanded = atTop" in contacts.code)
        assertTrue("the permission gate is the suite's own page", "SuiteEmptyState(" in contacts.body("fun ContactsGate") && "SuiteTray(" in contacts.body("fun ContactsGate"))
    }

    @Test
    fun theListIsLazyKeyedAndComputedOffTheMainThread() {
        val list = contacts.body("fun ContactsTab")
        assertTrue("sections are computed on Dispatchers.Default", "produceState" in list && "Dispatchers.Default" in list)
        val sections = contacts.body("fun contactSections")
        assertTrue("sticky letter headers with stable keys", "stickyHeader(key" in sections && "key = { _, person -> person.id }" in sections)
        assertFalse("rows are never keyed by their position", "items(people.size" in contacts.code)
        assertTrue("favourite and other results cannot share a key", "\"\$prefix\${person.id}\"" in contacts.code)
        assertTrue("the A-Z rail, the account chips and the favourites strip", "AlphabetIndex(" in list && "AccountSwitcher(" in list && "FavouritesStrip(" in list)
        assertTrue("search is a pill that lives in the list and results are grouped", "ContactSearchField(" in list && "resultGroup(\"f\"" in contacts.code)
    }

    @Test
    fun theEditorHasTraysChipsAndAnEqualSaveAndCancelPair() {
        val screen = contacts.body("fun ContactEditorScreen")
        assertTrue("a full page with the animated way back", "AppFullPage(" in screen)
        val page = contacts.body("fun EditorPage")
        assertTrue("the large title and a tray per section", "SuiteTopBar(" in page && "NameTray(" in page && "PhoneFields(" in page && "EmailFields(" in page)
        val bar = contacts.body("fun ActionBar")
        assertTrue("Save and Cancel are one equal pair", "SuiteActionPair(" in bar && "\"Cancel\"" in bar && "\"Save\"" in bar)
        assertTrue("the kind of a number is a row of chips", "SuiteChip(" in contacts.body("fun KindChips"))
        assertTrue("unsaved changes are asked about before the page leaves", "state.dirty" in screen && "BackHandler(" in screen)
    }

    @Test
    fun duplicatesShowBeforeAndAfterAndSettingsAreTrays() {
        val merge = contacts.body("fun MergeCard")
        assertTrue("before and after, then the bold pair", "BEFORE" in merge && "AfterRow(" in merge && "SuiteActionPair(" in merge)
        val prefs = contacts.body("fun ContactsPrefsScreen")
        assertTrue("settings are trays of chips", "SuiteTray(" in prefs && "OrderChip(" in prefs)
        assertTrue("both pages share the suite's page frame", "SuiteSubPage(" in contacts.body("fun DuplicatesScreen") && "SuiteSubPage(" in prefs)
    }

    @Test
    fun theDetailKeepsItsTraysForDatesCallsAndMessages() {
        val body = contacts.body("fun DetailBody")
        listOf("QuickActions(", "NumbersTray(", "DatesTray(", "RecentCallsTray(", "MessagesTray(", "SavedInRow(", "DeleteRow(").forEach {
            assertTrue("$it is on the detail page", it in body)
        }
        assertTrue("the hero grows with the text size so a large font cannot clip it", "fontScale" in contacts.body("fun DetailPage"))
    }
}
