package com.zyke.message.data

import android.app.NotificationManager
import android.content.Context
import java.io.File
import java.security.KeyStore

/**
 * Deletes everything the app has kept on the phone: what it read from messages (and the key that protects it), the
 * person's setup, entries, pictures and caches. The messages in the phone's own inbox are not touched; the app never
 * writes to them. The caller closes the app straight afterwards, so nothing in memory writes it back.
 */
object DataWipe {
    private const val CACHE_KEY_ALIAS = "zyke_classification_cache"

    /** The port the Settings screen uses (see [com.zyke.message.domain.privacy.DataEraser]). */
    class Eraser(private val context: Context) : com.zyke.message.domain.privacy.DataEraser {
        override fun eraseAll() = wipe(context)
    }

    fun wipe(context: Context) {
        // In Demo mode "delete" would reach the real files; there is nothing of the demo on disk to delete, so do nothing.
        if (com.zyke.message.data.demo.DemoMode.active) return
        val app = context.applicationContext
        com.zyke.message.data.diag.DevLog.d("wipe") { "deleting all app data" }
        runCatching { app.getSystemService(NotificationManager::class.java)?.cancelAll() }
        runCatching { com.zyke.message.notifications.DigestScheduler(app).apply(false) }
        runCatching { com.zyke.message.notifications.LiveAlerts.setEnabled(app, false) }
        runCatching { com.zyke.message.notifications.FlightTrackingControl.cancelAll(app) }
        runCatching { com.zyke.message.notifications.TrainTrackingControl.cancelAll(app) }

        // Every preference file, whatever its name.
        File(app.applicationInfo.dataDir, "shared_prefs").listFiles()?.forEach { app.deleteSharedPreferences(it.nameWithoutExtension) }
        app.databaseList().forEach { app.deleteDatabase(it) }
        app.filesDir.listFiles()?.forEach { it.deleteRecursively() }
        app.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(CACHE_KEY_ALIAS) }
        // The mailbox password's key goes too (its sealed copy was in the preference files deleted above).
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(com.zyke.message.data.email.EmailPasswordVault.ALIAS) }
    }
}
