package com.zyke.message.domain

import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.classification.MessageClassifier
import com.zyke.message.domain.conversation.ConversationBuilder
import com.zyke.message.domain.conversation.SenderGroups
import com.zyke.message.domain.ledger.Counting
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.model.SmsMessage
import com.zyke.message.domain.model.UserMessageState
import com.zyke.message.domain.nickname.CategoryChoice
import com.zyke.message.domain.nickname.NamingEdits
import com.zyke.message.domain.repository.CategoryOverrideRepository
import com.zyke.message.domain.repository.MutedSenderRepository
import com.zyke.message.domain.repository.NicknameRepository
import com.zyke.message.domain.repository.NoCustomCategories
import com.zyke.message.domain.repository.SenderImageRepository
import com.zyke.message.domain.repository.SmsRepository
import com.zyke.message.domain.usecase.ObserveMessagesUseCase
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sender alias groups: senders given the same name and the same category are one row in the sender-wise inbox, share one picture,
 * and open as one conversation. Everything runs through the real inbox pipeline, so what is pinned is what a person gets.
 */
class SenderGroupsTest {
    private val classifier = MessageClassifier()
    private val builder = ConversationBuilder()
    private val base = 1_700_000_000_000L
    private val carrier = MessageCategory.NETWORK_CARRIERS

    private class Names(initial: Map<String, String> = emptyMap()) : NicknameRepository {
        override val nicknames = MutableStateFlow(initial)
        override fun set(key: String, name: String?) { nicknames.value = if (name.isNullOrBlank()) nicknames.value - key else nicknames.value + (key to name) }
    }

    private class Overrides(initial: Map<String, MessageCategory> = emptyMap()) : CategoryOverrideRepository {
        override val overrides = MutableStateFlow(initial)
        override fun set(key: String, category: MessageCategory?) { overrides.value = if (category == null) overrides.value - key else overrides.value + (key to category) }
        override fun clearAll() { overrides.value = emptyMap() }
    }

    private class Pictures(keys: Set<String> = emptySet(), stamps: Map<String, Long> = emptyMap()) : SenderImageRepository {
        override val keysWithImage = MutableStateFlow(keys)
        override val chosenAt: StateFlow<Map<String, Long>> = MutableStateFlow(stamps)
    }

    private class Muted(initial: Set<String>) : MutedSenderRepository {
        override val muted = MutableStateFlow(initial)
        override fun setMuted(senderKey: String, muted: Boolean) { this.muted.value = if (muted) this.muted.value + senderKey else this.muted.value - senderKey }
    }

    private class Sms(private val messages: List<SmsMessage>) : SmsRepository {
        override fun observeInbox(): Flow<List<SmsMessage>> = flowOf(messages)
    }

    private var nextId = 1L
    private fun sms(sender: String, body: String, minutes: Long, read: Boolean = true) = SmsMessage(nextId++, sender, body, base + minutes * 60_000, read)

    private fun run(
        inbox: List<SmsMessage>,
        names: Names = Names(),
        overrides: Overrides = Overrides(),
        pictures: Pictures = Pictures(),
        muted: Muted = Muted(emptySet())
    ): List<ClassifiedMessage> = runBlocking {
        ObserveMessagesUseCase(
            Sms(inbox), classifier, Dispatchers.Unconfined,
            categoryOverrides = overrides, senderImages = pictures, mutedSenders = muted, nicknameRepository = names
        )().first()
    }

    /** The four headers of the real example, each with a message or two, in one inbox. */
    private fun airtelInbox() = listOf(
        sms("AIRTEL-S", "Your daily data is 80% used", 10, read = false),
        sms("VM-AIRTEL-S", "Your Airtel bill of Rs 799 is due on 5 Dec", 50, read = false),
        sms("AX-AIRTELP-T", "Recharge successful, validity 28 days", 30),
        sms("Airtel", "Welcome to Airtel Thanks", 5, read = false),
        sms("VM-HDFCBK", "Your statement is ready", 40)
    )

    private val airtelKeys = listOf("airtel-s", "vm-airtel-s", "ax-airtelp-t", "airtel")

    private fun grouped(vararg names: String): Pair<Names, Overrides> {
        val given = airtelKeys.zip(names.toList()).toMap()
        return Names(given) to Overrides(airtelKeys.associateWith { carrier })
    }

    // ---- the group, and what makes one

