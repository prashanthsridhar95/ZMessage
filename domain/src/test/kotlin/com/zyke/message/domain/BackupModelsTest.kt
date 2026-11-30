package com.zyke.message.domain

import com.zyke.message.domain.backup.BackupFailure
import com.zyke.message.domain.backup.BackupFailureNote
import com.zyke.message.domain.backup.BackupMechanism
import com.zyke.message.domain.backup.BackupResult
import com.zyke.message.domain.backup.BackupView
import com.zyke.message.domain.backup.NoBackupService
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupModelsTest {
    private val at = Instant.parse("2026-11-30T10:00:00Z")

    @Test fun aViewReadsTheResultAndTheSwitchOfEachPlace() {
        val view = BackupView(
            localEnabled = true, driveEnabled = false, folderEnabled = true,
            lastLocal = BackupResult(at, 10), lastFolder = BackupResult(at.plusSeconds(5), 20),
            failure = mapOf(BackupMechanism.DRIVE to BackupFailureNote(at, BackupFailure.AUTH_EXPIRED))
        )
        assertTrue(view.enabled(BackupMechanism.LOCAL))
        assertFalse(view.enabled(BackupMechanism.DRIVE))
        assertEquals(10L, view.result(BackupMechanism.LOCAL)?.sizeBytes)
        assertNull(view.result(BackupMechanism.DRIVE))
        assertEquals(at.plusSeconds(5), view.lastSuccess(BackupMechanism.FOLDER))
        assertEquals(at, view.lastFailure(BackupMechanism.DRIVE))
        assertNull(view.lastFailure(BackupMechanism.LOCAL))
    }

    @Test fun everyFailureHasASentenceForThePerson() {
        BackupFailure.entries.forEach { assertTrue("$it", it.message.isNotBlank()) }
        assertTrue(BackupFailure.NO_NETWORK.retrySoon)
        assertFalse(BackupFailure.NO_KEY.retrySoon)
    }

    @Test fun withoutBackupNothingRunsAndNothingIsFound() = runBlocking {
        assertEquals(emptyMap<BackupMechanism, Boolean>(), NoBackupService.run(com.zyke.message.domain.backup.BackupTrigger.MANUAL, setOf(BackupMechanism.LOCAL)))
        assertNull(NoBackupService.findPhoneBackup())
        assertFalse(NoBackupService.hasPhoneFile())
        assertFalse(NoBackupService.keyReady)
        assertFalse(NoBackupService.restoreAvailable)
        assertEquals(BackupView(), NoBackupService.view.value)
    }
}
