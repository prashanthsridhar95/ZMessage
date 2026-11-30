package com.zyke.message.presentation.ledger

import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.categories.CustomCategoryState
import com.zyke.message.domain.classification.MessageClassifier
import com.zyke.message.domain.ledger.NoCardBills
import com.zyke.message.domain.ledger.NoManualEntries
import com.zyke.message.domain.ledger.NoSamePayments
import com.zyke.message.domain.ledger.SetAsideStore
import com.zyke.message.domain.logo.LogoEntry
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.model.SmsMessage
import com.zyke.message.domain.nickname.NamingEdits
import com.zyke.message.domain.notes.PaymentNotes
import com.zyke.message.domain.repository.CategoryOverrideRepository
import com.zyke.message.domain.repository.CustomCategoryStore
import com.zyke.message.domain.repository.LogoListRepository
import com.zyke.message.domain.repository.NicknameRepository
import com.zyke.message.domain.repository.PaymentNotesRepository
import com.zyke.message.domain.repository.SenderImageRepository
import com.zyke.message.domain.repository.TokenRuleRepository
import com.zyke.message.presentation.ledger.LedgerContract.CategorySave
import com.zyke.message.presentation.ledger.LedgerContract.Effect
import com.zyke.message.presentation.ledger.LedgerContract.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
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
class LedgerViewModelTest {
    private class Names : NicknameRepository {
        val flow = MutableStateFlow<Map<String, String>>(emptyMap())
        override val nicknames: StateFlow<Map<String, String>> = flow
        override fun set(key: String, name: String?) { flow.value = if (name.isNullOrBlank()) flow.value - key else flow.value + (key to name) }
    }

    private class Overrides : CategoryOverrideRepository {
        val flow = MutableStateFlow<Map<String, MessageCategory>>(emptyMap())
        override val overrides: StateFlow<Map<String, MessageCategory>> = flow
        override fun set(key: String, category: MessageCategory?) { flow.value = if (category == null) flow.value - key else flow.value + (key to category) }
        override fun clearAll() { flow.value = emptyMap() }
    }

    private class Words : TokenRuleRepository {
        val flow = MutableStateFlow<Map<String, MessageCategory>>(emptyMap())
        override val rules: StateFlow<Map<String, MessageCategory>> = flow
        override fun set(token: String, category: MessageCategory?) { flow.value = if (category == null) flow.value - token else flow.value + (token to category) }
    }

    private class Images : SenderImageRepository {
        val keys = MutableStateFlow(setOf("raju"))
        override val keysWithImage: StateFlow<Set<String>> = keys
        val copies = mutableListOf<Pair<String, String>>()
        override suspend fun copyChosen(fromKey: String, toKey: String): Boolean { copies += fromKey to toKey; return true }
        override fun removeChosen(key: String) { keys.value = keys.value - key }
    }

    private class Logos : LogoListRepository {
        val flow = MutableStateFlow(listOf(LogoEntry("swiggy", "https://swiggy.com/logo.png")))
        override val entries: StateFlow<List<LogoEntry>> = flow
        override fun record(name: String, url: String): Boolean {
            if (!url.startsWith("https://")) return false
            flow.value = flow.value.filter { it.key != name } + LogoEntry(name, url)
            return true
        }
        override fun forget(name: String) { flow.value = flow.value.filter { it.key != name } }
    }

    private class Notes : PaymentNotesRepository {
        val flow = MutableStateFlow<Map<String, PaymentNotes>>(emptyMap())
        override val notes: StateFlow<Map<String, PaymentNotes>> = flow
        override fun set(key: String, value: PaymentNotes?) { flow.value = if (value == null || value.isEmpty) flow.value - key else flow.value + (key to value) }
    }

    private val classifier = MessageClassifier()
    private fun pay(id: Long, to: String) =
        classifier.classify(SmsMessage(id, "AD-HDFCBK", "Sent Rs.100.00\nFrom HDFC Bank A/C *5765\nTo $to\nOn 26/10/26\nRef $id", id * 1000, true))

    private val inbox = MutableStateFlow<List<ClassifiedMessage>>(listOf(pay(1, "Swiggy Instamart"), pay(2, "Swiggy Genie"), pay(3, "Raju Tea Stall")))
    private val names = Names()
    private val overrides = Overrides()
    private val words = Words()
    private val images = Images()
    private val logos = Logos()
    private val notes = Notes()
    private val customs = CustomCategoryStore(CustomCategoryState())

    private fun viewModel() = LedgerViewModel(
        names, overrides, customs, words, images, logos, notes, NamingEdits(names, overrides, customs),
        SetAsideStore(), NoManualEntries, NoCardBills, NoSamePayments,
        inbox = { inbox }, calmInbox = { inbox }, computation = Dispatchers.Unconfined
    )

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun theStateFollowsWhatWasTaught() {
        val model = viewModel()
        names.set("raju", "Raju")
        overrides.set("raju", MessageCategory.FOOD)
        words.set("swiggy", MessageCategory.FOOD)
        val state = model.state.value
        assertEquals("Raju", state.nicknames["raju"])
        assertEquals(MessageCategory.FOOD, state.overrides["raju"])
        assertEquals(MessageCategory.FOOD, state.wordRules["swiggy"])
        assertEquals(setOf("raju"), state.pictureKeys)
        assertEquals(listOf("swiggy"), state.logoEntries.map { it.key })
    }

