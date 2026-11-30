package com.zyke.message.data.demo

import android.content.Context
import com.zyke.message.domain.demo.DemoModeState

/**
 * Demo mode seen through the `:domain` port [DemoModeState]: the flag is [DemoMode.active] (read live, so it is whatever
 * `Application.onCreate` decided) and entering or leaving goes through [DemoSwitch], which saves the switch and restarts.
 */
class DemoModeAdapter(context: Context) : DemoModeState {
    private val app: Context = context.applicationContext

    override val active: Boolean get() = DemoMode.active
    override fun isSaved(): Boolean = DemoSwitch.isOn(app)
    override fun enter() = DemoSwitch.enter(app)
    override fun exit() = DemoSwitch.exit(app)
}
