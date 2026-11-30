package com.zyke.message.presentation.backup

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.backup.BackupService
import com.zyke.message.presentation.backup.WelcomeBackContract.Effect
import com.zyke.message.presentation.backup.WelcomeBackContract.Intent
import com.zyke.message.presentation.backup.WelcomeBackContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.launch

/** The welcome-back view model, provided by MainActivity so no composable reaches the container. */
val LocalWelcomeBack = staticCompositionLocalOf<WelcomeBackViewModel> { error("MainActivity provides the welcome-back view model") }

/**
 * Starting fresh is remembered first, so nothing after it can bring the step back; the old backup file is then removed, so it is
 * not kept, or uploaded again, for nothing. If the backup parts cannot be built ([BackupService.restoreAvailable] is false) Welcome still works.
 */
class WelcomeBackViewModel(private val source: () -> BackupService) : MviViewModel<State, Intent, Effect>(State()) {
    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.Shown -> shown()
            Intent.Hidden -> source().welcomeOnScreen(false)
            Intent.StartFreshTapped -> startFresh()
        }
    }

    private fun shown() {
        val backup = source()
        reduce { copy(available = backup.restoreAvailable) }
        backup.welcomeOnScreen(true)
        if (backup.restoreAvailable) {
            viewModelScope.launch {
                val made = backup.phoneBackupMadeAt()
                reduce { copy(phoneBackupMadeAt = made) }
            }
        }
    }

    private fun startFresh() {
        val backup = source()
        backup.welcomeDone("start fresh")
        viewModelScope.launch {
            backup.deleteLocalCopy()
            emitEffect(Effect.Finished)
        }
    }

    class Factory(private val source: () -> BackupService) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = WelcomeBackViewModel(source) as T
    }
}
