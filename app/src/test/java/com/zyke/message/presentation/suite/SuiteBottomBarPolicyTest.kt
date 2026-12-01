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
    fun theSharedBarIsTheMaterialNavigationBarUnderAHairlineWithTheChromeTextCap() {
        assertTrue("NavigationBar(" in bar && "NavigationBarItem(" in bar && "HorizontalDivider(" in bar)
        assertTrue("labels shrink to one line and follow the text size only up to the chrome cap", "ChromeScale {" in bar && "FitText(" in bar)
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
}
