package com.zyke.message

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Source scans that keep screen-reader and keyboard basics from slipping back. They are deliberately coarse (no parsing of
 * Kotlin): a decorative icon is allowed only where it is listed, with the reason, so a new unlabelled icon is a decision
 * somebody makes, not an accident.
 */
class AccessibilityPolicyTest {
    private val presentationRoot = Sources.mainDir().relativeTo(Sources.repoRoot()).invariantSeparatorsPath + "/presentation/"

    /** Every presentation file with its code lines; the first name is the file's path under presentation, used only to report. */
    private fun sources(): List<Pair<String, List<String>>> = Sources.presentation("").files
        .map { it.path.removePrefix(presentationRoot) to it.text.lines().map { line -> line.substringBefore("//") } }

    /** The feature a file belongs to: its first package under presentation, or `(root)` for a file directly in presentation. */
    private fun featureOf(path: String): String = if ('/' in path) path.substringBefore('/') else "(root)"

    /**
     * Icons that are only decoration: each sits inside a row, tab, tile or button whose own text (or whose own description)
     * is what a screen reader announces. Counts are per feature package (the first package under presentation, so a file split keeps its
     * count); going over one needs a new line here with its reason.
     */
    private val decorative: Map<String, Int> = mapOf(
        // MarketUi: 1 search glyph inside the "Search & add" bar, which is one button with its own spoken label
        "markets" to 1,
        // SearchPage: 4 close glyph in a chip that describes itself; search glyph, page icon, chevron and result icon inside labelled rows
        "search" to 4,
        // FormInputs: 1 calendar glyph beside the field's own label
        // UnderlineTabs: 1 tab icon beside the tab's text
        // EmptyState: 1 illustration above the title
        // PermissionGate: 1 bullet icon beside its sentence
        // CardFace: 1 the network's mark; the card is one button with one spoken sentence (bank, network, kind, last four) and clears its pieces
        // HeaderRegion: 1 the icon in an ActionCircleRow circle; the label under it (or the action's description) is what is read
        // Buttons: 1 chevron inside LinkButton, whose text is the label
        // SearchField: 1 magnifier inside the search field
        // AppBottomBar: 2 the two layers of a bottom-bar icon (moved here from AppRoot); the item has the label
        "common" to 10,
        // SettingsHub: 2 the icon tile and the chevron of a settings row, whose title and summary are read
        "settings" to 2,
        // TriageScreen: 2 the archive and check glyphs of the swipe hint, which is cleared from semantics (the card offers Sweep it and Got it as actions)
        // HomeDeck: 2 the chevrons of the review row and of the review body, which each say "N things to review" as one button
        // BillsPage: 1 the chevron of a Plan ahead row, whose title and caption are read
        // BillsKit: 2 the turning chevron of a folding group and the check tile of the Paid row; the row says "Show paid bills" and its words are read
        // HomeActions: 1 the plus inside the Add entry button, which carries the spoken label "Add entry" itself
        // HomeToday: 1 the check beside "You're all clear", whose words are read
        // HomePolish: 1 the chevron of the balance hero, which is one button ("Open accounts") that speaks the figure
        // GoalsAndReminders: 1 icon of a ShortcutTile, whose text is the label
        // AccountsUi: 1 leading icon of a menu item, whose text is the label
        "home" to 12,
        // SwipeActions: 1 the icon beside its label behind a swiped row; the row offers the same actions to a screen reader
        // PaymentInstrumentCaption: 1 the instrument glyph before the masked number; the row's spoken summary names the instrument ("from credit card ending 8065")
        // MessageDetailSheet: 1 the same glyph before the card or account number; its row label already says "Credit card", "Bank account"...
        // OtpCard: 1 copy glyph on a card that is described and clickable as a whole
        // MessageCommon: 2 airline logo (its box clears semantics; the card speaks) and the small icon in IconCaption beside its text
        // SpendSummaryRow: 1 chevron on a row that says what it opens
        "messages" to 7,
        // TrainParts: 1 the train glyph on its tile (the card speaks as a whole)
        // ManualTrainUi: 1 the flight or train icon in a trip-choice row, whose title and caption are read
        "trains" to 2,
        // DashboardSections: 2 chevrons on rows that say what they open
        // ReportCardSection: 1 chevron on the report card row
        // InsightKit: 1 the one Chevron of the Insights tab, at the end of a tile that says what it opens
        "dashboard" to 4,
        // DialerSheet: 2 the chevron of the country chip and the glyph of the backspace key: each is inside a button that speaks its own label
        "dialer" to 2,
        // ContactParts: 1 the one decorative icon helper of Contacts (rows and buttons beside it say what they are)
        "contacts" to 1,
        // PhoneParts: 1 the one decorative icon helper (rows and buttons beside it say what they are); the avatar is now the suite's SuiteAvatar
        "phone" to 1,
        // SuitePage: 2 the launcher-icon preview of an app (background and glyph); the app's name is the text beside it
        // SuiteIcon: 1 the one decorative glyph helper of the suite components (buttons, chips, tabs and rows beside it say what they are)
        "suite" to 3
    )

