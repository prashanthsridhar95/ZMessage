package com.zyke.message.presentation

import com.zyke.message.domain.tour.TourAnchor
import com.zyke.message.domain.tour.TourPage
import com.zyke.message.domain.tour.TourTab
import com.zyke.message.domain.tour.Tours
import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keeps the guided tour honest as the app changes. Anchors are how the tour points at real elements; if one is removed
 * from a screen, or two screens claim the same one, the tour would point at nothing, so these scans fail the build.
 */
class TourPolicyTest {
    private fun presentation(): List<Pair<String, String>> = Sources.presentation("").files.map { it.path to it.text }
    private val tourPaths by lazy { Sources.presentation("tour").files.map { it.path }.toSet() }

    private fun code(text: String) = text.lines().filterNot { it.trim().startsWith("//") || it.trim().startsWith("*") || it.trim().startsWith("/*") }

    @Test fun everyAnchorIsAttachedToExactlyOneElement() {
        val files = presentation()
        val problems = TourAnchor.entries.mapNotNull { anchor ->
            val uses = files.sumOf { (_, text) -> code(text).count { Regex("""\bTourAnchor\.${anchor.name}\b""").containsMatchIn(it) } }
            if (uses != 1) "${anchor.name} is used $uses times (must be exactly once)" else null
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun anchorsAreRegisteredThroughTheModifier() {
        val used = presentation().filter { it.first !in tourPaths }.sumOf { (_, text) -> Regex("""\.tourAnchor\(""").findAll(text).count() }
        assertTrue("no Modifier.tourAnchor( call sites found", used >= 20)
    }

    @Test fun everyStepPointsAtAnAnchorThatExists() {
        val used = presentation().joinToString("\n") { it.second }
        Tours.full().forEach { step ->
            listOfNotNull(step.anchor, step.fallbackAnchor).forEach {
                assertTrue("${step.id}: ${it.name} is not attached to any element", "TourAnchor.${it.name}" in used)
            }
        }
    }

    @Test fun listsThatHoldTourTargetsAreScrollableByTheTour() {
        val text = presentation().joinToString("\n") { it.second }
        listOf(TourTab.HOME, TourTab.ACCOUNTS, TourTab.INSIGHTS, TourTab.BILLS).forEach {
            assertTrue("TourScroll(TourTab.${it.name}, ...) missing", "TourScroll(TourTab.${it.name}," in text)
        }
    }

    @Test fun settingsPagesMapToRealSettingsGroups() {
        val screen = Sources.declaring("enum class SettingsGroup").text
        val enumBody = screen.substringAfter("enum class SettingsGroup").substringBefore("\n}")
        val groups = Regex("""^\s*([A-Z_]+)\(""", RegexOption.MULTILINE).findAll(enumBody).map { it.groupValues[1] }.toSet()
        TourPage.entries.mapNotNull { it.settingsGroup }.forEach { assertTrue("Settings has no group $it", it in groups) }
    }

    @Test fun theOverlayUsesOnlyThemeColoursAndTheMoneyAwareText() {
        val forbidden = Regex("""Color\.(Black|White)\b|\bColor\(\s*0x""")
        presentation().filter { it.first in tourPaths }.forEach { (name, text) ->
            code(text).forEachIndexed { i, line ->
                assertTrue("$name:${i + 1} uses a colour literal", !forbidden.containsMatchIn(line))
                assertTrue("$name:${i + 1} uses Material's Text", line.trim() != "import androidx.compose.material3.Text")
                assertTrue("$name:${i + 1} uses a bare AppBottomSheet", !Regex("""\bAppBottomSheet\(""").containsMatchIn(line))
            }
        }
    }

    @Test fun theScrimComesFromTheTheme() {
        val host = Sources.declaring("fun TourHost").text
        assertTrue(host.contains("colorScheme.scrim"))
    }

    @Test fun theOverlayIsAccessible() {
        val host = Sources.declaring("fun TourHost").text
        listOf("paneTitle", "liveRegion", "clearAndSetSemantics", "contentDescription", "rememberMotion", "isTouchExplorationEnabled", "BackHandler").forEach {
            assertTrue("TourHost should use $it", it in host)
        }
    }

    @Test fun tourStateIsLeftOutOfBackups() {
        val prefs = Sources.declaring("object PrefsBackup").text
        assertTrue(prefs.substringAfter("EXCLUDED = setOf(").substringBefore(")").contains("\"tour_state\""))
    }

    @Test fun theTourIsMountedInTheAppShellAboveSheetsAndPages() {
        val shell = Sources.declaring("fun AppRoot").text
        val tour = shell.indexOf("TourHost(")
        assertTrue(tour > 0)
        assertTrue("TourHost must be drawn after the pages and sheets", tour > shell.indexOf("SheetHostLayer(sheetHost)"))
        assertTrue("TourHost must be drawn before the snackbar", tour < shell.indexOf("PrivateSnackbarHost("))
    }

    @Test fun theAddEntryAnchorLivesOnTheOneAddButton() {
        val actions = Sources.declaring("fun HomeQuickActions").text
        assertTrue("HOME_ADD is on the Add entry button, once", Regex("""FloatingActionButton\([\s\S]{0,120}tourAnchor\(TourAnchor\.HOME_ADD\)""").containsMatchIn(actions))
        assertTrue("the Ask AI button carries no anchor", "TourAnchor.HOME_ADD" !in actions.substringBefore("onClick = onAdd"))
    }

    @Test fun theAskZykePageAddsNoTourAnchor() {
        Sources.presentation("ai").files.forEach { assertTrue("${it.path} must not anchor the tour", "tourAnchor" !in it.text) }
    }
}
