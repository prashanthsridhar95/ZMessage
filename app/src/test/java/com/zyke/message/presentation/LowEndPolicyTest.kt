package com.zyke.message.presentation

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards what keeps the app usable on a budget phone (Redmi, POCO, Galaxy A0x): little memory, a weak GPU, a narrow
 * screen, large text, and a vendor that forces dark mode. Each rule is easy to break by accident and invisible on a
 * Pixel. See docs/LOWEND.md.
 */
class LowEndPolicyTest {

    /** Every presentation file, with its path (to report) and its text. */
    private fun presentation(): List<Pair<String, Sources.SourceFile>> = Sources.presentation("").files.map { it.path to it }

    private fun codeLines(file: Sources.SourceFile): List<String> = file.text.lines().map { it.substringBefore("//") }

    /** The paths of the files that declare the given symbols: an allow-list names what a file declares, not where it sits. */
    private fun declaredIn(symbols: Collection<String>): Set<String> = symbols.map { Sources.declaring(it).path }.toSet()

    /**
     * Looping animations keep the GPU and the CPU busy for as long as the screen is open. Every one must be switched off
     * by reduced motion, which lite mode implies (rememberReduceMotion reads LocalLite): the call or a line just before
     * it has to branch on that. Files that may loop are listed with why.
     */
    private val loopingAllowed = mapOf(
        "fun movingBorder" to "movingBorder: the light round the priority card; static outline when reduced",
        "fun JourneySheet" to "the journey scene's clouds and wheels; frozen when reduced",
        "fun MessageListSkeleton" to "the loading pulse; a still placeholder when reduced"
    )
    private val loopingAllowedPaths by lazy { declaredIn(loopingAllowed.keys) }

