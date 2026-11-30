package com.zyke.message.domain.dialer

/** One country the dialer can put in front of a national number: its ISO 3166 code, its English name and its calling code (digits only, no plus). */
data class CallingCountry(val iso: String, val name: String, val code: String) {
    /** How the country shows on its chip: `+91`. */
    val plusCode: String get() = "+$code"
}

/**
 * The calling codes the dialer offers, as plain data. Not every country is listed: this is the short list a person is likely to
 * reach for, and a number typed with its own plus and country code never needs the list at all.
 */
object CallingCodes {
    /** Used when neither the SIM nor the phone's language says where the person is. */
    const val FALLBACK_ISO = "IN"

    val all: List<CallingCountry> = listOf(
        "AF" to "Afghanistan" to "93", "AL" to "Albania" to "355", "DZ" to "Algeria" to "213", "AD" to "Andorra" to "376",
        "AO" to "Angola" to "244", "AR" to "Argentina" to "54", "AM" to "Armenia" to "374", "AU" to "Australia" to "61",
        "AT" to "Austria" to "43", "AZ" to "Azerbaijan" to "994", "BH" to "Bahrain" to "973", "BD" to "Bangladesh" to "880",
        "BY" to "Belarus" to "375", "BE" to "Belgium" to "32", "BJ" to "Benin" to "229", "BT" to "Bhutan" to "975",
        "BO" to "Bolivia" to "591", "BA" to "Bosnia and Herzegovina" to "387", "BW" to "Botswana" to "267", "BR" to "Brazil" to "55",
        "BN" to "Brunei" to "673", "BG" to "Bulgaria" to "359", "KH" to "Cambodia" to "855", "CM" to "Cameroon" to "237",
        "CA" to "Canada" to "1", "CL" to "Chile" to "56", "CN" to "China" to "86", "CO" to "Colombia" to "57",
        "CR" to "Costa Rica" to "506", "HR" to "Croatia" to "385", "CU" to "Cuba" to "53", "CY" to "Cyprus" to "357",
        "CZ" to "Czechia" to "420", "DK" to "Denmark" to "45", "EC" to "Ecuador" to "593", "EG" to "Egypt" to "20",
        "SV" to "El Salvador" to "503", "EE" to "Estonia" to "372", "ET" to "Ethiopia" to "251", "FI" to "Finland" to "358",
        "FR" to "France" to "33", "GE" to "Georgia" to "995", "DE" to "Germany" to "49", "GH" to "Ghana" to "233",
        "GR" to "Greece" to "30", "GT" to "Guatemala" to "502", "HN" to "Honduras" to "504", "HK" to "Hong Kong" to "852",
        "HU" to "Hungary" to "36", "IS" to "Iceland" to "354", "IN" to "India" to "91", "ID" to "Indonesia" to "62",
        "IR" to "Iran" to "98", "IQ" to "Iraq" to "964", "IE" to "Ireland" to "353", "IL" to "Israel" to "972",
        "IT" to "Italy" to "39", "JP" to "Japan" to "81", "JO" to "Jordan" to "962", "KZ" to "Kazakhstan" to "7",
        "KE" to "Kenya" to "254", "KW" to "Kuwait" to "965", "KG" to "Kyrgyzstan" to "996", "LA" to "Laos" to "856",
        "LV" to "Latvia" to "371", "LB" to "Lebanon" to "961", "LY" to "Libya" to "218", "LT" to "Lithuania" to "370",
        "LU" to "Luxembourg" to "352", "MO" to "Macau" to "853", "MY" to "Malaysia" to "60", "MV" to "Maldives" to "960",
        "ML" to "Mali" to "223", "MT" to "Malta" to "356", "MU" to "Mauritius" to "230", "MX" to "Mexico" to "52",
        "MD" to "Moldova" to "373", "MC" to "Monaco" to "377", "MN" to "Mongolia" to "976", "ME" to "Montenegro" to "382",
        "MA" to "Morocco" to "212", "MZ" to "Mozambique" to "258", "MM" to "Myanmar" to "95", "NA" to "Namibia" to "264",
        "NP" to "Nepal" to "977", "NL" to "Netherlands" to "31", "NZ" to "New Zealand" to "64", "NI" to "Nicaragua" to "505",
        "NG" to "Nigeria" to "234", "NO" to "Norway" to "47", "OM" to "Oman" to "968", "PK" to "Pakistan" to "92",
        "PS" to "Palestine" to "970", "PA" to "Panama" to "507", "PY" to "Paraguay" to "595", "PE" to "Peru" to "51",
        "PH" to "Philippines" to "63", "PL" to "Poland" to "48", "PT" to "Portugal" to "351", "QA" to "Qatar" to "974",
        "RO" to "Romania" to "40", "RU" to "Russia" to "7", "RW" to "Rwanda" to "250", "SA" to "Saudi Arabia" to "966",
        "SN" to "Senegal" to "221", "RS" to "Serbia" to "381", "SG" to "Singapore" to "65", "SK" to "Slovakia" to "421",
        "SI" to "Slovenia" to "386", "ZA" to "South Africa" to "27", "KR" to "South Korea" to "82", "ES" to "Spain" to "34",
        "LK" to "Sri Lanka" to "94", "SD" to "Sudan" to "249", "SE" to "Sweden" to "46", "CH" to "Switzerland" to "41",
        "SY" to "Syria" to "963", "TW" to "Taiwan" to "886", "TJ" to "Tajikistan" to "992", "TZ" to "Tanzania" to "255",
        "TH" to "Thailand" to "66", "TN" to "Tunisia" to "216", "TR" to "Turkey" to "90", "TM" to "Turkmenistan" to "993",
        "UG" to "Uganda" to "256", "UA" to "Ukraine" to "380", "AE" to "United Arab Emirates" to "971", "GB" to "United Kingdom" to "44",
        "US" to "United States" to "1", "UY" to "Uruguay" to "598", "UZ" to "Uzbekistan" to "998", "VE" to "Venezuela" to "58",
        "VN" to "Vietnam" to "84", "YE" to "Yemen" to "967", "ZM" to "Zambia" to "260", "ZW" to "Zimbabwe" to "263"
    ).map { (pair, code) -> CallingCountry(pair.first, pair.second, code) }