    @Test
    fun sendersWithTheSameNameAndCategoryAreOneRowWithEverythingInIt() {
        val (names, overrides) = grouped("Airtel", "Airtel", "AIRTEL ", "Airtel!")
        val all = run(airtelInbox(), names, overrides)

        val rows = builder.conversations(all, UserMessageState())
        val airtel = rows.single { it.isGroup }
        assertEquals(2, rows.size)
        assertEquals("group:airtel|NETWORK_CARRIERS", airtel.key)
        assertEquals("airtel|NETWORK_CARRIERS", airtel.groupKey)
        assertEquals(4, airtel.messages.size)
        assertEquals("the newest message of any member is the preview", "Your Airtel bill of Rs 799 is due on 5 Dec", airtel.newest.message.body)
        assertEquals("unread counts add up", 3, airtel.unreadCount)
        assertEquals(listOf("VM-AIRTEL-S", "AX-AIRTELP-T", "AIRTEL-S", "Airtel"), airtel.memberSenders)
        assertEquals("the person's name is the row's name", "Airtel", airtel.merchant.name)
        assertTrue("the other sender is untouched", rows.any { it.key == "HDFCBK" && !it.isGroup })
    }

    @Test
    fun theSameNameInAnotherCategoryOrWithNoneIsNotMerged() {
        val names = Names(airtelKeys.associateWith { "Airtel" })
        // Two senders are Network Carrier, one is Utilities, one has no category chosen at all (the app's own guess does not count).
        val overrides = Overrides(mapOf("airtel-s" to carrier, "vm-airtel-s" to carrier, "ax-airtelp-t" to MessageCategory.UTILITIES))
        val rows = builder.conversations(run(airtelInbox(), names, overrides), UserMessageState())

        val group = rows.single { it.isGroup }
        // AIRTEL-S and the sender key AIRTEL (VM-AIRTEL-S, plus "Airtel", which has no category chosen but is the same sender) are the two members.
        assertEquals(3, group.messages.size)
        assertEquals(setOf("AIRTEL-S", "VM-AIRTEL-S", "Airtel"), group.memberSenders.toSet())
        assertEquals("the Utilities sender and the other one stay on their own", setOf("AIRTELP", "HDFCBK"), rows.filter { !it.isGroup }.map { it.key }.toSet())
    }

    @Test
    fun aNameAloneNeverMerges() {
        val rows = builder.conversations(run(airtelInbox(), Names(airtelKeys.associateWith { "Airtel" })), UserMessageState())
        assertTrue(rows.none { it.isGroup })
        assertEquals(setOf("AIRTEL-S", "AIRTEL", "AIRTELP", "HDFCBK"), rows.map { it.key }.toSet())
    }

    @Test
    fun namesAreComparedByCaseSpacingAndPunctuationOnlyNeverFuzzily() {
        assertEquals(SenderGroups.nameKey("airtel"), SenderGroups.nameKey("AIRTEL "))
        assertEquals(SenderGroups.nameKey("Airtel"), SenderGroups.nameKey("  Airtel!!"))
        assertEquals(SenderGroups.nameKey("Bajaj  SIP"), SenderGroups.nameKey("bajaj-sip"))
        assertFalse("Air-tel is two words, not the same name as Airtel", SenderGroups.nameKey("Air-tel") == SenderGroups.nameKey("Airtel"))
        assertFalse(SenderGroups.nameKey("Airtel") == SenderGroups.nameKey("Airtell"))
        assertFalse(SenderGroups.nameKey("Airtel") == SenderGroups.nameKey("Airtel Xstream"))
    }

    @Test
    fun clearingOrChangingANameOrCategoryTakesTheSenderOutOfTheGroupAtOnce() {
        val (names, overrides) = grouped("Airtel", "Airtel", "Airtel", "Airtel")
        val inbox = airtelInbox()
        assertEquals(listOf(4), builder.conversations(run(inbox, names, overrides), UserMessageState()).filter { it.isGroup }.map { it.messages.size })

        names.set("ax-airtelp-t", null)
        val afterClear = builder.conversations(run(inbox, names, overrides), UserMessageState())
        assertEquals(3, afterClear.single { it.isGroup }.messages.size)
        assertTrue(afterClear.any { it.key == "AIRTELP" && !it.isGroup })

        overrides.set("airtel-s", MessageCategory.UTILITIES)
        val afterRefile = builder.conversations(run(inbox, names, overrides), UserMessageState())
        // Left: vm-airtel-s and airtel share a sender key (AIRTEL), so they are one sender again and no group of two senders remains.
        assertTrue(afterRefile.none { it.isGroup })
    }

