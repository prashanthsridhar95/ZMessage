package com.zyke.message.data.perf

import com.zyke.message.domain.device.DeviceTier
import kotlinx.coroutines.flow.StateFlow

/** [LowEnd] and [LiteRuntime] seen through the `:domain` port [DeviceTier]; every call goes straight to them. */
class DeviceTierAdapter : DeviceTier {
    override val lowEndDetected: StateFlow<Boolean> get() = LowEnd.detected
    override val isLite: Boolean get() = LiteRuntime.isLite
    override fun applyLite(lite: Boolean) = LiteRuntime.apply(lite)
    override fun calmGapMs(): Long = LiteRuntime.calmGapMs()
    override suspend fun <T> bounded(work: () -> T): T = LiteRuntime.bounded(work)
}
