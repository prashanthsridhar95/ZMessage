package com.zyke.message.presentation

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keeps the app's motion calm and in one place (docs/DESIGN.md): nothing loops, every animation spec comes from the
 * Motion tokens, and the reduce-motion / lite switch sits in the one function everything goes through. It scans the
 * motion package and the shared components, which every screen is built from; screens are brought under the same rule
 * wave by wave.
 */
class MotionPolicyTest {

    private fun code(file: Sources.SourceFile): List<String> =
        file.text.lines().map { it.substringBefore("//") }.filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("/*") }

    /** The text of the file that declares [symbol] (`"fun SwipeActions"`): a component is named by what it declares, not by where it sits. */
    private fun text(symbol: String) = Sources.declaring(symbol).text
    private fun file(symbol: String) = Sources.declaring(symbol)

    /** The files that declare the given symbols; every scope list below names symbols so that moving or renaming a file keeps it valid. */
    private fun scope(symbols: List<String>): List<Sources.SourceFile> = Sources.declaringAll(*symbols.toTypedArray()).files

    private fun motionFiles(): List<Sources.SourceFile> = Sources.presentation("motion").files

    /** The shared components every screen is made of, plus the shell that moves tabs, pages and sheets, and Home (the reference screen). */
    private val shared: List<Sources.SourceFile> by lazy { scope(listOf(
        "class ScrubState", "fun FintechCard", "class PageHost", "class SheetHost", "fun AdaptiveSheet", "class MaskedSnackbarData",
        "class Choice", "class Responsive", "fun PillSwitch", "fun EmptyState", "fun CardHeader",
        "fun FormSheet", "fun ErrorState", "fun AppRoot", "fun HomeScreen", "fun HomeQuickActions", "fun BudgetCalendarSheet",
        // Home's summary page, its sheets and its trip sheets, split off HomeScreen (phase 8).
        "fun SummaryPage", "fun HomeSheets", "fun TripSheets", "fun RecentRow", "fun rememberMarkPaid",
        "fun MessageListSkeleton", "fun AttentionStrip", "object Spacing",
        // Messages (wave B1): the list, the row anatomy, the swipe, the bars and the detail sheet.
        "fun MessagesScreen", "fun MessageList", "fun MessageItem",
        "fun MessageRow", "fun SwipeActions", "fun SlidingTabIndicator",
        "fun InboxModeBar", "fun QuickFilterTabs", "fun BarIcon",
        "fun MessageDetailSheet", "class MergeDragState", "fun GenericCard",
        "fun OtpCard", "fun TransactionCard", "fun LifeCard",
        "fun FastTagCard", "fun ScheduledPaymentCard", "fun SendersList",
        "fun ThreadSheet", "fun UnderlineTabs",
        // Settings, Search, onboarding and the empty / error / loading pages (wave B5).
        "fun SettingsHub", "fun SettingsRoute", "fun SearchPage", "fun highlighted", "fun SearchField",
        "fun LoadingState", "fun ConfirmDialog", "fun LearnMore", "fun OnboardingHero", "fun PermissionGate",
        "fun WelcomeBack", "fun TourHost", "fun TourPreview", "class TourRegistry"
    )) }

    /** The Insights tab (every file under dashboard/) and the year in review, brought under the same rules in wave B3. */
    private val insights: List<Sources.SourceFile> by lazy { Sources.presentation("dashboard").files + file("fun YearPage") }

    /** The Bills tab and the pages beside it (reminders, goals, calendar, budget calendar), brought under the same rules in wave B4. */
    private val bills: List<Sources.SourceFile> by lazy {
        scope(listOf("fun BillsPage", "fun BillsSection", "class PlanActionHandler", "class Tone", "fun GoalsContent", "fun GoalDialog", "fun PaidBillsLink", "fun CalendarPage", "fun Group", "fun SlideSwap"))
    }

    /** Files that may call tween/spring/snap themselves, and why. */
    private val rawSpecsAllowed = mapOf(
        "fun rememberMotion" to "the funnel: the only place a spec is built, and it returns instant ones when reduced",
        "fun movingBorder" to "movingBorder: the light round the priority card, a loop that is a faint static outline when reduced (LowEndPolicyTest)"
    )
    private val rawSpecsAllowedPaths by lazy { rawSpecsAllowed.keys.map { file(it).path }.toSet() }

    private val loop = Regex("""rememberInfiniteTransition|infiniteRepeatable|InfiniteRepeatableSpec|repeatMode|RepeatMode|rememberInfinite""")
    private val rawSpec = Regex("""(?<![\w.])(tween|spring|snap|keyframes)\s*[(<]""")
    private val animationApi = Regex("""\banimate\w*AsState\b|\bAnimatable\(|\bAnimatedVisibility\(|\bAnimatedContent\(|\bupdateTransition\(|\banimateItem\(""")

    @Test
    fun theMotionPackageNeverLoops() {
        val offenders = motionFiles().flatMap { f ->
            code(f).mapIndexedNotNull { i, line ->
                if (!line.trimStart().startsWith("import ") && loop.containsMatchIn(line)) "${f.name}:${i + 1}: ${line.trim()}" else null
            }
        }
        assertTrue("Motion is one-shot; no looping animation in the motion package:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun sharedComponentsDoNotLoopEither() {
        val offenders = (shared + insights + bills).filter { it.path !in rawSpecsAllowedPaths }.flatMap { f ->
            code(f).mapIndexedNotNull { i, line ->
                if (!line.trimStart().startsWith("import ") && loop.containsMatchIn(line)) "${f.path}:${i + 1}: ${line.trim()}" else null
            }
        }
        assertTrue("Shared components must not loop:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun animationSpecsComeFromTheMotionTokens() {
        val motionPaths = motionFiles().map { it.path }.toSet()
        val files = motionFiles() + (shared + insights + bills).filter { it.path !in motionPaths }
        val offenders = files.filter { it.path !in rawSpecsAllowedPaths }.flatMap { file ->
            code(file).mapIndexedNotNull { i, line ->
                if (!line.trimStart().startsWith("import ") && rawSpec.containsMatchIn(line)) "${file.path}:${i + 1}: ${line.trim()}" else null
            }
        }
        assertTrue(
            "Use rememberMotion().tween / snappy / gentle / exit (tokens in the motion package) instead of a raw spec, or add the file (by a symbol it declares) to the allow-list with a reason:\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty()
        )
    }

    @Test
    fun insightsSwapContentThroughTheMotionFunnel() {
        val rawSwap = Regex("""(?<![\w.])(Crossfade|AnimatedContent)\s*\(""")
        val motionPaths = motionFiles().map { it.path }.toSet()
        val offenders = (insights + bills.filter { it.path !in motionPaths }).flatMap { f ->
            code(f).mapIndexedNotNull { i, line ->
                if (!line.trimStart().startsWith("import ") && rawSwap.containsMatchIn(line)) "${f.path}:${i + 1}: ${line.trim()}" else null
            }
        }
        assertTrue("Use CrossfadeContent / CrossfadeKeyed (motion package) instead of a raw Crossfade or AnimatedContent:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun insightsCardsAreTonalCardsWithOneHeader() {
        // DashboardSections is where the settings-style SectionCard itself lives.
        val sections = file("fun SectionCard").path
        val offenders = insights.filter { it.path != sections }.flatMap { f ->
            code(f).mapIndexedNotNull { i, line ->
                if (Regex("""(?<![\w.])SectionCard\s*\(""").containsMatchIn(line)) "${f.path}:${i + 1}: ${line.trim()}" else null
            }
        }
        assertTrue("Insights cards are InsightCard (FintechCard + CardHeader), not the settings SectionCard:\n" + offenders.joinToString("\n"), offenders.isEmpty())
        val kit = text("fun InsightCard")
        assertTrue("InsightCard must start with a CardHeader", "CardHeader(title" in kit && "FintechCard(" in kit)
    }

    @Test
    fun insightsChartsAreSizedFromTheirWidthNotAFixedHeight() {
        val fixed = Regex("""\.height\(\s*(\d{3})\.dp\s*\)""")
        val offenders = insights.flatMap { f ->
            code(f).mapIndexedNotNull { i, line ->
                // A date picker is a dialog's body, not a chart.
                if (fixed.containsMatchIn(line) && "DateRangePicker" !in line) "${f.path}:${i + 1}: ${line.trim()}" else null
            }
        }
        assertTrue("Size a chart with ChartBox (aspect of its width), not a fixed height of 100 dp or more:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun everyInsightsChartHasATextAlternativeThatHonoursHiddenAmounts() {
        val offenders = insights.filter { f ->
            val text = code(f).joinToString("\n")
            ("Canvas(" in text || "drawWithCache" in text) && "contentDescription" !in text
        }.map { it.path }
        assertTrue("A chart needs a contentDescription (a spoken summary): $offenders", offenders.isEmpty())
        val unmasked = insights.filter { f ->
            val text = code(f).joinToString("\n")
            Regex("""contentDescription\s*=[^\n]*rupees\(""").containsMatchIn(text) &&
                "privateSpeech" !in text && "maskSpoken" !in text && "hidden" !in text
        }.map { it.path }
        assertTrue("Spoken amounts must be masked while hidden (privateSpeech / AmountMasker.maskSpoken): $unmasked", unmasked.isEmpty())
    }

    @Test
    fun theMotionFunnelHonoursReducedMotionAndLite() {
        val funnel = text("object Motion")
        assertTrue("rememberMotion must read rememberReduceMotion", Regex("""fun rememberMotion[\s\S]*?rememberReduceMotion\(\)""").containsMatchIn(funnel))
        assertTrue("every spec must be instant when reduced", Regex("""if \(reduced\) snap\(\)""").findAll(funnel).count() >= 3)
        assertTrue("transitions must be none when reduced", "EnterTransition.None" in funnel && "ExitTransition.None" in funnel)
    }

    @Test
    fun everyAnimatingFileInTheMotionPackageIsGatedByTheFunnel() {
        val offenders = motionFiles().filter { f ->
            f.name != "Motion.kt" && code(f).any { animationApi.containsMatchIn(it) || it.contains("animateTo(") } &&
                code(f).none { it.contains("rememberMotion()") || it.contains("rememberReduceMotion()") }
        }.map { it.name }
        assertTrue("These animate without asking rememberMotion(): $offenders", offenders.isEmpty())
    }

    @Test
    fun hapticsFollowTheSettingAndStayInOnePlace() {
        val haptics = text("class Haptics")
        assertTrue("Haptics must check the setting before every call", Regex("""if \(enabled\)""").findAll(haptics).count() >= 2)
        val hapticsPath = file("class Haptics").path
        val offenders = Sources.presentation("").files
            .filter { it.path != hapticsPath && code(it).any { l -> l.contains("performHapticFeedback(") } }.map { it.name }
        assertTrue("Call rememberHaptics() instead of performHapticFeedback directly (it respects the setting): $offenders", offenders.isEmpty())
    }

    @Test
    fun theEntranceIsBoundedAndPlaysOnce() {
        val text = text("class EnterGate")
        assertTrue("the entrance must consult the gate", "gate.shouldAnimate(index)" in text)
        assertTrue("the gate must survive rotation", "rememberSaveable" in text)
        assertTrue("the stagger is capped", "STAGGER_CAP = 8" in Sources.domain("motion").text)
    }

    /**
     * Messages (docs/DESIGN.md, Messages): rows dip on press and share one anatomy, the list animates through the tokens,
     * the swipe ticks at its threshold, comes back at once when motion is reduced, and a screen reader gets its actions.
     */
    @Test
    fun messageRowsAndSwipesFollowTheMessagesRules() {
        val row = text("fun MessageRow")
        assertTrue("every row dips on press", "pressFeedback(source)" in row && "val RowTile = 48.dp" in row)
        assertTrue("a row carries the swipe's screen-reader actions", "LocalRowCustomActions" in row && "customActions" in row)
        val swipe = text("fun SwipeActions")
        assertTrue("the swipe ticks at its threshold", "haptics.tick()" in swipe && "snapshotFlow" in swipe)
        assertTrue("the swipe returns at once when motion is reduced", "motion.reduced" in swipe && "snapTo(SwipeToDismissBoxValue.Settled)" in swipe)
        assertTrue("the swipe offers the actions to TalkBack", "CustomAccessibilityAction" in swipe)
        assertTrue("the swipe takes its colours from the theme", "primaryContainer" in swipe && "secondaryContainer" in swipe)
        val list = text("fun MessageList")
        assertTrue("rows move with the item motion", "itemMotion()" in list && "animateItem(" !in list)
        assertTrue("the first rows enter once", "enterOnce(gate" in list)
        assertTrue("no spring is left on the row", "animateContentSize" !in text("fun MessageItem"))
        val screen = text("fun MessagesScreen")
        assertTrue("loading, list and empty crossfade", "CrossfadeContent(body" in screen && "rememberEnterGate()" in screen)
        assertTrue("the Messages tabs slide their line with the tab token", "Motion.TAB_MS" in text("fun SlidingTabIndicator"))
        val detail = Sources.around("fun MessageDetailSheet").text
        assertTrue("deleting an entry asks first and gives the firmer buzz", "haptics.reject()" in detail && "AlertDialog(" in detail)
        assertTrue("a payment's rules are the payee's, with an equal-width scope choice", "PayeeRulesGroup(" in detail && "SegmentedChoice(" in detail && "TransactionRules." in detail)
    }

    /**
     * Bills and Calendar (docs/DESIGN.md, Bills and Calendar): one hero, rows on the shared anatomy with equal-width actions,
     * the mark-paid beat and its Paid group, a collapsible chevron that turns once, the calendar's direction-aware paging, day
     * cells that dip and speak, and destructive deletes that ask first and buzz.
     */
    @Test
    fun billsAndCalendarFollowTheBillsRules() {
        val page = text("fun BillsPage")
        assertTrue("the hero is first and only", "BillsHero(" in page && page.indexOf("BillsHero(") < page.indexOf("\"reminders\""))
        assertTrue("the first cards enter once", "enterOnce(gate" in page && "itemMotion()" in page)
        assertTrue("rows that come and go use the column animation", "AnimatedColumnItems(open" in page && "AnimatedColumnItems(paidLines" in page)
        assertTrue("a paid bill gets a beat then moves", "settling" in page && "haptics.tick()" in page && "markPaid(item)" in page)
        assertTrue("one empty voice", "No bills due" in page && "EmptyState(" in page)
        val kit = text("fun BillsSection")
        assertTrue("the hero is the tonal hero with a count-up and a revealed bar", "Tonal.Hero" in kit && "AnimatedAmount(" in kit && "ProgressReveal(" in kit)
        assertTrue("the status chip crossfades and the check scales in once", "CrossfadeKeyed(" in kit && "scaleIn(" in kit)
        assertTrue("the chevron turns with a token spec", "rotationZ" in kit && "Motion.QUICK_MS" in kit)
        assertTrue("a row dips on press and keeps its role", "pressFeedback(source)" in kit && "Role.Button" in kit)
        assertTrue("a delete asks first and gives the firmer buzz", "haptics.reject()" in kit && "AlertDialog(" in kit)
        assertTrue("a bill row is the shared PlanRow with a logo tile and a fitted amount", "PlanRow(" in kit && "MerchantChip(" in kit && "RowAmount(" in kit)
        val actions = text("class PlanActionHandler")
        assertTrue("actions are equal-width cells that stack when narrow", "ResponsiveRow(" in actions && ".cell()" in actions && "FlowRow(" !in actions)
        val group = text("fun Group")
        assertTrue("a group opens through AppearVisibility and its chevron turns", "AppearVisibility(expanded)" in group && "ChevronTurn(expanded)" in group && "AnimatedVisibility(" !in group)
        val calendar = text("fun CalendarPage")
        assertTrue("the month grid slides in the direction of time", "SlideSwap(" in calendar && "CalendarPaging.direction" in calendar)
        assertTrue("the title crossfades by month", "CrossfadeKeyed(month" in calendar)
        assertTrue("paging ticks", "haptics.tick()" in calendar)
        assertTrue("a swipe turns the page past a threshold, horizontally only", "detectHorizontalDragGestures" in calendar && "CalendarPaging.swipe(" in calendar)
        assertTrue("a day cell dips, fades its fill and speaks", "pressFeedback(source)" in calendar && "animateColorAsState" in calendar && "CalendarPaging.spoken(" in calendar && "Role.Button" in calendar)
        assertTrue("the dots are capped", "CalendarPaging.dots(" in calendar)
        assertTrue("an empty day is the shared empty state", "EmptyState(\"A free day\"" in calendar)
        val dialogs = text("fun GoalDialog") + calendar
        assertTrue("goals, reminders and events confirm before deleting", Regex("ConfirmDelete\\(").findAll(dialogs).count() >= 3)
        val slide = text("fun SlideSwap")
        assertTrue("the slide asks the funnel and is instant when reduced", "rememberMotion()" in slide && "motion.reduced" in slide)
    }

    @Test
    fun billsAndCalendarUseTokensNotOneOffSpacing() {
        val oneOff = Regex("""(?:padding|spacedBy|RoundedCornerShape|width|size)\((?:[a-z]+ = )?(?:10|13|14|18|22)\.dp""")
        val offenders = listOf("fun BillsPage", "fun BillsSection", "class Tone", "fun GoalsContent", "fun CalendarPage").flatMap { rel ->
            code(file(rel)).mapIndexedNotNull { i, line ->
                if (oneOff.containsMatchIn(line)) "$rel:${i + 1}: ${line.trim()}" else null
            }
        }
        assertTrue("Use Spacing / Radius tokens instead of 10, 13, 14, 18 or 22 dp one-offs:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun everyTimeSeriesChartScrubsThroughTheOneSharedModifier() {
        val charts = listOf(
            "fun TrendChart", "fun LineTrend", "fun IncomeExpenseCard", "fun ForecastCard",
            "fun MonthlySummaryCard", "fun YearPage", "fun StockSheet"
        )
        val own = Regex("""detectHorizontalDragGestures|detectDragGestures|detectTapGestures""")
        charts.forEach { rel ->
            val text = code(file(rel)).joinToString("\n")
            assertTrue("$rel must scrub with chartScrub(...)", "chartScrub(" in text && "ScrubTooltip(" in text)
            assertTrue("$rel must not keep its own touch code for a chart", !own.containsMatchIn(text))
        }
        val scrub = text("class ScrubState")
        assertTrue("a touch must select at once and a vertical drag must go to the page", "awaitFirstDown" in scrub && "touchSlop" in scrub && "cancelled" in scrub)
        assertTrue("TalkBack gets Previous / Next", "Previous $" in scrub && "Next $" in scrub)
        assertTrue("the tooltip is flat: no shadow", "shadow(" !in scrub)
    }

    /** Ask Zyke: the thinking dots appear once through the funnel and never loop, the list follows the newest bubble instantly when motion is reduced. */
    @Test
    fun theAskChatMovesOnlyThroughTheFunnelAndNeverLoops() {
        val bubbles = code(file("class ChatActions")).joinToString("\n")
        val page = code(file("fun AskZykePage")).joinToString("\n")
        assertTrue("the dots ask rememberMotion() and fade in once", "rememberMotion()" in bubbles && "motion.tween<Float>(" in bubbles && "animateFloatAsState(" in bubbles)
        assertTrue("Thinking is said in words", "\"Thinking…\"" in bubbles)
        listOf(bubbles, page).forEach { assertTrue("no loop in the chat", !loop.containsMatchIn(it) && !rawSpec.containsMatchIn(it)) }
        assertTrue("the list jumps instead of gliding when motion is reduced", "if (motion.reduced) listState.scrollToItem(target) else listState.animateScrollToItem(target)" in page)
        assertTrue("the page title row takes quiet actions", "entry.actions" in text("class PageHost"))
    }

    @Test
    fun theWhatsAppDialerMovesOnlyThroughTheFunnelAndNeverLoops() {
        val dialer = Sources.presentation("dialer").files + file("class DialerSheetActivity") + file("fun DialerSettingsSection")
        assertTrue("the dialer files exist", dialer.size >= 6)
        dialer.forEach { f ->
            val text = code(f).joinToString("\n")
            assertTrue("${f.name} loops", !loop.containsMatchIn(text))
            assertTrue("${f.name} builds its own spec", !rawSpec.containsMatchIn(text))
            assertTrue("${f.name} animates by itself", !animationApi.containsMatchIn(text))
        }
        val sheet = code(file("fun DialerSheet")).joinToString("\n")
        // A key dips through the press-feedback funnel and ticks through the haptics funnel; the sheet's own slide is Material's.
        assertTrue("keys use pressFeedback and Haptics", "pressFeedback(source, pressedScale = Motion.PRESSED_SCALE)" in sheet && "rememberHaptics()" in sheet && "haptics.tick()" in sheet && "haptics.longPress()" in sheet)
        // The window has no animation of its own, so the launcher never flashes.
        val activity = text("class DialerSheetActivity")
        assertTrue("overridePendingTransition(0, 0)" in activity && "overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)" in activity)
        val theme = Sources.appText("src/main/res/values/themes.xml")
        assertTrue("<item name=\"android:windowAnimationStyle\">@null</item>" in theme && "windowIsTranslucent" in theme)
    }
}
