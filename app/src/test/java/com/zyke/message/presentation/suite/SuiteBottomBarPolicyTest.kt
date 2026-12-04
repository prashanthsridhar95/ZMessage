package com.zyke.message.presentation.suite

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bottom navigation of Zyke Phone, Contacts and Calendar is Zyke Message's own bar (`AppBottomBar`), not a look-alike: one component, the app's
 * accent through `SuiteTheme`, a bar in the layout (content ends above it) and the floating button standing a fixed gap over it.
 */
class SuiteBottomBarPolicyTest {
    private val bar get() = Sources.declaring("fun AppBottomBar").code

    @Test
    fun theSharedBarIsAFloatingPillWithAGlidingHighlightAndTheChromeTextCap() {
        assertTrue("a pill lifted off the page", "PillShape" in bar && ".shadow(" in bar && "navigationBarsPadding()" in bar)
        assertTrue("the highlight glides on a spring", "animateDpAsState(" in bar && "motion.lively()" in bar)
        assertTrue("tabs for TalkBack, named and selectable", "Role.Tab" in bar && "selectableGroup()" in bar && "contentDescription = spoken" in bar)
        assertTrue("the count follows the text size only up to the chrome cap", "ChromeScale {" in bar)
        assertTrue("selecting fills the glyph through the motion funnel", "rememberMotion()" in Sources.declaring("fun AnimatedTabIcon").code)
    }

    @Test
    fun messagePhoneContactsAndCalendarAllUseIt() {
        assertTrue("Zyke Message", "AppBottomBar(" in Sources.declaring("fun MessageBottomBar").code)
        assertTrue("Zyke Phone", "AppBottomBar(" in Sources.declaring("fun PhoneScreen").code + Sources.declaring("fun PhoneBar").code)
        assertTrue("Zyke Contacts", "AppBottomBar(" in Sources.declaring("fun HomeBody").code)
        assertTrue("Zyke Calendar", "AppBottomBar(" in Sources.declaring("fun CalendarBar").code)
    }

    @Test
    fun theFloatingDockIsGoneAndNoSuiteAppHasItsOwnNavigationBar() {
        val suiteApps = listOf("phone", "contacts", "calendar", "suite").joinToString("\n") { Sources.presentation(it).code }
        assertFalse("SuiteDock", "SuiteDock" in suiteApps)
        assertFalse("aboveDock", "aboveDock" in suiteApps)
        assertFalse("a Material NavigationBar of its own", "NavigationBar(" in suiteApps)
    }

    @Test
    fun theButtonStandsAboveTheBarAndTheListsEndAboveIt() {
        val fab = Sources.presentation("suite").code.substringAfter("fun Modifier.aboveBar()").substringBefore("\n")
        assertTrue("the standard gap over the bar, no system inset (the bar already clears it)", "SuiteMetrics.fabGap" in fab && "navigationBarsPadding" !in fab)
        val bottom = Sources.declaring("fun suiteBottomInset").code
        assertTrue("content padding is a small breathing room, not a dock clearance", "SuiteMetrics.contentBottom" in bottom)
    }

    @Test
    fun everyBarIconIsDrawnInAFixed24dpBoxAndEveryDrawableItUsesIs24dp() {
        val bar = Sources.declaring("fun AnimatedTabIcon").code
        assertTrue("a fixed-size box and size-constrained glyphs", "Box(Modifier.size(ICON_SIZE)" in bar && Regex("""Modifier\.size\(ICON_SIZE\)\.graphicsLayer""").findAll(bar).count() == 2)
        assertTrue("the size is 24 dp", "ICON_SIZE = 24.dp" in Sources.declaring("fun AppBottomBar").code)
        val suiteIcons = Sources.declaring("object SuiteIcons").code
        val named = Regex("""val (\w+) = R\.drawable\.(\w+)""").findAll(suiteIcons).associate { it.groupValues[1] to it.groupValues[2] }
        val used = listOf("phone", "contacts", "calendar").flatMap { pkg ->
            Sources.presentation(pkg).code.lines().filter { "BottomBarItem(" in it }.flatMap { line ->
                Regex("""SuiteIcons\.(\w+)|viewIcon""").findAll(line).mapNotNull { named[it.groupValues[1]] }.toList()
            }
        } + listOf("Month", "Week", "Day", "Agenda", "Keypad", "Recents", "Star", "Search").mapNotNull { named[it] } +
            Regex("""R\.drawable\.(\w+)""").findAll(Sources.declaring("enum class AppTab").body("enum class AppTab")).map { it.groupValues[1] }.toList()
        assertTrue("found the bar drawables", used.size >= 14)
        used.distinct().forEach { name ->
            val xml = Sources.appText("src/main/res/drawable/$name.xml")
            assertTrue("$name is 24 x 24 dp", """android:width="24dp"""" in xml && """android:height="24dp"""" in xml)
            assertTrue("$name has a 24 x 24 viewport", """android:viewportWidth="24"""" in xml && """android:viewportHeight="24"""" in xml)
        }
    }
}
