package com.zyke.message.presentation.suite

import com.zyke.message.domain.contacts.ContactPresentation
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.presentation.theme.SuiteColors
import com.zyke.message.presentation.theme.SuitePalette
import com.zyke.message.presentation.theme.contrastRatio
import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Zyke suite design language (docs/SUITE_DESIGN.md) as invariants: the shared components use tokens only, every tap says what it is,
 * motion goes through the funnel, nothing is stateful or business-aware, and every public component is documented. The palette itself is
 * checked for contrast in every app and mode. Components are named by a symbol they declare, so splitting a file keeps the rules true.
 */
class SuiteDesignPolicyTest {
    private val symbols = arrayOf(
        "object SuiteTheme", "object PebbleShape", "fun SuiteIcon", "fun SuiteAvatar", "fun SuiteDock", "fun SuiteTopBar", "fun SuiteTray",
        "fun SuiteActionButton", "fun SuiteKey", "fun SuiteChip", "fun SuiteFab", "fun SuiteEmptyState"
    )
    private val components by lazy { Sources.declaringAll(*symbols).files }

    private fun lines(file: Sources.SourceFile) = file.code.lines()

    private fun hits(pattern: Regex): List<String> = components.flatMap { f ->
        lines(f).mapIndexedNotNull { i, line -> if (pattern.containsMatchIn(line)) "${f.path}:${i + 1}: ${line.trim()}" else null }
    }