    @Test
    fun aNameOrCategoryGivenToOnePaymentOrAPayeeDoesNotSpeakForTheSender() {
        val tx = classifier.classify(sms("AX-AIRTELP-T", "Sent Rs.540.00\nFrom HDFC Bank A/C *5765\nTo  Corner Cafe \nOn 26/10/26\nRef 1", 1))
        val key = CategoryKey.of(tx)!!
        val payeeNamed = tx.copy(merchant = tx.merchant.copy(name = "Airtel", renamed = true, originalName = "Corner Cafe"), categoryOverridden = true)
        assertTrue("a payee's name is not the sender's", key != CategoryKey.normalise(tx.message.sender))
        assertNull(SenderGroups.keyOf(payeeNamed))
        val own = classifier.classify(sms("AIRTEL-S", "hello", 2))
        val named = own.copy(merchant = own.merchant.copy(name = "Airtel", renamed = true, originalName = "AIRTEL-S"), categoryOverridden = true, category = carrier)
        assertEquals("airtel|NETWORK_CARRIERS", SenderGroups.keyOf(named))
        assertNull("one payment's own name", SenderGroups.keyOf(named.copy(nicknameOwn = true)))
        assertNull("one payment's own category", SenderGroups.keyOf(named.copy(categoryOwn = true)))
        assertNull("a guessed category", SenderGroups.keyOf(named.copy(categoryOverridden = false)))
        assertNull("a hand-made entry is named from the start, not by a nickname", SenderGroups.keyOf(named.copy(merchant = named.merchant.copy(originalName = null))))
    }

    // ---- the picture

    private fun imageKeysByHeader(all: List<ClassifiedMessage>) = all.associate { it.message.sender to it.merchant.imageKey }

    @Test
    fun aMemberWithNoPictureShowsTheGroupsAndNothingIsCopied() {
        val (names, overrides) = grouped("Airtel", "Airtel", "Airtel", "Airtel")
        val all = run(airtelInbox(), names, overrides, Pictures(setOf("ax-airtelp-t")))
        val images = imageKeysByHeader(all)
        assertEquals("ax-airtelp-t", images["AIRTEL-S"])
        assertEquals("ax-airtelp-t", images["VM-AIRTEL-S"])
        assertEquals("ax-airtelp-t", images["AX-AIRTELP-T"])
        assertEquals("ax-airtelp-t", images["Airtel"])
        assertNull("a sender outside the group is not touched", images["VM-HDFCBK"])
        assertEquals("ax-airtelp-t", builder.conversations(all, UserMessageState()).single { it.isGroup }.merchant.imageKey)
    }

    @Test
    fun theMostRecentlyChosenPictureWinsSoChoosingOnOneMemberAppliesToAll() {
        val (names, overrides) = grouped("Airtel", "Airtel", "Airtel", "Airtel")
        val pictures = Pictures(setOf("airtel-s", "ax-airtelp-t"), mapOf("airtel-s" to 100L, "ax-airtelp-t" to 200L))
        assertEquals(setOf("ax-airtelp-t"), run(airtelInbox(), names, overrides, pictures).filter { it.message.sender != "VM-HDFCBK" }.mapTo(HashSet()) { it.merchant.imageKey })
        // Removing the newest one shows the older one, for all of them.
        val removed = Pictures(setOf("airtel-s"), mapOf("airtel-s" to 100L))
        assertEquals(setOf("airtel-s"), run(airtelInbox(), names, overrides, removed).filter { it.message.sender != "VM-HDFCBK" }.mapTo(HashSet()) { it.merchant.imageKey })
    }

    @Test
    fun pictureTiesGoToTheLargerMemberThenTheSmallerKeyAndNeverFlip() {
        val (names, overrides) = grouped("Airtel", "Airtel", "Airtel", "Airtel")
        val inbox = airtelInbox() + sms("AX-AIRTELP-T", "one more", 60) + sms("AX-AIRTELP-T", "and another", 61)
        val first = run(inbox, names, overrides, Pictures(setOf("airtel-s", "ax-airtelp-t")))
        assertEquals("the member with more messages", "ax-airtelp-t", imageKeysByHeader(first)["AIRTEL-S"])
        val equal = run(airtelInbox(), names, overrides, Pictures(setOf("vm-airtel-s", "airtel-s")))
        assertEquals("then the smaller key", "airtel-s", imageKeysByHeader(equal)["AX-AIRTELP-T"])
    }

