package com.zyke.message.presentation

import com.zyke.message.domain.dialer.DialerPreferences
import com.zyke.message.domain.dialer.InMemoryDialerPreferences
import com.zyke.message.domain.dialer.WhatsAppApp
import com.zyke.message.presentation.dialer.DialerContract.Effect
import com.zyke.message.presentation.dialer.DialerContract.Intent
import com.zyke.message.presentation.dialer.DialerViewModel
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
class DialerViewModelTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(
        installed: List<WhatsAppApp> = listOf(WhatsAppApp.WHATSAPP),
        prefs: DialerPreferences = InMemoryDialerPreferences(),
        sim: String? = "in",
        locale: String? = "US"
    ) = DialerViewModel(prefs, { installed }, sim, locale)

    private fun DialerViewModel.type(text: String) = text.forEach { onIntent(Intent.Digit(it)) }

    @Test fun theChipStartsOnTheRememberedCountryThenTheSimThenTheLanguage() {
        assertEquals("IN", vm().state.value.country.iso)
        assertEquals("GB", vm(sim = "gb").state.value.country.iso)
        assertEquals("US", vm(sim = "", locale = "US").state.value.country.iso)
        assertEquals("IN", vm(sim = null, locale = null).state.value.country.iso)
        assertEquals("AE", vm(prefs = InMemoryDialerPreferences(iso = "AE"), sim = "gb").state.value.country.iso)
    }

    @Test fun typingBuildsTheDisplayAndEnablesSubmitOnceThePlausible() {
        val vm = vm()
        assertFalse(vm.state.value.canSubmit)
        vm.type("98765")
        assertEquals("98765", vm.state.value.display)
        assertFalse(vm.state.value.canSubmit)
        vm.type("43210")
        assertEquals("98765 43210", vm.state.value.display)
        assertTrue(vm.state.value.canSubmit)
        vm.onIntent(Intent.Backspace)
        assertEquals("98765 4321", vm.state.value.display)
        assertTrue(vm.state.value.canSubmit)
    }

    @Test fun onlyPadKeysAreTypedAndTheLengthIsBounded() {
        val vm = vm()
        vm.onIntent(Intent.Digit('a'))
        vm.onIntent(Intent.Digit('+'))
        assertEquals("", vm.state.value.digits)
        vm.type("1".repeat(40))
        assertEquals(24, vm.state.value.digits.length)
    }

    @Test fun backspaceDeletesOneAndClearEmptiesTheNumber() {
        val vm = vm()
        vm.type("1234567")
        vm.onIntent(Intent.Backspace)
        assertEquals("123456", vm.state.value.digits)
        vm.onIntent(Intent.Clear)
        assertEquals("", vm.state.value.digits)
        assertEquals("", vm.state.value.display)
        // Nothing to delete is not an error.
        vm.onIntent(Intent.Backspace)
        vm.onIntent(Intent.Clear)
        assertEquals("", vm.state.value.digits)
    }

    @Test fun aLongPressOnZeroPutsAPlusInFrontOnceAndAPlusNumberKeepsItsOwnCountry() {
        val vm = vm()
        vm.onIntent(Intent.Plus)
        assertEquals("+", vm.state.value.digits)
        vm.type("14155552671")
        assertEquals("+1 415 555 2671", vm.state.value.display)
        assertTrue(vm.state.value.canSubmit)
        // A second long press on 0 types a 0: the plus is already there.
        vm.onIntent(Intent.Plus)
        assertEquals("+141555526710", vm.state.value.digits)
        // A number typed without one gets it in front.
        val other = vm()
        other.type("919876543210")
        other.onIntent(Intent.Plus)
        assertEquals("+919876543210", other.state.value.digits)
    }

    @Test fun pasteReplacesTheNumberWithItsDigitsAndIgnoresATextWithNone() {
        val vm = vm()
        vm.type("123")
        vm.onIntent(Intent.Paste("Call +91 98765-43210 x12"))
        assertEquals("+919876543210", vm.state.value.digits)
        assertEquals("+91 98765 43210", vm.state.value.display)
        vm.onIntent(Intent.Paste("nothing to see"))
        assertEquals("+919876543210", vm.state.value.digits)
    }

    @Test fun pickingACountryChangesTheCodeKeepsTheNumberAndIsRemembered() {
        val prefs = InMemoryDialerPreferences()
        val vm = vm(prefs = prefs)
        vm.type("4155552671")
        vm.onIntent(Intent.OpenCountries)
        assertTrue(vm.state.value.choosingCountry)
        vm.onIntent(Intent.PickCountry("us"))
        assertFalse(vm.state.value.choosingCountry)
        assertEquals("US", vm.state.value.country.iso)
        assertEquals("US", prefs.countryIso())
        assertEquals("415 555 2671", vm.state.value.display)
        assertTrue(vm.state.value.canSubmit)
        vm.onIntent(Intent.PickCountry("zz"))
        assertEquals("US", vm.state.value.country.iso)
        vm.onIntent(Intent.OpenCountries)
        vm.onIntent(Intent.CloseCountries)
        assertFalse(vm.state.value.choosingCountry)
    }

    @Test fun submitOpensTheChatInTheOneInstalledApp() = runTest {
        val vm = vm()
        vm.type("9876543210")
        vm.onIntent(Intent.Submit)
        assertEquals(Effect.LaunchWhatsApp("https://wa.me/919876543210", "com.whatsapp"), vm.effects.first())
    }

    @Test fun submitWithTooFewDigitsDoesNothing() = runTest {
        val vm = vm()
        vm.type("98765")
        vm.onIntent(Intent.Submit)
        vm.onIntent(Intent.Dismiss)
        assertEquals(Effect.Dismiss, vm.effects.first())
        assertFalse(vm.state.value.choosingApp)
    }

    @Test fun withBothAppsInstalledItAsksOnceAndRemembersTheChoice() = runTest {
        val prefs = InMemoryDialerPreferences()
        val both = listOf(WhatsAppApp.WHATSAPP, WhatsAppApp.BUSINESS)
        val vm = vm(installed = both, prefs = prefs)
        vm.type("9876543210")
        vm.onIntent(Intent.Submit)
        assertTrue(vm.state.value.choosingApp)
        assertEquals(both, vm.state.value.installed)
        vm.onIntent(Intent.ChooseApp(WhatsAppApp.BUSINESS))
        assertEquals(WhatsAppApp.BUSINESS, prefs.app())
        assertEquals(Effect.LaunchWhatsApp("https://wa.me/919876543210", "com.whatsapp.w4b"), vm.effects.first())
        // Next time it does not ask.
        val again = vm(installed = both, prefs = prefs)
        again.type("9876543210")
        again.onIntent(Intent.Submit)
        assertFalse(again.state.value.choosingApp)
        assertEquals(Effect.LaunchWhatsApp("https://wa.me/919876543210", "com.whatsapp.w4b"), again.effects.first())
    }

    @Test fun typingAgainClosesTheAppQuestion() {
        val vm = vm(installed = listOf(WhatsAppApp.WHATSAPP, WhatsAppApp.BUSINESS))
        vm.type("9876543210")
        vm.onIntent(Intent.Submit)
        assertTrue(vm.state.value.choosingApp)
        vm.onIntent(Intent.Backspace)
        assertFalse(vm.state.value.choosingApp)
    }

    @Test fun withNeitherAppInstalledTheBrowserLinkIsOpenedWithAPlainMessage() = runTest {
        val vm = vm(installed = emptyList())
        vm.type("9876543210")
        vm.onIntent(Intent.Submit)
        val first = vm.effects.first()
        assertTrue(first is Effect.ShowMessage)
        val message = (first as Effect.ShowMessage).text
        assertTrue("WhatsApp is not installed" in message && "9876" !in message)
    }

    @Test fun theBrowserEffectFollowsTheMessageWithoutAPackage() = runTest {
        val vm = vm(installed = emptyList())
        vm.type("9876543210")
        vm.onIntent(Intent.Submit)
        // Two effects, in order: the message, then the link with no package.
        val flow = vm.effects
        val message = flow.first()
        assertTrue(message is Effect.ShowMessage)
        val rest = flow.first()
        assertEquals(Effect.LaunchWhatsApp("https://wa.me/919876543210", null), rest)
    }

    @Test fun dismissAsksTheScreenToClose() = runTest {
        val vm = vm()
        vm.onIntent(Intent.Dismiss)
        assertEquals(Effect.Dismiss, vm.effects.first())
    }
}
