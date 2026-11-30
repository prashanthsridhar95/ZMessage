package com.zyke.message.domain.usecase

import com.zyke.message.domain.repository.NoMerges
import com.zyke.message.domain.repository.MergeRepository
import com.zyke.message.domain.merge.Merges
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.CoroutineScope
import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.diag.DiagLog
import com.zyke.message.domain.classification.MessageClassifier
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.ai.ModelTransactionParser
import com.zyke.message.domain.ai.NoModel
import com.zyke.message.domain.cards.CardMatcher
import com.zyke.message.domain.classification.GenericTransactionParser
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.domain.insights.CategorySuggester
import com.zyke.message.domain.repository.CardRepository
import com.zyke.message.domain.repository.CategoryOverrideRepository
import com.zyke.message.domain.repository.NoCards
import com.zyke.message.domain.repository.NoCategoryOverrides
import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.model.SmsMessage
import com.zyke.message.domain.repository.ClassificationCache
import com.zyke.message.domain.repository.MutedSenderRepository
import com.zyke.message.domain.repository.NoClassificationCache
import com.zyke.message.domain.repository.UserMessageStateRepository
import com.zyke.message.domain.repository.NoMutedSenders
import com.zyke.message.domain.repository.NicknameRepository
import com.zyke.message.domain.repository.NoNicknames
import com.zyke.message.domain.repository.NoSenderImages
import com.zyke.message.domain.repository.SenderImageRepository
import com.zyke.message.domain.repository.SmsRepository
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/** Newest-first, de-duplicated (same text on the same day), classified inbox with the user's categories applied. */
class ObserveMessagesUseCase(
    private val repository: SmsRepository,
    private val classifier: MessageClassifier,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val categoryOverrides: CategoryOverrideRepository = NoCategoryOverrides,
    private val tokenRules: com.zyke.message.domain.repository.TokenRuleRepository = com.zyke.message.domain.repository.NoTokenRules,
    private val cardRepository: CardRepository = NoCards,
    private val modelParser: ModelTransactionParser = ModelTransactionParser(NoModel),
    private val senderImages: SenderImageRepository = NoSenderImages,
    private val mutedSenders: MutedSenderRepository = NoMutedSenders,
    private val nicknameRepository: NicknameRepository = NoNicknames,
    private val mergeRepository: MergeRepository = NoMerges,
    private val classificationCache: ClassificationCache = NoClassificationCache,
    /** When given, marks for messages that have left the inbox are dropped each time the inbox is read. */
    private val userState: UserMessageStateRepository? = null,
    /** When given, the result is shared by every screen that asks for it instead of being worked out again for each. */
    private val scope: CoroutineScope? = null,
    /** True while the person has paused reading messages: the inbox is left alone and what was remembered is shown. */
    private val isReadingPaused: () -> Boolean = { false },
    /** Payments the person records by hand; they are read as if they had come in a message. */
    private val manualEntries: com.zyke.message.domain.ledger.ManualEntryRepository = com.zyke.message.domain.ledger.NoManualEntries,
    /** Payments left out of the totals and transfers between the person's own accounts. */
    private val setAsides: com.zyke.message.domain.ledger.SetAsideRepository = com.zyke.message.domain.ledger.NoSetAsides,
    /** Message formats the person taught; applied to messages the built-in rules left as plain text. */
    private val learnedTemplates: com.zyke.message.domain.repository.LearnedTemplateRepository = com.zyke.message.domain.repository.NoLearnedTemplates,
    /** The person's notes and tags on single payments. */
    private val paymentNotes: com.zyke.message.domain.repository.PaymentNotesRepository = com.zyke.message.domain.repository.NoPaymentNotes,
    /** The categories the person made, and what is filed under them. */
    private val customCategories: com.zyke.message.domain.repository.CustomCategoryRepository = com.zyke.message.domain.repository.NoCustomCategories,
    /** What the person said about which debits paid a credit card's bill. */
    private val cardBills: com.zyke.message.domain.ledger.CardBillRepository = com.zyke.message.domain.ledger.NoCardBills,
    /** What the person said about which texts are the same payment as a bank debit. */
    private val samePayments: com.zyke.message.domain.ledger.SamePaymentRepository = com.zyke.message.domain.ledger.NoSamePayments,
    /** Moves rules saved under a payee's older key to its current key as messages arrive (see [com.zyke.message.domain.categories.LegacyKeyMigration]); null where nothing is stored. */
    private val legacyKeys: com.zyke.message.domain.categories.LegacyKeyMigration? = null,
    /** Bank alert emails the person let the app read: parsed on the phone and kept as fields, read here as messages of source Email. Nothing when off. */
    private val emailAlerts: com.zyke.message.domain.email.EmailAlertRepository = com.zyke.message.domain.email.NoEmailAlerts
) {
    /** [userState] for the stages that drop the marks of messages no longer in the inbox: the marks on email alerts stay, they were never in the inbox. */
    private val markState: UserMessageStateRepository? =
        userState?.let { com.zyke.message.domain.email.KeepEmailMarks(it) { emailAlerts.state.value.alerts } }

    /** Ids of notification items folded into a picture message by [RichMerge]; they are not rows any more, and their marks moved. */
    private val foldedIds = java.util.concurrent.ConcurrentHashMap<Long, Long>()

    /** Ids of chat or picture-message copies of an SMS (and provider double inserts) folded into the SMS that stays, see [com.zyke.message.domain.mms.InboxCopies]. */
    private val copiedIds = java.util.concurrent.ConcurrentHashMap<Long, Long>()

    /** Which notification item was folded into which picture message so far (dropped id to kept id), copies included; read by the developer inbox audit. */
    fun foldedInto(): Map<Long, Long> = HashMap(foldedIds)

    /** The part of [foldedInto] that was an identical copy of an SMS (dropped id to the SMS kept); read by the developer inbox audit. */
    fun copiedInto(): Map<Long, Long> = HashMap(copiedIds)

    private val progressive: ProgressiveInbox? by lazy {
        if (repository.supportsWindows) {
            ProgressiveInbox(repository, ::classifyBatch, classificationCache, markState, paused = isReadingPaused, folded = { foldedIds.keys })
        } else {
            null
        }
    }

    /** How far a very large inbox has been read; always done for a small one. */
    val progress: StateFlow<LoadProgress> get() = progressive?.progress ?: DONE

    private val shared: Flow<List<ClassifiedMessage>>? by lazy {
        scope?.let { pipeline().shareIn(it, SharingStarted.WhileSubscribed(SHARE_TIMEOUT_MS), replay = 1) }
    }

    /** The classified inbox: the newest month first, older months added behind it as they are read. */
    operator fun invoke(): Flow<List<ClassifiedMessage>> = shared ?: pipeline()

    /**
     * The same inbox for a screen that rebuilds a lot from it: the first list at once; while older months are still
     * being read, at most one list per [minGapMs] (the newest is kept, never dropped); afterwards every change at once.
     */
    fun calm(minGapMs: Long = CALM_GAP_MS): Flow<List<ClassifiedMessage>> = calm { minGapMs }

    /** [calm] with the gap asked for each time it matters, so it can follow a setting that changes while the app runs. */
    fun calm(minGapMs: () -> Long): Flow<List<ClassifiedMessage>> = kotlinx.coroutines.flow.flow {
        var last = 0L
        invoke().conflate().collect { list ->
            // A change the person just made is never held back: the gap is only for the bulk re-reads of a big inbox.
            if (last != 0L && !progress.value.isDone && !urgent.getAndSet(false)) {
                val wait = minGapMs() - (System.currentTimeMillis() - last)
                if (wait > 0) kotlinx.coroutines.delay(wait)
            }
            emit(list)
            last = System.currentTimeMillis()
        }
    }

    /** Set when the person changed a category, a word rule, a name or a picture: the next list goes out at once, see [calm]. */
    private val urgent = java.util.concurrent.atomic.AtomicBoolean(false)

    /** When the last change the person made reached the pipeline (nanoTime), or 0; used for the "applied in N ms" line. */
    @Volatile private var changeStartedAt = 0L

    private fun userChanged() {
        urgent.set(true)
        changeStartedAt = System.nanoTime()
    }

    private fun pipeline(): Flow<List<ClassifiedMessage>> {
        // What the heavy stages made of their input last time, so a category change patches them instead of re-running them over the whole inbox.
        val cardBillMemo = CategoryOnlyMemo(com.zyke.message.domain.ledger.CardBillPayments::categorySensitivity)
        val setAsideMemo = CategoryOnlyMemo()
        val mergeMemo = CategoryOnlyMemo()
        val samePaymentMemo = CategoryOnlyMemo()
        var lastOverrides: Map<String, com.zyke.message.domain.model.MessageCategory>? = null
        var lastWords: Map<String, com.zyke.message.domain.model.MessageCategory>? = null
        var lastCustom: Any? = null
        var lastNicknames: Any? = null
        var lastImages: Any? = null
        // The messages made from the email alerts, made again only when the alerts change (so the stages below see the same instances).
        var emailFrom: List<com.zyke.message.domain.email.EmailAlert>? = null
        var emailMade: List<ClassifiedMessage> = emptyList()
        return (progressive?.messages() ?: whole())
            .onEach { migrateLegacyKeys(it) }
            .combine(manualEntries.entries) { classified, entries ->
                if (entries.isEmpty()) {
                    classified
                } else {
                    val zone = ZoneId.systemDefault()
                    (classified + entries.map { com.zyke.message.domain.ledger.ManualEntries.toMessage(it, zone) }).sortedByDescending { it.message.date }
                }
            }
            .combine(emailAlerts.state) { classified, email ->
                val alerts = email.alerts
                if (alerts.isEmpty()) {
                    classified
                } else {
                    if (alerts != emailFrom) {
                        val zone = ZoneId.systemDefault()
                        emailMade = alerts.map { com.zyke.message.domain.email.EmailAlerts.toMessage(it, classifier, zone) }
                        emailFrom = alerts
                    }
                    (classified + emailMade).sortedByDescending { it.message.date }
                }
            }
            .combine(learnedTemplates.templates) { classified, templates -> applyLearned(classified, templates) }
            .combine(categoryOverrides.overrides.combine(tokenRules.rules) { o, t -> o to t }) { classified, (overrides, words) ->
                if (lastOverrides != null && (overrides != lastOverrides || words != lastWords)) userChanged()
                lastOverrides = overrides
                lastWords = words
                val applied = classified.map { CategoryKey.apply(it, overrides, words) }
                DiagLog.d("pipeline") {
                    "category overrides: ${overrides.size} set, ${applied.count { it.categoryOverridden }} of ${applied.size} messages carry one, ${applied.count { it.categoryOwn }} their own"
                }
                applied
            }
            .combine(customCategories.state) { classified, custom ->
                if (lastCustom != null && custom != lastCustom) userChanged()
                lastCustom = custom
                DiagLog.d("pipeline") { "custom categories: ${custom.categories.size} made, ${custom.assignments.size} filed" }
                com.zyke.message.domain.categories.CustomCategories.apply(classified, custom)
            }
            .combine(cardRepository.cards) { classified, cards ->
                if (cards.isEmpty()) classified else classified.map { CardMatcher.apply(it, cards) }
            }
            .combine(senderImages.keysWithImage) { classified, keys ->
                if (lastImages != null && keys != lastImages) userChanged()
                lastImages = keys
                if (keys.isEmpty()) classified else classified.map { message ->
                    // A picture chosen for this one payment beats one chosen for everything from its sender or receiver.
                    val own = CategoryKey.messageKey(message.id)
                    val key = CategoryKey.of(message)
                    when {
                        own in keys -> message.copy(merchant = message.merchant.copy(imageKey = own))
                        key != null && key in keys -> message.copy(merchant = message.merchant.copy(imageKey = key))
                        else -> message
                    }
                }
            }
            .combine(mutedSenders.muted) { classified, muted ->
                if (muted.isEmpty()) classified else classified.map { message ->
                    if (SenderKey.of(message.message.sender) in muted) message.copy(isPromotional = true, isMuted = true) else message
                }
            }
            .combine(nicknameRepository.nicknames) { classified, nicknames ->
                if (lastNicknames != null && nicknames != lastNicknames) userChanged()
                lastNicknames = nicknames
                DiagLog.d("pipeline") {
                    val named = classified.count { it.merchant.renamed }
                    "nicknames: ${nicknames.size} set, ${classified.count { m -> nicknames.containsKey(CategoryKey.messageKey(m.id)) || CategoryKey.of(m)?.let(nicknames::containsKey) == true }} of ${classified.size} messages match one (before applying), $named already renamed"
                }
                if (nicknames.isEmpty()) classified else classified.map { message -> com.zyke.message.domain.nickname.NicknameStage.apply(message, nicknames) }
            }
            .combine(senderImages.chosenAt) { classified, chosenAt ->
                // Senders the person gave one name and one category are one sender: they share one picture (see SenderGroups).
                // Placed here because the names and categories that make a group are on the messages only after the stages above.
                com.zyke.message.domain.conversation.SenderGroups.shareImages(classified, chosenAt)
            }
            .combine(cardBills.state) { classified, decisions ->
                // A payment of a card's bill moves the person's own money: the swipes were counted when they were made.
                cardBillMemo.run(classified, decisions) { com.zyke.message.domain.ledger.CardBillPayments.apply(it, decisions, ZoneId.systemDefault()) }
            }
            .combine(setAsides.state) { classified, asides ->
                DiagLog.d("pipeline") { "set aside: ${asides.excluded.size} left out, ${asides.transfers.size} transfers, ${asides.dismissed.size} dismissed suggestions, over ${classified.size} messages" }
                if (asides.excluded.isEmpty() && asides.transfers.isEmpty()) classified else setAsideMemo.run(classified, asides) { all ->
                    all.map { message ->
                        val kind = message.setAside ?: asides.kindOf(message.id) ?: return@map message
                        val content = message.content
                        val internal = if (content is MessageContent.Transaction) content.copy(isCardPayment = true) else content
                        message.copy(content = internal, setAside = kind)
                    }
                }
            }
            .combine(mergeRepository.merges) { classified, merges -> mergeMemo.run(classified, merges) { Merges.apply(it, merges) } }
            .combine(samePayments.state) { classified, decisions ->
                // One payment, several texts: the bank's debit counts, a gateway's or merchant's confirmation of it does not.
                samePaymentMemo.run(classified, decisions) { com.zyke.message.domain.ledger.SamePayment.apply(it, decisions, ZoneId.systemDefault()) }
            }
            .combine(paymentNotes.notes) { classified, notes ->
                if (notes.isEmpty()) classified else classified.map { com.zyke.message.domain.notes.PaymentNotes.apply(it, notes) }
            }
            .map(CategorySuggester::annotate)
            // Nothing changed for any message (every one is the same instance): do not wake every screen again.
            .distinctUntilChanged(::sameInstances)
            .onEach { list ->
                val started = changeStartedAt
                if (started != 0L) {
                    changeStartedAt = 0L
                    DiagLog.d("category") { "change applied in ${(System.nanoTime() - started) / 1_000_000} ms (${list.size} messages)" }
                }
            }
            .flowOn(dispatcher)
    }

    /**
     * Before any stage reads the rules: a payee's rules saved under its older key move to the current one. The stores publish
     * the move, so a list built from the old values is followed by one re-emission; it never stops the list from showing.
     */
    private fun migrateLegacyKeys(list: List<ClassifiedMessage>) {
        val migration = legacyKeys ?: return
        try {
            val started = System.nanoTime()
            val moved = migration.run(list)
            if (moved > 0) DiagLog.d("category") { "legacy keys: $moved saved keys moved in ${(System.nanoTime() - started) / 1_000_000} ms" }
        } catch (e: Exception) {
            DiagLog.d("category") { "legacy keys: not moved (${e.javaClass.simpleName})" }
        }
    }

    /** Only messages left as plain text that a taught format reads fully are copied; every other one stays the same instance. */
    private fun applyLearned(classified: List<ClassifiedMessage>, templates: List<com.zyke.message.domain.teach.LearnedTemplate>): List<ClassifiedMessage> {
        if (templates.isEmpty()) return classified
        return classified.map { message ->
            if (message.content != MessageContent.Generic) return@map message
            val (template, tx) = com.zyke.message.domain.teach.LearnedTemplates.firstMatch(templates, message.message) ?: return@map message
            val read = classifier.fromLearned(message.message, tx)
            val category = template.category
            val filed = if (category == null) read else read.copy(category = category, merchant = read.merchant.copy(category = category))
            filed.copy(learnedTemplateId = template.id)
        }
    }

    private fun sameInstances(a: List<ClassifiedMessage>, b: List<ClassifiedMessage>): Boolean {
        if (a === b) return true
        if (a.size != b.size) return false
        for (i in a.indices) if (a[i] !== b[i]) return false
        return true
    }

    /** A small inbox, or a repository that cannot read by month: read all of it at once. */
    private fun whole(): Flow<List<ClassifiedMessage>> =
        repository.observeInbox().map { inbox ->
            if (isReadingPaused()) return@map classificationCache.load().values.sortedByDescending { it.message.date }
            val classified = classifyBatch(inbox)
            if (inbox.isNotEmpty()) {
                // A message deleted in the messaging app is gone from here too, along with every trace of it.
                val present = inbox.mapTo(HashSet()) { it.id }.apply { removeAll(foldedIds.keys) }
                classificationCache.retainOnly(present)
                markState?.retainOnly(present)
            }
            classified
        }

    /** Reads [inbox] (all of it, or one month): from memory where a message is remembered, by the rules where it is new. */
    private suspend fun classifyBatch(inbox: List<SmsMessage>): List<ClassifiedMessage> {
        // Every message in the phone's inbox is a message of its own: nothing is dropped as a "copy" here. Five alike
        // payment alerts, even in one minute, are five payments (a duplicate is only ever suggested in Needs review).
        // One rich card, one message: the MMS row and the notification items of the same card become one, before anything is read.
        val merge = com.zyke.message.domain.mms.RichMerge.apply(inbox)
        // The same text delivered twice (a chat notification or picture-message copy of an SMS, a provider double insert) is one message; the SMS stays.
        val copies = com.zyke.message.domain.mms.InboxCopies.apply(merge.messages)
        copiedIds.putAll(copies.folded)
        carryMarks(merge.folded + copies.folded)
        val ordered = copies.messages.sortedByDescending { it.date }
        val remembered = classificationCache.load(ordered.map { it.id })
        val fresh = ArrayList<ClassifiedMessage>()

        val classified = ordered.map { sms -> remembered[sms.id]?.takeIf { sameText(it.message, sms) }?.withMessage(sms) ?: read(sms, fresh) }

        // Only what is new or changed is saved.
        if (fresh.isNotEmpty()) classificationCache.save(fresh)

        return if (modelParser.isAvailable) classified.map { upgrade(it) } else classified
    }

    private fun read(sms: SmsMessage, fresh: MutableList<ClassifiedMessage>): ClassifiedMessage =
        classifier.classify(sms).also { fresh += it }

    /** What the person marked on a folded notification item (read, pinned, archived) moves to the message it was folded into. */
    private fun carryMarks(folded: Map<Long, Long>) {
        if (folded.isEmpty()) return
        foldedIds.putAll(folded)
        val repo = userState ?: return
        val state = repo.state.value
        for ((from, to) in folded) {
            if (from in state.readIds && to !in state.readIds) repo.markRead(to)
            if (from in state.pinnedIds && to !in state.pinnedIds) repo.setPinned(to, true)
            if (from in state.archivedIds && to !in state.archivedIds) repo.setArchived(to, true)
        }
    }

    /** The same text from the same sender at the same time; the read flag may have changed since, which does not matter. */
    private fun sameText(old: SmsMessage, new: SmsMessage) =
        old.sender == new.sender && old.body == new.body && old.date == new.date

    private fun ClassifiedMessage.withMessage(sms: SmsMessage) = if (message == sms) this else copy(message = sms)

    /** Money messages the rules left as plain text get a second read by the on-device model, if the phone has one. */
    private suspend fun upgrade(message: ClassifiedMessage): ClassifiedMessage {
        if (message.content != MessageContent.Generic || message.isPromotional) return message
        val body = message.message.body
        if (!GenericTransactionParser.mentionsMoney(body)) return message
        val transaction = modelParser.parse(body) ?: return message
        return classifier.fromTransaction(message.message, transaction)
    }

    private companion object {
        const val SHARE_TIMEOUT_MS = 5_000L
        const val CALM_GAP_MS = 700L
        val DONE: StateFlow<LoadProgress> = MutableStateFlow(LoadProgress())
    }
}
