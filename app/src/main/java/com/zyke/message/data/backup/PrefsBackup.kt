package com.zyke.message.data.backup

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File

/**
 * Captures and restores the person's own setup by copying the preference files the app keeps it in (plan, limits,
 * cards, goals, reminders, events, entries, names, categories, muted senders, the trusted people codes are shared with, merges, set-asides, hidden accounts,
 * marks and settings). Not included: the messages (they live in the phone's own inbox), what was read from them
 * (rebuilt on the next open), sender pictures, the developer log and alarm bookkeeping.
 *
 * The snapshot is plain JSON bytes; encrypting it is [com.zyke.message.domain.backup.BackupCrypto]'s job.
 */
object PrefsBackup {
    private const val SNAPSHOT_VERSION = 1
    // recent_searches: what someone looked up stays on this phone.
    // backup_secret (the wrapped backup key), backup_state (Drive link, last results, first-run marker) and backup_folder
    // (the chosen folder's access grant, which does not survive a reinstall) never travel (and tour_state, so a restored phone does not replay the tour): after a restore the folder
    // setting is off until the person picks a folder again.
    // demo_mode: the Demo mode switch is never saved or restored (it would turn a restored phone into a demonstration).
    // code_sharing_log: what was forwarded from this phone (the trusted people and their services travel, in code_sharing).
    // code_sharing_seen: the "Recent codes seen" list (sender headers and times) and when the receiver last heard a text; it describes this phone.
    // balance_check_device: the saved UAN and the last balance request per account (the presets the person changed travel, in balance_check).
    // card_limits (the monthly limit per card, from the Cards tab) is the person's own setting and travels.
    // train_key_device and train_usage_device: the person's own train data key and the count of requests made today; they describe this phone, so a backup never carries the key.
    // flight_plan and train_plan: the journeys the alarm and the tracking service work from when the app is closed (rebuilt whenever Home is shown); manual_flights and manual_trains travel.
    // home_layout (which optional parts of Home are shown) is the person's own setting and travels.
    // spend_places_settings: the "Remember where I spend" switch and its choices describe this phone, so a restored phone never starts collecting places on its own.
    // messaging_settings: the default messaging app's lock-screen choice and the count of picture messages Zyke could not open; they describe this phone.
    // spend_places (the places themselves) travels ONLY when the person turned on "Include places in my backup" (off by default): see OPT_IN and placesOptedIn.
    // ai_settings (the on-device AI switches describe this phone's model, so a restored phone never starts using it on its own) and ai_cache
    // (what the AI suggested, derived from message text) never travel.
    // email_alerts_settings, email_alerts and email_secret: the mailbox connected on this phone, the alerts read from it (parsed fields and a masked snippet; they
    // come back from the mailbox on the next sync) and the sealed app password. They describe this phone and its mailbox and never travel.
    // zyke_phone_dismissed: the Call back cards put away (a number key and a time each); they describe this phone's call log and never travel.
    private val EXCLUDED = setOf("zyke_phone_dismissed", "email_alerts_settings", "email_alerts", "email_secret", "ai_settings", "ai_cache", "spend_places_settings", "messaging_settings", "flight_plan", "train_plan", "code_sharing_log", "code_sharing_seen", "balance_check_device", "train_key_device", "train_usage_device", "sender_images", "developer", "perf", "reminder_alarms", "recent_searches", "backup_secret", "backup_state", "backup_folder", "tour_state", "demo_mode")
    /** Files that are left out of a backup unless the person opted in (read from [SETTINGS_FILE] when the snapshot is made). */
    private val OPT_IN = setOf("spend_places")
    private const val SETTINGS_FILE = "spend_places_settings"
    private const val BACKUP_FLAG = "backup"
    private val VALID_NAME = Regex("[a-z][a-z0-9_]{0,63}")

    /** A parsed snapshot that has been checked and is ready to apply. Holds nothing but preference values. */
    class Snapshot internal constructor(internal val files: Map<String, List<Entry>>) {
        val fileCount: Int get() = files.size
    }

    internal class Entry(val key: String, val type: String, val value: Any)

    /** Why a decrypted snapshot cannot be used. */
    class InvalidSnapshotException : Exception("The backup does not contain a usable setup.")

    private fun includes(name: String) = name !in EXCLUDED && name !in OPT_IN && VALID_NAME.matches(name)

    private fun placesOptedIn(context: Context): Boolean =
        runCatching { context.applicationContext.getSharedPreferences(SETTINGS_FILE, Context.MODE_PRIVATE).getBoolean(BACKUP_FLAG, false) }.getOrDefault(false)

    private fun includesForCapture(context: Context, name: String) = includes(name) || (name in OPT_IN && placesOptedIn(context) && VALID_NAME.matches(name))

