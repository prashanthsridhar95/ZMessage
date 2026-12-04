package com.zyke.message.presentation.phone

import com.zyke.message.domain.phone.BlockCopy
import com.zyke.message.domain.phone.BlockResult
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.presentation.phone.PhoneContract.Effect
import com.zyke.message.presentation.phone.PhoneContract.State

/**
 * The phone line's own settings and lists, apart from calling: the SIM chosen for calls, the permission that lists the SIMs, and the
 * phone's blocked-numbers list. Owned by [PhoneViewModel] next to [PhoneActions]; nothing is logged.
 */
internal class PhoneLineActions(
    private val deps: PhoneDependencies,
    private val change: (State.() -> State) -> Unit,
    private val emit: (Effect) -> Unit
) {
    /** Settings, "Show my SIMs": the system's dialog for READ_PHONE_STATE, or the app's settings page once it can no longer ask. */
    fun allowSims() {
        if (deps.system.asked(SuitePermission.READ_PHONE_STATE) && !deps.showRationale(SuitePermission.READ_PHONE_STATE)) {
            emit(Effect.OpenAppSettings)
            return
        }
        deps.system.markAsked(listOf(SuitePermission.READ_PHONE_STATE))
        emit(Effect.Request(listOf(SuitePermission.READ_PHONE_STATE)))
    }

    /** The SIM other calls go out on; null hands the choice back to the phone. Kept in the dialer's private preferences. */
    fun chooseSim(id: String?) {
        deps.preferences.setCallSim(id)
        change { copy(callSim = id) }
    }

    /** Whether [number] is on the phone's blocked list, remembered in the state so the menus can say Block or Unblock. */
    fun checkBlocked(number: String) {
        val key = SuiteLinks.numberKey(number) ?: return
        val blocked = !deps.demo && deps.blocker.isBlocked(number)
        change { copy(blocked = if (blocked) this.blocked + key else this.blocked - key) }
    }

    /** Blocks (or unblocks) [number] on the phone's own list; [who] is how the message names it. Only on a tap. */
    fun block(number: String, who: String, block: Boolean) {
        val key = SuiteLinks.numberKey(number) ?: return
        if (deps.demo) {
            change { copy(blocked = if (block) blocked + key else blocked - key) }
            emit(Effect.ShowMessage(if (block) BlockCopy.blocked(who) else BlockCopy.unblocked(who)))
            return
        }
        when (if (block) deps.blocker.block(number) else deps.blocker.unblock(number)) {
            BlockResult.DONE -> {
                change { copy(blocked = if (block) blocked + key else blocked - key) }
                emit(Effect.ShowMessage(if (block) BlockCopy.blocked(who) else BlockCopy.unblocked(who)))
            }
            BlockResult.OPENED_SETTINGS -> emit(Effect.ShowMessage(BlockCopy.OPENED))
            BlockResult.NOT_AVAILABLE -> emit(Effect.ShowMessage(BlockCopy.UNAVAILABLE))
        }
    }
}
