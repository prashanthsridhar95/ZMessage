package com.zyke.message.presentation.backup

import com.zyke.message.domain.backup.BackupFailure
import com.zyke.message.domain.backup.BackupFailureNote
import com.zyke.message.domain.backup.BackupMechanism
import com.zyke.message.domain.backup.BackupSchedule
import com.zyke.message.domain.backup.BackupService
import com.zyke.message.domain.backup.BackupTrigger
import com.zyke.message.domain.backup.BackupView
import com.zyke.message.presentation.backup.AutoBackupContract.Effect
import com.zyke.message.presentation.backup.AutoBackupContract.Intent
import com.zyke.message.presentation.backup.AutoBackupContract.SignInFor
import java.time.Instant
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
class AutoBackupViewModelTest {
    private class Fake : BackupService {
        val flow = MutableStateFlow(BackupView())
        override val view: StateFlow<BackupView> get() = flow
        override var keyReady = true
        var phoneFile = false
        var keySaved = true
        var runs = emptyList<Triple<BackupTrigger, Set<BackupMechanism>, String?>>()
        var reschedules = 0
        var localOff = 0
        var deleted = 0
        var folderCleared = 0
        var folderKept = true
        var exported = emptyList<Pair<String, String>>()

        override suspend fun hasPhoneFile() = phoneFile
        override fun setLocalEnabled(on: Boolean) { flow.value = flow.value.copy(localEnabled = on); if (!on) localOff += 1 }
        override fun setDriveEnabled(on: Boolean) { flow.value = flow.value.copy(driveEnabled = on) }
        override fun rescheduleAll() { reschedules += 1 }
        override fun setSchedule(schedule: BackupSchedule) { flow.value = flow.value.copy(schedule = schedule) }
        override suspend fun run(trigger: BackupTrigger, places: Set<BackupMechanism>, driveToken: String?): Map<BackupMechanism, Boolean> {
            runs = runs + Triple(trigger, places, driveToken)
            return places.associateWith { true }
        }
        override suspend fun deleteLocalCopy() { deleted += 1 }
        override suspend fun clearFolder() { folderCleared += 1 }
        override suspend fun chooseFolder(tree: String) = folderKept
        override suspend fun saveKey(secret: CharArray) = keySaved
        override fun refresh() = Unit
        override suspend fun exportSetup(uri: String, secret: CharArray): Boolean { exported = exported + (uri to String(secret)); return true }
    }

    private val fake = Fake()
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()
    private fun viewModel() = AutoBackupViewModel { fake }.also { it.onIntent(Intent.Opened) }

    @Test fun theCardFollowsTheSettingsAndLooksForThePhoneFile() {
        fake.phoneFile = true
        val model = viewModel()
        assertTrue(model.state.value.hasPhoneFile)
        fake.flow.value = fake.flow.value.copy(wifiOnly = false)
        assertFalse(model.state.value.view.wifiOnly)
    }

    @Test fun switchingThePhoneCopyOnWithAKeyBacksUpAtOnce() {
        val model = viewModel()
        model.onIntent(Intent.LocalToggled(true))
        assertTrue(model.state.value.view.localEnabled)
        assertEquals(listOf(Triple(BackupTrigger.SETUP, setOf(BackupMechanism.LOCAL), null)), fake.runs)
        assertEquals(1, fake.reschedules)
    }

    @Test fun withoutAKeyThePinIsAskedForFirstAndTheSwitchCarriesOnAfterIt() {
        fake.keyReady = false
        val model = viewModel()
        model.onIntent(Intent.LocalToggled(true))
        assertTrue(model.state.value.choosingPin)
        assertFalse(model.state.value.view.localEnabled)
        model.onIntent(Intent.PinSubmitted("123456".toCharArray()))
        assertFalse(model.state.value.choosingPin)
        assertTrue(model.state.value.view.localEnabled)
        assertEquals(1, fake.runs.size)
    }

    @Test fun aPinThatCouldNotBeSavedKeepsTheSheetOpenWithAMessage() {
        fake.keyReady = false
        fake.keySaved = false
        val model = viewModel()
        model.onIntent(Intent.PinRequested)
        model.onIntent(Intent.PinSubmitted("123456".toCharArray()))
        assertTrue(model.state.value.choosingPin)
        assertTrue(model.state.value.pinFailed)
        assertFalse(model.state.value.pinSaving)
    }

    @Test fun aPinChosenOnItsOwnBacksUpToTheOnPlaces() {
        fake.flow.value = BackupView(folderEnabled = true)
        fake.keyReady = false
        val model = viewModel()
        model.onIntent(Intent.PinRequested)
        model.onIntent(Intent.PinSubmitted("123456".toCharArray()))
        assertEquals(listOf(Triple(BackupTrigger.MANUAL, setOf(BackupMechanism.FOLDER), null)), fake.runs)
    }

