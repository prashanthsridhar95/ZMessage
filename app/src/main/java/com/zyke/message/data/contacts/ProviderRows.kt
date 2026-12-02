package com.zyke.message.data.contacts

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import com.zyke.message.domain.contacts.ContactAccount

/**
 * The one way the contacts adapters read a provider table: a query that never throws. A missing permission or a provider that is
 * not there (any RuntimeException: SecurityException, IllegalArgumentException, SQLiteException) is an empty result, so a phone without READ_CONTACTS shows an
 * empty list instead of crashing. Nothing read is logged.
 */
internal fun <T> ContentResolver.rows(
    uri: Uri,
    projection: Array<String>,
    selection: String? = null,
    args: Array<String>? = null,
    order: String? = null,
    map: (Cursor) -> T?
): List<T> = try {
    query(uri, projection, selection, args, order)?.use { cursor -> cursor.collect(map) } ?: emptyList()
} catch (_: RuntimeException) {
    // A missing permission (SecurityException), a provider that is not there (IllegalArgumentException), a database that misbehaves
    // (SQLiteException) and a dead provider process (DeadObjectException as a RuntimeException) all read as "nothing".
    emptyList()
}

private fun <T> Cursor.collect(map: (Cursor) -> T?): List<T> {
    val out = ArrayList<T>(count.coerceAtLeast(0))
    while (moveToNext()) {
        val row = map(this)
        if (row != null) out += row
    }
    return out
}

internal fun Cursor.string(index: Int): String? = if (isNull(index)) null else getString(index)

internal fun Cursor.long(index: Int): Long = if (isNull(index)) 0L else getLong(index)

internal fun Cursor.int(index: Int): Int = if (isNull(index)) 0 else getInt(index)

/** An account from the provider's own two columns: both null is "on this phone". */
internal fun accountOf(name: String?, type: String?): ContactAccount = ContactAccount(name.orEmpty(), type.orEmpty())