    private fun existingNames(context: Context): List<String> =
        File(context.applicationInfo.dataDir, "shared_prefs").listFiles()
            ?.filter { it.isFile && it.name.endsWith(".xml") }
            ?.map { it.name.removeSuffix(".xml") }
            ?.filter { includesForCapture(context, it) }
            ?.sorted()
            .orEmpty()

    /**
     * Whether this install already holds someone's setup (any included preference file with a value in it). Reads the
     * files cheaply without loading them, so it can run before anything else has touched them.
     */
    fun hasSetupData(context: Context): Boolean =
        File(context.applicationInfo.dataDir, "shared_prefs").listFiles().orEmpty().any { f ->
            f.isFile && f.name.endsWith(".xml") && includes(f.name.removeSuffix(".xml")) &&
                runCatching {
                    f.inputStream().use { input ->
                        val buf = ByteArray(PEEK_BYTES)
                        val n = input.read(buf).coerceAtLeast(0)
                        String(buf, 0, n, Charsets.UTF_8).contains("name=\"")
                    }
                }.getOrDefault(false)
        }

    private const val PEEK_BYTES = 512

    fun capture(context: Context): ByteArray {
        check(!com.zyke.message.data.demo.DemoMode.active) { "Demo mode is never backed up" }
        val app = context.applicationContext
        val prefsJson = JSONObject()
        for (name in existingNames(app)) {
            val file = JSONObject()
            for ((key, value) in app.getSharedPreferences(name, Context.MODE_PRIVATE).all) {
                val entry = when (value) {
                    is String -> JSONObject().put("t", "s").put("v", value)
                    is Boolean -> JSONObject().put("t", "b").put("v", value)
                    is Int -> JSONObject().put("t", "i").put("v", value.toString())
                    is Long -> JSONObject().put("t", "l").put("v", value.toString())
                    is Float -> JSONObject().put("t", "f").put("v", value.toString())
                    is Set<*> -> JSONObject().put("t", "ss").put("v", JSONArray().apply { value.forEach { if (it is String) put(it) } })
                    else -> null
                }
                if (entry != null) file.put(key, entry)
            }
            prefsJson.put(name, file)
        }
        return JSONObject().put("snapshot", SNAPSHOT_VERSION).put("prefs", prefsJson).toString().toByteArray(Charsets.UTF_8)
    }

    /** Parses and checks everything without touching the phone's data. */
    @Throws(InvalidSnapshotException::class)
    fun parse(bytes: ByteArray): Snapshot {
        try {
            val root = JSONObject(String(bytes, Charsets.UTF_8))
            if (root.optInt("snapshot", -1) != SNAPSHOT_VERSION) throw InvalidSnapshotException()
            val prefs = root.getJSONObject("prefs")
            val files = LinkedHashMap<String, List<Entry>>()
            for (name in prefs.keys()) {
                if (!includes(name) && name !in OPT_IN) continue
                val file = prefs.getJSONObject(name)
                val entries = ArrayList<Entry>()
                for (key in file.keys()) {
                    val e = file.getJSONObject(key)
                    val value: Any = when (e.getString("t")) {
                        "s" -> e.getString("v")
                        "b" -> e.getBoolean("v")
                        "i" -> e.getString("v").toInt()
                        "l" -> e.getString("v").toLong()
                        "f" -> e.getString("v").toFloat()
                        "ss" -> e.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                        else -> throw InvalidSnapshotException()
                    }
                    entries.add(Entry(key, e.getString("t"), value))
                }
                files[name] = entries
            }
            return Snapshot(files)
        } catch (e: JSONException) {
            throw InvalidSnapshotException()
        } catch (e: NumberFormatException) {
            throw InvalidSnapshotException()
        }
    }

    /**
     * Replaces the setup with the snapshot: every included file is cleared and then filled from it (files the backup
     * does not have end up empty). The caller must close the app straight afterwards so nothing in memory writes the
     * old values back.
     */
    @Suppress("UNCHECKED_CAST")
    fun apply(context: Context, snapshot: Snapshot) {
        check(!com.zyke.message.data.demo.DemoMode.active) { "Demo mode never restores a setup" }
        val app = context.applicationContext
        for (name in (existingNames(app) + snapshot.files.keys).distinct()) {
            val editor = app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            for (e in snapshot.files[name].orEmpty()) {
                when (e.type) {
                    "s" -> editor.putString(e.key, e.value as String)
                    "b" -> editor.putBoolean(e.key, e.value as Boolean)
                    "i" -> editor.putInt(e.key, e.value as Int)
                    "l" -> editor.putLong(e.key, e.value as Long)
                    "f" -> editor.putFloat(e.key, e.value as Float)
                    "ss" -> editor.putStringSet(e.key, e.value as Set<String>)
                }
            }
            editor.commit()
        }
    }
}
