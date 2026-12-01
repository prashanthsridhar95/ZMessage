package com.zyke.message.presentation

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keeps the Accounts tab (bank accounts, cards, investments, and their sheets) on the design system (docs/DESIGN.md,
 * "Accounts"): the shared tokens, motion from the funnel, one-shot movement, haptics where a choice is made or something
 * is thrown away. MotionPolicyTest covers the shared components; this covers the screens of this wave.
 */
class AccountsPolicyTest {

    private fun text(pkg: String) = Sources.presentation(pkg).text

    private fun code(file: Sources.SourceFile): List<String> =
        file.text.lines().map { it.substringBefore("//") }.filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("/*") }

    /**
     * The screens of this wave, named by one symbol each (the file that declares it), so a file move keeps them in scope.
     * A section split off one of these files joins the list.
     */
    private val screenSymbols = listOf(
        "fun balanceWhy", "fun heroEntering", "class CardTabModel",
        "fun BalanceHero", "class BalanceTarget", "class NetWorthHint",
        "class NetWorthPull", "fun shortDate", "class InvestmentsUiState",
        "fun signedMoney", "fun InvestmentDetailPage", "fun InvestmentsDialogs",
        "fun HeaderRegion", "fun SpendCard", "fun BankLogoTile",
        "fun tappable",
        // Sections split off the Fintech and accounts files (phase 8).
        "fun AccountsHeader", "fun AccountSheet", "fun FundTile", "fun HeaderSkeleton", "fun CodesSheet"
    )
    private val cardFace = Sources.declaring("fun BankLogoTile")
    private val netWorthPages = Sources.declaring("fun shortDate")
    private val screens: List<Sources.SourceFile> = Sources.declaringAll(*screenSymbols.toTypedArray()).files

    private val loop = Regex("""rememberInfiniteTransition|infiniteRepeatable|InfiniteRepeatableSpec|repeatMode|RepeatMode""")
    private val rawSpec = Regex("""(?<![\w.])(tween|spring|snap|keyframes)\s*[(<]""")

    private fun offenders(regex: Regex, files: List<Sources.SourceFile> = screens): List<String> = files.flatMap { file ->
        code(file).mapIndexedNotNull { i, line -> if (!line.trimStart().startsWith("import ") && regex.containsMatchIn(line)) "${file.path}:${i + 1}: ${line.trim()}" else null }
    }

    @Test
    fun theAccountsScreensNeverLoopAndTakeEverySpecFromTheMotionTokens() {
        assertTrue("no looping animation:\n" + offenders(loop).joinToString("\n"), offenders(loop).isEmpty())
        assertTrue(
            "use rememberMotion().tween / snappy / gentle instead of a raw spec:\n" + offenders(rawSpec).joinToString("\n"),
            offenders(rawSpec).isEmpty()
        )
    }

    @Test
    fun spacingAndCornersComeFromTheTokens() {
        // CardFace is artwork (a real card's proportions and a drawn chip), so its own few numbers stay.
        val files = screens.filter { it.path != cardFace.path && it.path != netWorthPages.path }
        val literal = Regex("""RoundedCornerShape\(\s*\d|spacedBy\(\s*\d+\.dp|contentSpacing = \d+\.dp|padding\(\s*(?:[a-z]+\s*=\s*)?[1-9]\d*\.dp""")
        val found = offenders(literal, files)
        assertTrue("use Spacing / Radius / AppShapes instead of a number:\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test
    fun theHeroFiguresCountThroughAnimatedAmount() {
        assertTrue("no legacy count-up helper on these screens", offenders(Regex("""rememberAnimatedRupees""")).isEmpty())
        val header = Sources.declaring("fun heroEntering").text
        assertEquals("the bank total and the investments total", 2, Regex("""fromZero = entering""").findAll(header).count())
        assertTrue("each sub-tab's hero counts once, on its first visit", "fun EnterGate.heroEntering" in header && "played = true" in header)
        assertTrue("one gate per sub-tab", "heroGates" in text("home"))
    }

    @Test
    fun theOldRedesignLeftoversAreGone() {
        val all = Sources.presentation("").files.map { it.text }
        listOf("BankAccountTile", "CardStatusPanel", "CardsHero", "InvestmentsHero", "ACCOUNTS_HERO_MIN_HEIGHT", "fun Sparkline").forEach { name ->
            assertFalse("$name is unused and was removed", all.any { name in it })
        }
        assertTrue("Home's hero stays", "fun BalanceHero" in text("home"))
        assertTrue("Settings still draws its deck with CardDeck", "fun CardDeck" in text("common"))
    }

    @Test
    fun theDeckMovesThroughTheTokensAndTicksWhenASwipeCommits() {
        val deck = text("common")
        assertTrue("the deck asks rememberMotion()", "rememberMotion()" in deck)
        assertTrue("fly-off is a short emphasized slide", "motion.tween<Float>(Motion.STANDARD_MS, Motion.Emphasized)" in deck)
        assertTrue("the spring back is the gentle spring", "motion.gentle<Float>()" in deck)
        assertTrue("the commit rule is the tested one", "DeckModel.commits(" in deck)
        assertTrue("a tick when the card is sent away, none on a spring back", deck.contains("if (away) onCommit()") && deck.contains("haptics.tick()"))
        assertTrue("the dots change width with tokens", "animateDpAsState" in deck && "motion.tween<Dp>(Motion.QUICK_MS)" in deck)
        assertTrue("the front title crossfades with the front card", "CrossfadeContent(frontKey" in text("home"))
    }

    @Test
    fun everyTappableCellDipsAndTicks() {
        val deck = text("common")
        val cell = deck.substringAfter("private fun ActionCell").substringBefore("Slot colours")
        assertTrue("the action circle dips while held", "pressFeedback(source" in cell)
        assertTrue("and gives a light tick on a tap", "haptics.tick(); action.onClick()" in cell)
        assertTrue("the icon and the working ring swap by crossfade in a fixed circle", "CrossfadeContent(" in cell && "Modifier.size(CIRCLE)" in cell)
        val investments = text("investments")
        assertTrue("chips and tiles use the shared pressable", investments.contains(".tappable(") && !investments.contains(".clickable("))
    }

    @Test
    fun theSubTabsSwitchBySharedAxisAndShowSkeletonsWhileLoading() {
        val page = text("home")
        assertTrue("one header item whose content crossfades", Regex("""item\(key = "header"\)[\s\S]*?CrossfadeContent\(""").containsMatchIn(page))
        assertTrue("the body slides along the shared axis by the tab distance", "Motion.TAB_SLIDE_DP" in page && "Motion.TAB_MS" in page)
        assertTrue("a still skeleton while the first read goes", "HeaderSkeleton()" in page && "BodySkeleton(" in page && "fadeInOnce()" in page)
        assertTrue("the shared empty state, one voice", "They appear when your bank texts you about a card." in page && "EmptyState(" in page)
    }

    @Test
    fun destructiveConfirmsBuzz() {
        assertTrue("Leave out and Remove", Regex("""haptics\.reject\(\)""").findAll(text("home")).count() >= 2)
        assertTrue("Remove limit", "haptics.reject()" in text("home"))
        assertTrue("Delete an investment", "haptics.reject()" in text("investments"))
    }

    @Test
    fun theSpendCardBarsGrowOnceAndItsRowsRiseInTurn() {
        val spend = text("common")
        assertTrue("the limit bar is a ProgressReveal", "ProgressReveal(" in spend)
        assertTrue("category rows enter in turn", "enterOnce(gate, i)" in spend && "rememberEnterGate()" in spend)
        assertTrue("the segmented bar is revealed once", ".revealOnce()" in text("common"))
        assertTrue("the section label is the shared CardHeader", "CardHeader(title)" in spend)
    }

    @Test
    fun theBalanceCheckSwapIsOneCrossfadeInAFixedSlot() {
        val row = text("home").substringAfter("fun CheckBalanceRow").substringBefore("Whether the person has switched on")
        assertTrue("button, progress and updated swap by crossfade", "CrossfadeContent(state, Modifier.heightIn(min = 48.dp)" in row)
    }

    @Test
    fun theInvestmentRowsComeAndGoWithItemMotion() {
        val tab = text("investments")
        assertTrue("holdings, closed rows and the matured cards", Regex("""itemMotion\(\)""").findAll(tab).count() >= 5)
        assertTrue("the value in a row counts when it changes", "AnimatedAmount(" in tab)
        assertTrue("gain colours come from the theme", "AppColors.success" in text("investments") && "AppColors.danger" in text("investments"))
    }

    // ---- Overview (the first sub-tab) and net worth

    private fun allPresentation(): List<Pair<String, String>> = Sources.presentation("").files.map { it.path to it.text }

    @Test
    fun accountsHasFourSubTabsAndOpensOnOverview() {
        val page = text("home")
        assertTrue("Overview comes first", """labels = listOf("Overview", "Accounts", "Cards", "Investments")""" in page)
        assertTrue("it is the default sub-tab", Regex("""var tab by rememberSaveable \{ mutableStateOf\(0\) \}""").containsMatchIn(page))
        assertEquals("one hero gate per sub-tab", 4, Regex("""rememberEnterGate\(\)""").findAll(page.substringAfter("val heroGates").substringBefore("\n")).count())
        assertTrue("the Overview total counts up once", "fromZero = entering" in text("home"))
        assertTrue("the empty state says what Overview is waiting for", "Billed and unbilled appear when your bank texts you about a card." in text("home"))
    }

    @Test
    fun overviewShowsBilledUnbilledAndTotalAsTilesThatStackAndOpenTheBreakdown() {
        val tab = Sources.declaring("class NetWorthHint").text
        assertTrue("equal-width tiles through ResponsiveRow, which stacks at large text", "ResponsiveRow(" in tab && "Modifier.cell()" in tab)
        listOf("\"Billed\"", "\"Unbilled\"", "\"Total card dues\"").forEach { assertTrue("$it tile", it in tab) }
        assertTrue("each tile opens the per-card sheet", "onClick = onOpen" in tab && "fun CardDuesSheet" in tab)
        assertTrue("every figure is private-aware", !Regex("""\bText\(\s*DisplayFormatters\.rupees""").containsMatchIn(tab))
        assertTrue("rows enter in turn, once", "enterOnce(gate, 0)" in tab && "enterOnce(gate, 1)" in tab)
        // The tab bar already goes to Accounts, Cards and Investments, so Overview carries no second set of buttons for them.
        assertTrue("no link chips under the content", listOf("OverviewLinks", "LinkChip", "onGoTo", "ov-links", "FlowRow", "\"Investments\"").none { it in tab })
        assertTrue("and nothing passes their counts or a tab switch", "onGoTo" !in text("home") && "bankCount" !in text("home"))
    }

    @Test
    fun netWorthIsOnlyRevealedByThePullOrItsAlternativesAndAlwaysPassesTheSameCheck() {
        val page = text("home")
        val pull = text("home")
        assertTrue("pull only on Overview, never over the deck's gestures", "enabled = tab == 0" in page)
        assertTrue("no Material pull-to-refresh", allPresentation().none { (_, t) -> "pullToRefresh" in t || "PullToRefresh" in t })
        assertTrue("the stretch is read while drawing", "graphicsLayer { translationY = pull.stretchPx }" in page && "PullReveal.stretch(" in pull)
        assertTrue("a tick at the threshold", "onArmed()" in pull && "tick.value.tick()" in pull)
        assertTrue("one gate for the pull, the button and the TalkBack action", "val requestNetWorth" in page && "amountReveal.requestReveal" in page)
        assertTrue("the pull, the button and the action all call the gate", page.contains("onReveal = requestNetWorth") && page.contains("onShowNetWorth = requestNetWorth"))
        assertTrue("TalkBack gets an action", "CustomAccessibilityAction(\"Show net worth\")" in text("home"))
        assertTrue("and reduced motion or a screen reader gets a button", "AppButton(\"Show net worth\"" in text("home") && "!reduceMotion && !screenReader" in page)
        assertTrue("the hint is gone after the first reveal, from the settings store", "NET_WORTH_PULL_TIP" in page && "DismissAttention(NET_WORTH_PULL_TIP, forever = true)" in page)
        assertTrue("the panel is never kept", "val shownState = remember { mutableStateOf(false) }" in page && "var showNetWorth by remember { mutableStateOf(false) }" in page)
        assertTrue("put away on leaving the tab, hiding amounts, and the app going out of sight",
            "LaunchedEffect(tab) { if (tab != 0) shownState.value = false }" in page && "LaunchedEffect(privacy.hidden)" in page && "repeatOnLifecycle" in page)
    }

    @Test
    fun theNetWorthPageHasNoOtherDoorThanThePanel() {
        val all = allPresentation()
        val pages = Sources.presentation("networth").files.map { it.path }.toSet()
        val openers = all.filter { (path, t) -> "NetWorthPage(" in t && path !in pages }.map { it.first }
        assertEquals("only Accounts opens the page: $openers", 1, openers.size)
        assertTrue("and it is the Accounts screen", "/presentation/home/" in openers.single())
        val panel = all.filter { (path, t) -> "NetWorthPanel(" in t && path !in pages }.map { it.first }
        assertEquals("and only through the panel, from the same place", openers, panel)
        assertTrue("the old card is gone", all.none { (_, t) -> "NetWorthCard" in t })
        // Home's balance card and every header only navigate; none of them names Net worth.
        listOf(Sources.declaring("fun HomeScreen"), Sources.declaring("fun HeaderLabel"), Sources.declaring("fun rememberInvestmentsModel")).forEach {
            assertTrue("${it.path} has no entry to Net worth", !Regex("""(?i)net worth""").containsMatchIn(code(it).joinToString("\n").replace(Regex("""counted in the same total as net worth does"""), "")))
        }
    }
}