    @Test
    fun componentsUseTokensNotLiteralColoursOrOneOffFonts() {
        val offenders = hits(Regex("""Color\.(Black|White)\b|\bColor\(\s*0x|FontFamily\(|Font\(R\.font"""))
        assertTrue("Suite components read SuiteTheme.colors and the theme's type:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun everyTapIsALabelledControlWithARole() {
        components.forEach { file ->
            val rows = lines(file)
            rows.forEachIndexed { i, line ->
                val window = rows.subList(i, minOf(rows.size, i + 5)).joinToString(" ")
                if (".tappable(" in line) assertTrue("${file.path}:${i + 1}: tappable without onClickLabel", "onClickLabel =" in window)
                if (".selectable(" in line || "combinedClickable(" in line) {
                    assertTrue("${file.path}:${i + 1}: a tap without a role", "role = Role." in window)
                }
                assertTrue("${file.path}:${i + 1}: use tappable / selectable (they carry the role)", ".clickable(" !in line)
            }
            if (file.code.contains(".tappable(") || file.code.contains(".selectable(") || file.code.contains("combinedClickable(")) {
                assertTrue("${file.path}: a tappable component speaks its own description", "contentDescription =" in file.code)
            }
        }
    }

    @Test
    fun motionGoesThroughTheFunnelAndNothingLoopsOrCastsAShadow() {
        val forbidden = hits(
            Regex("""(?<![\w.])(tween|spring|snap|keyframes)\s*[(<]|rememberInfiniteTransition|infiniteRepeatable|Modifier\.shadow\(|\.blur\(|RenderEffect""")
        )
        assertTrue("Specs come from rememberMotion(); the suite is flat:\n" + forbidden.joinToString("\n"), forbidden.isEmpty())
        components.forEach { file ->
            val rows = lines(file)
            rows.forEachIndexed { i, line ->
                if (Regex("""\banimate\w*AsState\(""").containsMatchIn(line)) {
                    val window = rows.subList(i, minOf(rows.size, i + 4)).joinToString(" ")
                    assertTrue("${file.path}:${i + 1}: an animation without motion.tween/snappy/gentle", "motion." in window)
                }
            }
        }
    }

    @Test
    fun componentsAreStatelessAndKnowNothingOfTheApp() {
        val offenders = hits(
            Regex("""mutableStateOf|rememberSaveable|ViewModel|AppContainer|ZykeMessagesApplication|rememberCoroutineScope|Repository|\.container\b""")
        )
        assertTrue("Components take values and callbacks; MVI stays in the screens:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun textGoesThroughTheMoneyAwareText() {
        val plain = components.filter { "androidx.compose.material3.Text" in it.text }.map { it.path }
        assertTrue("Import com.zyke.message.presentation.common.Text: $plain", plain.isEmpty())
    }

    @Test
    fun everyPublicComponentIsDocumentedWithAKdocAndInTheDesignDoc() {
        val doc = Sources.text("docs/SUITE_DESIGN.md")
        val publicFun = Regex("""(?m)^(@Composable\s+)?fun (Suite\w+|Modifier\.aboveDock|rememberSuite\w+|suiteTopInset|suiteBottomInset)\(""")
        components.forEach { file ->
            val rows = file.text.lines()
            rows.forEachIndexed { i, row ->
                if (publicFun.containsMatchIn(row)) {
                    val before = rows.take(i).takeLastWhile { it.isNotBlank() }
                    assertTrue("${file.path}:${i + 1}: a public component needs a KDoc", before.any { it.trim().endsWith("*/") })
                    val name = publicFun.find(row)!!.groupValues[2].removePrefix("Modifier.")
                    assertTrue("$name is missing from docs/SUITE_DESIGN.md", name in doc)
                }
            }
        }
        listOf("SuiteTheme", "PebbleShape", "SuiteColors", "SuiteMetrics", "SuiteType", "SuiteIcons").forEach {
            assertTrue("$it is missing from docs/SUITE_DESIGN.md", it in doc)
        }
    }

    @Test
    fun theLanguageIsDocumentedWithItsMocks() {
        val doc = Sources.text("docs/SUITE_DESIGN.md")
        val mocks = listOf(
            "phone-keypad-empty", "phone-keypad-typed", "phone-recents", "phone-favourites", "contacts-list", "contacts-detail",
            "calendar-month", "calendar-week", "calendar-day", "calendar-agenda"
        )
        mocks.forEach { assertTrue("$it.png is not shown in docs/SUITE_DESIGN.md", "design/suite/$it.png" in doc) }
    }

    // ---- palette

    private fun palettes(): List<Triple<String, String, SuiteColors>> = SuiteApps.entries.flatMap { app ->
        listOf(
            Triple(app.id, "light", SuitePalette.colors(app, dark = false, black = false)),
            Triple(app.id, "dark", SuitePalette.colors(app, dark = true, black = false)),
            Triple(app.id, "black", SuitePalette.colors(app, dark = true, black = true))
        )
    }

    @Test
    fun everyTextPairReadsAtFourAndAHalfToOne() {
        val failures = palettes().flatMap { (app, mode, c) ->
            listOf(
                "ink on paper" to contrastRatio(c.ink, c.paper), "ink on tray" to contrastRatio(c.ink, c.tray),
                "ink on key" to contrastRatio(c.ink, c.key), "muted on paper" to contrastRatio(c.muted, c.paper),
                "muted on tray" to contrastRatio(c.muted, c.tray), "muted on key" to contrastRatio(c.muted, c.key),
                "accent ink on paper" to contrastRatio(c.accentInk, c.paper), "accent ink on tray" to contrastRatio(c.accentInk, c.tray),
                "accent ink on wash" to contrastRatio(c.accentInk, c.wash), "accent ink on strong wash" to contrastRatio(c.accentInk, c.washStrong),
                "label on accent" to contrastRatio(c.onAccent, c.accent), "dock ink on dock" to contrastRatio(c.dockInk, c.dock),
                "label on dock accent" to contrastRatio(c.dockOnAccent, c.dockAccent), "danger on tray" to contrastRatio(c.danger, c.tray)
            ).filter { it.second < TEXT_RATIO }.map { "$app $mode ${it.first}: ${it.second}" }
        }
        assertTrue("Text pairs below 4.5:1:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun glyphsAndFillsReadAtThreeToOne() {
        val failures = palettes().flatMap { (app, mode, c) ->
            listOf(
                "accent on paper" to contrastRatio(c.accent, c.paper), "dock accent on dock" to contrastRatio(c.dockAccent, c.dock)
            ).filter { it.second < GRAPHIC_RATIO }.map { "$app $mode ${it.first}: ${it.second}" }
        }
        assertTrue("Fills below 3:1:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun theAvatarTintsReadAndMatchTheDomainsCount() {
        assertEquals(ContactPresentation.TINT_COUNT, SuitePalette.tintCount)
        (0 until SuitePalette.tintCount).forEach { i ->
            val t = SuitePalette.tint(i)
            assertTrue("tint $i light", contrastRatio(t.lightInk, t.lightFill) >= TEXT_RATIO)
            assertTrue("tint $i dark", contrastRatio(t.darkInk, t.darkFill) >= TEXT_RATIO)
        }
        assertEquals("an index outside the range wraps", SuitePalette.tint(1), SuitePalette.tint(1 + SuitePalette.tintCount))
    }

    @Test
    fun eachAppHasItsOwnAccentAndTheModesDiffer() {
        val accents = SuiteApps.entries.map { SuitePalette.colors(it, dark = false, black = false).accent }
        assertEquals("one accent per app", accents.size, accents.toSet().size)
        SuiteApps.entries.forEach { app ->
            val light = SuitePalette.colors(app, dark = false, black = false)
            val dark = SuitePalette.colors(app, dark = true, black = false)
            val black = SuitePalette.colors(app, dark = true, black = true)
            assertTrue(light.paper != dark.paper && dark.paper != black.paper)
            assertEquals("true black is pure black", 0f, black.paper.red + black.paper.green + black.paper.blue, 0f)
        }
    }

    private companion object {
        const val TEXT_RATIO = 4.5f
        const val GRAPHIC_RATIO = 3f
    }
}
