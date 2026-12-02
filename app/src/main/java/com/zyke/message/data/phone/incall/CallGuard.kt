package com.zyke.message.data.phone.incall

import com.zyke.message.domain.diag.AppLog

/**
 * Every entry from the phone's call service and every command to a call goes through here. A default phone app that crashes breaks calls, so a
 * bug in a mapping or a refusal from the phone (a call that ended a moment ago, a missing permission) is caught, noted by its kind only (the
 * step and the exception's class, never a number or a name) and the call carries on.
 */
internal object CallGuard {
    private const val TAG = "incall"

    inline fun run(step: String, block: () -> Unit) {
        try {
            block()
        } catch (ignored: Exception) {
            failed(step, ignored)
        }
    }

    fun failed(step: String, error: Exception) {
        AppLog.e(TAG, "in-call step '$step' failed: ${error.javaClass.simpleName}")
    }

    /** A counts-only line for the developer log: how many calls there are and how many are live. Never who they are. */
    fun counts(calls: Int, live: Int) {
        AppLog.d(TAG) { "calls=$calls live=$live" }
    }
}
