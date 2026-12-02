package com.zyke.message.data.phone.recording

/**
 * The foreground service that keeps a recording alive, as the recorder sees it. Implemented in `notifications` (a service is an entry point);
 * the recorder only asks it to start and stop, and the service answers through [RecordingHostCallbacks].
 */
interface RecordingHost {
    /** Asks Android to start the service. False when Android refuses at once. */
    fun start(): Boolean
    fun stop()
}

/** What the host service tells the recorder: it is in the foreground and the microphone may open, or it could not be. */
interface RecordingHostCallbacks {
    fun hostReady()
    fun hostFailed()
}

/** No service, ever: tests. */
object NoRecordingHost : RecordingHost {
    override fun start(): Boolean = false
    override fun stop() = Unit
}
