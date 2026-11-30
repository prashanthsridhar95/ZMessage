package com.zyke.message.presentation.backup

import com.zyke.message.domain.backup.BackupException
import com.zyke.message.domain.backup.BackupFailure
import com.zyke.message.domain.backup.BackupFailureException
import com.zyke.message.domain.backup.BackupService
import com.zyke.message.domain.backup.ChosenFile
import com.zyke.message.domain.backup.FoundBackup
import com.zyke.message.domain.backup.InvalidBackupSetupException
import com.zyke.message.domain.backup.NoBackupService
import com.zyke.message.domain.backup.PreparedRestore
import com.zyke.message.domain.backup.RemoteBackup
import com.zyke.message.presentation.backup.RestoreContract.Effect
import com.zyke.message.presentation.backup.RestoreContract.Intent
import com.zyke.message.presentation.backup.RestoreContract.Step
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RestoreViewModelTest {
    private class Prepared(override val createdAt: Long = 5L, override val pictureCount: Int = 2) : PreparedRestore

    private class Fake : BackupService by NoBackupService {
        var phone: FoundBackup? = null
        var chosen: ChosenFile = ChosenFile.Rejected("no")
        var made: Long? = 7L
        var drive: List<RemoteBackup> = emptyList()
        var driveFailure: BackupFailureException? = null
        var prepareError: Exception? = null
        var existing = false
        var applyOk = true
        var applied = emptyList<Boolean>()
        var secrets = emptyList<String>()

        override suspend fun findPhoneBackup() = phone
        override suspend fun readChosenFile(uri: String) = chosen
        override suspend fun createdAt(file: String) = made
        override suspend fun listDrive(token: String?): List<RemoteBackup> = driveFailure?.let { throw it } ?: drive
        override suspend fun downloadDrive(id: String, token: String?) = "file-$id"
        override suspend fun prepare(file: String, secret: CharArray): PreparedRestore {
            secrets = secrets + String(secret)
            prepareError?.let { throw it }
            return Prepared()
        }
        override suspend fun hasSetupData() = existing
        override suspend fun apply(prepared: PreparedRestore, replacingExisting: Boolean): Boolean { applied = applied + replacingExisting; return applyOk }
    }

    private val fake = Fake()
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()
    private fun viewModel() = RestoreViewModel { fake }

    @Test fun aBackupOnThePhoneAsksForThePin() {
        fake.phone = FoundBackup("text", 9L)
        val model = viewModel()
        model.onIntent(Intent.Started(RestoreSource.PHONE, null))
        assertEquals(Step.EnterPin("text", 9L), model.state.value.step)
    }

    @Test fun withNoBackupOnThePhoneItSaysSo() {
        val model = viewModel()
        model.onIntent(Intent.Started(RestoreSource.PHONE, null))
        assertEquals(Step.Failed("No backup was found on this phone."), model.state.value.step)
    }

    @Test fun aFileThatIsRejectedShowsWhy() {
        fake.chosen = ChosenFile.Rejected("Too big")
        val model = viewModel()
        model.onIntent(Intent.Started(RestoreSource.FILE, "content://x"))
        assertEquals(Step.Failed("Too big"), model.state.value.step)
    }

    @Test fun aFileThatIsNotABackupIsRefusedBeforeThePin() {
        fake.chosen = ChosenFile.Text("text")
        fake.made = null
        val model = viewModel()
        model.onIntent(Intent.Started(RestoreSource.FILE, "content://x"))
        assertEquals(Step.Failed("This doesn't look like a Zyke backup."), model.state.value.step)
    }

    @Test fun noFileChosenFails() {
        val model = viewModel()
        model.onIntent(Intent.Started(RestoreSource.FILE, null))
        assertEquals(Step.Failed("No file was chosen."), model.state.value.step)
    }

    @Test fun driveAsksThePageForSignInThenListsTheBackups() = runTest {
        fake.drive = listOf(RemoteBackup("a", Instant.EPOCH, 10))
        val model = viewModel()
        model.onIntent(Intent.Started(RestoreSource.DRIVE, null))
        assertEquals(Effect.SignIn, model.effects.first())
        model.onIntent(Intent.SignInAnswered("tok"))
        assertEquals(Step.Choosing(fake.drive, "tok"), model.state.value.step)
        model.onIntent(Intent.BackupPicked("a"))
        assertEquals(Step.EnterPin("file-a", 7L), model.state.value.step)
    }

    @Test fun aCancelledSignInOrAnEmptyDriveFails() {
        val model = viewModel()
        model.onIntent(Intent.Started(RestoreSource.DRIVE, null))
        model.onIntent(Intent.SignInAnswered(null))
        assertEquals(Step.Failed("Google sign-in was not completed."), model.state.value.step)
        model.onIntent(Intent.SignInAnswered("tok"))
        assertEquals(Step.Failed("No backups were found in your Google Drive."), model.state.value.step)
    }

    @Test fun aDriveFailureShowsItsSentence() {
        fake.driveFailure = BackupFailureException(BackupFailure.NO_NETWORK)
        val model = viewModel()
        model.onIntent(Intent.SignInAnswered("tok"))
        assertEquals(Step.Failed(BackupFailure.NO_NETWORK.message), model.state.value.step)
    }

    private fun askingForPin(): RestoreViewModel {
        fake.phone = FoundBackup("text", 9L)
        return viewModel().also { it.onIntent(Intent.Started(RestoreSource.PHONE, null)) }
    }

    @Test fun theRightPinOnAnEmptyPhoneRestoresAtOnce() {
        val model = askingForPin()
        model.onIntent(Intent.PinSubmitted("123456"))
        assertEquals(Step.Restored, model.state.value.step)
        assertEquals(listOf("123456"), fake.secrets)
        assertEquals(listOf(false), fake.applied)
    }

    @Test fun aSetupThatIsAlreadyThereIsNeverReplacedWithoutAsking() {
        fake.existing = true
        val model = askingForPin()
        model.onIntent(Intent.PinSubmitted("123456"))
        assertEquals(Step.Confirm(2), model.state.value.step)
        assertTrue(fake.applied.isEmpty())
        model.onIntent(Intent.ReplaceConfirmed)
        assertEquals(Step.Restored, model.state.value.step)
        assertEquals(listOf(true), fake.applied)
    }

    @Test fun aWrongPinKeepsTheSheetAndSaysWhy() {
        fake.prepareError = BackupException.WrongPassphrase()
        val model = askingForPin()
        model.onIntent(Intent.PinSubmitted("000000"))
        assertTrue(model.state.value.step is Step.EnterPin)
        assertTrue(model.state.value.error!!.startsWith("That PIN or passphrase does not open"))
        assertEquals(false, model.state.value.busy)
        model.onIntent(Intent.PinEdited)
        assertNull(model.state.value.error)
    }

    @Test fun aBackupWithNoUsableSetupSaysSo() {
        fake.prepareError = InvalidBackupSetupException()
        val model = askingForPin()
        model.onIntent(Intent.PinSubmitted("123456"))
        assertEquals("This backup does not contain a usable setup.", model.state.value.error)
    }

    @Test fun aRestoreThatCannotBeAppliedFails() {
        fake.applyOk = false
        val model = askingForPin()
        model.onIntent(Intent.PinSubmitted("123456"))
        assertEquals(Step.Failed("The backup could not be restored."), model.state.value.step)
    }
}
