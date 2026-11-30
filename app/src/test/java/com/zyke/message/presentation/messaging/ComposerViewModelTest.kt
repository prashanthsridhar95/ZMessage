package com.zyke.message.presentation.messaging

import com.zyke.message.domain.messaging.ComposeDraft
import com.zyke.message.domain.messaging.DeleteMessagesUseCase
import com.zyke.message.domain.messaging.IncomingSms
import com.zyke.message.domain.messaging.SendProblem
import com.zyke.message.domain.messaging.SendSmsUseCase
import com.zyke.message.domain.messaging.SendState
import com.zyke.message.domain.messaging.SimChoice
import com.zyke.message.domain.messaging.SmsOutbox
import com.zyke.message.domain.messaging.SmsProviderWriter
import com.zyke.message.domain.messaging.SmsRole
import com.zyke.message.presentation.messaging.ComposerContract.Effect
import com.zyke.message.presentation.messaging.ComposerContract.Intent
import com.zyke.message.presentation.messaging.ComposerContract.Mode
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
class ComposerViewModelTest {
    private class Writer(var default: Boolean) : SmsProviderWriter {
        val deleted = ArrayList<Long>()
        val states = ArrayList<SendState>()
        override fun isDefault() = default
        override fun insertIncoming(sms: IncomingSms) = -1L
        override fun insertOutgoing(address: String, body: String, dateMillis: Long, subscriptionId: Int) = 11L
        override fun updateOutgoing(rowId: Long, state: SendState): Boolean { states += state; return true }
        override fun markAddressRead(address: String) = 0
        override fun markRead(rowId: Long) = true
        override fun delete(rowIds: List<Long>): Int { deleted += rowIds; return rowIds.size }
        override fun deleteAddress(address: String) = 0
        override fun insertPlaceholder(address: String, text: String, dateMillis: Long) = -1L
    }

    private class Outbox(var allowed: Boolean = true) : SmsOutbox {
        val sent = ArrayList<Pair<String, String>>()
        override fun canSend() = allowed
        override fun sims() = emptyList<SimChoice>()
        override fun send(number: String, body: String, rowId: Long, subscriptionId: Int): Boolean { sent += number to body; return true }
    }

    private class Role(var default: Boolean) : SmsRole {
        override fun isDefault() = default
        override fun isAvailable() = true
    }

    private val writer = Writer(default = true)
    private val outbox = Outbox()
    private val role = Role(default = true)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(demo: Boolean = false) =
        ComposerViewModel(SendSmsUseCase(writer, outbox, demo), DeleteMessagesUseCase(writer), role, demo, io = Dispatchers.Unconfined)

    @Test fun typingKeepsTheCounterAndClearsAProblem() {
        val vm = viewModel()
        vm.onIntent(Intent.OpenThread("9876543210"))
        vm.onIntent(Intent.BodyChanged("a".repeat(150)))
        assertEquals("150/160 · 1 part", vm.state.value.counter)
        assertTrue(vm.state.value.canSend)
    }

    @Test fun sendGoesToTheOpenConversationOnly_andClearsTheBox() {
        val vm = viewModel()
        vm.onIntent(Intent.OpenThread("9876543210"))
        vm.onIntent(Intent.BodyChanged("on my way"))
        vm.onIntent(Intent.Send)
        assertEquals(listOf("9876543210" to "on my way"), outbox.sent)
        assertEquals("", vm.state.value.body)
        assertFalse(vm.state.value.sending)
    }

    @Test fun anEmptyDraftIsRefusedWithAReason() {
        val vm = viewModel()
        vm.onIntent(Intent.OpenNew(ComposeDraft("9876543210", "")))
        vm.onIntent(Intent.Send)
        assertEquals(SendProblem.EMPTY_TEXT, vm.state.value.problem)
        assertTrue(outbox.sent.isEmpty())
    }

    @Test fun notTheDefaultAppSendsNothingAndPointsToTheDefaultPage() = runTest {
        role.default = false
        writer.default = false
        val vm = viewModel()
        vm.onIntent(Intent.OpenThread("9876543210"))
        vm.onIntent(Intent.BodyChanged("hi"))
        vm.onIntent(Intent.Send)
        assertEquals(Effect.OpenDefaultPage, vm.effects.first())
        assertTrue(outbox.sent.isEmpty())
        assertFalse(vm.state.value.canSend)
    }

    @Test fun demoModeSendsNothing() {
        val vm = viewModel(demo = true)
        vm.onIntent(Intent.OpenNew(ComposeDraft("9876543210", "hi")))
        vm.onIntent(Intent.Send)
        assertTrue(outbox.sent.isEmpty())
    }

    @Test fun aNewMessageClosesWhenQueued_andAForwardOpensItWithTheWords() {
        val vm = viewModel()
        vm.onIntent(Intent.Forward("see you at 6"))
        assertEquals(Mode.NEW, vm.state.value.mode)
        assertEquals("see you at 6", vm.state.value.body)
        vm.onIntent(Intent.RecipientChanged("98765 43210"))
        vm.onIntent(Intent.Send)
        assertEquals(Mode.CLOSED, vm.state.value.mode)
        assertEquals(listOf("9876543210" to "see you at 6"), outbox.sent)
    }

    @Test fun retryResendsAndRemovesTheFailedRow() {
        val vm = viewModel()
        vm.onIntent(Intent.Retry(rowId = 5, address = "9876543210", body = "again"))
        assertEquals(listOf("9876543210" to "again"), outbox.sent)
        assertEquals(listOf(5L), writer.deleted)
    }

    @Test fun refreshFollowsTheRole() {
        role.default = false
        val vm = viewModel()
        assertFalse(vm.state.value.isDefault)
        role.default = true
        vm.onIntent(Intent.Refresh)
        assertTrue(vm.state.value.isDefault)
    }

    @Test fun theContactPickerGivesANormalisedNumber() {
        val vm = viewModel()
        vm.onIntent(Intent.OpenNew())
        vm.onIntent(Intent.ContactPicked("+91 98765-43210"))
        assertEquals("+919876543210", vm.state.value.recipient)
    }
}
