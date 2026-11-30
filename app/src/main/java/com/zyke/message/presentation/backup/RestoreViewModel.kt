package com.zyke.message.presentation.backup

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.backup.BackupException
import com.zyke.message.domain.backup.BackupFailureException
import com.zyke.message.domain.backup.BackupService
import com.zyke.message.domain.backup.ChosenFile
import com.zyke.message.domain.backup.InvalidBackupSetupException
import com.zyke.message.domain.backup.PreparedRestore
import com.zyke.message.domain.diag.AppLog
import com.zyke.message.presentation.backup.RestoreContract.Effect
import com.zyke.message.presentation.backup.RestoreContract.Intent
import com.zyke.message.presentation.backup.RestoreContract.State
import com.zyke.message.presentation.backup.RestoreContract.Step
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The restore view model, provided by MainActivity so no composable reaches the container. */
val LocalRestore = staticCompositionLocalOf<RestoreViewModel> { error("MainActivity provides the restore view model") }

/** Runs the restore flow as a state machine over [BackupService]: nothing about files, keys or Google is known here. */
class RestoreViewModel(private val source: () -> BackupService) : MviViewModel<State, Intent, Effect>(State()) {
    private var job: Job? = null
    private var prepared: PreparedRestore? = null

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.Started -> start(intent.source, intent.fileUri)
            is Intent.SignInAnswered -> signedIn(intent.token)
            Intent.SignInUnavailable -> fail("Google sign-in is not available here.")
            is Intent.BackupPicked -> download(intent.id)
            Intent.PinEdited -> reduce { copy(error = null) }
            is Intent.PinSubmitted -> open(intent.pin)
            Intent.ReplaceConfirmed -> replace()
        }
    }

    private fun fail(message: String) = reduce { copy(step = Step.Failed(message), busy = false) }

    private fun start(from: RestoreSource, fileUri: String?) {
        job?.cancel()
        prepared = null
        reduce { State() }
        job = viewModelScope.launch {
            try {
                begin(source(), from, fileUri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.d("backup") { "restore step failed class=${e.javaClass.simpleName}" }
                fail("The backup could not be opened.")
            }
        }
    }

    private suspend fun begin(backup: BackupService, from: RestoreSource, fileUri: String?) {
        when (from) {
            RestoreSource.PHONE -> {
                val found = backup.findPhoneBackup()
                if (found == null) fail("No backup was found on this phone.") else reduce { copy(step = Step.EnterPin(found.text, found.madeAt)) }
            }
            RestoreSource.FILE -> {
                if (fileUri == null) {
                    fail("No file was chosen.")
                } else {
                    // Size cap and header check happen before the PIN is asked for.
                    when (val read = backup.readChosenFile(fileUri)) {
                        is ChosenFile.Rejected -> fail(read.message)
                        is ChosenFile.Text -> {
                            val made = backup.createdAt(read.text)
                            if (made == null) fail("This doesn't look like a Zyke backup.") else reduce { copy(step = Step.EnterPin(read.text, made)) }
                        }
                    }
                }
            }
            RestoreSource.DRIVE -> emitEffect(Effect.SignIn)
        }
    }

    private fun signedIn(token: String?) {
        if (token == null) {
            fail("Google sign-in was not completed.")
            return
        }
        job?.cancel()
        job = viewModelScope.launch {
            try {
                val items = source().listDrive(token)
                reduce { copy(step = if (items.isEmpty()) Step.Failed("No backups were found in your Google Drive.") else Step.Choosing(items, token)) }
            } catch (e: BackupFailureException) {
                fail(e.failure.message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail("The backup could not be found.")
            }
        }
    }

    private fun download(id: String) {
        val choosing = currentState().step as? Step.Choosing ?: return
        reduce { copy(step = Step.Working) }
        job?.cancel()
        job = viewModelScope.launch {
            try {
                val backup = source()
                val text = backup.downloadDrive(id, choosing.token)
                val made = backup.createdAt(text)
                reduce { copy(step = if (made == null) Step.Failed("That file is not a Zyke backup.") else Step.EnterPin(text, made)) }
            } catch (e: BackupFailureException) {
                fail(e.failure.message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail("The backup could not be downloaded.")
            }
        }
    }

    private fun open(pin: String) {
        val asking = currentState().step as? Step.EnterPin ?: return
        val secret = pin.toCharArray()
        reduce { copy(busy = true, error = null) }
        job?.cancel()
        job = viewModelScope.launch {
            try {
                val backup = source()
                val ready = backup.prepare(asking.file, secret)
                prepared = ready
                // Never silently overwrite: ask first when there is already a setup on this phone.
                if (backup.hasSetupData()) {
                    reduce { copy(step = Step.Confirm(ready.pictureCount), busy = false) }
                } else {
                    if (backup.apply(ready, replacingExisting = false)) reduce { copy(step = Step.Restored, busy = false) } else fail("The backup could not be restored.")
                }
            } catch (e: BackupException.WrongPassphrase) {
                reduce { copy(error = "That PIN or passphrase does not open this backup, or the file has been changed. Try again.", busy = false) }
            } catch (e: BackupException) {
                reduce { copy(error = e.reason, busy = false) }
            } catch (e: InvalidBackupSetupException) {
                reduce { copy(error = "This backup does not contain a usable setup.", busy = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.d("backup") { "restore open failed class=${e.javaClass.simpleName}" }
                reduce { copy(error = "That backup could not be opened.", busy = false) }
            } finally {
                secret.fill(' ')
            }
        }
    }

    private fun replace() {
        val ready = prepared ?: return
        job?.cancel()
        job = viewModelScope.launch {
            val ok = source().apply(ready, replacingExisting = true)
            if (ok) reduce { copy(step = Step.Restored) } else fail("The backup could not be restored.")
        }
    }

    class Factory(private val source: () -> BackupService) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = RestoreViewModel(source) as T
    }
}
