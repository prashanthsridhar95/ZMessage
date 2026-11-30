package com.zyke.message.presentation

import com.zyke.message.domain.diag.DeveloperChecks
import com.zyke.message.domain.diag.LiveCheckReport
import com.zyke.message.domain.diagnostics.InboxAuditReport
import com.zyke.message.presentation.settings.DiagnosticsContract.Intent
import com.zyke.message.presentation.settings.DiagnosticsViewModel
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
class DiagnosticsViewModelTest {
    private class Checks(override val demo: Boolean = false, override var hasTrainKey: Boolean = true) : DeveloperChecks {
        val asked = mutableListOf<String>()
        var reply: String? = null
        override suspend fun snapshot(): List<String> { asked += "snapshot"; return listOf("a", "b") }
        override suspend fun selfTest(): List<String> { asked += "selfTest"; return listOf("PASS") }
        override suspend fun inboxAudit(): InboxAuditReport? = null
        override suspend fun trainStatus(number: String): LiveCheckReport? { asked += "train $number"; return null }
        override suspend fun flightStatus(flightCode: String, zone: ZoneId): LiveCheckReport? { asked += "flight $flightCode"; return null }
        override fun lastReplyText(): String? = reply
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun theChecksKeepWhatTheyFound() {
        val checks = Checks()
        val model = DiagnosticsViewModel(checks)
        model.onIntent(Intent.LogSnapshot)
        assertEquals(listOf("a", "b"), model.state.value.checkLines)
        assertFalse(model.state.value.checksRunning)
        model.onIntent(Intent.TestRenameAndCategory)
        assertEquals(listOf("PASS"), model.state.value.checkLines)
        assertEquals(listOf("snapshot", "selfTest"), checks.asked)
    }

    @Test fun anAuditThatCannotReadTheInboxSaysSo() {
        val model = DiagnosticsViewModel(Checks())
        model.onIntent(Intent.RunInboxAudit)
        assertNull(model.state.value.audit)
        assertEquals("Could not read the inbox: allow SMS access first.", model.state.value.auditNote)
        assertFalse(model.state.value.auditRunning)
    }

    @Test fun aTrainTestWithoutAKeyExplainsWhyNothingWasSent() {
        val checks = Checks(hasTrainKey = false)
        val model = DiagnosticsViewModel(checks)
        model.onIntent(Intent.TestTrainStatus)
        assertEquals("Nothing was sent: add a train data key first.", model.state.value.liveNote)
        checks.hasTrainKey = true
        model.onIntent(Intent.TestTrainStatus)
        assertEquals("Nothing was sent.", model.state.value.liveNote)
        assertEquals(listOf("train 12676", "train 12676"), checks.asked)
    }

    @Test fun aFlightTestAsksForTheSampleAndTheReplyIsShareableOnlyOnceThereIsOne() {
        val checks = Checks()
        val model = DiagnosticsViewModel(checks)
        assertFalse(model.state.value.liveShareable)
        checks.reply = "raw"
        model.onIntent(Intent.TestFlightStatus)
        assertEquals(listOf("flight 6E 2345"), checks.asked)
        assertTrue(model.state.value.liveShareable)
        assertEquals("raw", model.state.value.lastReply)
    }

    @Test fun theDemoShowsNoTools() {
        assertTrue(DiagnosticsViewModel(Checks(demo = true)).state.value.demo)
    }
}
