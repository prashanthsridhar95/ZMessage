package com.zyke.message.presentation.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.categories.FilingOffers
import com.zyke.message.domain.categories.NameCheck
import com.zyke.message.domain.ledger.CardBillRepository
import com.zyke.message.domain.ledger.ManualEntryRepository
import com.zyke.message.domain.ledger.SamePaymentRepository
import com.zyke.message.domain.ledger.SetAsideRepository
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.nickname.NamingEdits
import com.zyke.message.domain.notes.PaymentNotes
import com.zyke.message.domain.repository.CategoryOverrideRepository
import com.zyke.message.domain.repository.CustomCategoryRepository
import com.zyke.message.domain.repository.LogoListRepository
import com.zyke.message.domain.repository.NicknameRepository
import com.zyke.message.domain.repository.PaymentNotesRepository
import com.zyke.message.domain.repository.SenderImageRepository
import com.zyke.message.domain.repository.TokenRuleRepository
import com.zyke.message.presentation.common.LedgerActions
import com.zyke.message.presentation.ledger.LedgerContract.CategorySave
import com.zyke.message.presentation.ledger.LedgerContract.Effect
import com.zyke.message.presentation.ledger.LedgerContract.Intent
import com.zyke.message.presentation.ledger.LedgerContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Holds what the person taught the app (names, categories, word rules, pictures, the logo list) and does what the sheets and pages
 * ask: file, name, forget and undo. It also watches for a sender being filed and offers to do the same for others alike
 * ([FilingOffers]); the app shell shows those offers and every Undo ([Effect.Offer]). The inbox is a flow of its own, read where a
 * screen needs the payments behind a choice.
 */
