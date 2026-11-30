package com.zyke.message.domain.device

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What kind of phone this is and what lite mode changes outside the screens (the screens read `LocalLite`): whether the
 * phone was found to be low-end, whether lite mode is on right now, and the pacing of the work that builds a screen's
 * numbers. The implementation reads the system's memory figures; the decision itself is [com.zyke.message.domain.model.LowEndRules]
 * and [com.zyke.message.domain.model.LiteMode].
 */
interface DeviceTier {
    /** True once the phone was found to be low-end. False until known, so the first frame is the full experience. */
    val lowEndDetected: StateFlow<Boolean>

    /** Whether lite mode is on right now. */
    val isLite: Boolean

    /** Sets whether lite mode is on; read by the pipelines when they start their next piece of work. */
    fun applyLite(lite: Boolean)

    /** The least time between two rebuilds of a screen while the inbox is still being read. */
    fun calmGapMs(): Long

    /** Runs one derive part: freely on a normal phone, a few at a time in lite mode. */
    suspend fun <T> bounded(work: () -> T): T
}

/** A phone that is not low-end with lite mode off: the default until the app installs the real one, and what tests see. */
object NoDeviceTier : DeviceTier {
    /** The pause between rebuilds on a normal phone. */
    const val CALM_GAP_MS = 700L

    override val lowEndDetected: StateFlow<Boolean> = MutableStateFlow(false)
    override val isLite: Boolean get() = false
    override fun applyLite(lite: Boolean) = Unit
    override fun calmGapMs(): Long = CALM_GAP_MS
    override suspend fun <T> bounded(work: () -> T): T = work()
}

/** The one device tier of the process; [install]ed by the `Application`, [NoDeviceTier] until then. */
object AppTier : DeviceTier {
    @Volatile
    private var target: DeviceTier = NoDeviceTier

    fun install(tier: DeviceTier) {
        target = tier
    }

    override val lowEndDetected: StateFlow<Boolean> get() = target.lowEndDetected
    override val isLite: Boolean get() = target.isLite
    override fun applyLite(lite: Boolean) = target.applyLite(lite)
    override fun calmGapMs(): Long = target.calmGapMs()
    override suspend fun <T> bounded(work: () -> T): T = target.bounded(work)
}
