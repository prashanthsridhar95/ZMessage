package com.zyke.message.domain.diag

import com.zyke.message.domain.device.DeviceProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DeveloperOptionsTest {
    private class Fake : DeveloperOptions {
        override val developerMode = MutableStateFlow(false)
        override val logging = MutableStateFlow(false)
        override val deviceProfile = MutableStateFlow(DeviceProfile.OFF)
        var cleared = false
        override fun setDeveloperMode(on: Boolean) { developerMode.value = on }
        override fun setLogging(on: Boolean) { logging.value = on }
        override fun setDeviceProfile(profile: DeviceProfile) { deviceProfile.value = profile }
        override fun sizeBytes(): Long = 2048L
        override fun tail(): String = "last line"
        override fun clear() { cleared = true }
    }

    @After fun reset() = AppDeveloper.install(NoDeveloperOptions)

    @Test fun offAndEmptyUntilInstalled() {
        assertFalse(AppDeveloper.developerMode.value)
        assertFalse(AppDeveloper.logging.value)
        assertEquals(DeviceProfile.OFF, AppDeveloper.deviceProfile.value)
        assertEquals(0L, AppDeveloper.sizeBytes())
        assertEquals("", AppDeveloper.tail())
        AppDeveloper.setDeveloperMode(true)
        AppDeveloper.setLogging(true)
        assertFalse("the null object keeps nothing", AppDeveloper.developerMode.value)
        assertFalse(NoDeveloperOptions.logging.value)
    }

    @Test fun followsTheInstalledOptions() {
        val fake = Fake()
        AppDeveloper.install(fake)
        val mode: StateFlow<Boolean> = AppDeveloper.developerMode
        AppDeveloper.setDeveloperMode(true)
        AppDeveloper.setLogging(true)
        assertEquals(true, mode.value)
        assertEquals(true, AppDeveloper.logging.value)
        assertEquals(2048L, AppDeveloper.sizeBytes())
        assertEquals("last line", AppDeveloper.tail())
        AppDeveloper.clear()
        assertEquals(true, fake.cleared)
    }
}