    @Test fun forgettingARuleClearsItAndOffersAnUndoThatBringsItBack() = runTest {
        names.set("raju", "Raju")
        overrides.set("raju", MessageCategory.FOOD)
        val model = viewModel()
        model.onIntent(Intent.Clear(listOf("raju"), names = true, categories = true, undoText = "Rule forgotten"))
        assertNull(names.flow.value["raju"])
        assertNull(overrides.flow.value["raju"])
        val offer = model.effects.first() as Effect.Offer
        assertEquals("Rule forgotten", offer.message)
        assertEquals("Undo", offer.actionLabel)
        assertTrue(offer.isUndo)
        offer.action()
        assertEquals("Raju", names.flow.value["raju"])
        assertEquals(MessageCategory.FOOD, overrides.flow.value["raju"])
    }

    @Test fun aWordRuleForgottenComesBackWithTheUndo() = runTest {
        words.set("swiggy", MessageCategory.FOOD)
        val model = viewModel()
        model.onIntent(Intent.ForgetWordRule("swiggy", MessageCategory.FOOD))
        assertTrue(words.flow.value.isEmpty())
        (model.effects.first() as Effect.Offer).action()
        assertEquals(MessageCategory.FOOD, words.flow.value["swiggy"])
    }

    @Test fun aScreensOwnChoiceCanBeTakenBackWithASnapshot() {
        val model = viewModel()
        overrides.set("raju", MessageCategory.FOOD)
        val before = model.snapshot(listOf("raju"))
        overrides.set("raju", MessageCategory.FUEL)
        model.onIntent(Intent.Undo(before))
        assertEquals(MessageCategory.FOOD, overrides.flow.value["raju"])
    }

    @Test fun filingOneSenderOffersToFileTheOthersAlike() = runTest {
        val model = viewModel()
        val key = CategoryKey.of(inbox.value.first())!!
        overrides.set(key, MessageCategory.FOOD)
        val offer = model.effects.first() as Effect.Offer
        assertFalse(offer.isUndo)
        assertEquals("File them", offer.actionLabel)
        assertTrue(offer.message.startsWith("Also file "))
        assertTrue(offer.message.contains("Genie"))
        offer.action()
        assertEquals(MessageCategory.FOOD, overrides.flow.value["swiggy genie"])
    }

    @Test fun aNewCategoryIsAnsweredAndTheAnswerIsHandledOnce() {
        val model = viewModel()
        model.onIntent(Intent.SaveCategory(null, "Gym", "x", 1))
        val saved = model.state.value.categorySave as CategorySave.Saved
        assertEquals("Gym", saved.category.name)
        assertEquals(listOf("Gym"), model.state.value.customCategories.categories.map { it.name })
        model.onIntent(Intent.CategorySaveHandled)
        assertNull(model.state.value.categorySave)
    }

    @Test fun aCategoryNameThatIsTakenIsRefusedWithAReason() {
        val model = viewModel()
        model.onIntent(Intent.SaveCategory(null, "Gym", null, 0))
        model.onIntent(Intent.CategorySaveHandled)
        model.onIntent(Intent.SaveCategory(null, "gym", null, 0))
        assertTrue(model.state.value.categorySave is CategorySave.Refused)
        assertEquals(1, model.state.value.customCategories.categories.size)
    }

    @Test fun deletingACategoryOffersAnUndoThatPutsItBack() = runTest {
        val model = viewModel()
        model.onIntent(Intent.SaveCategory(null, "Gym", null, 0))
        val id = (model.state.value.categorySave as CategorySave.Saved).category.id
        model.onIntent(Intent.DeleteCategory(id))
        assertTrue(model.state.value.customCategories.categories.isEmpty())
        val offer = model.effects.first() as Effect.Offer
        assertEquals("Deleted Gym", offer.message)
        offer.action()
        assertEquals(listOf("Gym"), model.state.value.customCategories.categories.map { it.name })
    }

    @Test fun aTagIsAddedAndRemovedWithUndo() = runTest {
        val model = viewModel()
        model.onIntent(Intent.SaveNote("msg:1", "for the trip"))
        model.onIntent(Intent.AddTag("msg:1", "Trip"))
        assertEquals(PaymentNotes.of("for the trip", listOf("trip")), model.state.value.paymentNotes["msg:1"])
        model.onIntent(Intent.RemoveTag("msg:1", "trip"))
        assertEquals(emptySet<String>(), model.state.value.paymentNotes["msg:1"]?.tags)
        (model.effects.first() as Effect.Offer).action()
        assertEquals(setOf("trip"), model.state.value.paymentNotes["msg:1"]?.tags)
        assertEquals("for the trip", model.state.value.paymentNotes["msg:1"]?.note)
    }

    @Test fun aPictureFromTheWebIsRecordedAndANoAddressForgetsTheEntry() {
        val model = viewModel()
        model.onIntent(Intent.RecordLogo("zomato", "https://zomato.com/logo.png"))
        assertEquals(setOf("swiggy", "zomato"), model.state.value.logoEntries.map { it.key }.toSet())
        model.onIntent(Intent.RecordLogo("zomato", null))
        model.onIntent(Intent.RecordLogo("swiggy", "http://not-clean"))
        assertTrue(model.state.value.logoEntries.isEmpty())
    }

    @Test fun picturesAreCopiedAndRemoved() {
        val model = viewModel()
        model.onIntent(Intent.CopyPicture("raju", "raju two"))
        assertEquals(listOf("raju" to "raju two"), images.copies)
        model.onIntent(Intent.RemovePicture("raju"))
        assertTrue(model.state.value.pictureKeys.isEmpty())
    }

    @Test fun theInboxIsReadByWhoeverAsks() = runTest {
        val model = viewModel()
        assertEquals(3, model.messages().first().size)
        assertEquals(3, model.calmMessages(2_000L).first().size)
    }
}
