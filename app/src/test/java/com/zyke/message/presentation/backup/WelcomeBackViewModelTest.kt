package com.zyke.message.presentation.backup

import com.zyke.message.domain.backup.BackupService
import com.zyke.message.domain.backup.NoBackupService
import com.zyke.message.presentation.backup.WelcomeBackContract.Effect
import com.zyke.message.presentation.backup.WelcomeBackContract.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class WelcomeBackViewModelTest {
    private class Fake(override val restoreAvailable: Boolean, private val made: Long?) : BackupService by NoBackupService {
        val events = mutableListOf<String>()
        override fun welcomeOnScreen(on: Boolean) { events += "on=$on" }
        override fun welcomeDone(why: String) { events += "done=$why" }
        override suspend fun phoneBackupMadeAt() = made
        override suspend fun deleteLocalCopy() { events += "deleted" }
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun whenShownItLooksForTheFileAndTellsTheCrashRecorder() {
        val fake = Fake(restoreAvailable = true, made = 99L)
        val model = WelcomeBackViewModel { fake }
        model.onIntent(Intent.Shown)
        assertTrue(model.state.value.available)
        assertEquals(99L, model.state.value.phoneBackupMadeAt)
        model.onIntent(Intent.Hidden)
        assertEquals(listOf("on=true", "on=false"), fake.events)
    }

    @Test fun withoutBackupPartsOnlyStartFreshIsOffered() {
        val fake = Fake(restoreAvailable = false, made = null)
        val model = WelcomeBackViewModel { fake }
        model.onIntent(Intent.Shown)
        assertFalse(model.state.value.available)
        assertNull(model.state.value.phoneBackupMadeAt)
    }

    @Test fun startingFreshIsRememberedFirstThenTheOldFileGoesThenTheStepFinishes() = runTest {
        val fake = Fake(restoreAvailable = true, made = 1L)
        val model = WelcomeBackViewModel { fake }
        model.onIntent(Intent.StartFreshTapped)
        assertEquals(listOf("done=start fresh", "deleted"), fake.events)
        assertEquals(Effect.Finished, model.effects.first())
    }
}
