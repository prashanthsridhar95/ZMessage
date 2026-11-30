package com.zyke.message.domain.demo

/**
 * Whether the app is showing the made-up Demo setup instead of the person's own data, and the two ways to change it.
 * A process is wholly one or the other: the switch is read once at start and changing it restarts the app, so [active]
 * never flips while a screen is open.
 */
interface DemoModeState {
    /** True while this process is the demo. */
    val active: Boolean

    /** Whether the switch is saved on (read from storage, so it is right even before the process has started it). */
    fun isSaved(): Boolean

    /** Saves the switch on, clears what the app posted to the notification shade, and restarts the app as the demo. */
    fun enter()

    /** Saves the switch off, deletes the demo's scratch files, and restarts the app as the real one. */
    fun exit()
}

/** The real app, never the demo, and nothing to switch: the default until the app installs the real one. */
object NoDemoModeState : DemoModeState {
    override val active: Boolean get() = false
    override fun isSaved(): Boolean = false
    override fun enter() = Unit
    override fun exit() = Unit
}

/** The one demo flag of the process; [install]ed by the `Application`, [NoDemoModeState] until then. */
object AppDemo : DemoModeState {
    @Volatile
    private var target: DemoModeState = NoDemoModeState

    fun install(state: DemoModeState) {
        target = state
    }

    override val active: Boolean get() = target.active
    override fun isSaved(): Boolean = target.isSaved()
    override fun enter() = target.enter()
    override fun exit() = target.exit()
}
