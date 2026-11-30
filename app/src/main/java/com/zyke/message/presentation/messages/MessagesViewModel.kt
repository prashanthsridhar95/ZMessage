package com.zyke.message.presentation.messages

import com.zyke.message.domain.repository.NoMerges
import com.zyke.message.domain.repository.MergeRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.conversation.ConversationBuilder
import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.feed.FeedBuilder
import com.zyke.message.domain.feed.MessageFilter
import com.zyke.message.domain.feed.SmartFilter
import com.zyke.message.domain.repository.CategoryOverrideRepository
import com.zyke.message.domain.repository.MutedSenderRepository
import com.zyke.message.domain.repository.NoMutedSenders
import com.zyke.message.domain.repository.NicknameRepository
import com.zyke.message.domain.repository.NoNicknames
import com.zyke.message.domain.repository.NoCategoryOverrides
import com.zyke.message.domain.repository.UserMessageStateRepository
import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.usecase.ObserveMessagesUseCase
import com.zyke.message.presentation.messages.MessagesContract.Effect
import com.zyke.message.presentation.messages.MessagesContract.Intent
import com.zyke.message.presentation.messages.MessagesContract.PermissionStatus
import com.zyke.message.presentation.messages.MessagesContract.State
import com.zyke.message.presentation.messages.MessagesContract.ViewMode
import com.zyke.message.presentation.common.MessageActions
import com.zyke.message.presentation.mvi.MviViewModel
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

