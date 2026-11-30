package com.zyke.message.presentation.home

import com.zyke.message.domain.balance.BalanceRequest
import com.zyke.message.domain.balance.BalanceSendResult
import com.zyke.message.domain.balance.BalanceSender
import com.zyke.message.domain.balance.InMemoryBalanceCheck
import com.zyke.message.domain.balance.RequestStatus
import com.zyke.message.presentation.home.BalanceCheckContract.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class BalanceCheckViewModelTest {
    private class Sender(var result: BalanceSendResult = BalanceSendResult.QUEUED) : BalanceSender {
        val sent = mutableListOf<Triple<String, String, String>>()
        override fun send(requestKey: String, number: String, text: String): BalanceSendResult {
            sent += Triple(requestKey, number, text)
            return result
        }
    }

    private val repository = InMemoryBalanceCheck()
    private val sender = Sender()
    private fun viewModel() = BalanceCheckViewModel(repository, sender, io = Dispatchers.Unconfined)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun theChoicesAreSavedAndShown() {
        val model = viewModel()
        model.onIntent(Intent.SetSkipConfirm("hdfc", true))
        assertTrue("hdfc" in model.state.value.skipConfirm)
        model.onIntent(Intent.SetSkipConfirm("hdfc", false))
        assertFalse("hdfc" in model.state.value.skipConfirm)
        model.onIntent(Intent.SaveUan("100123456789"))
        assertEquals("100123456789", model.state.value.uan)
    }

    @Test fun aRequestStartedByHandIsRecorded() {
        val model = viewModel()
        model.onIntent(Intent.RecordRequest(BalanceRequest("acct", 1_000L, RequestStatus.SENT)))
        assertEquals(RequestStatus.SENT, model.state.value.requests["acct"]?.status)
    }

    @Test fun sendingGoesThroughThePortAndAnswersWhatHappened() = runTest {
        val model = viewModel()
        assertEquals(BalanceSendResult.QUEUED, model.send("acct", "9212357123", "BAL"))
        sender.result = BalanceSendResult.TOO_SOON
        assertEquals(BalanceSendResult.TOO_SOON, model.send("acct", "9212357123", "BAL"))
        assertEquals(2, sender.sent.size)
        assertEquals(Triple("acct", "9212357123", "BAL"), sender.sent.first())
    }
}
