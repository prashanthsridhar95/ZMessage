package com.zyke.message.presentation.ai

import com.zyke.message.domain.ai.AiAvailability
import com.zyke.message.domain.ai.AiCategory
import com.zyke.message.domain.ai.AiFailure
import com.zyke.message.domain.ai.AiFeature
import com.zyke.message.domain.ai.AiResult
import com.zyke.message.domain.ai.DigestFacts
import com.zyke.message.domain.ai.MonthFacts
import com.zyke.message.domain.ai.Phrased
import com.zyke.message.domain.ai.Understanding
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.presentation.ai.AiContract.Answer
import com.zyke.message.presentation.ai.AiContract.Intent
import com.zyke.message.presentation.ai.AiContract.Phrase
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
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
class AiViewModelTest {
    private val unconfined = UnconfinedTestDispatcher()
    private val name = Phrase.Name("SWIGGY*ORDER 4455")

    @Before fun setUp() = Dispatchers.setMain(unconfined)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun newVm(ai: FakeAi = FakeAi(), inputs: AiInputs = AiInputs(), clock: Clock = Clock.systemDefaultZone()) =
        AiViewModel(ai, inputs, clock, unconfined)

    @Test fun theStateFollowsTheSwitchesAndTheModel() {
        val ai = FakeAi(availability = AiAvailability.NeedsDownload)
        val vm = newVm(ai)
        assertFalse(vm.state.value.visible(AiFeature.NAMES))
        ai.on(AiFeature.NAMES)
        assertTrue(vm.state.value.visible(AiFeature.NAMES))
        assertFalse("not ready until the model can answer", vm.state.value.ready)
        ai.availabilityFlow.value = AiAvailability.Ready
        assertTrue(vm.state.value.ready)
        assertTrue(vm.state.value.on)
    }

    @Test fun demoShowsNoSurfaceWhateverTheSwitchesSay() {
        val ai = FakeAi(demo = true)
        ai.on(*AiFeature.entries.toTypedArray())
        val vm = newVm(ai)
        AiFeature.entries.forEach { assertFalse(it.name, vm.state.value.visible(it)) }
        assertFalse("the digest is never prepared in the demo", vm.state.value.digestPrepOn)
    }

    @Test fun anAskIsThinkingThenDone() {
        val ai = FakeAi()
        ai.hold = CompletableDeferred()
        val vm = newVm(ai)
        vm.onIntent(Intent.Ask(name))
        assertEquals(Answer.Thinking, vm.state.value.answers[name.key])
        ai.hold?.complete(Unit)
        assertEquals(Answer.Done("Swiggy"), vm.state.value.answers[name.key])
    }

    @Test fun cancellingStopsTheRequestAndForgetsIt() {
        val ai = FakeAi()
        ai.hold = CompletableDeferred()
        val vm = newVm(ai)
        vm.onIntent(Intent.Ask(name))
        vm.onIntent(Intent.Cancel(name.key))
        assertNull(vm.state.value.answers[name.key])
        ai.hold?.complete(Unit)
        assertNull("a cancelled request shows nothing when it would have finished", vm.state.value.answers[name.key])
    }

    @Test fun askingTwiceWhileThinkingAsksOnce() {
        val ai = FakeAi()
        ai.hold = CompletableDeferred()
        val vm = newVm(ai)
        vm.onIntent(Intent.Ask(name))
        vm.onIntent(Intent.Ask(name))
        assertEquals(1, ai.nameRequests)
    }

    @Test fun aRejectedAnswerSaysSoAndAFailureSaysWhy() {
        val ai = FakeAi()
        val vm = newVm(ai)
        ai.name = Phrased.Rejected("number")
        vm.onIntent(Intent.Ask(name))
        assertEquals(Answer.Problem(REJECTED_TEXT), vm.state.value.answers[name.key])
        ai.name = Phrased.Failed(AiFailure.TIMEOUT)
        vm.onIntent(Intent.Ask(name))
        assertEquals(Answer.Problem(failureText(AiFailure.TIMEOUT)), vm.state.value.answers[name.key])
    }

