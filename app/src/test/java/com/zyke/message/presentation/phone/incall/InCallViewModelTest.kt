package com.zyke.message.presentation.phone.incall

import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.contacts.NoContactsRepository
import com.zyke.message.domain.contacts.ContactsReader
import com.zyke.message.domain.phone.incall.CallAudioRoute
import com.zyke.message.domain.phone.recording.RecordingSource
import com.zyke.message.domain.phone.recording.RecorderStatus
import com.zyke.message.domain.phone.incall.CallController
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.DemoInCall
import com.zyke.message.domain.phone.incall.DemoScenario
import com.zyke.message.domain.phone.incall.DisconnectReason
import com.zyke.message.domain.phone.incall.InCallRules
import com.zyke.message.domain.phone.incall.NoCallController
import com.zyke.message.domain.phone.incall.NoInCallRepository
import com.zyke.message.domain.phone.incall.PendingDial
import com.zyke.message.domain.phone.screening.DemoCallTranscriber
import com.zyke.message.domain.phone.screening.TranscribeStatus
import com.zyke.message.domain.suite.NoSuiteNavigator
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteNavigator
import com.zyke.message.domain.suite.SuiteOpenResult
import com.zyke.message.presentation.phone.incall.InCallContract.Effect
import com.zyke.message.presentation.phone.incall.InCallContract.Intent
import com.zyke.message.presentation.phone.incall.InCallContract.Panel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestCoroutineScheduler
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
class InCallViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private var clock = 100_000L
    private val demo = DemoInCall { clock }

    /** Records what the screen asked of the phone, over the made-up call. */
    private class Recording(private val inner: CallController) : CallController by inner {
        val log = mutableListOf<String>()
        override fun answer(callId: String) { log += "answer"; inner.answer(callId) }
        override fun reject(callId: String) { log += "reject"; inner.reject(callId) }
        override fun rejectWithMessage(callId: String, text: String) { log += "reply:$text"; inner.rejectWithMessage(callId, text) }
        override fun playDtmf(callId: String, key: Char) { log += "dtmf:$key" }
        override fun stopDtmf(callId: String) { log += "dtmf-stop" }
        override fun addCall() { log += "add-call" }
        override fun silenceRinger() { log += "silence" }
    }

    private class Opened : SuiteNavigator by NoSuiteNavigator {
        var apps = mutableListOf<SuiteApps>()
        override fun openApp(app: SuiteApps): SuiteOpenResult { apps += app; return SuiteOpenResult.OPENED_IN_SUITE }
        override fun open(link: SuiteLink): SuiteOpenResult = SuiteOpenResult.UNAVAILABLE
    }

    private val recording = Recording(demo)
    private val navigator = Opened()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher(scheduler))
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(contacts: ContactsReader = NoContactsRepository, isDemo: Boolean = true) =
        InCallViewModel(demo, recording, contacts, navigator, isDemo, { clock })

    @Test fun anIncomingCallShowsTheIncomingScreenAndNothingIsAnsweredByItself() {
        demo.start(DemoScenario.INCOMING)
        val vm = viewModel()
        assertTrue(vm.state.value.loaded)
        assertEquals(CallState.Ringing, vm.state.value.primary?.state)
        assertTrue(recording.log.isEmpty())
        assertTrue(vm.state.value.actions.answer)
    }

    @Test fun answerAndDeclineGoToTheController() {
        demo.start(DemoScenario.INCOMING)
        val vm = viewModel()
        val id = vm.state.value.primary!!.id
        vm.onIntent(Intent.Answer(id))
        assertEquals(CallState.Active, vm.state.value.primary?.state)
        assertEquals(listOf("answer"), recording.log)
    }

    @Test fun decliningWithAMessageSendsTheCleanedText() {
        demo.start(DemoScenario.INCOMING)
        val vm = viewModel()
        val id = vm.state.value.primary!!.id
        vm.onIntent(Intent.OpenPanel(Panel.REPLIES))
        assertEquals(Panel.REPLIES, vm.state.value.panel)
        vm.onIntent(Intent.Reply(id, "  Can't talk   now "))
        assertEquals(listOf("reply:Can't talk now"), recording.log)
        assertEquals(Panel.NONE, vm.state.value.panel)
    }

    @Test fun anEmptyReplyIsAPlainDecline() {
        demo.start(DemoScenario.INCOMING)
        val vm = viewModel()
        vm.onIntent(Intent.Reply(vm.state.value.primary!!.id, "   "))
        assertEquals(listOf("reject"), recording.log)
    }

    @Test fun theNotificationsAnswerOnlyAnswersACallThatIsStillRinging() {
        demo.start(DemoScenario.INCOMING)
        val vm = viewModel()
        val id = vm.state.value.primary!!.id
        vm.onIntent(Intent.AnswerFromNotification("someone-else"))
        assertTrue(recording.log.isEmpty())
        vm.onIntent(Intent.AnswerFromNotification(id))
        assertEquals(listOf("answer"), recording.log)
        vm.onIntent(Intent.AnswerFromNotification(id))
        assertEquals("a second tap on a call that is no longer ringing does nothing", listOf("answer"), recording.log)
    }

    @Test fun silenceAndAddCallAreForwarded() {
        demo.start(DemoScenario.INCOMING)
        val vm = viewModel()
        vm.onIntent(Intent.Silence)
        vm.onIntent(Intent.AddCall)
        assertEquals(listOf("silence", "add-call"), recording.log)
    }

    @Test fun theKeypadOnlyOpensForATalkingCallAndTypesTonesThatEndAfterAMoment() {
        demo.start(DemoScenario.INCOMING)
        val vm = viewModel()
        vm.onIntent(Intent.OpenPanel(Panel.KEYPAD))
        assertEquals("not while it rings", Panel.NONE, vm.state.value.panel)
        vm.onIntent(Intent.Answer(vm.state.value.primary!!.id))
        vm.onIntent(Intent.OpenPanel(Panel.KEYPAD))
        assertEquals(Panel.KEYPAD, vm.state.value.panel)
        vm.onIntent(Intent.Key('4'))
        vm.onIntent(Intent.Key('x'))
        vm.onIntent(Intent.Key('#'))
        assertEquals("4#", vm.state.value.typed)
        assertTrue("dtmf:4" in recording.log && "dtmf:#" in recording.log && "dtmf:x" !in recording.log)
        scheduler.advanceTimeBy(500)
        scheduler.runCurrent()
        assertTrue("dtmf-stop" in recording.log)
        vm.onIntent(Intent.ClosePanel)
        assertEquals("", vm.state.value.typed)
    }

    @Test fun muteHoldAndSpeakerChangeTheCall() {
        demo.start(DemoScenario.ONGOING)
        val vm = viewModel()
        vm.onIntent(Intent.ToggleMute)
        assertTrue(vm.state.value.snapshot.audio.muted)
        vm.onIntent(Intent.ToggleMute)
        assertFalse(vm.state.value.snapshot.audio.muted)
        val id = vm.state.value.primary!!.id
        vm.onIntent(Intent.ToggleHold(id))
        assertEquals(CallState.Holding, vm.state.value.primary?.state)
        vm.onIntent(Intent.ToggleHold(id))
        assertEquals(CallState.Active, vm.state.value.primary?.state)
        vm.onIntent(Intent.ToggleSpeaker)
        assertEquals(CallAudioRoute.Speaker, vm.state.value.snapshot.audio.route)
        vm.onIntent(Intent.ToggleSpeaker)
        assertEquals(CallAudioRoute.Earpiece, vm.state.value.snapshot.audio.route)
    }

    @Test fun pickingARouteClosesThePanel() {
        demo.start(DemoScenario.ONGOING)
        val vm = viewModel()
        vm.onIntent(Intent.OpenPanel(Panel.AUDIO))
        assertEquals(Panel.AUDIO, vm.state.value.panel)
        vm.onIntent(Intent.PickRoute(CallAudioRoute.Speaker))
        assertEquals(CallAudioRoute.Speaker, vm.state.value.snapshot.audio.route)
        assertEquals(Panel.NONE, vm.state.value.panel)
    }

    @Test fun aSecondCallWaitsBehindTheFirstAndAnsweringItHoldsTheFirst() {
        demo.start(DemoScenario.ONGOING)
        val vm = viewModel()
        vm.onIntent(Intent.AddCall)
        recording.log.clear()
        demo.addCall()
        val waiting = vm.state.value.waiting!!
        assertEquals(CallState.Ringing, waiting.state)
        assertEquals(CallState.Active, vm.state.value.primary?.state)
        vm.onIntent(Intent.Answer(waiting.id))
        assertEquals(waiting.id, vm.state.value.primary?.id)
        assertEquals(CallState.Holding, vm.state.value.secondary?.state)
        vm.onIntent(Intent.Swap)
        assertEquals(CallState.Active, vm.state.value.primary?.state)
        assertTrue(vm.state.value.actions.merge || vm.state.value.actions.swap)
    }

    @Test fun mergingMakesAConferenceThatCanBeManaged() {
        demo.start(DemoScenario.ONGOING)
        val vm = viewModel()
        demo.addCall()
        vm.onIntent(Intent.Answer(vm.state.value.waiting!!.id))
        demo.merge(vm.state.value.primary!!.id)
        assertTrue(vm.state.value.primary!!.isConference)
        assertTrue(vm.state.value.actions.manage)
        vm.onIntent(Intent.OpenPanel(Panel.CONFERENCE))
        assertEquals(Panel.CONFERENCE, vm.state.value.panel)
        val member = vm.state.value.primary!!.childIds.first()
        vm.onIntent(Intent.Split(member))
        assertEquals("the conference is gone, so its panel closes", Panel.NONE, vm.state.value.panel)
    }

    @Test fun contactsOpenFromTheCallScreen() {
        demo.start(DemoScenario.ONGOING)
        viewModel().onIntent(Intent.OpenContacts)
        assertEquals(listOf(SuiteApps.CONTACTS), navigator.apps)
    }

    @Test fun anEndedCallStaysForAMomentAndThenTheScreenCloses() = runTest(scheduler) {
        demo.start(DemoScenario.ONGOING)
        val vm = viewModel()
        val id = vm.state.value.primary!!.id
        vm.onIntent(Intent.End(id))
        assertEquals(CallState.Disconnected(DisconnectReason.LOCAL), vm.state.value.primary?.state)
        assertTrue(vm.state.value.snapshot.calls.isNotEmpty())
        clock += InCallRules.ENDED_LINGER_MS
        scheduler.advanceTimeBy(InCallRules.ENDED_LINGER_MS + 1)
        scheduler.runCurrent()
        assertEquals(Effect.Finish, vm.effects.first())
    }

    @Test fun withNoCallTheScreenClosesAtOnce() = runTest(scheduler) {
        val vm = viewModel()
        assertEquals(Effect.Finish, vm.effects.first())
        assertNull(vm.state.value.primary)
    }

    @Test fun theCloseButtonClosesTheScreen() = runTest(scheduler) {
        demo.start(DemoScenario.ONGOING)
        val vm = viewModel()
        vm.onIntent(Intent.Close)
        assertEquals(Effect.Finish, vm.effects.first())
    }

    @Test fun theTimerFollowsTheTick() {
        demo.start(DemoScenario.ONGOING)
        val vm = viewModel()
        vm.onIntent(Intent.Tick(clock + 65_000L))
        assertEquals(clock + 65_000L, vm.state.value.now)
    }

    @Test fun aNumberThatIsInTheContactsShowsTheContactsName() {
        demo.start(DemoScenario.INCOMING)
        val reader = object : ContactsReader by NoContactsRepository {
            override suspend fun findByNumber(number: String): ContactSummary? = ContactSummary(7L, "key", "Asha Rao", hasPhoto = true)
        }
        val vm = viewModel(reader, isDemo = false)
        val call = vm.state.value.primary!!
        assertEquals("Asha Rao", call.displayName)
        assertEquals(7L, vm.state.value.personOf(call)?.contactId)
        assertTrue(vm.state.value.personOf(call)?.hasPhoto == true)
    }

    @Test fun theDemoNeverAsksTheContacts() {
        demo.start(DemoScenario.INCOMING)
        var asked = false
        val reader = object : ContactsReader by NoContactsRepository {
            override suspend fun findByNumber(number: String): ContactSummary? { asked = true; return null }
        }
        viewModel(reader, isDemo = true)
        assertFalse(asked)
    }

    private fun placed() = InCallViewModel(
        NoInCallRepository, NoCallController, NoContactsRepository, navigator, false, { clock }, dialing = "5550100"
    )

    @Test fun aPlacedCallShowsCallingAtOnceBeforeThePhoneReportsIt() = runTest(scheduler) {
        val vm = placed()
        val front = vm.state.value.primary!!
        assertEquals(PendingDial.ID, front.id)
        assertEquals(CallState.Dialing, front.state)
        assertEquals("5550100", front.number)
        assertTrue(vm.state.value.snapshot.hasLive)
    }

    @Test fun theStandInGivesUpWhenNoCallComes() = runTest(scheduler) {
        val vm = placed()
        clock += PendingDial.WAIT_MS
        scheduler.advanceTimeBy(PendingDial.WAIT_MS + 1)
        scheduler.runCurrent()
        assertEquals(Effect.Finish, vm.effects.first())
        assertNull(vm.state.value.primary)
    }

    @Test fun endingTheStandInOnlyClosesTheScreen() = runTest(scheduler) {
        val vm = placed()
        vm.onIntent(Intent.End(PendingDial.ID))
        assertEquals(Effect.Finish, vm.effects.first())
    }

    @Test fun leavingForAnotherAppAsksTheLockScreenToOpenFirst() = runTest(scheduler) {
        demo.start(DemoScenario.ONGOING)
        val vm = viewModel()
        vm.onIntent(Intent.OpenContacts)
        assertEquals(Effect.Unlock, vm.effects.first())
    }

    private fun transcribing(isDemo: Boolean, transcriber: DemoCallTranscriber = DemoCallTranscriber()) =
        InCallViewModel(demo, recording, NoContactsRepository, navigator, isDemo, { clock }, transcriber = transcriber)

    @Test fun transcribeAnswersOnTheSpeakerAndWritesDownWhatIsSaid() {
        demo.start(DemoScenario.INCOMING)
        val vm = transcribing(isDemo = true)
        assertTrue(vm.state.value.canTranscribe)
        val id = vm.state.value.primary!!.id
        vm.onIntent(Intent.AnswerAndTranscribe(id))
        assertEquals(listOf("answer"), recording.log)
        assertEquals(CallState.Active, vm.state.value.primary?.state)
        assertEquals(CallAudioRoute.Speaker, vm.state.value.snapshot.audio.route)
        val heard = vm.state.value.transcriptOf(vm.state.value.primary!!)
        assertTrue(heard != null && heard.active && heard.lines.isNotEmpty())
        vm.onIntent(Intent.StopTranscribing)
        assertFalse(vm.state.value.transcript.active)
        assertEquals("the call goes on", CallState.Active, vm.state.value.primary?.state)
    }

    @Test fun transcribeAsksForTheMicrophoneFirstAndLeavesTheCallRinging() = runTest(scheduler) {
        demo.start(DemoScenario.INCOMING)
        val vm = transcribing(isDemo = false)
        val id = vm.state.value.primary!!.id
        vm.onIntent(Intent.AnswerAndTranscribe(id))
        assertEquals(Effect.RequestMicrophone, vm.effects.first())
        assertTrue("nothing is answered before the microphone", recording.log.isEmpty())
        vm.onIntent(Intent.MicrophoneAnswered(false))
        assertEquals(CallState.Ringing, vm.state.value.primary?.state)
        assertEquals(TranscribeStatus.NO_PERMISSION.message, vm.state.value.transcribeNotice)
    }

    @Test fun anAnsweredCallWithoutTranscribeShowsNoTranscript() {
        demo.start(DemoScenario.INCOMING)
        val vm = transcribing(isDemo = true)
        vm.onIntent(Intent.Answer(vm.state.value.primary!!.id))
        assertNull(vm.state.value.transcriptOf(vm.state.value.primary!!))
    }

    @Test fun aCallYouPlacedCanBeTranscribedToo() {
        demo.start(DemoScenario.ONGOING)
        val vm = transcribing(isDemo = true)
        val call = vm.state.value.primary!!
        assertTrue(vm.state.value.offersTranscribe(call))
        vm.onIntent(Intent.StartTranscribing(call.id))
        assertEquals(CallAudioRoute.Speaker, vm.state.value.snapshot.audio.route)
        val heard = vm.state.value.transcriptOf(vm.state.value.primary!!)
        assertTrue(heard != null && heard.active)
        assertFalse("no second Transcribe while it is writing", vm.state.value.offersTranscribe(vm.state.value.primary!!))
        vm.onIntent(Intent.StopTranscribing)
        vm.onIntent(Intent.StartTranscribing(call.id))
        assertTrue("Start again works", vm.state.value.transcript.active)
    }

    @Test fun aPhoneWithoutARecogniserSaysWhatToInstallInsteadOfAnswering() {
        demo.start(DemoScenario.INCOMING)
        val none = object : com.zyke.message.domain.phone.screening.CallTranscriber by DemoCallTranscriber() {
            override fun available() = false
            override fun supported() = true
        }
        val vm = InCallViewModel(demo, recording, NoContactsRepository, navigator, false, { clock }, transcriber = none)
        assertTrue("the button shows on a phone that could", vm.state.value.canTranscribe)
        vm.onIntent(Intent.AnswerAndTranscribe(vm.state.value.primary!!.id))
        assertTrue("the call is not answered", recording.log.isEmpty())
        assertEquals(TranscribeStatus.UNSUPPORTED.message, vm.state.value.transcribeNotice)
    }

    private class FakeRecorder : com.zyke.message.domain.phone.recording.CallRecorder {
        override val status = kotlinx.coroutines.flow.MutableStateFlow<RecorderStatus>(RecorderStatus.Idle)
        override fun start(request: com.zyke.message.domain.phone.recording.RecordRequest) = Unit
        override suspend fun stop(): com.zyke.message.domain.phone.recording.CallRecording? = null
    }

    private fun recordingWith(recorder: FakeRecorder, bothSides: Boolean): RecordingParts {
        val settings = com.zyke.message.domain.phone.recording.InMemoryRecordingSettings(
            com.zyke.message.domain.phone.recording.RecordingSettings(bothSides = bothSides)
        )
        return RecordingParts(RecordingParts.none().coordinator, recorder, settings, RecordingParts.none().access)
    }

    @Test fun aRecordingOfOnlyYourSideMovesTheCallToTheSpeakerOnce() {
        demo.start(DemoScenario.ONGOING)
        val recorder = FakeRecorder()
        val vm = InCallViewModel(demo, recording, NoContactsRepository, navigator, true, { clock }, recording = recordingWith(recorder, true))
        val id = vm.state.value.primary!!.id
        assertEquals(CallAudioRoute.Earpiece, vm.state.value.snapshot.audio.route)
        recorder.status.value = RecorderStatus.Recording(id, clock, RecordingSource.YOUR_SIDE)
        assertEquals("both sides: the speaker lets the microphone hear them", CallAudioRoute.Speaker, vm.state.value.snapshot.audio.route)
        vm.onIntent(Intent.PickRoute(CallAudioRoute.Earpiece))
        recorder.status.value = RecorderStatus.Recording(id, clock + 1, RecordingSource.YOUR_SIDE)
        assertEquals("going back to the earpiece is respected", CallAudioRoute.Earpiece, vm.state.value.snapshot.audio.route)
    }

    @Test fun withBothSidesOffOrTheCallAudioAvailableTheRouteStays() {
        demo.start(DemoScenario.ONGOING)
        val off = FakeRecorder()
        val vm = InCallViewModel(demo, recording, NoContactsRepository, navigator, true, { clock }, recording = recordingWith(off, false))
        val id = vm.state.value.primary!!.id
        off.status.value = RecorderStatus.Recording(id, clock, RecordingSource.YOUR_SIDE)
        assertEquals(CallAudioRoute.Earpiece, vm.state.value.snapshot.audio.route)
        val whole = FakeRecorder()
        val vm2 = InCallViewModel(demo, recording, NoContactsRepository, navigator, true, { clock }, recording = recordingWith(whole, true))
        whole.status.value = RecorderStatus.Recording(vm2.state.value.primary!!.id, clock, RecordingSource.BOTH_SIDES)
        assertEquals(CallAudioRoute.Earpiece, vm2.state.value.snapshot.audio.route)
    }
}
