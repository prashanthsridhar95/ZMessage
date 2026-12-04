package com.zyke.message.data.phone

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.BlockedNumberContract
import android.provider.BlockedNumberContract.BlockedNumbers
import android.telecom.TelecomManager
import com.zyke.message.domain.phone.BlockResult
import com.zyke.message.domain.phone.NumberBlocker

/**
 * [NumberBlocker] over Android's own blocked-numbers list. The phone itself turns away a blocked number's calls and texts, so nothing here
 * screens a call or reads a message. Android lets only the default phone or SMS app touch the list (no permission is involved); otherwise the
 * phone's own Blocked numbers page is opened so the person can do it there. Only ever called from a tap.
 */
class NumberBlockerAdapter(context: Context) : NumberBlocker {
    private val app: Context = context.applicationContext ?: context

    override fun canBlock(): Boolean = try {
        BlockedNumberContract.canCurrentUserBlockNumbers(app) && writable()
    } catch (_: SecurityException) {
        false
    }

    override fun isBlocked(number: String): Boolean {
        if (number.isBlank()) return false
        return try {
            BlockedNumberContract.isBlocked(app, number)
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    override fun block(number: String): BlockResult {
        if (number.isBlank()) return BlockResult.NOT_AVAILABLE
        if (!canBlock()) return openSettings()
        return try {
            if (!BlockedNumberContract.isBlocked(app, number)) {
                app.contentResolver.insert(BlockedNumbers.CONTENT_URI, ContentValues().apply {
                    put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number)
                })
            }
            BlockResult.DONE
        } catch (_: SecurityException) {
            openSettings()
        } catch (_: IllegalArgumentException) {
            BlockResult.NOT_AVAILABLE
        }
    }

    override fun unblock(number: String): BlockResult {
        if (number.isBlank()) return BlockResult.NOT_AVAILABLE
        if (!canBlock()) return openSettings()
        return try {
            BlockedNumberContract.unblock(app, number)
            BlockResult.DONE
        } catch (_: SecurityException) {
            openSettings()
        } catch (_: IllegalArgumentException) {
            BlockResult.NOT_AVAILABLE
        }
    }

    /** The default phone or SMS app: Android answers SecurityException to anything else, so ask the list itself, harmlessly. */
    private fun writable(): Boolean = try {
        BlockedNumberContract.isBlocked(app, PROBE)
        true
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalArgumentException) {
        true
    }

    private fun openSettings(): BlockResult {
        val telecom = app.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return BlockResult.NOT_AVAILABLE
        return try {
            app.startActivity(telecom.createManageBlockedNumbersIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            BlockResult.OPENED_SETTINGS
        } catch (_: ActivityNotFoundException) {
            BlockResult.NOT_AVAILABLE
        } catch (_: SecurityException) {
            BlockResult.NOT_AVAILABLE
        }
    }

    private companion object {
        const val PROBE = "0"
    }
}
