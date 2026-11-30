package com.zyke.message.presentation.ai

import com.zyke.message.domain.ai.AiFailure
import com.zyke.message.domain.ai.AiFeature
import com.zyke.message.domain.ai.AskGroup
import com.zyke.message.domain.ai.AskMetric
import com.zyke.message.domain.ai.AskOutcome
import com.zyke.message.domain.ai.AskPeriod
import com.zyke.message.domain.ai.AskQuery
import com.zyke.message.domain.cycle.CycleRule
import com.zyke.message.presentation.ai.AskChatContract.Intent
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AskChatViewModelTest {
    private val unconfined = UnconfinedTestDispatcher()
    private val clock = Clock.fixed(Instant.parse("2025-03-10T10:00:00Z"), ZoneOffset.UTC)
    private val cycle = CycleRule()
    private val spent = AskQuery(AskMetric.SPENT, null, null, AskPeriod.THIS_MONTH, AskGroup.NONE)

    @Before fun setUp() = Dispatchers.setMain(unconfined)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun readyAi(): FakeAi = FakeAi().also { it.on(AiFeature.ASK) }

    private fun chat(ai: FakeAi) = AskChatViewModel(ai, ai, clock, unconfined)

    private fun AskChatViewModel.send(text: String) = onIntent(Intent.Send(text, emptyList(), cycle))

    @Test fun aQuestionAndItsAnswerAreTwoBubbles() {
        val ai = readyAi().also { it.outcome = AskOutcome.Understood(spent) }
        val chat = chat(ai)
        chat.send("  how much did I spend  ")
        val entries = chat.state.value.entries
        assertEquals(2, entries.size)
        assertEquals("how much did I spend", (entries[0] as ChatEntry.Said).text)
        val reply = (entries[1] as ChatEntry.Replied).reply
        assertTrue(reply is Reply.Answer)
        assertFalse(chat.state.value.thinking)
    }

    @Test fun aFollowUpCarriesTheRequestBeforeIt() {
        val ai = readyAi().also { it.outcome = AskOutcome.Understood(spent) }
        val chat = chat(ai)
        chat.send("this month")
        chat.send("and last month?")
        assertEquals(listOf(null, spent), ai.asks)
    }

    @Test fun aQuestionTheModelCannotReadIsSaidSo() {
        val ai = readyAi().also { it.outcome = AskOutcome.Refused("not about money") }
        val chat = chat(ai)
        chat.send("what is the weather")
        assertEquals(Reply.NotUnderstood("not about money", "what is the weather"), (chat.state.value.entries.last() as ChatEntry.Replied).reply)
    }

    @Test fun anUnavailableModelIsNotReadyAndOtherFailuresAreProblems() {
        val ai = readyAi()
        val chat = chat(ai)
        ai.outcome = AskOutcome.Failed(AiFailure.UNAVAILABLE)
        chat.send("one")
        assertEquals(Reply.NotReady, (chat.state.value.entries.last() as ChatEntry.Replied).reply)
        ai.outcome = AskOutcome.Failed(AiFailure.TIMEOUT)
        chat.send("two")
        assertEquals(Reply.Problem(failureText(AiFailure.TIMEOUT), "two"), (chat.state.value.entries.last() as ChatEntry.Replied).reply)
    }

    @Test fun withTheSwitchOffTheModelIsNeverAsked() {
        val ai = FakeAi()
        val chat = chat(ai)
        chat.send("how much")
        assertEquals(Reply.NotReady, (chat.state.value.entries.last() as ChatEntry.Replied).reply)
        assertTrue(ai.asks.isEmpty())
    }

    @Test fun stopKeepsWhatWasAskedAndNothingMoreArrives() {
        val ai = readyAi().also { it.outcome = AskOutcome.Understood(spent); it.hold = CompletableDeferred() }
        val chat = chat(ai)
        chat.send("how much")
        assertTrue(chat.state.value.thinking)
        chat.onIntent(Intent.Stop)
        assertFalse(chat.state.value.thinking)
        ai.hold?.complete(Unit)
        assertEquals(1, chat.state.value.entries.size)
        assertTrue(chat.state.value.entries.single() is ChatEntry.Said)
    }

    @Test fun onlyOneQuestionIsWorkedOnAtATime() {
        val ai = readyAi().also { it.outcome = AskOutcome.Understood(spent); it.hold = CompletableDeferred() }
        val chat = chat(ai)
        chat.send("one")
        chat.send("two")
        assertEquals(1, ai.asks.size)
        assertEquals(1, chat.state.value.entries.size)
    }

    @Test fun clearEmptiesTheChatAndForgetsTheRequestBefore() {
        val ai = readyAi().also { it.outcome = AskOutcome.Understood(spent) }
        val chat = chat(ai)
        chat.send("this month")
        chat.onIntent(Intent.Queue("later"))
        chat.onIntent(Intent.Clear)
        assertTrue(chat.state.value.entries.isEmpty())
        assertNull(chat.state.value.queued)
        chat.send("and last month?")
        assertEquals("the follow-up has nothing to change after a clear", listOf(null, null), ai.asks)
    }

    @Test fun aQueuedQuestionIsAskedOnceWhenThePageOpens() {
        val ai = readyAi().also { it.outcome = AskOutcome.Understood(spent) }
        val chat = chat(ai)
        chat.onIntent(Intent.Queue("how much on food"))
        chat.onIntent(Intent.Entered(false))
        chat.onIntent(Intent.SendQueued(emptyList(), cycle))
        assertEquals(2, chat.state.value.entries.size)
        assertNull(chat.state.value.queued)
        chat.onIntent(Intent.SendQueued(emptyList(), cycle))
        assertEquals("nothing queued, nothing asked", 2, chat.state.value.entries.size)
    }

    @Test fun theDemoHoldsMadeUpExamplesAndNeverAsksTheModel() {
        val ai = FakeAi(demo = true).also { it.on(AiFeature.ASK) }
        val chat = chat(ai)
        chat.onIntent(Intent.Entered(true))
        val examples = chat.state.value.entries
        assertTrue(examples.isNotEmpty())
        assertTrue(examples.filterIsInstance<ChatEntry.Replied>().all { (it.reply as Reply.Answer).example })
        chat.send("how much")
        chat.onIntent(Intent.Queue("how much"))
        chat.onIntent(Intent.SendQueued(emptyList(), cycle))
        assertEquals(examples, chat.state.value.entries)
        assertTrue(ai.asks.isEmpty())
        chat.onIntent(Intent.Entered(false))
        assertTrue("leaving the demo drops the examples", chat.state.value.entries.isEmpty())
    }

    @Test fun enteringTwiceInTheSameModeKeepsTheChat() {
        val ai = readyAi().also { it.outcome = AskOutcome.Understood(spent) }
        val chat = chat(ai)
        chat.onIntent(Intent.Entered(false))
        chat.send("this month")
        chat.onIntent(Intent.Entered(false))
        assertEquals(2, chat.state.value.entries.size)
    }
}
