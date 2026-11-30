package com.zyke.message.domain.sharing

import com.zyke.message.domain.classification.MessageClassifier
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.SmsMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCodesTest {
    private val classifier = MessageClassifier()
    private val now = 1_800_000_000_000L
    private val sister = TrustedContact("c1", "Sister", "+919876543210", ShareServices.all.map { it.id }.toSet())

    /** A repository that keeps what it is told, over the inert one for everything else. */
    private class Memory(rules: CodeSharingRules) : CodeSharingRepository by NoCodeSharing {
        override val rules: StateFlow<CodeSharingRules> = MutableStateFlow(rules)
        private val logs = MutableStateFlow<List<ShareLogEntry>>(emptyList())
        override val log: StateFlow<List<ShareLogEntry>> = logs
        val seenEntries = mutableListOf<SeenCode>()
        val remembered = mutableListOf<SentRecord>()
        override fun addLog(entry: ShareLogEntry) { logs.value = logs.value + entry }
        override fun addSeen(entry: SeenCode) { seenEntries += entry }
        override fun remember(record: SentRecord) { remembered += record }
    }

    private class Phone(var allowed: Boolean = true, var accepts: Boolean = true) : CodeTextSender {
        val sent = mutableListOf<Pair<TrustedContact, String>>()
        override fun canSend(): Boolean = allowed
        override fun send(contact: TrustedContact, text: String, entry: ShareLogEntry): Boolean {
            sent += contact to text
            return accepts
        }
    }

    private var ids = 0
    private fun use(repository: Memory, phone: Phone) = ShareCodes(repository, phone, classifier, clock = { now }, newId = { "id${ids++}" })

    private fun netflix(): ClassifiedMessage = classifier.classify(
        SmsMessage(1, "VM-NFLXIN-S", "482913 is your Netflix verification code. Do not share it with anyone.", now - 5_000L, isRead = false)
    )

    private fun on(vararg people: TrustedContact) = CodeSharingRules(enabled = true, contacts = people.toList())

    @Test
    fun aCodeFromAChosenServiceGoesToEachPersonAndIsNotedWithoutTheCode() {
        val repository = Memory(on(sister))
        val phone = Phone()
        use(repository, phone).onLiveMessage(netflix())
        assertEquals(1, phone.sent.size)
        assertEquals(sister, phone.sent.single().first)
        assertTrue(phone.sent.single().second.contains("482913"))
        assertEquals(ShareStatus.SENDING, repository.log.value.single().status)
        assertEquals(1, repository.remembered.size)
        val seen = repository.seenEntries.single()
        assertEquals(SeenOutcome.SENT, seen.outcome)
        assertEquals("Sister", seen.detail)
        assertFalse(seen.toString().contains("482913"))
    }

    @Test
    fun withSharingOffNothingHappensAndNothingIsNoted() {
        val repository = Memory(CodeSharingRules(enabled = false, contacts = listOf(sister)))
        val phone = Phone()
        use(repository, phone).onLiveMessage(netflix())
        assertTrue(phone.sent.isEmpty())
        assertTrue(repository.seenEntries.isEmpty())
        assertTrue(repository.log.value.isEmpty())
    }

    @Test
    fun withoutPermissionToSendNothingIsSentAndTheNoteSaysSo() {
        val repository = Memory(on(sister))
        val phone = Phone(allowed = false)
        use(repository, phone).onLiveMessage(netflix())
        assertTrue(phone.sent.isEmpty())
        assertEquals(SeenOutcome.NO_PERMISSION, repository.seenEntries.single().outcome)
    }

    @Test
    fun aTextThePhoneRefusesIsNotedAsFailed() {
        val repository = Memory(on(sister))
        val phone = Phone(accepts = false)
        use(repository, phone).onLiveMessage(netflix())
        assertEquals(1, phone.sent.size)
        assertEquals(SeenOutcome.SEND_FAILED, repository.seenEntries.single().outcome)
    }

    @Test
    fun aBankCodeIsNeverPassedOn() {
        val repository = Memory(on(sister))
        val phone = Phone()
        val bank = classifier.classify(
            SmsMessage(2, "AX-HDFCBK", "123456 is the OTP for txn of Rs.1,500.00 at NETFLIX on card ending 4321. Do not share it.", now - 5_000L, isRead = false)
        )
        use(repository, phone).onLiveMessage(bank)
        assertTrue(phone.sent.isEmpty())
    }

    @Test
    fun theTestTextNeedsPermissionAndWaitsAMinuteBetweenSends() {
        val repository = Memory(on(sister))
        assertEquals(ShareTestResult.NO_PERMISSION, use(repository, Phone(allowed = false)).sendTest(sister))
        val phone = Phone()
        val shareCodes = use(repository, phone)
        assertEquals(ShareTestResult.QUEUED, shareCodes.sendTest(sister))
        assertEquals(CodeSharing.TEST_TEXT, phone.sent.single().second)
        assertEquals(ShareTestResult.TOO_SOON, shareCodes.sendTest(sister))
        assertEquals(ShareTestResult.FAILED, use(Memory(on(sister)), Phone(accepts = false)).sendTest(sister))
    }

    @Test
    fun aTestCodeFollowsTheRealRulesAndSaysWhatHappened() {
        val phone = Phone()
        assertEquals("Switch Share codes on first", use(Memory(CodeSharingRules(enabled = false, contacts = listOf(sister))), phone).sendTestCode(sister, "netflix"))
        assertEquals("Choose a sender first", use(Memory(on(sister)), phone).sendTestCode(sister, "nothing-like-it"))
        val repository = Memory(on(sister))
        assertEquals("Test code sent to Sister", use(repository, phone).sendTestCode(sister, "netflix"))
        assertTrue(phone.sent.single().second.startsWith("Zyke TEST"))
        // The real history is untouched by a test: nothing is remembered as already sent.
        assertTrue(repository.remembered.isEmpty())
        assertEquals("A test was just sent: wait a minute", use(repository, phone).sendTestCode(sister, "netflix"))
    }
}