class MessagesViewModel(
    private val observeMessages: ObserveMessagesUseCase,
    private val userStateRepository: UserMessageStateRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val categoryOverrides: CategoryOverrideRepository = NoCategoryOverrides,
    private val mutedSenders: MutedSenderRepository = NoMutedSenders,
    private val nicknames: NicknameRepository = NoNicknames,
    private val merges: MergeRepository = NoMerges,
    /** The texts this phone sent, for the open conversation. */
    private val sentTexts: com.zyke.message.domain.messaging.SentTextsRepository = com.zyke.message.domain.messaging.NoSentTexts,
    /** Whether Zyke is the default messaging app now (cheap; asked on every tick and when the screen comes back). */
    private val defaultApp: () -> Boolean = { false },
    /** Called off the main thread with the senders of an opened conversation that had unread texts (marks them read in the phone's store). */
    private val onThreadOpened: (List<String>) -> Unit = {},
    /** Removes texts from the phone's store; returns how many went. Off the main thread. */
    private val deleter: (List<Long>) -> Int = { 0 },
    private val io: kotlin.coroutines.CoroutineContext = kotlinx.coroutines.Dispatchers.IO,
    /** Where the feed is built; never the main thread outside tests. */
    private val deriveContext: kotlin.coroutines.CoroutineContext = kotlinx.coroutines.Dispatchers.Default
) : MviViewModel<State, Intent, Effect>(State(now = clock.instant(), userState = userStateRepository.state.value)) {

    private val zone: ZoneId get() = clock.zone
    private val conversationBuilder = ConversationBuilder()
    private var observeJob: Job? = null

    /** The choices shared with Home (pin, mute, archive, copy, open, category), written once in [MessageActions]. */
    private val actions = MessageActions(
        userState = userStateRepository, categoryOverrides = categoryOverrides, mutedSenders = mutedSenders, screen = "messages",
        messages = { currentState().messages }, pinnedIds = { currentState().userState.pinnedIds },
        write = { it() },
        showOverlay = { pending ->
            reduce {
                val shown = pending.overlay(messages)
                if (shown === messages) this else copy(messages = shown, feed = com.zyke.message.domain.feed.FeedPatch.sync(feed, com.zyke.message.domain.feed.FeedPatch.changed(messages, shown)))
            }
            requestDerive()
        }
    )

    /** A nickname just given or taken away, shown on the messages held here in the same moment as the tap (see [PendingNicknames]). */
    private val pendingNames = com.zyke.message.domain.nickname.PendingNicknames()

    init {
        startDeriving("messages", deriveContext) { snapshot -> deriveFeed(snapshot) }
        viewModelScope.launch {
            nicknames.nicknames.drop(1).collect { names ->
                pendingNames.changed()
                reduce {
                    val shown = pendingNames.overlay(messages, names)
                    if (shown === messages) this else copy(messages = shown, feed = com.zyke.message.domain.feed.FeedPatch.sync(feed, com.zyke.message.domain.feed.FeedPatch.changed(messages, shown)))
                }
                requestDerive()
            }
        }
        viewModelScope.launch {
            userStateRepository.state.collect { userState -> reduceFeed { copy(userState = userState) } }
        }
        viewModelScope.launch {
            sentTexts.observe().catch { }.collect { sent -> reduce { copy(sentTexts = sent) } }
        }
        // A conversation was opened: as the default app, its unread texts are marked read in the phone's store (the notification goes with them).
        viewModelScope.launch {
            state.map { it.thread?.conversation?.key }.distinctUntilChanged().collect { key ->
                val conversation = currentState().thread?.conversation
                if (key != null && conversation != null && currentState().isDefaultApp) {
                    val unread = conversation.messages.filter { !it.message.isRead && !it.message.isRcs && !it.message.isEmail }.map { it.message.sender }.distinct()
                    if (unread.isNotEmpty()) kotlinx.coroutines.withContext(io) { onThreadOpened(unread) }
                }
            }
        }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.ScreenStarted -> {
                reduce { copy(isDefaultApp = defaultApp()) }
                onScreenStarted(intent.permissionGranted)
            }
            is Intent.PermissionResult -> onPermissionResult(intent.granted)
            Intent.RequestPermission -> emitEffect(Effect.LaunchPermissionRequest)
            Intent.Retry ->
                if (currentState().permission == PermissionStatus.GRANTED) {
                    reduce { copy(hasError = false, isLoading = true) }
                    startObserving()
                } else {
                    emitEffect(Effect.LaunchPermissionRequest)
                }
            Intent.Tick -> reduceFeed { copy(now = clock.instant(), isDefaultApp = defaultApp()) }

            is Intent.SetViewMode -> reduceFeed { copy(viewMode = intent.mode, openThreadKey = null, focusMessageId = null) }
            is Intent.OpenMessage -> openMessage(intent.messageId)
            Intent.CloseDetail -> reduce { copy(detailMessageId = null) }
            is Intent.OpenThreadFor -> openThreadFor(intent.messageId)
            is Intent.OpenSender -> reduceFeed { copy(openThreadKey = intent.key, focusMessageId = null) }
            Intent.CloseThread -> reduceFeed { copy(openThreadKey = null, focusMessageId = null) }

            is Intent.SelectSmartFilter -> reduceFeed { copy(filter = filter.copy(smart = intent.filter)) }
            is Intent.SelectCategory -> reduceFeed { copy(filter = filter.copy(category = intent.category)) }
            Intent.OpenFilters -> reduce { copy(showFilterSheet = true) }
            Intent.CloseFilters -> reduce { copy(showFilterSheet = false) }
            Intent.ResetFilters -> reduceFeed { copy(filter = MessageFilter.All) }
            Intent.ResetExtras -> reduceFeed { copy(filter = filter.withoutExtras()) }
            is Intent.SelectStatus -> reduceFeed { copy(filter = filter.copy(status = intent.status)) }
            is Intent.SelectWindow -> reduceFeed { copy(filter = filter.copy(window = intent.window)) }
            Intent.ToggleSearch -> reduceFeed {
                copy(isSearching = !isSearching, query = "")
            }
            is Intent.SetQuery -> reduceFeed { copy(query = intent.query) }

            is Intent.ToggleGroup -> reduce {
                copy(expandedGroups = expandedGroups.toggle(intent.key))
            }
            Intent.OpenSummary -> reduce { copy(showSummarySheet = true) }
            Intent.CloseSummary -> reduce { copy(showSummarySheet = false) }

            is Intent.CopyOtp -> {
                actions.markReadForCopy(intent.messageId)
                emitEffect(Effect.CopyToClipboard("One-time Password", intent.code))
            }
            is Intent.Archive -> {
                if (currentState().detailMessageId == intent.messageId) reduce { copy(detailMessageId = null) }
                actions.archive(intent.messageId)
                emitEffect(Effect.MessageArchived(intent.messageId))
            }
            is Intent.Unarchive -> actions.unarchive(intent.messageId)
            is Intent.SetRead -> setRead(intent.messageId, intent.read)
            is Intent.SetReadMany -> intent.ids.forEach { if (intent.read) userStateRepository.markRead(it) else userStateRepository.markUnread(it) }
            is Intent.ToggleMute -> actions.toggleMute(intent.messageId)
            is Intent.ArchiveMany -> {
                intent.ids.forEach { userStateRepository.setArchived(it, true) }
                emitEffect(Effect.ManyArchived(intent.ids))
            }
            is Intent.UnarchiveMany -> intent.ids.forEach { userStateRepository.setArchived(it, false) }
            is Intent.TogglePin -> actions.pin(intent.messageId)
            is Intent.RequestMerge -> if (intent.primaryId != intent.duplicateId) reduce { copy(mergeRequest = intent.primaryId to intent.duplicateId) }
            Intent.SwapMerge -> reduce { copy(mergeRequest = mergeRequest?.let { (primary, duplicate) -> duplicate to primary }) }
            Intent.ConfirmMerge -> {
                currentState().mergeRequest?.let { (primary, duplicate) -> merges.merge(primary, duplicate) }
                reduce { copy(mergeRequest = null, detailMessageId = null) }
            }
            Intent.CancelMerge -> reduce { copy(mergeRequest = null) }
            is Intent.Unmerge -> merges.unmerge(intent.duplicateId)
            is Intent.SetMessageCategory -> actions.setMessageCategory(intent.messageId, intent.category)
            is Intent.SetCategory -> actions.setCategory(intent.messageId, intent.category) { message, previous ->
                if (intent.announce) emitEffect(Effect.CategoryChanged(message.id, CategoryKey.label(message), intent.category, previous))
            }
            is Intent.DismissAttention -> actions.dismissAttention(intent.key, intent.forever)
            is Intent.OpenLink -> emitEffect(Effect.OpenLink(intent.url))
            is Intent.DeleteMessages -> hideForDelete(intent.ids)
            Intent.DeleteThread -> {
                val conversation = currentState().thread?.conversation
                if (conversation != null) {
                    hideForDelete(conversation.messages.filter { !it.message.isRcs && !it.message.isEmail && !it.message.isMms }.map { it.id })
                    reduceFeed { copy(openThreadKey = null, focusMessageId = null) }
                }
            }
            is Intent.CommitDelete -> viewModelScope.launch { kotlinx.coroutines.withContext(io) { deleter(intent.ids) } }
        }
    }

    /** Soft-hides the texts (the archive mark, which Undo takes back) and offers Undo; only the default app may delete. */
    private fun hideForDelete(ids: List<Long>) {
        if (!currentState().isDefaultApp || ids.isEmpty()) return
        if (currentState().detailMessageId in ids) reduce { copy(detailMessageId = null) }
        ids.forEach { userStateRepository.setArchived(it, true) }
        emitEffect(Effect.DeleteScheduled(ids))
    }

    /**
     * The swipe: reading marks the row as a whole (the payment and the repeats inside it, as opening it does); unread takes back
     * only this message's own mark. Only what really changes is announced, so Undo restores exactly that.
     */
    private fun setRead(messageId: Long, read: Boolean) {
        val state = currentState()
        val anchor = state.messages.firstOrNull { it.id == messageId } ?: return
        if (read) {
            val repeats = com.zyke.message.domain.ledger.PaymentGroups.of(state.messages).followersOf(messageId)
            val changed = (listOf(anchor) + repeats).filter { state.isUnread(it) }.map { it.id }
            if (changed.isEmpty()) return
            changed.forEach { userStateRepository.markRead(it) }
            emitEffect(Effect.ReadChanged(changed, nowRead = true))
        } else {
            if (anchor.message.isRead || anchor.id !in state.userState.readIds) return
            userStateRepository.markUnread(anchor.id)
            emitEffect(Effect.ReadChanged(listOf(anchor.id), nowRead = false))
        }
    }

    private fun openMessage(messageId: Long) {
        if (currentState().messages.none { it.id == messageId }) return
        actions.markOpened(messageId)
        reduce { copy(detailMessageId = messageId) }
    }

    private fun openThreadFor(messageId: Long) {
        val message = currentState().messages.firstOrNull { it.id == messageId } ?: return
        reduceFeed {
            copy(
                detailMessageId = null,
                openThreadKey = SenderKey.of(message.message.sender),
                focusMessageId = messageId
            )
        }
    }

    private fun onScreenStarted(permissionGranted: Boolean) {
        when {
            permissionGranted -> onPermissionResult(true)
            currentState().permission == PermissionStatus.UNKNOWN -> emitEffect(Effect.LaunchPermissionRequest)
        }
    }

    private fun onPermissionResult(granted: Boolean) {
        if (granted) {
            reduce { copy(permission = PermissionStatus.GRANTED) }
            startObserving()
        } else {
            reduce { copy(permission = PermissionStatus.DENIED, isLoading = false) }
        }
    }

    private fun startObserving() {
        if (observeJob?.isActive == true) return
        reduce { copy(isLoading = messages.isEmpty(), hasError = false) }

        observeJob = viewModelScope.launch {
            observeMessages.calm { com.zyke.message.domain.device.AppTier.calmGapMs() }
                .catch { reduceFeed { copy(isLoading = false, hasError = true) } }
                .collect { inbox ->
                    reduceFeed {
                        copy(
                            isLoading = false,
                            hasError = false,
                            messages = pendingNames.overlay(actions.pending.settle(inbox), nicknames.nicknames.value),
                            now = clock.instant()
                        )
                    }
                }
        }
    }

    /** Applies [change] at once and asks for the derived [State.feed] to be rebuilt away from the main thread. */
    private fun reduceFeed(change: State.() -> State) {
        reduce { change().withValidFilter() }
        requestDerive()
    }

    private suspend fun deriveFeed(updated: State): State.() -> State {
        val started = System.nanoTime()
        val query = if (updated.isSearching) updated.query else ""
        // The list, the conversations and the open thread read the same messages and nothing else: side by side.
        val (feed, conversations, thread) = kotlinx.coroutines.coroutineScope {
            val threadWork = async(deriveContext) { com.zyke.message.domain.device.AppTier.bounded {
                updated.openThreadKey?.let { conversationBuilder.thread(updated.messages, it, updated.userState, zone) }
            } }
            val feedWork = async(deriveContext) { com.zyke.message.domain.device.AppTier.bounded {
                FeedBuilder.build(
                    messages = updated.messages,
                    userState = updated.userState,
                    filter = updated.filter,
                    query = query,
                    now = updated.now,
                    zone = zone
                )
            } }
            val conversationWork = async(deriveContext) { com.zyke.message.domain.device.AppTier.bounded {
                if (updated.viewMode == ViewMode.SENDERS) conversationBuilder.conversations(updated.messages, updated.userState, query) else emptyList()
            } }
            Triple(feedWork.await(), conversationWork.await(), threadWork.await())
        }
        val key = updated.openThreadKey
        com.zyke.message.domain.diag.AppLog.d("feed") { "feed rebuilt in ${(System.nanoTime() - started) / 1_000_000} ms (${updated.messages.size} messages)" }
        return {
            // Messages that changed while this was being built (a category just chosen) are shown as they are now, not as they were.
            val newer = if (messages === updated.messages) emptyMap() else com.zyke.message.domain.feed.FeedPatch.changed(updated.messages, messages)
            val built = copy(feed = com.zyke.message.domain.feed.FeedPatch.sync(feed, newer), conversations = conversations, thread = thread)
            // A conversation that has no messages left (all archived) closes itself.
            if (key != null && thread == null && openThreadKey == key) built.copy(openThreadKey = null, focusMessageId = null) else built
        }
    }

    /** The Archived chip vanishes once nothing is archived, so a filter on it resets to All. */
    private fun State.withValidFilter(): State =
        if (selectedSmartFilter == SmartFilter.ARCHIVED && userState.archivedIds.isEmpty()) {
            copy(filter = filter.copy(smart = SmartFilter.ALL))
        } else {
            this
        }

    private fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

    class Factory(
        private val observeMessages: ObserveMessagesUseCase,
        private val userStateRepository: UserMessageStateRepository,
        private val categoryOverrides: CategoryOverrideRepository = NoCategoryOverrides,
        private val mutedSenders: MutedSenderRepository = NoMutedSenders,
        private val nicknames: NicknameRepository = NoNicknames,
        private val merges: MergeRepository = NoMerges,
        private val sentTexts: com.zyke.message.domain.messaging.SentTextsRepository = com.zyke.message.domain.messaging.NoSentTexts,
        private val defaultApp: () -> Boolean = { false },
        private val onThreadOpened: (List<String>) -> Unit = {},
        private val deleter: (List<Long>) -> Int = { 0 }
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            MessagesViewModel(
                observeMessages, userStateRepository, categoryOverrides = categoryOverrides, mutedSenders = mutedSenders, nicknames = nicknames, merges = merges,
                sentTexts = sentTexts, defaultApp = defaultApp, onThreadOpened = onThreadOpened, deleter = deleter
            ) as T
    }
}
