package com.zyke.message.di

import android.content.Context
import com.zyke.message.data.phone.CallLogAdapter
import com.zyke.message.data.phone.CallPlacerAdapter
import com.zyke.message.data.phone.PhonePrefs
import com.zyke.message.data.phone.PhoneSystemAdapter
import com.zyke.message.data.phone.incall.DialerRoleAdapter
import com.zyke.message.domain.phone.CallLogRepository
import com.zyke.message.domain.phone.CallPlacer
import com.zyke.message.domain.phone.DemoCallLog
import com.zyke.message.domain.phone.NoCallPlacer
import com.zyke.message.domain.phone.NoPhoneSystem
import com.zyke.message.domain.phone.PhoneSystem
import com.zyke.message.domain.phone.incall.DialerRole
import com.zyke.message.domain.phone.incall.NoDialerRole

/** Zyke Phone: the phone's call log, placing a call, and what the app knows about its permissions. */
interface PhoneParts {
    /** The phone's call log (READ_CALL_LOG); a made-up one held in memory in Demo mode, which never reads the real one. */
    val callLog: CallLogRepository

    /** Places a call: `TelecomManager.placeCall` with CALL_PHONE, the dial pad without. Nothing in Demo mode: no call is ever placed. */
    val callPlacer: CallPlacer

    /** Which permissions are granted and which were asked for (names only). Nothing is granted in Demo mode. */
    val phoneSystem: PhoneSystem

    /** Whether Zyke Phone is the default phone app (opt-in). Nothing in Demo mode: the demo never asks for the role. */
    val dialerRole: DialerRole
}

internal class PhoneModule(private val context: Context, private val demo: Boolean) : PhoneParts {
    private val prefs: PhonePrefs by lazy { PhonePrefs(context) }

    override val callLog: CallLogRepository by lazy {
        if (demo) DemoCallLog(System.currentTimeMillis()) else CallLogAdapter(context, prefs)
    }

    override val phoneSystem: PhoneSystem by lazy { if (demo) NoPhoneSystem else PhoneSystemAdapter(context, prefs) }

    override val dialerRole: DialerRole by lazy { if (demo) NoDialerRole else DialerRoleAdapter(context) }

    override val callPlacer: CallPlacer by lazy { if (demo) NoCallPlacer else CallPlacerAdapter(context, phoneSystem) }
}