    @Test fun puttingASuggestionAwayKeepsItAwayUntilTheBlockLeaves() {
        val vm = newVm()
        vm.onIntent(Intent.Ask(name))
        vm.onIntent(Intent.Dismiss(name.key))
        assertEquals(Answer.Idle, vm.state.value.answers[name.key])
        vm.onIntent(Intent.Cancel(name.key))
        assertNull(vm.state.value.answers[name.key])
    }

    @Test fun theMonthSentenceIsTakenFromTheStoreOrAskedForOnlyWhenTheModelCanAnswer() {
        val facts = MonthFacts(BigDecimal("100"), BigDecimal("80"), 25, "Food", BigDecimal("60"), null, null)
        val ai = FakeAi(availability = AiAvailability.NeedsDownload)
        ai.month = "A sentence."
        val vm = newVm(ai)
        vm.onIntent(Intent.MonthShown(facts))
        assertTrue("the model cannot answer yet", vm.state.value.monthSentences.isEmpty())
        ai.availabilityFlow.value = AiAvailability.Ready
        vm.onIntent(Intent.MonthShown(facts))
        assertEquals("A sentence.", vm.state.value.monthSentences[facts.key])
        val stored = FakeAi().also { it.knownMonth = "Stored." }
        val second = newVm(stored)
        second.onIntent(Intent.MonthShown(facts))
        assertEquals("Stored.", second.state.value.monthSentences[facts.key])
    }

    @Test fun aCategoryIdeaIsAskedForOnceAndForgottenWhenTheSheetCloses() {
        val ai = FakeAi()
        ai.idea = AiCategory(MessageCategory.FOOD, null, "Food")
        val vm = newVm(ai)
        vm.onIntent(Intent.AskCategoryIdea("Swiggy"))
        assertEquals(ai.idea, vm.state.value.ideas["Swiggy"]?.category)
        assertTrue(vm.state.value.ideas.getValue("Swiggy").asked)
        vm.onIntent(Intent.ForgetCategoryIdea("Swiggy"))
        assertNull(vm.state.value.ideas["Swiggy"])
    }

    @Test fun aMessageIsReadOnceAndNotRightIsRemembered() {
        val ai = FakeAi()
        ai.understanding = Understanding.NoSuggestion("not a payment")
        val vm = newVm(ai)
        vm.onIntent(Intent.Understand(7L, "HDFCBK", "body"))
        assertEquals(Understanding.NoSuggestion("not a payment"), vm.state.value.understandings[7L])
        vm.onIntent(Intent.NotRight("HDFCBK", "body"))
        assertEquals(listOf("HDFCBK" to "body"), ai.dismissed)
        vm.onIntent(Intent.ForgetUnderstanding(7L))
        assertNull(vm.state.value.understandings[7L])
    }

    @Test fun closingTheSheetStopsTheReading() {
        val ai = FakeAi()
        ai.hold = CompletableDeferred()
        val vm = newVm(ai)
        vm.onIntent(Intent.Understand(7L, "HDFCBK", "body"))
        vm.onIntent(Intent.ForgetUnderstanding(7L))
        ai.hold?.complete(Unit)
        assertNull(vm.state.value.understandings[7L])
    }

    @Test fun theReviewPileCheckSendsTheUnclearMessagesToTheBatch() {
        val ai = FakeAi()
        val vm = newVm(ai, AiInputs(messages = { emptyList() }, unclear = { _, _ -> emptyList() }))
        vm.onIntent(Intent.CheckReviewPile)
        assertEquals(listOf(emptyList<com.zyke.message.domain.ai.BatchItem>()), ai.batches)
        vm.onIntent(Intent.CheckThese(emptyList()))
        assertEquals(2, ai.batches.size)
    }

    @Test fun theMorningDigestIsPreparedForTheNextEightOClock() {
        val zone = ZoneOffset.UTC
        val early = LocalDateTime.of(2025, 3, 10, 6, 30)
        val late = LocalDateTime.of(2025, 3, 10, 21, 0)
        assertEquals(early.toLocalDate().atTime(8, 0).toInstant(zone), DigestPrep.morning(early, zone))
        assertEquals(late.toLocalDate().plusDays(1).atTime(8, 0).toInstant(zone), DigestPrep.morning(late, zone))
    }

