package com.zyke.message.domain.diag

import com.zyke.message.domain.device.DeviceProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the Developer section of Settings reads and changes: whether developer mode and logging are on, the pretend
 * phone, and the log file itself (its size, its newest lines, clearing it). The implementation keeps it in the app's
 * private storage; nothing here is part of a backup.
 */
interface DeveloperOptions {
    /** Whether the person has unlocked developer options. */
    val developerMode: StateFlow<Boolean>

    /** Whether lines are being written to the file now. */
    val logging: StateFlow<Boolean>

    /** The pretend phone chosen under "Simulate a small phone"; only applied while developer mode is on. */
    val deviceProfile: StateFlow<DeviceProfile>

    fun setDeveloperMode(on: Boolean)
    fun setLogging(on: Boolean)
    fun setDeviceProfile(profile: DeviceProfile)

    fun sizeBytes(): Long
    fun tail(): String
    fun clear()
}

/** Developer options that are off and keep nothing: the default until the app installs the real ones. */
object NoDeveloperOptions : DeveloperOptions {
    private val off = MutableStateFlow(false)
    private val pretend = MutableStateFlow(DeviceProfile.OFF)

    override val developerMode: StateFlow<Boolean> = off
    override val logging: StateFlow<Boolean> = off
    override val deviceProfile: StateFlow<DeviceProfile> = pretend

    override fun setDeveloperMode(on: Boolean) = Unit
    override fun setLogging(on: Boolean) = Unit
    override fun setDeviceProfile(profile: DeviceProfile) = Unit
    override fun sizeBytes(): Long = 0L
    override fun tail(): String = ""
    override fun clear() = Unit
}

/** The one set of developer options of the process; [install]ed by the `Application`, [NoDeveloperOptions] until then. */
object AppDeveloper : DeveloperOptions {
    @Volatile
    private var target: DeveloperOptions = NoDeveloperOptions

    fun install(options: DeveloperOptions) {
        target = options
    }

    // The flows are read once by a screen and collected for as long as it lives, so they follow the installed target
    // at the moment of the read (the app installs before any screen exists).
    override val developerMode: StateFlow<Boolean> get() = target.developerMode
    override val logging: StateFlow<Boolean> get() = target.logging
    override val deviceProfile: StateFlow<DeviceProfile> get() = target.deviceProfile

    override fun setDeveloperMode(on: Boolean) = target.setDeveloperMode(on)
    override fun setLogging(on: Boolean) = target.setLogging(on)
    override fun setDeviceProfile(profile: DeviceProfile) = target.setDeviceProfile(profile)
    override fun sizeBytes(): Long = target.sizeBytes()
    override fun tail(): String = target.tail()
    override fun clear() = target.clear()
}