    @Test
    fun aPictureChosenForOnePaymentStaysOnThatPaymentAndNoGroupMeansNoChange() {
        val all = run(airtelInbox(), Names(), Overrides(), Pictures(setOf("airtel-s")))
        val sharedStage = SenderGroups.shareImages(all, emptyMap())
        assertSame("no group: the very same list", all, sharedStage)

        val (names, overrides) = grouped("Airtel", "Airtel", "Airtel", "Airtel")
        val withGroup = run(airtelInbox(), names, overrides, Pictures(setOf("airtel-s")))
        val own = withGroup.first { it.message.sender == "AX-AIRTELP-T" }
        val patched = withGroup.map { if (it.id == own.id) it.copy(merchant = it.merchant.copy(imageKey = "msg:${it.id}")) else it }
        assertEquals("msg:${own.id}", SenderGroups.shareImages(patched, emptyMap()).first { it.id == own.id }.merchant.imageKey)
    }

    // ---- the thread

    @Test
    fun openingAnyMemberOpensTheWholeGroupNewestFirstAndEachMessageKeepsItsOwnHeader() {
        val (names, overrides) = grouped("Airtel", "Airtel", "Airtel", "Airtel")
        val all = run(airtelInbox(), names, overrides)
        val zone = ZoneId.of("UTC")

        for (key in listOf("group:airtel|NETWORK_CARRIERS", "AIRTELP", "AIRTEL-S", "AIRTEL")) {
            val thread = builder.thread(all, key, UserMessageState(), zone)!!
            assertEquals(key, 4, thread.conversation.messages.size)
            assertEquals("group:airtel|NETWORK_CARRIERS", thread.conversation.key)
            assertEquals(listOf("VM-AIRTEL-S", "AX-AIRTELP-T", "AIRTEL-S", "Airtel"), thread.sections.flatMap { s -> s.items.map { it.newest.message.sender } })
        }
        assertNull(builder.thread(all, "group:nobody|NETWORK_CARRIERS", UserMessageState(), zone))
        // A sender that is not in the group opens alone.
        assertEquals(1, builder.thread(all, "HDFCBK", UserMessageState(), zone)!!.conversation.messages.size)
    }

    @Test
    fun archivedMessagesLeaveTheGroupAndAnEmptyGroupIsGone() {
        val (names, overrides) = grouped("Airtel", "Airtel", "Airtel", "Airtel")
        val all = run(airtelInbox(), names, overrides)
        val ids = all.filter { it.message.sender != "VM-HDFCBK" }.map { it.id }.toSet()
        val some = UserMessageState(archivedIds = setOf(ids.first()))
        assertEquals(3, builder.conversations(all, some).single { it.isGroup }.messages.size)
        assertTrue(builder.conversations(all, UserMessageState(archivedIds = ids)).none { it.isGroup })
        assertNull(builder.thread(all, "group:airtel|NETWORK_CARRIERS", UserMessageState(archivedIds = ids), ZoneId.of("UTC")))
    }

    @Test
    fun searchFindsAGroupByAMembersHeader() {
        val (names, overrides) = grouped("Airtel", "Airtel", "Airtel", "Airtel")
        val all = run(airtelInbox(), names, overrides)
        assertEquals(listOf("group:airtel|NETWORK_CARRIERS"), builder.conversations(all, UserMessageState(), "AIRTELP").map { it.key })
    }

    // ---- pinned, muted

    @Test
    fun mutingStaysOnTheRawSenderAndAGroupIsMarkedMutedOnlyWhenAllOfItIs() {
        val (names, overrides) = grouped("Airtel", "Airtel", "Airtel", "Airtel")
        val inbox = airtelInbox()
        val one = run(inbox, names, overrides, muted = Muted(setOf("AIRTELP")))
        val group = builder.conversations(one, UserMessageState()).single { it.isGroup }
        assertFalse("one muted member does not mute the group", group.isMuted)
        assertEquals("the muted member's messages are still in it", 4, group.messages.size)
        assertEquals(listOf(true), group.messages.filter { it.message.sender == "AX-AIRTELP-T" }.map { it.isMuted }.distinct())

        val all = run(inbox, names, overrides, muted = Muted(setOf("AIRTELP", "AIRTEL", "AIRTEL-S")))
        assertTrue(builder.conversations(all, UserMessageState()).single { it.isGroup }.isMuted)
    }

    @Test
    fun aGroupIsPinnedWhenAnyOfItsMessagesIs() {
        val (names, overrides) = grouped("Airtel", "Airtel", "Airtel", "Airtel")
        val all = run(airtelInbox(), names, overrides)
        val member = all.first { it.message.sender == "AX-AIRTELP-T" }
        assertFalse(builder.conversations(all, UserMessageState()).single { it.isGroup }.hasPinned)
        assertTrue(builder.conversations(all, UserMessageState(pinnedIds = setOf(member.id))).single { it.isGroup }.hasPinned)
    }

