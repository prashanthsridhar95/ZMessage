package com.zyke.message.presentation.suite

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertTrue
import org.junit.Test

/** Touch feedback in Phone, Contacts and Calendar (docs/SUITE_DESIGN.md, section 7d): everything goes through the Haptics funnel, bursts are thinned, nothing is silent by accident. */
class SuiteHapticsPolicyTest {
    private val apps = listOf("phone", "contacts", "calendar", "suite")
    private val feedback = Regex("""rememberHaptics\(|tappable\(|pressFeedback\(|suitePress\(|rememberTick\(|SuiteChip\(|SuiteActionButton\(|SuiteGlyphButton\(""")

    /** Files whose raw clickables are quiet on purpose: they only open or reveal something and carry their own press feedback. */
    private val quiet = setOf("TimeGridView.kt")

    @Test
    fun everyFileWithATouchTargetUsesTheFeedbackHelpers() {
        val touch = Regex("""\.clickable\(|combinedClickable\(|\.toggleable\(|toggleRow\(""")
        val offenders = apps.flatMap { Sources.presentation(it).files }
            .filter { "/incall/" !in it.path && "/recording/" !in it.path && it.name !in quiet }
            .filter { touch.containsMatchIn(it.code) && !feedback.containsMatchIn(it.code) }.map { it.name }
        assertTrue("These files have touch targets and no tick, press dip or haptic helper (use tappable, pressFeedback or rememberHaptics): $offenders", offenders.isEmpty())
    }

    @Test
    fun switchesAndToggleRowsTick() {
        listOf("CalendarSheets.kt", "CalendarSettingsPage.kt", "EventEditorPage.kt", "SuitePage.kt").forEach { name ->
            val file = Sources.presentation("").files.first { it.name == name }
            assertTrue("$name: a switch row ticks", "haptics.tick()" in file.text)
        }
    }

    @Test
    fun theCalendarTicksOnEveryFifteenMinuteStepAndConfirmsTheDrop() {
        val blocks = Sources.declaring("fun moveByLongPress").text
        assertTrue("moving ticks when the block lands on a new step", "next.span != latest?.span" in blocks && "drag.onTick()" in blocks)
        val grid = Sources.declaring("fun createByDragging").text
        assertTrue("creating ticks on each step", "next.span != latest?.span" in grid)
        assertTrue("a drop confirms", "haptics.confirm()" in grid)
        val month = Sources.presentation("calendar").files.first { it.name == "MonthView.kt" }.text
        assertTrue("a day ticks, a long press buzzes", "haptics.tick()" in month && "haptics.longPress()" in month)
    }

    @Test
    fun tabChangesTickAndABurstOfTicksIsThinned() {
        assertTrue("the bottom bar ticks on a change of place", "haptics.tick()" in Sources.declaring("fun AppBottomBar").text)
        val haptics = Sources.declaring("class Haptics").text
        assertTrue("ticks are rate limited, a confirm is not", "HapticRate" in haptics && "fun confirm()" in haptics)
        assertTrue("glyph buttons tick", "tick = true" in Sources.declaring("fun SuiteGlyphButton").text)
    }
}
