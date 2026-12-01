package com.zyke.message.presentation

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keeps Home's deck honest (docs/DESIGN.md, "Home deck"): safety of auto-clear, the gestures having an alternative, motion through
 * the tokens, and colours from the theme only.
 */
class HomeDeckPolicyTest {
    /** The text of the file that declares [symbol] (`"fun TriageScreen"`): a screen is named by what it declares, not by where it sits. */
    private fun text(symbol: String) = Sources.declaring(symbol).text
    private fun code(symbol: String) = text(symbol).lines().filterNot { it.trim().startsWith("//") || it.trim().startsWith("*") || it.trim().startsWith("/*") }

    private val deckFiles = listOf("fun DeckSection", "fun TriageScreen", "fun TagRow", "fun HomeDeckEntry")

    @Test
    fun theDeckUsesNoLiteralColoursAndNoLoopsAndNoRawSpecs() {
        val literal = Regex("""Color\.(Black|White)\b|\bColor\(\s*0x""")
        val loops = Regex("""rememberInfiniteTransition|infiniteRepeatable|RepeatMode""")
        val raw = Regex("""(?<![\w.])(tween|spring|snap|keyframes)\s*[(<]""")
        for (f in deckFiles + "fun rememberCountUpInt") {
            code(f).forEachIndexed { i, line ->
                assertFalse("$f:${i + 1} literal colour", literal.containsMatchIn(line))
                assertFalse("$f:${i + 1} loop", loops.containsMatchIn(line))
                assertFalse("$f:${i + 1} raw animation spec", raw.containsMatchIn(line))
            }
        }
        // The only literals for the stacks are in the theme, and they come as light and dark pairs.
        assertEquals(8, Regex("""StackTone\(Color\(0x""").findAll(text("object StackPalette")).count() / 2)
    }

    @Test
    fun theSettingsOfferAutoClearOnlyWhereTheDomainAllowsIt() {
        val page = text("fun HomeDeckEntry")
        assertTrue("the choices come from the stack's own allowed modes", "spec.allowed.map" in page)
        assertFalse("no hand-made Auto clear choice", Regex("""Choice\(\s*TriageMode\.AUTO_CLEAR""").containsMatchIn(page))
        // The deck is built by one function that settings go through; a stack that is not auto-clearable is never an auto-cleared one.
        val build = Sources.declaring("object TriageStacks").text
        assertTrue("auto-clear needs the stack to allow it", "mode == TriageMode.AUTO_CLEAR && spec.canAutoClear" in build)
        assertTrue("and the message to be an expired code or marketing", "autoClearable(it, now)" in build)
        val settings = Sources.declaring("class TriageSettings").text
        assertEquals("only Codes and Offers can auto clear", 2, Regex("""canAutoClear = true""").findAll(settings).count())
    }