    @Test fun switchingThePhoneCopyOffDeletesItAndExplains() {
        val model = viewModel()
        model.onIntent(Intent.LocalToggled(true))
        model.onIntent(Intent.LocalToggled(false))
        assertEquals(1, fake.deleted)
        assertTrue(model.state.value.note!!.startsWith("Android may keep"))
    }

    @Test fun backingUpWithNothingOnSaysWhere() {
        val model = viewModel()
        model.onIntent(Intent.BackUpNowTapped)
        assertEquals("Turn on a place to back up to, above.", model.state.value.note)
        assertTrue(fake.runs.isEmpty())
    }

    @Test fun backingUpRunsEveryOnPlace() {
        fake.flow.value = BackupView(localEnabled = true, folderEnabled = true)
        val model = viewModel()
        model.onIntent(Intent.BackUpNowTapped)
        assertEquals(setOf(BackupMechanism.LOCAL, BackupMechanism.FOLDER), fake.runs.single().second)
    }

    @Test fun anExpiredDriveSignInAsksThePageToSignInAgain() = runTest {
        fake.flow.value = BackupView(driveEnabled = true, failure = mapOf(BackupMechanism.DRIVE to BackupFailureNote(Instant.EPOCH, BackupFailure.AUTH_EXPIRED)))
        val model = viewModel()
        model.onIntent(Intent.BackUpNowTapped)
        assertEquals(Effect.SignIn(SignInFor.BACK_UP), model.effects.first())
        model.onIntent(Intent.SignInAnswered(SignInFor.BACK_UP, "tok"))
        assertEquals("tok", fake.runs.single().third)
    }

    @Test fun switchingDriveOnWaitsForTheSignInAndStaysOffWithoutIt() = runTest {
        val model = viewModel()
        model.onIntent(Intent.DriveToggled(true))
        assertEquals(Effect.SignIn(SignInFor.ENABLE_DRIVE), model.effects.first())
        model.onIntent(Intent.SignInAnswered(SignInFor.ENABLE_DRIVE, null))
        assertFalse(model.state.value.view.driveEnabled)
        assertEquals("Google sign-in was not completed, so Drive backup stays off.", model.state.value.note)
        model.onIntent(Intent.SignInAnswered(SignInFor.ENABLE_DRIVE, "tok"))
        assertTrue(model.state.value.view.driveEnabled)
        assertEquals(Triple(BackupTrigger.SETUP, setOf(BackupMechanism.DRIVE), "tok"), fake.runs.single())
    }

    @Test fun theFolderIsPickedThenKeptAndBackedUp() = runTest {
        val model = viewModel()
        model.onIntent(Intent.FolderToggled(true))
        assertEquals(Effect.PickFolder, model.effects.first())
        model.onIntent(Intent.FolderPicked("content://tree"))
        assertEquals(BackupTrigger.SETUP, fake.runs.single().first)
        assertNull(model.state.value.note)
    }

    @Test fun aFolderTheSystemWillNotKeepIsExplained() {
        fake.folderKept = false
        val model = viewModel()
        model.onIntent(Intent.FolderPicked("content://tree"))
        assertEquals("Android would not keep access to that folder. Please pick it again.", model.state.value.note)
        assertTrue(fake.runs.isEmpty())
    }

    @Test fun aCancelledFolderPickerChangesNothing() {
        val model = viewModel()
        model.onIntent(Intent.FolderPicked(null))
        assertTrue(fake.runs.isEmpty())
        assertNull(model.state.value.note)
    }

    @Test fun switchingTheFolderOffForgetsIt() {
        val model = viewModel()
        model.onIntent(Intent.FolderToggled(false))
        assertEquals(1, fake.folderCleared)
        assertEquals("Files already saved in the folder stay there.", model.state.value.note)
    }

    @Test fun aChangedScheduleIsKeptAndRescheduled() {
        val model = viewModel()
        val schedule = BackupSchedule(frequency = com.zyke.message.domain.backup.BackupFrequency.WEEKLY)
        model.onIntent(Intent.ScheduleChanged(schedule))
        assertEquals(schedule, model.state.value.view.schedule)
        assertEquals(1, fake.reschedules)
    }

    @Test fun anExportIsWrittenAndItsAnswerShownOnce() {
        val model = viewModel()
        model.onIntent(Intent.ExportSetup("content://file", "a long passphrase".toCharArray()))
        assertEquals(listOf("content://file" to "a long passphrase"), fake.exported)
        assertEquals(true, model.state.value.exportSaved)
        model.onIntent(Intent.ExportAnswerShown)
        assertNull(model.state.value.exportSaved)
    }
}
