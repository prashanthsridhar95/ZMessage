package com.zyke.message.domain.diag

/** What came of offering the log files to the share sheet. */
enum class LogShareResult {
    SHARED, NOTHING_YET, FAILED;

    /** The line to tell the person, or null when the share sheet is already open. */
    val message: String?
        get() = when (this) {
            SHARED -> null
            NOTHING_YET -> "No logs yet"
            FAILED -> "Could not share the logs"
        }
}

/**
 * "Share logs" as a screen sees it: one call that bundles the start-up record and the developer log into a file and opens the share
 * sheet. The crash-proof helper that does it (`LogShare`, `BlackBox`) stays independent of the app on purpose, because it also runs when
 * the app cannot start; the `Application` installs an adapter over it here, and [BlackBox] itself is installed there too.
 */
interface LogSharing {
    fun share(): LogShareResult
}

object NoLogSharing : LogSharing {
    override fun share(): LogShareResult = LogShareResult.NOTHING_YET
}

/** The installed [LogSharing]; [NoLogSharing] until the `Application` installs one. */
object AppLogSharing : LogSharing {
    @Volatile private var installed: LogSharing = NoLogSharing

    fun install(sharing: LogSharing) { installed = sharing }

    override fun share(): LogShareResult = installed.share()
}
