package com.zyke.message.presentation

import androidx.compose.ui.graphics.Color
import com.zyke.message.presentation.theme.SemanticColors
import com.zyke.message.presentation.theme.contrastRatio
import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards the "dark mode text is black" class of bug: colours chosen for one theme only. */
class ThemeHygieneTest {

    /** Files (named by a symbol they declare) that may use literal colours, and why. Everything else must use MaterialTheme / AppColors tokens. */
    private val allowed = mapOf(
        "object YearCardImage" to "shareable PNG drawn with its own fixed palette, independent of the theme",
        "fun BankLogoTile" to "a card is drawn white-on-gradient in both themes: white ink, a gold chip and a dark scrim behind the footer",
        "class SheetHost" to "Color.Black scrim behind a sheet, a dimmer in both modes",
        "fun JourneySheet" to "illustrations: lit windows and aircraft dots are drawn art",
        "fun MessageRow" to "white tile behind brand logos; white letter on deep monogram fills",
        "object ChartColors" to "category hues, used only as fills/dots, never text",
        "fun PlanCard" to "category fills, never text",
        "fun CalendarPage" to "calendar kind dots, never text",
        "fun inkOn" to "black or white text on an event colour the calendar provider chose: it must read on any colour, in either theme",
        "fun CardDialog" to "colour swatches preview the card gradient, which is the same in both themes; white tick and A as on CardFace",
    )

    /** Packages that may use literal colours: the theme itself. */
    private val allowedPackages = listOf("theme")
    private val allowedPaths by lazy {
        allowed.keys.map { Sources.declaring(it).path }.toSet() + allowedPackages.flatMap { pkg -> Sources.presentation(pkg).files.map { it.path } }
    }

    private val forbidden = Regex("""Color\.(Black|White)\b|\bColor\(\s*0x""")

    @Test
    fun noLiteralColoursOutsideTheAllowList() {
        val offenders = Sources.presentation("").files.flatMap { f ->
            if (f.path in allowedPaths) emptyList()
            else f.text.lines().mapIndexedNotNull { i, line ->
                if (!line.trimStart().startsWith("//") && forbidden.containsMatchIn(line)) "${f.path}:${i + 1}: ${line.trim()}" else null
            }
        }
        assertTrue(
            "Literal colours found; use MaterialTheme.colorScheme or AppColors (or add the file (by a symbol it declares) to the allow-list with a reason):\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty()
        )
    }

    @Test
    fun semanticColoursReadAsTextOnTheirSurface() {
        val lightSurface = Color(0xFFFFFBFE)
        val darkSurface = Color(0xFF1C1B1F)
        listOf("success" to SemanticColors.light.success, "warning" to SemanticColors.light.warning,
            "danger" to SemanticColors.light.danger, "info" to SemanticColors.light.info).forEach { (n, c) ->
            assertTrue("light $n ${contrastRatio(c, lightSurface)}", contrastRatio(c, lightSurface) >= 4.5f)
        }
        listOf("success" to SemanticColors.dark.success, "warning" to SemanticColors.dark.warning,
            "danger" to SemanticColors.dark.danger, "info" to SemanticColors.dark.info).forEach { (n, c) ->
            assertTrue("dark $n ${contrastRatio(c, darkSurface)}", contrastRatio(c, darkSurface) >= 4.5f)
        }
    }

    @Test
    fun everyDayColourResourceHasANightValue() {
        val name = Regex("""<color name="([^"]+)">""")
        val day = name.findAll(Sources.appText("src/main/res/values/colors.xml")).map { it.groupValues[1] }.toSet()
        val night = name.findAll(Sources.appText("src/main/res/values-night/colors.xml")).map { it.groupValues[1] }.toSet()
        // Palette entries that are fixed on purpose (the brand accent).
        val fixed = setOf("zyke_accent")
        val missing = day.filter { it !in night && it !in fixed }
        assertTrue("colours without a values-night value: $missing", missing.isEmpty())
    }
}
