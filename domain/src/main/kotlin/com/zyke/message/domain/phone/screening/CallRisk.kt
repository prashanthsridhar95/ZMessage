package com.zyke.message.domain.phone.screening

import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.NumberVerification

/** How worried to be about a call, quiet to loud. */
enum class RiskLevel { NONE, CAUTION, SPAM, SCAM }

/** A call's risk and the plain reason for it ("The network marked this caller as spam", "Asks for an OTP"). */
data class CallRisk(val level: RiskLevel = RiskLevel.NONE, val reason: String? = null) {
    val title: String?
        get() = when (level) {
            RiskLevel.NONE -> null
            RiskLevel.CAUTION -> "Be careful"
            RiskLevel.SPAM -> "Likely spam"
            RiskLevel.SCAM -> "Likely scam"
        }

    companion object {
        val NONE = CallRisk()
    }
}

/**
 * Spam and scam signs for a call (docs/SUITE.md, "Spam and scam signs"), from two places, both on the phone:
 *  - the network: the name it sends (CNAP) when the operator labels the caller ("Suspected Spam", "Scam Likely", "Telemarketer"), and the
 *    number's caller-ID verification when it failed (Android 11 and later, on networks that verify);
 *  - the words: while a call is transcribed, what the caller says, scored against the patterns of the common phone scams (an OTP, a PIN or
 *    a remote-access app asked for, a "digital arrest" or a police or customs threat, a prize to claim) and of sales pitches.
 * The louder of the two wins; as the caller says more, the words can only add signs. A saved contact is never flagged by the network's
 * label (their own name is shown), only by what is said: a known number can be faked.
 */
object CallRiskRules {
    private val NETWORK_SCAM = Regex("""(?i)\b(scam\w*|fraud\w*|phish\w*)\b""")
    private val NETWORK_SPAM = Regex("""(?i)\b(spam\w*|suspected|suspicious|telemarket\w*|robocall\w*|nuisance|potential\s+risk)\b""")

    /** A sign in the caller's words: what it matches, how strong it is, and how it is said to the person. */
    private class Cue(pattern: String, val weight: Int, val reason: String) {
        val regex = Regex("(?i)$pattern")
    }

    private const val STRONG = 3
    private const val MEDIUM = 2
    private const val PITCH = 1

    private val SCAM_CUES = listOf(
        Cue(
            """\b(share|tell|read|give|send|forward)\b.{0,30}""" +
                """\b(otp|one[- ]time (pass(word|code)?|code)|verification code|code you (got|received))""",
            STRONG, "Asks for a one-time code"
        ),
        Cue(
            """\b(upi pin|atm pin|pin number|cvv|card number|net ?banking password|your password)\b""",
            STRONG, "Asks for a PIN or card details"
        ),
        Cue(
            """\b(any ?desk|team ?viewer|quick ?support|rust ?desk|remote access|screen ?shar\w*)\b""",
            STRONG, "Asks you to install a remote-access app"
        ),
        Cue("""\bdigital(ly)? arrest\w*\b""", STRONG, "Threatens a \"digital arrest\""),
        Cue("""\b(gift ?cards?|bitcoin|crypto\w*|usdt)\b""", STRONG, "Wants payment in gift cards or crypto"),
        Cue("""\b(otp|kyc|aadhaa?r|pan card)\b""", MEDIUM, "Talks about your OTP or KYC"),
        Cue(
            """\b(cbi|police|cyber ?(cell|crime)|customs|narcotics|income ?tax|enforcement directorate|trai|court)\b""",
            MEDIUM, "Claims to be police or a government office"
        ),
        Cue("""\b(arrest\w*|warrant|legal action|case (has been |is )?(filed|registered)|fir)\b""", MEDIUM, "Threatens legal action"),
        Cue(
            """\b(account|sim|card|number|connection|electricity)\b.{0,25}""" +
                """\b(block\w*|suspend\w*|deactivat\w*|disconnect\w*|frozen|freez\w*)""",
            MEDIUM, "Says your account or service will be blocked"
        ),
        Cue(
            """\b(parcel|package|courier)\b.{0,40}\b(seized|illegal|drugs|held|stopped)\b""",
            MEDIUM, "Says a parcel in your name was seized"
        ),
        Cue("""\b(lottery|lucky draw|jackpot|you (have )?won|winner|claim (your|the) (prize|reward))\b""", MEDIUM, "Says you won a prize"),
        Cue("""\b(transfer|send|pay|deposit)\b.{0,20}\b(money|amount|fee|rupees|dollars|charges)\b""", MEDIUM, "Asks you to send money"),
        Cue("""\b(refund|cashback)\b.{0,30}\b(process|credit|receive)\w*""", MEDIUM, "Offers a refund to process")
    )