class LedgerViewModel(
    private val nicknames: NicknameRepository,
    private val overrides: CategoryOverrideRepository,
    private val customs: CustomCategoryRepository,
    private val wordRules: TokenRuleRepository,
    private val images: SenderImageRepository,
    private val logos: LogoListRepository,
    private val notes: PaymentNotesRepository,
    private val naming: NamingEdits,
    private val asides: SetAsideRepository,
    private val manualEntries: ManualEntryRepository,
    private val cardBills: CardBillRepository,
    private val samePayments: SamePaymentRepository,
    private val inbox: () -> Flow<List<ClassifiedMessage>>,
    private val calmInbox: (Long) -> Flow<List<ClassifiedMessage>>,
    private val computation: CoroutineDispatcher = Dispatchers.Default
) : MviViewModel<State, Intent, Effect>(
    State(
        nicknames = nicknames.nicknames.value, overrides = overrides.overrides.value, customCategories = customs.state.value,
        wordRules = wordRules.rules.value, paymentNotes = notes.notes.value, pictureKeys = images.keysWithImage.value, logoEntries = logos.entries.value
    )
) {
    private var seenOverrides: Map<String, MessageCategory>? = null
    private var latestInbox: List<ClassifiedMessage> = emptyList()

    init {
        follow(nicknames.nicknames) { copy(nicknames = it) }
        follow(overrides.overrides) { copy(overrides = it) }
        follow(customs.state) { copy(customCategories = it) }
        follow(wordRules.rules) { copy(wordRules = it) }
        follow(images.keysWithImage) { copy(pictureKeys = it) }
        follow(logos.entries) { copy(logoEntries = it) }
        follow(notes.notes) { copy(paymentNotes = it) }
        viewModelScope.launch { inbox().collect { latestInbox = it } }
        viewModelScope.launch { overrides.overrides.collect { now -> offerFor(now) } }
    }

    /** The payments behind a choice, as the inbox shows them now. Collected by the sheet that needs them, so it costs nothing otherwise. */
    fun messages(): Flow<List<ClassifiedMessage>> = inbox()

    /** The same, for a screen that rebuilds a lot from it (see [com.zyke.message.domain.usecase.ObserveMessagesUseCase.calm]). */
    fun calmMessages(minGapMs: Long): Flow<List<ClassifiedMessage>> = calmInbox(minGapMs)

    /** What [keys] have now, for an Undo the screen offers itself with [Intent.Undo]. */
    fun snapshot(keys: Collection<String>): NamingEdits.Receipt = NamingEdits.Receipt(naming.snapshot(keys))

    /** What can be done to a payment's place in the totals; [offerUndo] shows its message with an Undo button. */
    fun ledgerActions(offerUndo: (message: String, undo: () -> Unit) -> Unit): LedgerActions =
        LedgerActions(asides, manualEntries, naming, cardBills, samePayments, offerUndo)

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.Clear -> {
                val receipt = naming.clear(intent.keys, intent.names, intent.categories)
                undoOffer(intent.undoText) { naming.undo(receipt) }
            }
            is Intent.Undo -> naming.undo(intent.receipt)
            is Intent.AssignCustom -> customs.assign(intent.key, intent.id)
            is Intent.SetCategories -> overrides.setAll(intent.changes)
            is Intent.SetWordRule -> wordRules.set(intent.token, intent.category)
            is Intent.ForgetWordRule -> {
                wordRules.set(intent.token, null)
                undoOffer("Rule forgotten") { wordRules.set(intent.token, intent.category) }
            }
            is Intent.CopyPicture -> viewModelScope.launch { images.copyChosen(intent.fromKey, intent.toKey) }
            is Intent.RemovePicture -> images.removeChosen(intent.key)
            is Intent.RecordLogo -> {
                val address = intent.address
                if (address == null || !logos.record(intent.name, address)) logos.forget(intent.name)
            }
            is Intent.ForgetLogo -> logos.forget(intent.name)
            is Intent.SaveNote -> notes.set(intent.key, PaymentNotes.of(intent.note, notes.notes.value[intent.key]?.tags.orEmpty()))
            is Intent.AddTag -> {
                val now = notes.notes.value[intent.key] ?: PaymentNotes()
                notes.set(intent.key, PaymentNotes.of(now.note, now.tags + intent.tag))
            }
            is Intent.RemoveTag -> {
                val before = notes.notes.value[intent.key] ?: PaymentNotes()
                notes.set(intent.key, PaymentNotes.of(before.note, before.tags - intent.tag))
                undoOffer("Tag removed") {
                    val now = notes.notes.value[intent.key] ?: PaymentNotes()
                    notes.set(intent.key, PaymentNotes.of(now.note, now.tags + intent.tag))
                }
            }
            is Intent.SaveCategory -> saveCategory(intent)
            Intent.CategorySaveHandled -> reduce { copy(categorySave = null) }
            is Intent.DeleteCategory -> customs.delete(intent.id)?.let { deleted ->
                undoOffer("Deleted ${deleted.category.name}") { customs.restore(deleted) }
            }
        }
    }

    private fun saveCategory(intent: Intent.SaveCategory) {
        val existing = intent.existing
        val answer: CategorySave = if (existing == null) {
            when (val result = customs.add(intent.name, intent.emoji, intent.colourIndex)) {
                is CustomCategoryRepository.Result.Created -> CategorySave.Saved(result.category)
                is CustomCategoryRepository.Result.Rejected -> CategorySave.Refused(result.reason)
            }
        } else {
            when (val result = customs.edit(existing.id, intent.name, intent.emoji, intent.colourIndex)) {
                is NameCheck.Valid -> CategorySave.Saved(existing.copy(name = result.name, emoji = intent.emoji, colourIndex = intent.colourIndex))
                is NameCheck.Invalid -> CategorySave.Refused(result.reason)
            }
        }
        reduce { copy(categorySave = answer) }
    }

    private fun undoOffer(message: String, undo: () -> Unit) {
        emitEffect(Effect.Offer(message, "Undo", isUndo = true, action = undo))
    }

    /** The person just filed something: when others alike are still unfiled (or their choices repeat a word), offer the one tap. */
    private suspend fun offerFor(now: Map<String, MessageCategory>) {
        val before = seenOverrides
        seenOverrides = now
        if (before == null) return
        val offer = withContext(computation) { FilingOffers.detect(before, now, latestInbox, wordRules.rules.value) } ?: return
        emitEffect(Effect.Offer(offer.text, offer.actionLabel, isUndo = false, action = actionFor(offer)))
    }

    private fun actionFor(offer: FilingOffers.Offer): () -> Unit = when (offer) {
        is FilingOffers.FileSimilar -> fun() { overrides.setAll(offer.keys.associateWith { offer.category }) }
        is FilingOffers.AddWordRule -> fun() { wordRules.set(offer.token, offer.category) }
    }

    class Factory(
        private val nicknames: NicknameRepository,
        private val overrides: CategoryOverrideRepository,
        private val customs: CustomCategoryRepository,
        private val wordRules: TokenRuleRepository,
        private val images: SenderImageRepository,
        private val logos: LogoListRepository,
        private val notes: PaymentNotesRepository,
        private val naming: NamingEdits,
        private val asides: SetAsideRepository,
        private val manualEntries: ManualEntryRepository,
        private val cardBills: CardBillRepository,
        private val samePayments: SamePaymentRepository,
        private val inbox: () -> Flow<List<ClassifiedMessage>>,
        private val calmInbox: (Long) -> Flow<List<ClassifiedMessage>>
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            LedgerViewModel(nicknames, overrides, customs, wordRules, images, logos, notes, naming, asides, manualEntries, cardBills, samePayments, inbox, calmInbox) as T
    }
}