    @Test
    fun everyGestureOnTheCardIsAlsoAButtonAndAScreenReaderAction() {
        val screen = Sources.declaringAll("fun TriageScreen", "fun TagRow").text
        for (label in listOf("Sweep it", "Got it", "Previous card", "Next card")) {
            assertTrue("custom action $label", Regex("""CustomAccessibilityAction\("$label"""").containsMatchIn(screen))
        }
        assertTrue("a control bar with the four buttons", Regex("""BarButton\(""").findAll(screen).count() >= 5)
        assertTrue("buttons are at least 48 dp", "heightIn(min = 52.dp)" in screen)
        assertTrue("the commit tick", "haptics.tick()" in screen)
        assertTrue("undo after every action", Regex("""withUndo\(""").findAll(screen).count() >= 2)
        assertTrue("reduced motion means no tilt", "if (!currentReduce) rotationZ" in screen)
    }

    @Test
    fun theDeckSectionIsOneKeyedItemWithATourAnchor() {
        val home = Sources.declaringAll("fun HomeScreen", "fun SummaryPage").text
        assertTrue(Regex("""item\(key = "deck"\)""").containsMatchIn(home))
        assertEquals(1, Regex("""TourAnchor\.HOME_DECK""").findAll(home).count())
        val deck = text("fun DeckSection")
        assertTrue("tiles enter once, in turn", "enterOnce(gate" in deck)
        assertTrue("the count comes from the motion package", "rememberCountUpInt" in deck)
        assertTrue("a long press is not needed: tiles are tappable buttons", "tappable(" in deck)
    }

    @Test
    fun theCardStackShowsWhereYouAreAndHintsQuietly() {
        val screen = Sources.declaringAll("fun TriageScreen", "fun TagRow").text
        assertTrue("the same page dots as the Accounts deck", "DeckDots(cards.size" in screen)
        assertFalse("archiving is never drawn in the error colour", "errorContainer" in screen)
        assertTrue("the swipe hint has icons", "baseline_archive_24" in screen && "baseline_check_24" in screen)
        assertTrue("the two decks tilt the same", "TILT_DEGREES = 8f" in screen && "TILT_DEGREES = 8f" in Sources.around("fun HeaderRegion").text)
        assertFalse("the decision buttons are equal in width", Regex("""weight\(1\.3f\)""").containsMatchIn(screen))
    }

    @Test
    fun homeShowsOneRealStackAndMergesTheReviewIntoIt() {
        val deck = text("fun DeckSection")
        assertTrue("the same swipe deck as the triage page, inline", "TriageDeck(" in deck && "compact = true" in deck)
        assertTrue("swipes archive and keep with undo and a tick", "Intent.TriageSweep" in deck && "Intent.TriageGotIt" in deck && "haptics.tick()" in deck && Regex("""withUndo\(""").findAll(deck).count() >= 2)
        assertTrue("page dots and the quiet hint", "DeckDots(cards.size" in deck && "Swipe left to archive, right to keep" in deck)
        assertTrue("the review is the deck's count and a footer item, not a competing row", "to review" in deck && "ReviewBody(" in deck && "FooterItem(" in deck)
        assertEquals("one tour anchor for the review", 1, Regex("""TourAnchor\.HOME_REVIEW""").findAll(deck).count())
        assertFalse("no labelled return in a composable lambda", Regex("""return@""").containsMatchIn(deck))
        val home = Sources.declaringAll("fun HomeScreen", "fun SummaryPage").text
        assertTrue("the caught-up row shows whenever the deck is on", "val showDeckSection = layout.shows(HomeSection.DECK) || state.review.count > 0" in home)
    }

    @Test
    fun theDeckIsOneCardWithAHeaderABodyAndAFooterToldApartByHairlines() {
        val deck = text("fun DeckSection")
        val code = code("fun DeckSection").joinToString("\n")
        assertEquals("one container for the whole module", 1, Regex("""HomeCard\(modifier\.fillMaxWidth\(\)\.enterOnce""").findAll(code).count())
        assertTrue("edge to edge segments with 20 dp gutters inside", "horizontal = 0.dp, vertical = 0.dp" in deck && Regex("""horizontal = Spacing\.xl""").containsMatchIn(deck))
        assertTrue("hairlines between header, body and footer", Regex("""DeckDivider\(divider\)""").findAll(code).count() == 3)
        assertTrue("the stack is clipped inside the card", "clipToBounds()" in deck)
        assertFalse("no wrapping chips outside the card", "FlowRow" in code || "DeckChip" in code)
        assertTrue("footer: equal segments, vertical hairlines, stacked at large text", "DeckFooter(" in deck && "weight(1f)" in deck && "IntrinsicSize.Min" in deck && "homeStacked()" in deck)
        assertTrue("footer targets are 48 dp", "heightIn(min = 48.dp).tappable(onClick = item.onClick" in deck)
        assertTrue("all stacks and the quiet counts live in the footer, also when nothing is new", "FooterItem(\"All stacks\"" in deck && "CaughtUpBody()" in deck)
        assertEquals("one HOME_DECK anchor on Home, one HOME_REVIEW here", 1, Regex("""TourAnchor\.HOME_REVIEW""").findAll(deck).count())
        assertFalse("no card inside the deck's card: the body draws no outline or clip of its own", Regex("""\.border\(|\.clip\(""").containsMatchIn(code))
        assertEquals("the container rises in once", 1, Regex("""enterOnce\(""").findAll(code).count())
    }

    @Test
    fun theStackLiesOnTheContainerAsAnElevatedTonalCardNotABorderedBox() {
        val screen = (code("fun TriageScreen") + code("fun TagRow")).joinToString("\n")
        val deck = text("fun DeckSection")
        assertTrue("Home's stack asks for the tray look", "tray = true" in deck)
        assertTrue("the inline face steps up the container tones with the smaller corner", "surfaceContainerHigh" in screen && "if (compact) AppShapes.control else AppShapes.card" in screen)
        assertTrue("the inline face and tray slabs are outlined only on true black", "outlined = !compact || LocalTrueBlack.current" in screen && "slabOutline = !tray || LocalTrueBlack.current" in screen)
        assertTrue("the review body says what it is; the header carries the count", "Needs a look · From your payments" in deck && "fun ReviewBody(" in deck)
    }
}