    private val PITCH_CUES = listOf(
        Cue(
            """\b(pre[- ]?approved|personal loan|instant loan|loan offer|credit card (offer|upgrade)|limit (increase|enhance\w*))\b""",
            PITCH, "A loan or credit card offer"
        ),
        Cue(
            """\b(insurance (plan|policy|offer)|investment (plan|opportunity)|trading (tips|calls)|stock tips|guaranteed returns?)\b""",
            PITCH, "An insurance or investment pitch"
        ),
        Cue("""\b(special|limited[- ]time|exclusive) offer\b""", PITCH, "A sales offer"),
        Cue("""\b(press (1|one)|this is an? (automated|recorded) (call|message))\b""", PITCH, "A recorded or automated call")
    )

    private val WARNING = Regex(
        """(?i)\b(never|do not|don't|dont|not to|should not|shouldn't)\s+""" +
            """(share|tell|read|give|send|forward|install|pay)\b[^.?!]*"""
    )

    private const val SCAM_AT = 3
    private const val CAUTION_AT = 2
    private const val SPAM_AT = 2

    /** What the network says about [call]: its label in the CNAP name, or a failed verification. Nothing for a saved contact. */
    fun ofNetwork(call: CallInfo, saved: Boolean): CallRisk {
        if (saved) return CallRisk.NONE
        val name = call.networkName.orEmpty()
        return when {
            NETWORK_SCAM.containsMatchIn(name) -> CallRisk(RiskLevel.SCAM, "Your network marked this caller as a scam")
            NETWORK_SPAM.containsMatchIn(name) -> CallRisk(RiskLevel.SPAM, "Your network marked this caller as spam")
            call.numberVerification == NumberVerification.FAILED -> CallRisk(RiskLevel.CAUTION, "Your network could not verify this number")
            else -> CallRisk.NONE
        }
    }

    /** What the caller's [words] sound like: a scam when the signs add up, a sales pitch, or nothing. */
    fun ofWords(words: List<String>): CallRisk {
        // A warning is not a request: "never share your OTP with anyone" is what a real bank says.
        val text = words.joinToString(" ").replace(WARNING, " ")
        if (text.isBlank()) return CallRisk.NONE
        val scam = SCAM_CUES.filter { it.regex.containsMatchIn(text) }
        val scamScore = scam.sumOf { it.weight }
        val pitch = PITCH_CUES.filter { it.regex.containsMatchIn(text) }
        val strongest = scam.maxByOrNull { it.weight }?.reason
        return when {
            scamScore >= SCAM_AT -> CallRisk(RiskLevel.SCAM, strongest)
            scamScore >= CAUTION_AT -> CallRisk(RiskLevel.CAUTION, strongest)
            pitch.sumOf { it.weight } + scamScore >= SPAM_AT -> CallRisk(RiskLevel.SPAM, pitch.firstOrNull()?.reason ?: strongest)
            else -> CallRisk.NONE
        }
    }

    /** The louder of the network's and the words' risk for [call] (the network's when both are as loud: it is said first). */
    fun of(call: CallInfo, saved: Boolean, words: List<String>): CallRisk {
        val network = ofNetwork(call, saved)
        val heard = ofWords(words)
        return if (heard.level > network.level) heard else network
    }
}
