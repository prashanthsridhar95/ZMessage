package com.zyke.message.domain.calendar

/** An online meeting link found in an event: which service it is and the address to open. */
data class ConferenceLink(val provider: String, val url: String)

/** Finds the Meet, Zoom, Teams or Webex link in an event's place or notes, so the page can offer one "Join" button. Pure. */
object Conferencing {
    private val services = listOf(
        "Google Meet" to Regex("""https?://meet\.google\.com/[a-z0-9\-_/?=&%.]+""", RegexOption.IGNORE_CASE),
        "Zoom" to Regex("""https?://[a-z0-9.\-]*zoom\.us/(?:j|my|wc/join)/[^\s<>"')]+""", RegexOption.IGNORE_CASE),
        "Microsoft Teams" to Regex("""https?://teams\.(?:microsoft|live)\.com/[^\s<>"')]+""", RegexOption.IGNORE_CASE),
        "Webex" to Regex("""https?://[a-z0-9.\-]*webex\.com/[^\s<>"')]+""", RegexOption.IGNORE_CASE),
        "Jitsi" to Regex("""https?://meet\.jit\.si/[^\s<>"')]+""", RegexOption.IGNORE_CASE)
    )
    private const val TRAILING = ".,;:!?"

    /** The first meeting link in [texts] (place first, then notes), or null. Trailing punctuation is not part of the address. */
    fun find(vararg texts: String?): ConferenceLink? {
        for (text in texts.filterNotNull()) {
            val hits = services.mapNotNull { (name, regex) ->
                regex.find(text)?.let { it.range.first to ConferenceLink(name, it.value.trimEnd { ch -> ch in TRAILING }) }
            }
            hits.minByOrNull { it.first }?.let { return it.second }
        }
        return null
    }
}
