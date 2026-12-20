package com.againstdefault.bounceguard.sms

/**
 * Keeps only bank / financial senders. TRAI headers look like "AD-ICICIT-S":
 * operator+circle prefix, a 6-letter header, and a suffix (-S service, -T transactional,
 * -G government, -P promotional). We keep S/T/G and drop P. Older SMS without a suffix are
 * kept only if the header is a known financial one.
 */
object SenderFilter {
    private val KNOWN_HEADERS = setOf(
        "ICICIT", "ICICIB", "ICICIC", "ICICIO", "SBIUPI", "SBIINB", "SBIATM", "SBICRD", "HDFCBK", "AXISBK",
        "KOTAKB", "BAJAJF", "HDBFIN", "FSTCRD", "PNBSMS", "CANBNK", "BOIIND", "UNIONB", "IDFCFB", "YESBNK",
    )
    private val PATTERN = Regex("^[A-Z]{2}-([A-Z0-9]{6})(?:-([STGP]))?$")

    enum class Verdict { KEEP, PROMOTIONAL, UNKNOWN_SENDER }

    fun check(sender: String): Verdict {
        val m = PATTERN.matchEntire(sender.trim().uppercase()) ?: return Verdict.UNKNOWN_SENDER
        val header = m.groupValues[1]
        return when (m.groupValues[2]) {
            "P" -> Verdict.PROMOTIONAL
            "S", "T", "G" -> Verdict.KEEP
            else -> if (header in KNOWN_HEADERS) Verdict.KEEP else Verdict.UNKNOWN_SENDER
        }
    }

    /** OTP messages carry amounts but are not transactions. */
    fun isOtp(body: String): Boolean {
        val b = body.lowercase()
        return ("otp" in b || "one time password" in b) && ("do not share" in b || "don't share" in b || "is the" in b || "is your" in b)
    }
}
