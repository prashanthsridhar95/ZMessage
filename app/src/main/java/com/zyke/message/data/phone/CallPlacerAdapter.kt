package com.zyke.message.data.phone

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Parcelable
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import com.zyke.message.domain.phone.CallCapability
import com.zyke.message.domain.phone.CallPlacer
import com.zyke.message.domain.phone.CallPlacerRules
import com.zyke.message.domain.phone.CallSim
import com.zyke.message.domain.phone.PhoneSystem
import com.zyke.message.domain.phone.PlaceCallResult
import com.zyke.message.domain.phone.incall.AppDialerRole
import com.zyke.message.domain.phone.incall.InCallIntents
import com.zyke.message.domain.suite.SuitePermission

/**
 * [CallPlacer] over `TelecomManager.placeCall`, used when CALL_PHONE is granted, and `ACTION_DIAL` (the dial pad, no permission) when
 * not. The call's screen belongs to the phone's default phone app: Zyke Phone's own only if the person chose it (docs/SUITE.md, section 4). What was typed is what is placed: nothing here looks at what the number is.
 * Only ever called from a tap; logs nothing. When this app is itself the handler the person picked for `tel:` links, the dial-pad
 * fallback excludes the app's own entry, so a call can never loop back into it.
 */
class CallPlacerAdapter(context: Context, private val system: PhoneSystem) : CallPlacer {
    private val app: Context = context.applicationContext ?: context

    override fun capability(): CallCapability =
        CallPlacerRules.capability(system.hasTelephony() && system.granted(SuitePermission.CALL_PHONE), hasDialer())

    override fun place(number: String): PlaceCallResult = place(number, null)

    override fun place(number: String, simId: String?): PlaceCallResult {
        val normal = CallPlacerRules.numberFor(number) ?: return PlaceCallResult.INVALID_NUMBER
        val capability = capability()
        if (capability == CallCapability.NONE) return PlaceCallResult.NOT_AVAILABLE
        if (capability == CallCapability.DIRECT && placeDirectly(normal, simId)) return PlaceCallResult.PLACED
        return if (openDialPad(normal)) PlaceCallResult.OPENED_DIAL_PAD else PlaceCallResult.NOT_AVAILABLE
    }

    /**
     * The SIMs that can place a call, as the phone names them. Listing them needs READ_PHONE_STATE (the default phone app is given it with
     * the role); without it the list is empty and the phone chooses, as before.
     */
    override fun sims(): List<CallSim> = handles().mapIndexed { slot, (handle, account) ->
        CallSim(idOf(handle), account.label?.toString()?.trim().orEmpty(), slot)
    }

    private fun handles(): List<Pair<PhoneAccountHandle, PhoneAccount>> {
        if (!system.granted(SuitePermission.READ_PHONE_STATE)) return emptyList()
        val telecom = app.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return emptyList()
        return try {
            telecom.callCapablePhoneAccounts.orEmpty().mapNotNull { handle ->
                telecom.getPhoneAccount(handle)
                    ?.takeIf { it.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) }
                    ?.let { handle to it }
            }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    private fun idOf(handle: PhoneAccountHandle): String = handle.componentName.flattenToShortString() + "/" + handle.id

    private fun placeDirectly(number: String, simId: String?): Boolean {
        val telecom = app.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
        showCallScreen(number)
        val extras = Bundle()
        // A chosen SIM that is still in the phone places the call; otherwise the phone picks (or asks), as it would anyway.
        simId?.let { id -> handles().firstOrNull { idOf(it.first) == id }?.first }
            ?.let { extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
        return try {
            telecom.placeCall(Uri.fromParts(SCHEME_TEL, number, null), extras)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    /**
     * Zyke Phone as the default phone app opens its call screen the moment the call is placed, on "Calling...", without waiting for the phone to
     * report the call (that takes a moment). The screen closes itself when no call follows. Never for any other default app.
     */
    private fun showCallScreen(number: String) {
        if (!AppDialerRole.isDefault()) return
        val screen = Intent().setClassName(app, IN_CALL_ACTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(InCallIntents.EXTRA_DIALING, number)
        try {
            app.startActivity(screen)
        } catch (_: ActivityNotFoundException) {
            // The call is still placed; the call service opens the screen when the phone reports it.
        } catch (_: SecurityException) {
            // Same.
        }
    }

    private fun openDialPad(number: String): Boolean {
        val dial = Intent(Intent.ACTION_DIAL, Uri.fromParts(SCHEME_TEL, number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val own = ComponentName(app.packageName, PHONE_DIAL_ACTIVITY)
        val resolved = app.packageManager.resolveActivity(dial, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        // Another app's dialer takes it directly; when this app (or the system's chooser) would answer, a chooser without this app is used.
        val direct = resolved != app.packageName && resolved != SYSTEM_PACKAGE
        val intent = if (direct) {
            dial
        } else {
            Intent.createChooser(dial, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,
                arrayOf<Parcelable>(own)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            app.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun hasDialer(): Boolean {
        val probe = Intent(Intent.ACTION_DIAL, Uri.fromParts(SCHEME_TEL, PROBE_NUMBER, null))
        return system.hasTelephony() ||
            app.packageManager.queryIntentActivities(probe,
                PackageManager.MATCH_DEFAULT_ONLY).any { it.activityInfo.packageName != app.packageName }
    }

    private companion object {
        const val SCHEME_TEL = "tel"
        const val PROBE_NUMBER = "0"
        const val SYSTEM_PACKAGE = "android"
        const val PHONE_DIAL_ACTIVITY = "com.zyke.message.presentation.phone.PhoneDialActivity"
        const val IN_CALL_ACTIVITY = "com.zyke.message.presentation.phone.incall.InCallActivity"
    }
}
