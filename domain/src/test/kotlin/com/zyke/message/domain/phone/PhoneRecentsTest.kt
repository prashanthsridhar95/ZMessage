package com.zyke.message.domain.phone

import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuitePermission
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneRecentsTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private val now = Instant.parse("2026-03-10T12:00:00Z").toEpochMilli()
    private val hour = 3_600_000L

    private fun call(id: Long, number: String, type: CallType, ago: Long, name: String? = null, seconds: Long = 0, seen: Boolean = true) =
        CallLogEntry(id, number, name, type, now - ago, seconds, seen)

    @Test fun callsOfOneNumberAndOutcomeInARowAreOneGroupWithACount() {
        val days = RecentCalls.group(
            listOf(
                call(1, "+91 98765 43210", CallType.MISSED, hour),
                call(2, "098765 43210", CallType.MISSED, 2 * hour),
                call(3, "+919876543210", CallType.MISSED, 3 * hour),
                call(4, "+919876543210", CallType.OUTGOING, 4 * hour, seconds = 20)
            ),
            now, zone
        )
        assertEquals(1, days.size)
        assertEquals(DayLabel.TODAY, days.single().label)
        val groups = days.single().groups
        assertEquals(listOf(3, 1), groups.map { it.count })
        assertEquals(listOf(1L, 2L, 3L), groups.first().ids)
        assertEquals(1L, groups.first().key)
    }

    @Test fun anotherNumberBetweenTwoCallsSplitsThem() {
        val groups = RecentCalls.group(
            listOf(call(1, "111222333", CallType.INCOMING, hour), call(2, "999888777", CallType.INCOMING, 2 * hour), call(3, "111222333", CallType.INCOMING, 3 * hour)),
            now, zone
        ).single().groups
        assertEquals(listOf(1, 1, 1), groups.map { it.count })
    }

    @Test fun daysAreLabelledAndOrderedNewestFirst() {
        val days = RecentCalls.group(
            listOf(call(1, "111222333", CallType.INCOMING, 30 * hour), call(2, "111222333", CallType.INCOMING, hour), call(3, "111222333", CallType.INCOMING, 100 * hour)),
            now, zone
        )
        assertEquals(listOf(DayLabel.TODAY, DayLabel.YESTERDAY, DayLabel.DATE), days.map { it.label })
        assertEquals(listOf(2L, 1L, 3L), days.map { it.groups.single().latest.id })
    }

    @Test fun aCallAcrossMidnightIsNotGroupedWithTheNextDay() {
        val days = RecentCalls.group(
            listOf(call(1, "111222333", CallType.INCOMING, hour), call(2, "111222333", CallType.INCOMING, 13 * hour)), now, zone
        )
        assertEquals(2, days.size)
    }

    @Test fun hiddenIdsAreLeftOutAndNamesComeFromTheLogOrTheContacts() {
        val entries = listOf(call(1, "+919876543210", CallType.INCOMING, hour, name = "Cached"), call(2, "+911111111111", CallType.INCOMING, 2 * hour))
        val shown = RecentCalls.group(entries, now, zone, hidden = setOf(2L), contactNames = mapOf("9876543210" to "Asha")).single().groups
        assertEquals(listOf("Asha"), shown.map { it.name })
        val cached = RecentCalls.group(entries, now, zone).single().groups
        assertEquals(listOf("Cached", null), cached.map { it.name })
        assertEquals("+911111111111", RecentCalls.title(cached.last()))
    }

    @Test fun aPrivateCallerHasNoNumberToCall() {
        val group = RecentCalls.group(listOf(call(1, "", CallType.MISSED, hour)), now, zone).single().groups.single()
        assertFalse(group.callable)
        assertEquals("Unknown caller", RecentCalls.title(group))
        assertEquals("Unknown", RecentCalls.subtitleNumber(group))
    }

    @Test fun searchMatchesANameOrDigitsOfANumber() {
        val entries = listOf(call(1, "+919876543210", CallType.INCOMING, hour, name = "Asha Rao"), call(2, "+911234567890", CallType.INCOMING, 2 * hour))
        assertEquals(listOf(1L), RecentCalls.filter(entries, "asha").map { it.id })
        assertEquals(listOf(2L), RecentCalls.filter(entries, "123 456").map { it.id })
        assertEquals(2, RecentCalls.filter(entries, "  ").size)
        assertEquals(listOf(2L), RecentCalls.filter(entries, "Priya", mapOf("1234567890" to "Priya")).map { it.id })
        assertTrue(RecentCalls.filter(entries, "9").isEmpty())
    }

    @Test fun theBadgeCountsOnlyUnseenMissedCalls() {
        val entries = listOf(
            call(1, "111", CallType.MISSED, hour, seen = false), call(2, "111", CallType.MISSED, hour, seen = true),
            call(3, "111", CallType.INCOMING, hour, seen = false)
        )
        assertEquals(1, RecentCalls.missedBadge(entries))
        assertTrue(RecentCalls.group(entries, now, zone).single().groups.first().hasNewMissed)
    }

    @Test fun durationsReadInTheTwoBiggestUnits() {
        assertEquals("0 s", CallFormat.duration(0))
        assertEquals("45 s", CallFormat.duration(45))
        assertEquals("2 min", CallFormat.duration(120))
        assertEquals("2 min 5 s", CallFormat.duration(125))
        assertEquals("1 h 1 min", CallFormat.duration(3_700))
        assertEquals("1 h", CallFormat.duration(3_600))
        assertEquals("0 s", CallFormat.duration(-5))
    }

    @Test fun everyCallTypeHasAWordAndAConnectedCallAddsItsLength() {
        assertEquals(CallType.entries.size, CallType.entries.map { CallFormat.typeLabel(it) }.toSet().size)
        assertEquals("Outgoing, 2 min", CallFormat.summary(call(1, "1", CallType.OUTGOING, 0, seconds = 120)))
        assertEquals("Missed", CallFormat.summary(call(1, "1", CallType.MISSED, 0, seconds = 12)))
        val group = RecentCalls.group(listOf(call(1, "+919876543210", CallType.MISSED, hour, name = "Asha"), call(2, "+919876543210", CallType.MISSED, 2 * hour)), now, zone)
            .single().groups.single()
        assertEquals("Missed call with Asha, 2 times, 11:00 am", CallFormat.spoken(group, "11:00 am"))
    }

    @Test fun frequentNumbersNeedTwoCallsAndRankByCountThenRecency() {
        val entries = listOf(
            call(1, "+91 98765 43210", CallType.OUTGOING, 1 * hour, name = "Asha"), call(2, "098765 43210", CallType.INCOMING, 2 * hour),
            call(3, "1112223334", CallType.OUTGOING, 3 * hour), call(4, "1112223334", CallType.OUTGOING, 4 * hour), call(5, "1112223334", CallType.OUTGOING, 5 * hour),
            call(6, "5556667778", CallType.INCOMING, 6 * hour), call(7, "", CallType.MISSED, 7 * hour), call(8, "", CallType.MISSED, 8 * hour),
            call(9, "7778889990", CallType.BLOCKED, 9 * hour), call(10, "7778889990", CallType.BLOCKED, 9 * hour)
        )
        val top = FrequentNumbers.top(entries)
        assertEquals(listOf("1112223334", "+91 98765 43210"), top.map { it.number })
        assertEquals(listOf(3, 2), top.map { it.count })
        assertEquals("Asha", top.last().name)
        assertEquals(1, FrequentNumbers.top(entries, limit = 1).size)
        assertTrue(FrequentNumbers.top(entries, limit = -2).isEmpty())
    }

    private fun contact(id: Long, name: String, number: String? = null, starred: Boolean = false) =
        ContactSummary(id, "k$id", name, starred, primaryNumber = number)

    @Test fun aServiceCodeIsDialledAsTypedAndNumbersAreNormalised() {
        assertEquals("*#06#", CallPlacerRules.numberFor("*#06#"))
        assertEquals("*123#", CallPlacerRules.numberFor(" *123# "))
        assertEquals("+919876543210", CallPlacerRules.numberFor("+91 98765 43210"))
        assertNull(CallPlacerRules.numberFor("*"))
        assertNull(CallPlacerRules.numberFor("AB*1"))
    }

    @Test fun theKeypadSpellsNamesAndMatchesTheStartOfAnyWord() {
        assertEquals("2742 726", PhoneT9.spell("Asha Rao"))
        assertEquals("2742", PhoneT9.spell("Ásha"))
        assertTrue(PhoneT9.matchesName("Asha Rao", "2742"))
        assertTrue("second word", PhoneT9.matchesName("Asha Rao", "726"))
        assertTrue("words run together", PhoneT9.matchesName("Asha Rao", "2742726"))
        assertFalse(PhoneT9.matchesName("Asha Rao", "2"))
        assertFalse(PhoneT9.matchesName("Asha Rao", "9999"))
        assertFalse(PhoneT9.matchesName("", "27"))
        assertFalse(PhoneT9.matchesName("Asha", "2*"))
        assertTrue(PhoneT9.matchesNumber("+91 98765 43210", "76543"))
        assertFalse(PhoneT9.matchesNumber("+91 98765 43210", "76"))
    }

    @Test fun typedDigitsAreOnlyForPlainNumbers() {
        assertEquals("2742", PhoneT9.typedDigits("2742"))
        assertNull(PhoneT9.typedDigits("+9198"))
        assertNull(PhoneT9.typedDigits("12#"))
        assertNull(PhoneT9.typedDigits(""))
    }

    @Test fun suggestionsPutNameStartsFirstThenNumbersWithoutDuplicates() {
        val all = listOf(
            contact(1, "Rao Asha", "111"), contact(2, "Asha Kumar", "222", starred = true), contact(3, "Bob", "99274211"),
            contact(4, "Ashley", "333"), contact(5, "Ashok", "444")
        )
        val picked = ContactSuggestions.pick(all, "2742", byNumber = listOf(all[2]), limit = 5)
        assertEquals(listOf(2L, 1L, 3L), picked.map { it.id })
        assertTrue(ContactSuggestions.pick(all, "+2742").isEmpty())
        assertEquals(1, ContactSuggestions.pick(all, "2742", limit = 1).size)
    }

    @Test fun callPromptExplainsOnceAndOnlyWhereItCanHelp() {
        val denied = PhoneAccess(call = PermissionState.DENIED, telephony = true, askedCall = false)
        assertEquals(CallStep.EXPLAIN, CallPrompt.step(CallCapability.DIAL_PAD, denied))
        assertEquals(CallStep.PLACE, CallPrompt.step(CallCapability.DIAL_PAD, denied.copy(askedCall = true)))
        assertEquals(CallStep.PLACE, CallPrompt.step(CallCapability.DIAL_PAD, denied.copy(call = PermissionState.PERMANENTLY_DENIED)))
        assertEquals(CallStep.PLACE, CallPrompt.step(CallCapability.DIAL_PAD, denied.copy(telephony = false)))
        assertEquals(CallStep.PLACE, CallPrompt.step(CallCapability.DIRECT, denied))
        assertEquals(CallStep.UNAVAILABLE, CallPrompt.step(CallCapability.NONE, denied))
    }

    @Test fun theSystemRemembersAskedButNeverTheAnswer() {
        val system = InMemoryPhoneSystem()
        assertFalse(system.asked(SuitePermission.CALL_PHONE))
        system.markAsked(listOf(SuitePermission.CALL_PHONE))
        assertTrue(system.asked(SuitePermission.CALL_PHONE))
        assertFalse(system.granted(SuitePermission.CALL_PHONE))
        system.grant(SuitePermission.CALL_PHONE)
        assertTrue(system.granted(SuitePermission.CALL_PHONE))
        assertFalse(NoPhoneSystem.hasTelephony())
        assertTrue(PhoneAccess(callLog = PermissionState.GRANTED, writeLog = PermissionState.GRANTED).let { it.canReadLog && it.canWriteLog })
    }

    @Test fun theDemoLogIsMadeUpAndStaysInMemory() = runBlocking {
        val log = DemoCallLog(now)
        val all = log.observeRecents().first()
        assertTrue(all.size >= 6)
        assertTrue(all.all { it.number.isEmpty() || it.number.startsWith("+1 555") })
        assertEquals(2, RecentCalls.missedBadge(all))
        log.markSeen()
        assertEquals(0, RecentCalls.missedBadge(log.observeRecents().first()))
        assertEquals(3, log.observeHistory("+15550100456").first().size)
        assertEquals(2, log.observeRecents(2).first().size)
        assertTrue(log.delete(listOf(3L)))
        assertEquals(2, log.observeHistory("+15550100456").first().size)
        assertTrue(log.clear())
        assertTrue(log.observeRecents().first().isEmpty())
    }
}
