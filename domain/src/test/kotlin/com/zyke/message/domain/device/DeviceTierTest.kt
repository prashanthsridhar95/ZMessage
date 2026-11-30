package com.zyke.message.domain.device

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceTierTest {
    private class Lite : DeviceTier {
        override val lowEndDetected: StateFlow<Boolean> = MutableStateFlow(true)
        override var isLite = false
        override fun applyLite(lite: Boolean) { isLite = lite }
        override fun calmGapMs(): Long = 1_200L
        override suspend fun <T> bounded(work: () -> T): T = work()
    }

    @After fun reset() = AppTier.install(NoDeviceTier)

    @Test fun aNormalPhoneUntilInstalled() = runBlocking {
        assertFalse(AppTier.lowEndDetected.value)
        assertFalse(AppTier.isLite)
        assertEquals(700L, AppTier.calmGapMs())
        assertEquals(42, AppTier.bounded { 42 })
        AppTier.applyLite(true)
        assertFalse("the null object stays full", AppTier.isLite)
    }

    @Test fun followsTheInstalledTier() {
        val lite = Lite()
        AppTier.install(lite)
        assertTrue(AppTier.lowEndDetected.value)
        AppTier.applyLite(true)
        assertTrue(AppTier.isLite)
        assertEquals(1_200L, AppTier.calmGapMs())
    }
}