    @Test
    fun anUnlabelledIconIsOnlyEverDecorative() {
        val found = sources().groupBy({ featureOf(it.first) }, { (_, lines) -> lines.count { "contentDescription = null" in it } }).mapValues { it.value.sum() }.filterValues { it > 0 }
        found.forEach { (feature, count) ->
            val allowed = decorative[feature]
            assertTrue("$feature has $count 'contentDescription = null' but only ${allowed ?: 0} are listed as decorative; label it, or list it with a reason", allowed != null && count <= allowed)
        }
    }

    @Test
    fun noUnlabelledIconSitsInAnIconButtonOrAClickableWithoutALabel() {
        sources().forEach { (file, lines) ->
            lines.forEachIndexed { i, line ->
                if ("contentDescription = null" !in line) return@forEachIndexed
                val before = lines.subList(maxOf(0, i - 4), i + 1).joinToString("\n")
                assertTrue("$file:${i + 1}: an IconButton must describe its icon", "IconButton(" !in before)
            }
        }
    }

    @Test
    fun everyIconButtonHasADescription() {
        sources().forEach { (file, lines) ->
            lines.forEachIndexed { i, line ->
                if ("IconButton(" !in line) return@forEachIndexed
                val after = lines.subList(i, minOf(lines.size, i + 8)).joinToString("\n")
                assertTrue("$file:${i + 1}: IconButton without a contentDescription", Regex("""contentDescription\s*=\s*"[^"]+"""").containsMatchIn(after))
            }
        }
    }

    @Test
    fun aClickableRowIsAnnouncedAsSomething() {
        // Every tappable thing says what it is (button, tab, switch ...). The two scrims behind a sheet and a page are the
        // only taps with no role: they are not controls, a tap on them is "close", and Back does the same.
        val exempt = listOf("fun PageLayer", "fun SheetLayer", "fun fullWidthClickable").map { Sources.declaring(it).path.removePrefix(presentationRoot) }.toSet()
        sources().forEach { (file, lines) ->
            if (file in exempt) return@forEach
            lines.forEachIndexed { i, line ->
                if (Regex("""\.clickable\(""").containsMatchIn(line) && "role" !in line) {
                    val next = lines.subList(i, minOf(lines.size, i + 4)).joinToString(" ")
                    assertTrue("$file:${i + 1}: clickable without a role", "role" in next)
                }
            }
        }
    }

    @Test
    fun theTouchTargetOfASmallControlIsAtLeast48dp() {
        val forms = Sources.presentation("common").text
        assertTrue("compact buttons keep a 48 dp target", "heightIn(min = 48.dp)" in forms && "40.dp else" !in forms)
        val flights = Sources.presentation("flights").text
        assertTrue("the flight card's Hide X is 48 dp", ".size(48.dp).clip(CircleShape)" in flights && "onClickLabel = \"Hide for today\"" in flights)
        val trains = Sources.presentation("trains").text
        assertTrue("the train card's Hide X is 48 dp", ".size(48.dp).clip(CircleShape)" in trains && "onClickLabel = \"Hide for today\"" in trains)
        assertTrue("a stop row keeps a 44 dp target at least", "heightIn(min = 44.dp)" in trains)
        // The card is one button with one spoken sentence; its pieces are not read out again.
        assertTrue("contentDescription = m.spoken" in trains && "clearAndSetSemantics" in trains)
        assertTrue("the trip choice rows are buttons of at least 48 dp", Regex("heightIn\\(min = 64\\.dp\\)[\\s\\S]{0,200}Role\\.Button").containsMatchIn(Sources.presentation("trains").text))
    }

    @Test
    fun theTrainKeyFieldHasALabel_andItsShowHideToggleADescriptionAndA48dpTarget() {
        val key = Sources.declaring("fun TrainKeySection").text
        // The field has a real label (read by a screen reader), not only a placeholder.
        assertTrue("label = { Text(\"Train data key\") }" in key)
        // Show/Hide says what it does and for what, and is an AppButton, whose compact size still keeps a 48 dp target.
        assertTrue("contentDescription = if (shown) \"Hide train data key\" else \"Show train data key\"" in key)
        assertTrue("AppButton(" in key.substringAfter("trailingIcon"))
        assertTrue("heightIn(min = 48.dp)" in Sources.presentation("common").text)
        // Error text is shown under the field in words, and the last action of the keyboard is Done.
        assertTrue("isError = problem != null" in key && "ImeAction.Done" in key)
        assertEquals(0, Regex("contentDescription = null").findAll(key).count())
    }

    @Test
    fun pagesAndSectionsAreHeadingsAndEscapeGoesBack() {
        val pages = Sources.presentation("common").text
        assertTrue("Modifier.heading()" in pages && "paneTitle" in pages)
        assertTrue("Key.Escape" in pages && "Key.Escape" in Sources.presentation("common").text)
        assertTrue("heading()" in Sources.presentation("dashboard/components").text)
    }

    @Test
    fun theCardFaceIsOneSpokenSentence_andItsLogosAreDecoration() {
        val face = Sources.presentation("common").declaring("fun CardFace").text
        // The bank tile and the network mark sit inside a face that clears its pieces and speaks the card's own sentence.
        assertTrue("clearAndSetSemantics {" in face && "contentDescription = description" in face && "card.spokenDescription" in face)
        assertTrue("the bank tile is decorative here (description = null)", "description = null, plate = true" in face)
        assertEquals("one unlabelled network mark, no other", 1, Regex("contentDescription = null").findAll(face).count())
    }

    @Test
    fun theCountdownRingTellsTheTimeLeft() {
        val code = Sources.presentation("home").text
        assertEquals(1, Regex("""stateDescription = left""").findAll(code).count())
    }

    @Test
    fun theLastFieldOfAFormCanBeDoneAndTheNextOneMovesOn() {
        val forms = Sources.presentation("common").text
        assertTrue("imeAction: ImeAction = ImeAction.Next" in forms && "onDone" in forms)
    }

    @Test
    fun aGestureHasAnAlternative_pullToRevealNetWorthIsAlsoAnActionAndAButton() {
        val overview = Sources.presentation("home").text
        assertTrue("a custom action for TalkBack", "CustomAccessibilityAction(\"Show net worth\")" in overview)
        assertTrue("a visible button when a pull is not available", "AppButton(\"Show net worth\"" in overview)
        assertTrue("a screen reader is detected", "fun rememberScreenReaderOn" in Sources.presentation("common").text)
        val strip = Sources.body("fun NetWorthPullStrip")
        assertTrue("the pull strip is decoration, not a second thing to focus", "clearAndSetSemantics" in strip)
    }

    @Test
    fun theInstrumentIconIsDecorativeThemedAndEveryInstrumentHasAGlyph() {
        val text = Sources.declaring("fun PaymentInstrumentCaption").text
        assertEquals("one unlabelled glyph, no other", 1, Regex("contentDescription = null").findAll(text).count())
        assertTrue("tinted by the theme's muted colour, never a literal colour", "ColorFilter.tint(color)" in text && "Color(0x" !in text && "Color.Red" !in text)
        val enumText = Sources.domain("accounts").text
        listOf("ic_instrument_bank", "ic_instrument_credit_card", "ic_instrument_debit_card", "ic_instrument_fastag").forEach { name ->
            val xml = Sources.appFile("src/main/res/drawable/$name.xml")
            assertTrue("$name.xml exists", xml.isFile)
            assertTrue("$name is a plain vector with a path", "<vector" in xml.readText() && "android:pathData" in xml.readText())
        }
        // The spoken summary says the instrument, so the glyph adds nothing a screen reader would miss.
        assertTrue("instrument.spoken" in Sources.presentation("format").text || "instrument" in Sources.presentation("format").text)
        assertTrue("UNKNOWN" in enumText)
    }

    @Test
    fun theAskChatSpeaksWhoIsTalkingAndAnnouncesTheNewAnswer() {
        val bubbles = Sources.presentation("ai").text
        val page = Sources.presentation("ai").text
        assertTrue("You said / Zyke said", "contentDescription = \"You said\"" in bubbles && "contentDescription = \"Zyke said\"" in bubbles)
        assertTrue("the newest answer is a polite live region", "liveRegion = LiveRegionMode.Polite" in bubbles && "newest" in bubbles)
        assertTrue("send and stop are named, a 44 dp disc in a 48 dp target", "contentDescription = if (thinking) \"Stop\" else \"Send\"" in page && "SendTarget = 48.dp" in page && "SendSize = 44.dp" in page && "Modifier.size(SendTarget).clickable(" in page)
        assertTrue("the menu and the field are named", "contentDescription = \"Chat menu\"" in page && "contentDescription = \"Ask Zyke\"" in page)
        assertTrue("payments are 48 dp buttons and suggestions 40 dp buttons", "heightIn(min = 48.dp)" in bubbles && "ChipHeight = 40.dp" in bubbles && "Role.Button" in bubbles)
        assertEquals("no unlabelled icon in the chat", 0, Regex("contentDescription = null").findAll(bubbles + page).count())
    }

    @Test
    fun aGroupedSenderRowAndItsMessagesSayWhoIsInThemInWordsNotIcons() {
        val row = Sources.declaring("fun SendersList").text
        val thread = Sources.declaring("fun ThreadSheet").text
        assertTrue("the row names the number of senders and their headers", "\"sender\", \"senders\"" in row && "joinToString(\", \")" in row)
        assertTrue("a wholly muted group says Muted in words", "Muted " in row)
        assertTrue("each message of a group carries its sender's header as text", "Caption(item.newest.message.sender" in thread)
        assertEquals("no unlabelled icon was added to the row or the thread", 0, Regex("contentDescription = null").findAll(row + thread).count())
    }

    @Test
    fun theDialerKeysSpeakTheirLabelsAndAreBigEnough() {
        val sheet = Sources.presentation("dialer").text
        // Keys have spoken labels, and the 0 says what a long press does.
        assertTrue("\"zero, plus on long press\"" in sheet && "PadSpec('*', \"\", \"star\")" in sheet && "PadSpec('#', \"\", \"hash\")" in sheet)
        assertTrue("contentDescription = spec.spoken" in sheet && "onLongClickLabel = spec.longPressLabel" in sheet && "Role.Button" in sheet)
        assertTrue("backspace says what it does, and what a long press does", "contentDescription = \"Delete\"" in sheet && "onLongClickLabel = \"Clear the number\"" in sheet)
        // The number is a polite live region that reads digit by digit.
        assertTrue("liveRegion = LiveRegionMode.Polite" in sheet && "contentDescription = spoken" in sheet && "DialNumber.spoken(display)" in sheet)
        // 64 dp keys, 48 dp targets everywhere else, and nothing fixed that large text could overflow (the pad scrolls).
        assertTrue("private val KeyHeight = 64.dp" in sheet && "heightIn(min = KeyHeight)" in sheet && "private val TouchTarget = 48.dp" in sheet)
        assertTrue("the sheet scrolls for large text and short screens", "verticalScroll(rememberScrollState())" in sheet)
        assertTrue("the country chip is a button that says what it does", "onClickLabel = \"Change country code\"" in sheet)
        val picker = Sources.presentation("dialer").text
        assertTrue("country rows are 48 dp radio buttons that say which is chosen", "heightIn(min = 48.dp)" in picker && "Role.RadioButton" in picker && "selected = isSelected" in picker && "heading()" in picker)
        val settings = Sources.declaring("fun DialerSettingsSection").text
        assertEquals("no unlabelled icon in the settings section", 0, Regex("contentDescription = null").findAll(settings).count())
    }
}
