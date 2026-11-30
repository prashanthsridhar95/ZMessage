package com.zyke.message.data.diag

import android.content.Context
import com.zyke.message.domain.device.DeviceProfile
import com.zyke.message.domain.diag.DevLogger
import com.zyke.message.domain.diag.DeveloperOptions
import kotlinx.coroutines.flow.StateFlow

/**
 * The developer log seen through the `:domain` ports [DevLogger] and [DeveloperOptions]. It adds nothing: every call goes
 * straight to [DevLog], which keeps the file, the switches and the thread that writes. It holds the application context
 * only because [DevLog] wants one to change a switch.
 */
class DevLogAdapter(context: Context) : DevLogger, DeveloperOptions {
    private val app: Context = context.applicationContext

    override fun d(tag: String, message: () -> String) = DevLog.d(tag, message)
    override fun e(tag: String, message: String, error: Throwable?) = DevLog.e(tag, message, error)
    override fun always(tag: String, message: String, error: Throwable?) = DevLog.always(tag, message, error)

    override fun mark(tag: String, step: String) = BlackBox.mark(tag, step)

    override val developerMode: StateFlow<Boolean> get() = DevLog.developerMode
    override val logging: StateFlow<Boolean> get() = DevLog.logging
    override val deviceProfile: StateFlow<DeviceProfile> get() = DevLog.deviceProfile

    override fun setDeveloperMode(on: Boolean) = DevLog.setDeveloperMode(app, on)
    override fun setLogging(on: Boolean) = DevLog.setLogging(app, on)
    override fun setDeviceProfile(profile: DeviceProfile) = DevLog.setDeviceProfile(profile)

    override fun sizeBytes(): Long = DevLog.sizeBytes()
    override fun tail(): String = DevLog.tail()
    override fun clear() = DevLog.clear()
}
