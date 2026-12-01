package com.zyke.message.presentation

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A nickname is the name the person sees, so every lookup that starts from a name starts from it: the picture search, the brand
 * logo, and the sheets' titles. The name in the message is only the second try. A nickname shows at once, like a category.
 */
class NicknamePolicyTest {
    /** The text of the file that declares [symbol] (`"fun SendersList"`), wherever it lives. */
    private fun read(symbol: String) = Sources.declaring(symbol).text
    private val detail = Sources.around("fun MessageDetailSheet").text
    private val picker = read("fun PictureSource")
    private val search = read("fun ImageSearchSheet")
    private val store = read("class ImageStore")

    @Test
    fun theDetailSheetsPictureSearchStartsFromTheNameShown() {
        assertFalse("the picker's label must not be the raw payee / sender text", Regex("rememberPicturePicker\\([^)]*CategoryKey\\.label").containsMatchIn(detail))
        val calls = Regex("rememberPicturePicker\\(([^\\n]*)").findAll(detail).map { it.groupValues[1] }.toList()
        assertEquals("one picker for the payee, one for this payment", 2, calls.size)
        assertTrue(calls.all { "Search.primary" in it && "Search.alternative" in it })
        assertTrue("PictureSearchQuery.forPayee(" in detail && "PictureSearchQuery.of(item)" in detail)
    }

    @Test
    fun everyPickerLabelIsAnArgumentNotAHardCodedHeader() {
        for (file in Sources.allMain().files) {
            val text = file.text
            for (call in Regex("rememberPicturePicker\\(([^\\n]*)").findAll(text).map { it.groupValues[1] }) {
                assertFalse("${file.name}: the picker must not be given the sender's header", "message.sender" in call || "SenderKey" in call)
            }
        }
    }

    @Test
    fun theSearchPageLetsThePersonEditTheNameAndOffersTheOriginalOne() {
        assertTrue("alternative: String? = null" in picker && "alternative = alternative" in picker)
        assertTrue("alternative: String? = null" in search)
        assertTrue("a field prefilled with the name shown", "SearchField(typed" in search && "mutableStateOf(startText)" in search)
        assertTrue("the second search is offered by name", "instead" in search && "search(withLogoWord(alternative))" in search)
        assertTrue("only a cleaned name is sent", "PictureSearchQuery.clean(" in search)
        assertFalse("the page address is not built from the raw query", Regex("searchAddress\\(query\\)").containsMatchIn(search))
    }

    @Test
    fun theSheetTitlesAndLogoRowsUseTheNameShown() {
        assertFalse("category sheet title", "\"Category for \${CategoryKey.label(item)}\"" in detail)
        assertTrue("logo turned off / on covers both names", "store.hideLogo(name, original)" in detail && "store.showLogo(name, original)" in detail)
        assertFalse("the logo rows must not look up the nickname alone", "store.hasLogo(name)" in detail)
        assertTrue("hiding a logo hides every name it could be found by", "BrandLogo.withLogo(" in store && "override fun hideLogo(name: String, original: String?)" in store && "fun hideLogo(name: String, original: String? = null)" in Sources.declaring("interface SenderPictures").text)
        assertTrue("the logo is looked up through the one resolution order", "BrandLogo.resolve(BrandLogo.names(name, original)" in store)
    }

    @Test
    fun everyChipThatLooksUpALogoByTheMerchantNameAlsoPassesTheOriginalName() {
        for (file in Sources.presentation("").files) {
            val text = file.text
            var from = 0
            while (true) {
                val start = text.indexOf("MerchantChip(", from)
                if (start < 0) break
                from = start + 1
                val head = text.substring(start, minOf(text.length, start + 420))
                if (Regex("[ (,]name = [A-Za-z.]*merchant\\.name").containsMatchIn(head)) {
                    assertTrue("${file.name}: a chip named by merchant.name must pass merchant.originalName", "originalName = " in head)
                }
            }
        }
    }

    @Test
    fun aNicknameShowsAtOnceOnBothScreensAndTheStageIsShared() {
        for (path in listOf("class MessagesViewModel", "class HomeViewModel")) {
            val source = read(path)
            assertTrue("$path must hold PendingNicknames", "PendingNicknames()" in source)
            assertTrue("$path must show a changed nickname in the same reduction", "pendingNames.changed()" in source && "pendingNames.overlay(messages, names)" in source)
            assertTrue("$path must bring a list from the pipeline up to the nicknames", "pendingNames.overlay(actions.pending.settle(inbox)" in source)
        }
        assertTrue("the pipeline uses the same stage the screens reapply", "NicknameStage.apply(" in read("class ObserveMessagesUseCase"))
    }

    @Test
    fun theSettingsRulesCanGiveAndTakeAwayAName() {
        val rules = read("fun RulesSection")
        assertTrue("a name is optional in the edit sheet", "primaryEnabled = true" in rules)
        assertFalse("the Name field is no longer only for rules that already have one", "if (rule.nickname != null) FormField(\"Name\"" in rules)
        // A forgotten single payment loses its name and every kind of category, a category of the person's own included (NamingEdits.clear, tested in the domain).
        assertTrue("a forgotten single payment loses its own category too", Regex("singles[\\s\\S]{0,900}Intent\\.Clear\\(listOf\\(rule\\.key\\), names = true, categories = true").containsMatchIn(rules))
    }

    @Test
    fun sendersWithOneNameAndCategoryAreOneRowOnePictureAndOneThread() {
        run {
            val text = read("object SenderGroups")
            assertTrue("a group is derived from the nickname and category stages' output, never stored", "merchant.originalName == null" in text && "categoryOverridden" in text)
            assertFalse("no store, no preference, no Android in the group rule", Regex("SharedPreferences|import android|MutableStateFlow").containsMatchIn(text))
            assertTrue("names are compared as everywhere else", "NicknameProfiles.normalise(" in text)
        }
        run {
            val use = read("class ObserveMessagesUseCase")
            assertTrue("the shared picture is worked out after the names and categories are on the messages", use.indexOf("NicknameStage.apply(") in 0 until use.indexOf("SenderGroups.shareImages("))
        }
        val senders = read("fun SendersList")
        assertTrue("the row says how many senders and which", "conversation.isGroup" in senders && "memberSenders" in senders && "\"sender\", \"senders\"" in senders)
        val thread = read("fun ThreadSheet")
        assertTrue("each message of a group shows its own header", "conversation.isGroup" in thread && "Caption(item.newest.message.sender" in thread)
        val ledger = read("class LedgerActions")
        assertTrue("the nudge is the existing Undo, with the group's name", "Grouped with" in ledger && "offerUndo(text)" in ledger)
        assertTrue("the editor names the other headers", "Also used by: " in detail && "SenderGroups.alsoUsedBy(" in detail)
    }
}
