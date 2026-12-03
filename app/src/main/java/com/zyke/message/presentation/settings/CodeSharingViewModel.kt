package com.zyke.message.presentation.settings

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.device.CodeSharingFacts
import com.zyke.message.domain.repository.SettingsRepository
import com.zyke.message.domain.sharing.CodeSharingRepository
import com.zyke.message.domain.sharing.CodeSharingSystem
import com.zyke.message.domain.sharing.ShareTestResult
import com.zyke.message.domain.sharing.TrustedContact
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.settings.CodeSharingContract.Effect
import com.zyke.message.presentation.settings.CodeSharingContract.Intent
import com.zyke.message.presentation.settings.CodeSharingContract.State
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The code sharing view model, provided by MainActivity so no composable reaches the container. */
val LocalCodeSharing = staticCompositionLocalOf<CodeSharingViewModel> { error("MainActivity provides the code sharing view model") }

/** Holds the code-sharing rules, log and receiver notes, changes them on the person's word, and asks the phone ([CodeSharingSystem]) what it allows. */
class CodeSharingViewModel(
    private val repository: CodeSharingRepository,
    private val settings: SettingsRepository,
    private val system: CodeSharingSystem,
    private val onReadingResumed: () -> Unit = {},
    private val io: CoroutineDispatcher = Dispatchers.Default
) : MviViewModel<State, Intent, Effect>(
    State(
        rules = repository.rules.value, log = repository.log.value, seen = repository.seen.value,
        lastReceiverAt = repository.lastReceiverAt.value, readingPaused = settings.settings.value.readingPaused
    )
) {
    init {
        follow(repository.rules) { copy(rules = it) }
        follow(repository.log) { copy(log = it) }
        follow(repository.seen) { copy(seen = it) }
        follow(repository.lastReceiverAt) { copy(lastReceiverAt = it) }
        follow(settings.settings.map { it.readingPaused }.distinctUntilChanged()) { copy(readingPaused = it) }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.SetEnabled -> {
                repository.setEnabled(intent.on)
                if (intent.on) system.prepareToShare()
            }
            is Intent.SetPausedUntil -> repository.setPausedUntil(intent.at)
            is Intent.SetWindow -> repository.setWindow(intent.window)
            is Intent.SetSenderName -> repository.setSenderName(intent.name)
            is Intent.SaveContact -> repository.saveContact(intent.contact)
            is Intent.RemoveContact -> repository.removeContact(intent.id)
            is Intent.SetContactEnabled -> repository.setContactEnabled(intent.id, intent.on)
            is Intent.AddSource -> repository.addSource(intent.source)
            is Intent.RenameSource -> repository.renameSource(intent.id, intent.label)
            is Intent.RemoveSource -> repository.removeSource(intent.id)
            is Intent.SetSourceFor -> repository.setSourceFor(intent.source, intent.contactId, intent.on)
            Intent.ClearLog -> repository.clearLog()
            Intent.ClearSeen -> repository.clearSeen()
            Intent.ResumeReading -> {
                settings.setReadingPaused(false)
                onReadingResumed()
            }
        }
    }

    /** What the phone allows right now (permissions, the receiver), for the "is it going to work?" card. */
    fun facts(now: Long): CodeSharingFacts = system.facts(now)

    /** Sends the harmless test text to [contact] and says what happened. Off the main thread; the screen answers with a message. */
    suspend fun sendTest(contact: TrustedContact): ShareTestResult = withContext(io) { system.sendTest(contact) }

    /** Sends a made-up code from [serviceId] to [contact] through the whole path; one plain sentence back. */
    suspend fun sendTestCode(contact: TrustedContact, serviceId: String): String = withContext(io) { system.sendTestCode(contact, serviceId) }

    class Factory(
        private val repository: CodeSharingRepository,
        private val settings: SettingsRepository,
        private val system: CodeSharingSystem,
        private val onReadingResumed: () -> Unit
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            CodeSharingViewModel(repository, settings, system, onReadingResumed) as T
    }
}