    @Test
    fun loopingAnimationsAreSwitchedOffByReducedMotionAndLiteMode() {
        val call = Regex("""rememberInfiniteTransition\(|infiniteRepeatable\(|InfiniteRepeatableSpec""")
        val gate = Regex("""\breduce(Motion)?\b|\bstill\b|\blite\b|LocalLite""")
        val offenders = presentation().flatMap { (rel, file) ->
            val lines = codeLines(file)
            lines.mapIndexedNotNull { i, line ->
                if (!call.containsMatchIn(line) || line.trimStart().startsWith("import ")) return@mapIndexedNotNull null
                when {
                    rel !in loopingAllowedPaths -> "$rel:${i + 1}: not on the allow-list (add it with a reason, gated by rememberReduceMotion)"
                    (maxOf(0, i - 6)..i).none { gate.containsMatchIn(lines[it]) } -> "$rel:${i + 1}: not gated by reduce motion / lite"
                    else -> null
                }
            }
        }
        assertTrue("Looping animations must be gated:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    /** Home's market row is static mini cards: nothing in the app uses a marquee, so there is nothing to gate. */
    @Test
    fun noMarquee() {
        val offenders = presentation().filter { (_, f) -> codeLines(f).any { it.contains("basicMarquee(") && !it.trimStart().startsWith("import ") } }.map { it.first }
        assertTrue("basicMarquee is not used (the market strip no longer scrolls by itself):\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    /** Blur and render effects are far too heavy for a weak GPU. */
    @Test
    fun noBlurOrRenderEffects() {
        val heavy = Regex("""\.blur\(|\bRenderEffect\b|BlurEffect|Modifier\.shadow\(""")
        // LinkSheet: the minimised web button is one small circle that is dragged around.
        val allowed = declaredIn(listOf("fun LinkSheet"))
        val offenders = presentation().filter { it.first !in allowed }.flatMap { (rel, f) ->
            codeLines(f).mapIndexedNotNull { i, line ->
                if (heavy.containsMatchIn(line) && !line.trimStart().startsWith("import ")) "$rel:${i + 1}: ${line.trim()}" else null
            }
        }
        assertTrue("Blur, render effects and shadows are not allowed (flat surfaces with a border are):\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    /** An off-screen layer costs a full-screen texture; the tour keeps the only one, and has a flat version for lite mode. */
    @Test
    fun offscreenLayersOnlyInTheTourSpotlightWhichHasALiteVersion() {
        val offenders = presentation().filter { it.first != Sources.declaring("fun TourHost").path }.flatMap { (rel, f) ->
            codeLines(f).mapIndexedNotNull { i, line -> if ("CompositingStrategy.Offscreen" in line) "$rel:${i + 1}" else null }
        }
        assertTrue("Offscreen compositing outside the tour:\n" + offenders.joinToString("\n"), offenders.isEmpty())
        val tour = Sources.declaring("fun TourHost").text
        assertTrue("The tour spotlight needs a lite version without Offscreen", "LocalLite" in tour && "if (lite)" in tour)
    }

    /** Lite mode reaches every screen that honours reduced motion because rememberReduceMotion reads it. */
    @Test
    fun liteImpliesReducedMotion() {
        val text = Sources.declaring("fun rememberReduceMotion").text
        assertTrue("rememberReduceMotion must include LocalLite", Regex("""fun rememberReduceMotion[\s\S]*?LocalLite""").containsMatchIn(text))
    }

    /** A fixed width wider than a 320 dp phone overflows it. Use fitWidthMax / widthIn(max = ...) instead. */
    @Test
    fun noFixedWidthWiderThanASmallPhone() {
        val fixed = Regex("""\.(width|requiredWidth|size|requiredSize)\((\d{3,})(\.\d+)?\.dp""")
        val offenders = presentation().flatMap { (rel, f) ->
            codeLines(f).mapIndexedNotNull { i, line ->
                val m = fixed.find(line)
                if (m != null && m.groupValues[2].toInt() > MAX_FIXED_DP) "$rel:${i + 1}: ${line.trim()}" else null
            }
        }
        assertTrue("Fixed sizes over $MAX_FIXED_DP dp overflow a 320 dp phone:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    /** The bottom tabs (Zyke Message's five, and the suite apps' three or four, all one `AppBottomBar`) share 320 to 411 dp: labels shrink to fit and follow text size only up to 1.3. */
    @Test
    fun bottomBarLabelsFitAndTheBarCapsTextSize() {
        val text = Sources.declaring("fun AppBottomBar").text
        assertTrue("an icon-only bar still names each place for TalkBack", "contentDescription = spoken" in text && "item.label" in text)
        assertTrue("the bar (and a badge's count) sits in ChromeScale", Regex("""ChromeScale\s*\{""").containsMatchIn(text))
    }

    /** Xiaomi, OPPO and Samsung can force dark mode on apps that do not opt out, which inverts the app's own colours. */
    @Test
    fun forceDarkIsOptedOut() {
        val theme = Sources.appText("src/main/res/values-v29/themes.xml")
        assertTrue("Theme.ZykeMessage must set android:forceDarkAllowed to false", Regex("""name="android:forceDarkAllowed">\s*false""").containsMatchIn(theme))
        assertTrue(Regex("""name="Theme\.ZykeMessage"""").containsMatchIn(theme))
    }

    /** The pretend phone only ever applies in developer mode and is kept out of every backup. */
    @Test
    fun theSimulatorNeedsDeveloperModeAndStaysOutOfBackups() {
        val main = Sources.declaring("class MainActivity").text
        assertTrue("the simulator profile must be gated by developer mode", Regex("""if \(developer\) pretend else""").containsMatchIn(main))
        val log = Sources.declaring("object DevLog").text
        assertTrue("the profile is stored in the developer preferences", "PREFS = \"developer\"" in log && "DEVICE" in log)
        val backup = Sources.declaring("object PrefsBackup").text
        assertTrue("developer and perf preferences are not backed up", "\"developer\"" in backup && "\"perf\"" in backup)
    }

    private companion object {
        const val MAX_FIXED_DP = 280
    }
}