    @Test fun theDigestLineIsPreparedFromTheFactsTheInputsGive() {
        val ai = FakeAi()
        var asked: Instant? = null
        val clock = Clock.fixed(Instant.parse("2025-03-10T21:00:00Z"), ZoneOffset.UTC)
        val facts = DigestFacts(listOf("Rent is due today"))
        val vm = newVm(ai, AiInputs(digestFacts = { morning, _ -> asked = morning; facts }), clock)
        vm.onIntent(Intent.PrepareDigest)
        assertEquals(listOf(facts), ai.digests)
        assertEquals(Instant.parse("2025-03-11T08:00:00Z"), asked)
    }

    @Test fun nothingIsPreparedWhenTheDigestIsOffOrEmpty() {
        val ai = FakeAi()
        newVm(ai).onIntent(Intent.PrepareDigest)
        assertTrue(ai.digests.isEmpty())
    }

    @Test fun theMasterSwitchNeedsTheExplanationFirst() {
        val ai = FakeAi()
        val vm = newVm(ai)
        vm.onIntent(Intent.MasterToggled(true))
        assertTrue(vm.state.value.explaining)
        assertFalse(ai.settingsFlow.value.master)
        vm.onIntent(Intent.ExplanationAccepted)
        assertFalse(vm.state.value.explaining)
        assertTrue(ai.settingsFlow.value.master && ai.settingsFlow.value.explained)
        assertEquals(1, ai.refreshes)
        vm.onIntent(Intent.MasterToggled(false))
        assertFalse(ai.settingsFlow.value.master)
        assertEquals(1, ai.warmUpCancels)
        vm.onIntent(Intent.MasterToggled(true))
        assertTrue("already explained: on at once", ai.settingsFlow.value.master)
        assertFalse(vm.state.value.explaining)
    }

    @Test fun eachFeatureIsItsOwnSwitchAndOffByDefault() {
        val ai = FakeAi()
        val vm = newVm(ai)
        assertTrue(vm.state.value.settings.enabled.isEmpty())
        vm.onIntent(Intent.FeatureToggled(AiFeature.NAMES, true))
        assertEquals(setOf(AiFeature.NAMES), vm.state.value.settings.enabled)
        vm.onIntent(Intent.FeatureToggled(AiFeature.NAMES, false))
        assertTrue(vm.state.value.settings.enabled.isEmpty())
        vm.onIntent(Intent.BatchOnlyWhileChargingChanged(false))
        assertFalse(vm.state.value.settings.batchOnlyWhileCharging)
    }

    @Test fun theSettingsPageAsksThePhoneAndWarmsUpOnItsTicks() {
        val ai = FakeAi(availability = AiAvailability.Ready)
        val vm = newVm(ai)
        vm.onIntent(Intent.PageOpened)
        assertEquals(1, ai.refreshes)
        vm.onIntent(Intent.Tick)
        assertEquals("a ready model is not polled", 1, ai.refreshes)
        assertEquals(1, ai.warmUps)
        ai.availabilityFlow.value = AiAvailability.Downloading(0.5f)
        vm.onIntent(Intent.Tick)
        assertEquals("a downloading model is", 2, ai.refreshes)
    }

    @Test fun theTryItBoxShowsTheAnswerWithItsTimeAndClears() {
        val ai = FakeAi()
        val vm = newVm(ai)
        vm.onIntent(Intent.RunTryIt("hello"))
        assertEquals("Hello there friend now  (1.5 s)", vm.state.value.tryIt.answer)
        assertFalse(vm.state.value.tryIt.busy)
        ai.tried = AiResult.Failure(AiFailure.UNAVAILABLE)
        vm.onIntent(Intent.RunTryIt("hello"))
        assertEquals(failureText(AiFailure.UNAVAILABLE), vm.state.value.tryIt.answer)
        vm.onIntent(Intent.ClearTry)
        assertNull(vm.state.value.tryIt.answer)
    }

    @Test fun theStoredAnswerIsReadWithoutAsking() {
        val ai = FakeAi()
        ai.known = "Swiggy"
        val vm = newVm(ai)
        assertEquals("Swiggy", vm.known(name))
        assertEquals(0, ai.nameRequests)
    }
}