    // ---- counting is untouched

    @Test
    fun groupingChangesNoTotalAndNoPaymentCount() {
        val payment = "Sent Rs.540.00\nFrom HDFC Bank A/C *5765\nTo  Corner Cafe \nOn 26/10/26\nRef %d"
        val inbox = airtelInbox() + listOf(
            sms("AX-AIRTELP-T", payment.format(11), 70), sms("AIRTEL-S", payment.format(12), 71), sms("VM-HDFCBK", payment.format(13), 72)
        )
        val plain = run(inbox)
        val (names, overrides) = grouped("Airtel", "Airtel", "Airtel", "Airtel")
        val withGroups = run(inbox, names, overrides, Pictures(setOf("airtel-s")))
        assertEquals(plain.map { Counting.of(it) }, withGroups.map { Counting.of(it) })
        assertEquals(plain.map { it.id }, withGroups.map { it.id })
    }

    // ---- the stage costs one pass

    @Test
    fun anInboxWithNoGroupIsOnePassAndTheSameListComesBack() {
        val big = (1..40_000).map { classifier.classify(SmsMessage(it.toLong(), "VM-SENDER${it % 300}", "hello $it", base + it, true)) }
        val started = System.nanoTime()
        assertTrue(SenderGroups.index(big).isEmpty)
        assertSame(big, SenderGroups.shareImages(big, emptyMap()))
        assertTrue("40,000 messages take well under a second", (System.nanoTime() - started) / 1_000_000 < 1_500)
    }

    // ---- the nudge and the editor line

    private fun inboxMessages() = run(airtelInbox())

    @Test
    fun namingASecondSenderWithTheSameNameAndCategoryReportsTheGroupAndCopiesNoPicture() {
        val names = Names(mapOf("airtel-s" to "Airtel", "airtel" to "airtel"))
        val overrides = Overrides(mapOf("airtel-s" to carrier, "airtel" to carrier))
        val edits = NamingEdits(names, overrides, NoCustomCategories)

        val outcome = edits.apply(
            NamingEdits.Request(listOf(NamingEdits.Target("ax-airtelp-t")), "Airtel", CategoryChoice.of(carrier)),
            inboxMessages(), setOf("airtel-s")
        )
        val joined = outcome.joined
        assertNotNull(joined)
        assertEquals("Airtel", joined?.name)
        assertEquals("AIRTEL-S and Airtel are two other senders", 2, joined?.otherSenders)
        assertTrue("the picture is shared by the group, not copied", outcome.pictureCopies.isEmpty())
    }

    @Test
    fun namingASenderWithTheSameNameInAnotherCategoryOrNoneShowsNothingAndStillCopiesThePicture() {
        val names = Names(mapOf("airtel-s" to "Airtel"))
        val overrides = Overrides(mapOf("airtel-s" to carrier))
        val edits = NamingEdits(names, overrides, NoCustomCategories)

        val other = edits.apply(
            NamingEdits.Request(listOf(NamingEdits.Target("ax-airtelp-t")), "Airtel", CategoryChoice.of(MessageCategory.UTILITIES)),
            inboxMessages(), setOf("airtel-s")
        )
        assertNull(other.joined)
        assertEquals("the older behaviour: a name in use brings its picture as a copy", listOf("airtel-s" to "ax-airtelp-t"), other.pictureCopies)

        val none = NamingEdits(Names(mapOf("airtel-s" to "Airtel")), Overrides(), NoCustomCategories).apply(
            NamingEdits.Request(listOf(NamingEdits.Target("ax-airtelp-t")), "Airtel", inherit = false), inboxMessages(), emptySet()
        )
        assertNull(none.joined)
    }

    @Test
    fun theEditorListsTheOtherHeadersOfTheGroup() {
        val (names, overrides) = grouped("Airtel", "Airtel", "Airtel", "Airtel")
        val index = SenderGroups.index(run(airtelInbox(), names, overrides))
        assertEquals(setOf("VM-AIRTEL-S", "Airtel", "AIRTEL-S"), SenderGroups.alsoUsedBy(index, "AX-AIRTELP-T").toSet())
        // Headers that are one sender key ("VM-AIRTEL-S" and "Airtel") are not told apart, so neither lists the other.
        assertEquals(listOf("AIRTEL-S", "AX-AIRTELP-T"), SenderGroups.alsoUsedBy(index, "VM-AIRTEL-S").sorted())
        assertTrue(SenderGroups.alsoUsedBy(index, "VM-HDFCBK").isEmpty())
    }
}
