package com.zyke.message.presentation.suite

import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteCopy
import com.zyke.message.domain.suite.SuiteIconState
import com.zyke.message.domain.suite.SuiteIcons
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteNavigator
import com.zyke.message.domain.suite.SuiteOpenResult
import com.zyke.message.presentation.suite.SuiteContract.Effect
import com.zyke.message.presentation.suite.SuiteContract.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SuiteViewModelTest {
    /** An icon controller that holds a shown/hidden choice per app and can be told to refuse. */
    private class FakeIcons(var refuse: Boolean = false) : SuiteIcons {
        val shown = mutableMapOf(SuiteApps.PHONE to true, SuiteApps.CONTACTS to false, SuiteApps.CALENDAR to false)
        var writes = 0

        override fun state(app: SuiteApps): SuiteIconState = when {
            !app.iconCanBeHidden -> SuiteIconState.SHOWN
            shown[app] == true -> SuiteIconState.SHOWN
            else -> SuiteIconState.HIDDEN
        }

        override fun setShown(app: SuiteApps, shown: Boolean): Boolean {
            writes++
            if (refuse) return false
            this.shown[app] = shown
            return true
        }

        override fun reconcile() = Unit
    }

    private class FakeNavigator(var result: SuiteOpenResult = SuiteOpenResult.OPENED_IN_SUITE, var accounts: Boolean = true) : SuiteNavigator {
        val opened = mutableListOf<SuiteApps>()
        var accountsOpened = 0

        override fun open(link: SuiteLink): SuiteOpenResult = result

        override fun openApp(app: SuiteApps): SuiteOpenResult { opened += app; return result }

        override fun openAccountSettings(): Boolean { accountsOpened++; return accounts }
    }

    private val icons = FakeIcons()
    private val navigator = FakeNavigator()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(demo: Boolean = false) = SuiteViewModel(icons, navigator, demo, io = UnconfinedTestDispatcher())

    @Test fun startsWithTheFourAppsAsThePhoneReportsThem() {
        val rows = viewModel().state.value.rows
        assertEquals(SuiteApps.entries, rows.map { it.app })
        assertEquals(SuiteIconState.SHOWN, rows.first { it.app == SuiteApps.MESSAGES }.icon)
        assertEquals(SuiteIconState.HIDDEN, rows.first { it.app == SuiteApps.CONTACTS }.icon)
    }

    @Test fun messagesIsNeverSwitchableOrOpenable_andAnUnfinishedAppIsNeitherToggledNorOpened() {
        val rows = viewModel().state.value.rows.associateBy { it.app }
        assertFalse(rows.getValue(SuiteApps.MESSAGES).canToggle)
        assertFalse(rows.getValue(SuiteApps.MESSAGES).canOpen)
        assertTrue(rows.getValue(SuiteApps.MESSAGES).shown)
        // Nothing is ready yet in this foundation; once a feature flips its flag the rule is the same, so it is stated on the app.
        for (app in listOf(SuiteApps.PHONE, SuiteApps.CONTACTS, SuiteApps.CALENDAR)) assertEquals(app.ready, rows.getValue(app).canOpen)
    }

    @Test fun theSwitchWritesToThePhoneAndThePageShowsWhatThePhoneSays() {
        val vm = viewModel()
        vm.onIntent(Intent.IconSwitched(SuiteApps.CONTACTS, true))
        assertEquals(1, icons.writes)
        assertEquals(SuiteIconState.SHOWN, vm.state.value.rows.first { it.app == SuiteApps.CONTACTS }.icon)
    }

    @Test fun aRefusalLeavesTheIconAsItWasAndSaysSo() = runTest {
        icons.refuse = true
        val vm = viewModel()
        vm.onIntent(Intent.IconSwitched(SuiteApps.CONTACTS, true))
        assertEquals(SuiteIconState.HIDDEN, vm.state.value.rows.first { it.app == SuiteApps.CONTACTS }.icon)
        assertEquals(Effect.ShowMessage(SuiteCopy.ICON_FAILED), vm.effects.first())
    }

    @Test fun demoModeChangesNoIcon() {
        val vm = viewModel(demo = true)
        vm.onIntent(Intent.IconSwitched(SuiteApps.PHONE, false))
        assertEquals(0, icons.writes)
        assertTrue(vm.state.value.demo)
    }

    @Test fun refreshReadsThePhoneAgain() {
        val vm = viewModel()
        icons.shown[SuiteApps.CALENDAR] = true
        vm.onIntent(Intent.Refresh)
        assertEquals(SuiteIconState.SHOWN, vm.state.value.rows.first { it.app == SuiteApps.CALENDAR }.icon)
    }

    @Test fun openAsksTheNavigatorAndSaysWhenItCannot() = runTest {
        val vm = viewModel()
        vm.onIntent(Intent.OpenTapped(SuiteApps.PHONE))
        assertEquals(listOf(SuiteApps.PHONE), navigator.opened)
        navigator.result = SuiteOpenResult.UNAVAILABLE
        vm.onIntent(Intent.OpenTapped(SuiteApps.CALENDAR))
        assertEquals(Effect.ShowMessage(SuiteCopy.OPEN_FAILED), vm.effects.first())
    }

    @Test fun theAccountsButtonOpensThePhonesAccountSettings() = runTest {
        val vm = viewModel()
        vm.onIntent(Intent.AccountsTapped)
        assertEquals(1, navigator.accountsOpened)
        navigator.accounts = false
        vm.onIntent(Intent.AccountsTapped)
        assertEquals(Effect.ShowMessage(SuiteCopy.ACCOUNTS_FAILED), vm.effects.first())
    }

    @Test fun eachRowSpeaksItsStatus() {
        val rows = viewModel().state.value.rows.associateBy { it.app }
        assertEquals("This is the app you are in", rows.getValue(SuiteApps.MESSAGES).status)
        assertEquals(SuiteCopy.status(SuiteApps.CONTACTS, SuiteIconState.HIDDEN), rows.getValue(SuiteApps.CONTACTS).status)
    }
}
