package com.zyke.message.domain.diag

/**
 * The developer log as the screens and view models see it: three ways to write a line, nothing else. The file, its
 * size limit and the switch that turns it on live in the data layer; this is only the door.
 *
 * Rules for what is written are the same as for [DiagLog]: ids, counts, kinds and timings; never message text,
 * amounts, account numbers or names (see `LogScrub`).
 */
interface DevLogger {
    /** A line for the log, built only when logging is on. */
    fun d(tag: String, message: () -> String)

    /** A failure; [error] adds its class, message and the start of its stack. */
    fun e(tag: String, message: String, error: Throwable? = null)

    /** Written even when logging is off (first launch and the guided tour only). Step names and exception classes. */
    fun always(tag: String, message: String, error: Throwable? = null)
}

/** Writes nothing. The default until the app installs the real one, and what tests and previews see. */
object NoDevLogger : DevLogger {
    override fun d(tag: String, message: () -> String) = Unit
    override fun e(tag: String, message: String, error: Throwable?) = Unit
    override fun always(tag: String, message: String, error: Throwable?) = Unit
}

/**
 * The one logger of the process: [install]ed by the `Application` before anything else runs, [NoDevLogger] until then.
 * It is a holder like [DiagLog.sink], so view models, composables and helpers log without reaching into the data layer.
 */
object AppLog : DevLogger {
    @Volatile
    private var target: DevLogger = NoDevLogger

    fun install(logger: DevLogger) {
        target = logger
    }

    override fun d(tag: String, message: () -> String) = target.d(tag, message)
    override fun e(tag: String, message: String, error: Throwable?) = target.e(tag, message, error)
    override fun always(tag: String, message: String, error: Throwable?) = target.always(tag, message, error)
}
