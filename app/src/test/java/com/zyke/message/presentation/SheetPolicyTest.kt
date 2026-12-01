package com.zyke.message.presentation

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Big content = page, small = sheet": a bare [AppBottomSheet] has no way to become a page, so it is only for the
 * compact pickers and confirmations listed here. Anything else goes through AdaptiveSheet / FormSheet, which turn a
 * sheet that would not fit into an AppPage.
 */
class SheetPolicyTest {

    private val compact = mapOf(
        "fun AppBottomSheet" to "the primitive itself",
        "fun AdaptiveSheet" to "the helper that wraps it",
        "fun FilterSheet" to "a partial-height list of choices",
        "fun PictureSource" to "two-way choice",
        "fun LinkSheet" to "the in-app web view, which has its own full-height behaviour",
        "fun BudgetSheet" to "BudgetSheet: one bar and a few lines",
        "fun DialerSheet" to "the dial pad: the whole screen of its own transparent activity, a pad of fixed size that scrolls; there is no page to become",
        "fun CountryPickerSheet" to "a short searchable list of calling codes in a list that scrolls inside the sheet"
    )

    /** The paths of the files that declare the compact sheets: the list names what a file declares, so a move keeps it valid. */
    private val compactPaths by lazy { compact.keys.map { Sources.declaring(it).path }.toSet() }

    @Test
    fun bareSheetsAreOnlyUsedForCompactContent() {
        val offenders = Sources.presentation("").files.flatMap { f ->
            if (f.path in compactPaths) emptyList()
            else f.text.lines().mapIndexedNotNull { i, line ->
                if (Regex("""\bAppBottomSheet\(""").containsMatchIn(line)) "${f.path}:${i + 1}" else null
            }
        }
        assertTrue(
            "Use AdaptiveSheet (big content becomes a page) or add the sheet to the compact list with a reason:\n" + offenders.joinToString("\n"),
            offenders.isEmpty()
        )
    }

    @Test
    fun sheetsAreNotGivenAFixedHeight() {
        val fixed = Regex("""SHEET_HEIGHT|AppBottomSheet[^\n]*\.height\(\s*\d+\.dp""")
        val offenders = Sources.presentation("").files.filter { f -> f.text.lines().any { fixed.containsMatchIn(it) } }.map { it.name }
        assertTrue("Fixed sheet heights break small phones and large fonts: $offenders", offenders.isEmpty())
    }
}
