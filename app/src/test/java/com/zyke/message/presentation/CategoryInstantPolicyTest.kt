package com.zyke.message.presentation

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A category the person picks shows up in the same frame: the screens apply it on the messages they already hold before the
 * choice goes through the pipeline, the pipeline gives a change the person made no waiting time, and no delay sits in the way.
 */
class CategoryInstantPolicyTest {
    /** The text of the file that declares [symbol] (`"class MessagesViewModel"`), wherever it lives. */
    private fun read(symbol: String) = Sources.declaring(symbol).text

    /** The text of the `is Intent.<name> ->` branch, up to the next `is Intent.` branch. */
    private fun branch(source: String, name: String): String {
        val start = source.indexOf("is Intent.$name ->")
        assertTrue("no branch for $name", start >= 0)
        val next = source.indexOf("is Intent.", start + 10).let { if (it < 0) source.length else it }
        return source.substring(start, next)
    }

    private val screens = mapOf("class MessagesViewModel" to "Messages", "class HomeViewModel" to "Home")

    @Test
    fun pickingACategoryAppliesItOnTheStateBeforeTheRepositoryWrite() {
        val source = read("class MessageActions")
        for (function in listOf("setCategory", "setMessageCategory")) {
            val start = source.indexOf("fun $function(")
            assertTrue("no $function", start >= 0)
            val next = source.indexOf("\n    fun ", start + 5).let { if (it < 0) source.length else it }
            val text = source.substring(start, next)
            val shown = text.indexOf("showCategoryNow(")
            val written = text.indexOf("categoryOverrides.set(")
            assertTrue("$function must show the choice at once", shown >= 0)
            assertTrue("$function must still save the choice", written >= 0)
            assertTrue("$function must show the choice before it is written", shown < written)
        }
        // The overlay is applied on the state before the (queued) write is even built.
        val show = source.substring(source.indexOf("private fun showCategoryNow("))
        assertTrue(show.indexOf("pending.add(") in 0 until show.indexOf("showOverlay("))
    }

    @Test
    fun bothScreensFileCategoriesThroughTheSharedActions() {
        for ((path, name) in screens) {
            val source = read(path)
            assertTrue("$name must use MessageActions", source.contains("MessageActions("))
            for (intent in listOf("SetCategory", "SetMessageCategory")) {
                assertTrue("$name $intent must delegate", branch(source, intent).contains("actions.${intent.replaceFirstChar { it.lowercase() }}("))
            }
            assertFalse("$name must not write overrides itself", source.contains("categoryOverrides.set("))
        }
    }

    @Test
    fun theInboxThatComesBackIsSettledAgainstThePendingChoices() {
        for ((path, name) in screens) {
            assertTrue("$name must settle each inbox against pending choices", read(path).contains("pending.settle(inbox)"))
        }
    }

    @Test
    fun theMessagesRowsAreNotLeftStaleByAFeedBuiltBeforeTheChoice() {
        val source = read("class MessagesViewModel")
        assertTrue(source.contains("FeedPatch.sync("))
        assertTrue(source.contains("FeedPatch.changed("))
    }

    @Test
    fun noDelayIsPutOnTheCategoryPath() {
        val files = listOf(
            "class MessagesViewModel", "class HomeViewModel", "class DashboardViewModel", "class CategoryOverrideRepositoryImpl"
        )
        for (path in files) {
            val code = read(path).lines().filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }.joinToString("\n")
            assertFalse("$path must not debounce or sample", Regex("""\.(debounce|sample)\(""").containsMatchIn(code))
        }
        // The only wait in the use case is the gap between bulk re-reads of a big inbox, and a change the person made skips it.
        assertTrue(read("class ObserveMessagesUseCase").contains("urgent.getAndSet(false)"))
    }

    @Test
    fun theChoiceIsPublishedBeforeItIsWrittenToDisk() {
        val source = read("class CategoryOverrideRepositoryImpl")
        val set = source.substring(source.indexOf("override fun set("), source.indexOf("override fun setAll("))
        assertTrue("set must publish the state before the preferences write", set.indexOf("_overrides.value =") in 0 until set.indexOf("editor.apply()"))
        val all = source.substring(source.indexOf("override fun setAll("), source.indexOf("override fun clearAll("))
        assertTrue("setAll must publish the state before the preferences write", all.indexOf("_overrides.value =") in 0 until all.indexOf("editor.apply()"))
        assertEquals("the write stays asynchronous", 0, Regex("""editor\.commit\(\)|\.commit\(\)""").findAll(source).count())
    }

    @Test
    fun aSenderGroupFollowsANameOrCategoryChangeWithNoStoreAndNoDelayOfItsOwn() {
        val groups = read("object SenderGroups")
        val builder = read("class ConversationBuilder")
        assertFalse("a group is read off the messages, so it moves the moment they do", Regex("""MutableStateFlow|SharedPreferences|\.set\(|setAll\(""").containsMatchIn(groups))
        assertFalse("no debounce or sample on the grouping path", Regex("""\.(debounce|sample)\(""").containsMatchIn(groups + builder))
        val use = read("class ObserveMessagesUseCase")
        assertTrue("the picture stage rides the pipeline and a picture change is still urgent", use.contains("senderImages.chosenAt") && use.contains("userChanged()"))
    }
}
