package com.zyke.message.domain.privacy

/**
 * "Delete all my data": removes everything the app has kept on the phone (what it read from messages and the key that protects it,
 * the person's setup, entries, pictures and caches, scheduled alarms and tracking). The messages in the phone's own inbox are not
 * touched. The caller closes the app straight afterwards, so nothing in memory writes it back. The implementation is in `data` and is
 * installed by the `Application`; in Demo mode it does nothing, because nothing of the demo is on disk.
 */
fun interface DataEraser {
    fun eraseAll()
}

/** Nothing is erased: previews and tests. */
object NoDataEraser : DataEraser {
    override fun eraseAll() = Unit
}

/** The installed [DataEraser]; [NoDataEraser] until the `Application` installs one. */
object AppDataEraser : DataEraser {
    @Volatile private var installed: DataEraser = NoDataEraser

    fun install(eraser: DataEraser) { installed = eraser }

    override fun eraseAll() = installed.eraseAll()
}
