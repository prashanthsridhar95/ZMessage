package com.zyke.message.domain.phone

/**
 * Voicemail is the carrier's: an app cannot answer a call, play a greeting to the caller or record them (Android keeps call audio to the
 * system). What Zyke Phone can do is ask the carrier, with the standard GSM forwarding codes, to send the calls you do not take to its
 * voicemail number; the carrier then plays its "leave a message after the beep" greeting and keeps the recording. The phone shows the
 * carrier's answer to the code on screen.
 */
object VoicemailForwarding {
    /** "All conditional forwarding off": unanswered, busy and unreachable calls ring out as before. */
    const val TURN_OFF = "##004#"
    private const val MIN_DIGITS = 3
    private const val MAX_CHARS = 20

    /** The voicemail number as it can go into a code: digits, with a leading + kept; null when it is not a number. */
    fun clean(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        val kept = text.filter { it.isDigit() || it == '+' }
        if (kept.count { it.isDigit() } < MIN_DIGITS || kept.length > MAX_CHARS) return null
        if (kept.lastIndexOf('+') > 0) return null
        return kept
    }

    /** "All conditional forwarding to [number]": unanswered, busy and unreachable calls go to voicemail. Null without a usable number. */
    fun turnOn(number: String?): String? = clean(number)?.let { "**004*$it#" }
}

/** Where the voicemail number comes from: one typed in Zyke Phone's settings, else the one the SIM gives. */
interface VoicemailNumbers {
    fun typed(): String?
    fun save(number: String?)
    fun fromSim(): String?
    fun current(): String? = typed() ?: fromSim()
}

object NoVoicemailNumbers : VoicemailNumbers {
    override fun typed(): String? = null
    override fun save(number: String?) = Unit
    override fun fromSim(): String? = null
}

/** The process's voicemail numbers, installed by the Application; [NoVoicemailNumbers] until then. */
object AppVoicemailNumbers : VoicemailNumbers {
    @Volatile private var installed: VoicemailNumbers = NoVoicemailNumbers

    fun install(numbers: VoicemailNumbers) { installed = numbers }

    override fun typed(): String? = installed.typed()
    override fun save(number: String?) = installed.save(number)
    override fun fromSim(): String? = installed.fromSim()
}

/** The words of the voicemail notification, from the count the phone gives (0 or less: none waiting, or a count it does not know). */
object VoicemailText {
    const val TEXT = "Your carrier has a message for you"

    fun title(count: Int): String = if (count > 1) "$count new voicemails" else "New voicemail"
}
