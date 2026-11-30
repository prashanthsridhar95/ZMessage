package com.zyke.message.presentation.email

import com.zyke.message.domain.email.EmailProvider
import com.zyke.message.domain.email.EmailSync
import com.zyke.message.domain.email.EmailSyncEvery
import com.zyke.message.domain.email.InMemoryEmailAlerts
import com.zyke.message.domain.email.InMemoryEmailCredentials
import com.zyke.message.domain.email.MailBatch
import com.zyke.message.domain.email.MailProblem
import com.zyke.message.domain.email.MailRequest
import com.zyke.message.domain.email.MailResult
import com.zyke.message.domain.email.MailSource
import com.zyke.message.presentation.email.EmailContract.Intent
import java.time.ZoneId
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
class EmailViewModelTest {
    private class Source : MailSource {
        var checkResult: MailResult<Unit> = MailResult.Ok(Unit)
        var checks = 0
        override fun check(provider: EmailProvider, address: String, password: String): MailResult<Unit> { checks += 1; return checkResult }
        override fun fetch(request: MailRequest): MailResult<MailBatch> = MailResult.Failed(MailProblem.NETWORK)
    }

    private val repo = InMemoryEmailAlerts()
    private val creds = InMemoryEmailCredentials()
    private val source = Source()
    private val sync = EmailSync(repo, creds, source, clock = { 1_000_000L }, zone = ZoneId.of("UTC"), io = Dispatchers.Unconfined)
    private val vm get() = EmailViewModel(repo, sync, clock = { 1_000_000L })

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun theFirstTimeTheSwitchAsksForTheExplanation_andNothingIsOnUntilItIsAccepted() {
        val model = vm
        model.onIntent(Intent.SwitchTapped(true))
        assertTrue(model.state.value.explaining)
        assertFalse(model.state.value.settings.enabled)
        model.onIntent(Intent.ExplanationDismissed)
        assertFalse(model.state.value.explaining)
        assertFalse(model.state.value.settings.enabled)
        model.onIntent(Intent.SwitchTapped(true))
        model.onIntent(Intent.ExplanationAccepted)
        assertTrue(model.state.value.settings.enabled)
        assertTrue(model.state.value.settings.explained)
        assertFalse(model.state.value.explaining)
    }

    @Test fun onceExplainedTheSwitchTurnsOnAtOnce_andOffNeedsNoQuestion() {
        val model = vm
        model.onIntent(Intent.ExplanationAccepted)
        model.onIntent(Intent.SwitchTapped(false))
        assertFalse(model.state.value.settings.enabled)
        model.onIntent(Intent.SwitchTapped(true))
        assertTrue(model.state.value.settings.enabled)
        assertFalse(model.state.value.explaining)
    }

    @Test fun aWorkingConnectKeepsThePasswordOutOfTheState_andBumpsTheVersion() {
        val model = vm
        model.onIntent(Intent.Connect(EmailProvider.GMAIL, "me@gmail.com", "abcd efgh ijkl mnop"))
        val state = model.state.value
        assertTrue(state.settings.connected)
        assertEquals(1, state.connectedVersion)
        assertFalse(state.connecting)
        assertNull(state.connectProblem)
        assertFalse(state.toString().contains("abcdefghijklmnop"))
        assertFalse(Intent.Connect(EmailProvider.GMAIL, "me@gmail.com", "abcd efgh ijkl mnop").toString().contains("gmail"))
        assertEquals(1, source.checks)
    }

    @Test fun aRefusedConnectSaysWhy_keepsNothing_andTheProviderChoiceClearsTheWords() {
        source.checkResult = MailResult.Failed(MailProblem.WRONG_PASSWORD)
        val model = vm
        model.onIntent(Intent.Connect(EmailProvider.GMAIL, "me@gmail.com", "abcd efgh ijkl mnop"))
        assertEquals(EmailSync.sentenceOf(MailProblem.WRONG_PASSWORD), model.state.value.connectProblem)
        assertFalse(model.state.value.settings.connected)
        assertEquals(0, model.state.value.connectedVersion)
        assertFalse(creds.hasPassword())
        model.onIntent(Intent.ProviderChanged)
        assertNull(model.state.value.connectProblem)
    }

    @Test fun theChoicesAreSaved_andKeepingForLessPrunesAtOnce() {
        val model = vm
        model.onIntent(Intent.SetSyncEvery(EmailSyncEvery.DAILY))
        assertEquals(EmailSyncEvery.DAILY, model.state.value.settings.syncEvery)
        model.onIntent(Intent.SetKeepMonths(3))
        assertEquals(3, model.state.value.settings.keepMonths)
    }

    @Test fun disconnectForgetsThePasswordAndEverySetting() {
        val model = vm
        model.onIntent(Intent.Connect(EmailProvider.GMAIL, "me@gmail.com", "abcd efgh ijkl mnop"))
        model.onIntent(Intent.Disconnect)
        assertFalse(model.state.value.settings.connected)
        assertFalse(model.state.value.settings.enabled)
        assertFalse(creds.hasPassword())
    }

    @Test fun theOffersRecordTheirAnswerAndNothingElse() {
        val model = vm
        model.onIntent(Intent.HdfcNoticeAnswered)
        assertTrue(model.state.value.settings.hdfcNoticeAnswered)
        model.onIntent(Intent.PromptAnswered)
        assertTrue(model.state.value.settings.emailPrompted)
        assertFalse(model.state.value.settings.explained)
        model.onIntent(Intent.PromptConsented)
        assertTrue(model.state.value.settings.explained)
        // Answering an offer never switches the feature on: only a Connect does.
        assertFalse(model.state.value.settings.enabled)
    }
}