    /** The country with this ISO code (any letter case), or null. */
    fun byIso(iso: String?): CallingCountry? {
        val wanted = iso?.trim()?.uppercase().orEmpty()
        if (wanted.length != ISO_LENGTH) return null
        return all.firstOrNull { it.iso == wanted }
    }

    /**
     * Where to start: the SIM's country if the table has it, else the phone's language region, else [FALLBACK_ISO].
     * Either argument may be null or blank (no SIM, a phone with no region in its language).
     */
    fun defaultFor(simIso: String?, localeIso: String?): CallingCountry =
        byIso(simIso) ?: byIso(localeIso) ?: checkNotNull(byIso(FALLBACK_ISO))

    /**
     * The countries that match what was typed in the picker's search box: by name (any word may start with it), by ISO code,
     * or by calling code (with or without a plus). A blank query lists every country, in the table's order.
     */
    fun search(query: String): List<CallingCountry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all
        val digits = q.removePrefix("+")
        val byCode = digits.isNotEmpty() && digits.all { it.isDigit() }
        return all.filter { country ->
            val name = country.name.lowercase()
            when {
                byCode -> country.code.startsWith(digits)
                else -> country.iso.lowercase() == q || name.startsWith(q) || name.split(' ').any { it.startsWith(q) }
            }
        }
    }

    /**
     * The longest calling code that starts [digits] (a full international number with no plus), or null. Calling codes are
     * prefix-free (no code is the start of another), so the first match is the only one; the table's shared codes (1 and 7)
     * give the first country listed with that code.
     */
    fun matchPrefix(digits: String): CallingCountry? {
        for (length in MAX_CODE_LENGTH downTo 1) {
            if (digits.length < length) continue
            val head = digits.substring(0, length)
            all.firstOrNull { it.code == head }?.let { return it }
        }
        return null
    }

    private const val ISO_LENGTH = 2
    private const val MAX_CODE_LENGTH = 3
}
