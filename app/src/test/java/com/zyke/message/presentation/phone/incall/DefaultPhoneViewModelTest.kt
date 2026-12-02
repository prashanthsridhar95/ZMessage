package com.zyke.message.presentation.phone.incall

import com.zyke.message.domain.phone.incall.DefaultPhoneCopy
import com.zyke.message.domain.phone.incall.DemoInCall
import com.zyke.message.domain.phone.incall.DemoScenario
import com.zyke.message.domain.phone.incall.DialerRole
import com.zyke.message.domain.phone.incall.NoInCallRepository
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.Effect
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.Intent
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultPhoneViewModelTest {
    private class Role(var default: Boolean = false, var available: Boolean = true, var alerts: Boolean = true) : DialerRole {
        override fun isDefault() = default
        override fun isAvailable() = available
        override fun callAlertsAllowed() = alerts
    }

    private val role = Role()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(demo: Boolean = false, calls: com.zyke.message.domain.phone.incall.InCallRepository = NoInCallRepository) =
        DefaultPhoneViewModel(role, calls, demo)

    @Test fun startsWithTheRealStatusAndRequestsNothing() {
        val vm = viewModel()
        assertFalse(vm.state.value.isDefault)
        assertEquals(DefaultPhoneCopy.STATUS_NOT, vm.state.value.statusTitle)
    }

    @Test fun theRoleIsRequestedOnlyWhenTheButtonIsTapped() = runTest {
        val vm = viewModel()
        vm.onIntent(Intent.MakeDefault)
        assertEquals(Effect.LaunchRequest, vm.effects.first())
    }

    @Test fun nothingIsRequestedInTheDemoOrWhenThePhoneOffersNoChoice() = runTest {
        val demo = viewModel(demo = true)
        demo.onIntent(Intent.MakeDefault)
        role.available = false
        val none = viewModel()
        none.onIntent(Intent.MakeDefault)
        assertEquals(DefaultPhoneCopy.UNAVAILABLE, none.state.value.notice)
        none.onIntent(Intent.TestScreen)
        assertEquals(Effect.LaunchDemoCall, none.effects.first())
    }

    @Test fun anAnswerIsReadBackNeverAssumed() {
        val vm = viewModel()
        vm.onIntent(Intent.RequestAnswered)
        assertFalse(vm.state.value.isDefault)
        assertEquals(DefaultPhoneCopy.DECLINED, vm.state.value.notice)
        role.default = true
        vm.onIntent(Intent.RequestAnswered)
        assertTrue(vm.state.value.isDefault)
        assertNull(vm.state.value.notice)
    }

    @Test fun refreshReadsTheRoleAndTheAlertsAgain() {
        val vm = viewModel()
        role.default = true
        role.alerts = false
        vm.onIntent(Intent.Refresh)
        assertTrue(vm.state.value.isDefault)
        assertFalse(vm.state.value.alertsOn)
    }

    @Test fun notNowChangesNothingAndSaysSo() {
        val vm = viewModel()
        vm.onIntent(Intent.NotNow)
        assertEquals(DefaultPhoneCopy.DECLINED, vm.state.value.notice)
        assertFalse(vm.state.value.isDefault)
    }

    @Test fun theTestOpensAMadeUpCallUnlessARealOneLives() = runTest {
        val vm = viewModel()
        vm.onIntent(Intent.TestScreen)
        assertEquals(Effect.LaunchDemoCall, vm.effects.first())
        val live = DemoInCall { 1_000L }.also { it.start(DemoScenario.ONGOING) }
        val busy = viewModel(calls = live)
        busy.onIntent(Intent.TestScreen)
        assertEquals(DefaultPhoneCopy.CALL_IN_PROGRESS, busy.state.value.notice)
    }

    @Test fun theAlertSettingsOpenOnATap() = runTest {
        val vm = viewModel()
        vm.onIntent(Intent.OpenAlertSettings)
        assertEquals(Effect.OpenNotificationSettings, vm.effects.first())
    }
}
