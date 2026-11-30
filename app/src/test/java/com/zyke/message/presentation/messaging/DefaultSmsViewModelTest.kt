package com.zyke.message.presentation.messaging

import com.zyke.message.domain.messaging.DefaultAppCopy
import com.zyke.message.domain.messaging.InMemoryMessagingSettings
import com.zyke.message.domain.messaging.SmsRole
import com.zyke.message.presentation.messaging.DefaultSmsContract.Effect
import com.zyke.message.presentation.messaging.DefaultSmsContract.Intent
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
class DefaultSmsViewModelTest {
    private class Role(var default: Boolean = false, var available: Boolean = true) : SmsRole {
        override fun isDefault() = default
        override fun isAvailable() = available
    }

    private val role = Role()
    private val settings = InMemoryMessagingSettings()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(demo: Boolean = false) = DefaultSmsViewModel(role, settings, demo)

    @Test fun startsWithTheRealStatus_andRequestsNothing() {
        val vm = viewModel()
        assertFalse(vm.state.value.isDefault)
        assertEquals(DefaultAppCopy.STATUS_NOT, vm.state.value.statusTitle)
    }

    @Test fun theRequestGoesOutOnlyWhenTheButtonIsTapped() = runTest {
        val vm = viewModel()
        vm.onIntent(Intent.MakeDefault)
        assertEquals(Effect.LaunchRequest, vm.effects.first())
    }

    @Test fun anAnswerIsReadBack_neverAssumed() {
        val vm = viewModel()
        vm.onIntent(Intent.RequestAnswered)
        assertFalse(vm.state.value.isDefault)
        assertEquals(DefaultAppCopy.DECLINED, vm.state.value.notice)
        role.default = true
        vm.onIntent(Intent.RequestAnswered)
        assertTrue(vm.state.value.isDefault)
        assertNull(vm.state.value.notice)
    }

    @Test fun resumeFollowsAChangeMadeInAndroidSettings() {
        val vm = viewModel()
        role.default = true
        vm.onIntent(Intent.Refresh)
        assertEquals(DefaultAppCopy.STATUS_IS, vm.state.value.statusTitle)
        role.default = false
        vm.onIntent(Intent.Refresh)
        assertFalse(vm.state.value.isDefault)
    }

    @Test fun aPhoneWithoutTheRoleSaysSoAndAsksNothing() {
        role.available = false
        val vm = viewModel()
        vm.onIntent(Intent.MakeDefault)
        assertEquals(DefaultAppCopy.UNAVAILABLE, vm.state.value.notice)
    }

    @Test fun demoModeNeverAsks() {
        val vm = viewModel(demo = true)
        vm.onIntent(Intent.MakeDefault)
        assertNull(vm.state.value.notice)
    }

    @Test fun lockScreenTextIsOffUntilChosen_andPicturesAreCounted() {
        val vm = viewModel()
        assertFalse(vm.state.value.showTextOnLockScreen)
        vm.onIntent(Intent.SetShowTextOnLockScreen(true))
        assertTrue(vm.state.value.showTextOnLockScreen)
        settings.notePictureReceived()
        assertEquals("1 picture or group message could not be opened. Zyke cannot open these yet.", vm.state.value.picturesWarning)
        vm.onIntent(Intent.ClearPictures)
        assertEquals("", vm.state.value.picturesWarning)
    }
}
