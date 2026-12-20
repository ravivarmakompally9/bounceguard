package com.againstdefault.bounceguard.engine

/**
 * Fallback when the Money Brain model can't load (build spec 7.6: the app still works without the model).
 * Simple keyword rules for the most common questions; anything else asks the user to pick.
 */
object RuleRouter {
    private val WORDS = mapOf(
        "లక్ష" to 100000L, "लाख" to 100000L, "lakh" to 100000L, "laksha" to 100000L,
        "వేలు" to 1000L, "వెయ్యి" to 1000L, "हज़ार" to 1000L, "हजार" to 1000L, "hazaar" to 1000L, "velu" to 1000L, "thousand" to 1000L,
        "వందలు" to 100L, "వంద" to 100L, "सौ" to 100L, "sau" to 100L, "hundred" to 100L,
    )
    private val TE_DIGITS = mapOf("ఒక" to 1, "రెండు" to 2, "మూడు" to 3, "నాలుగు" to 4, "ఐదు" to 5, "పది" to 10, "పదిహేను" to 15, "ఇరవై" to 20, "యాభై" to 50)
    private val HI_DIGITS = mapOf("एक" to 1, "दो" to 2, "तीन" to 3, "चार" to 4, "पाँच" to 5, "दस" to 10, "पंद्रह" to 15, "बीस" to 20, "पचास" to 50)

    /** Finds an amount in rupees: "15k", "₹15,000", "15 thousand", "1.5 lakh", "పదిహేను వేలు", "पंद्रह हज़ार". */
    fun amount(text: String): Long? {
        val t = text.lowercase()
        Regex("""(\d+(?:\.\d+)?)\s*(k|l|lakh|lakhs|thousand|hazaar|velu)\b""").find(t)?.let { m ->
            val n = m.groupValues[1].toDouble()
            val mul = when (m.groupValues[2]) { "k", "thousand", "hazaar", "velu" -> 1000.0; else -> 100000.0 }
            return Math.round(n * mul)
        }
        Regex("""(?:₹|rs\.?|inr)?\s*(\d{1,3}(?:,\d{2,3})+|\d+)""").find(t)?.let { return it.groupValues[1].replace(",", "").toLong() }
        for ((w, unit) in WORDS) if (w in text) {
            val before = text.substringBefore(w).trim().split(Regex("""\s+""")).lastOrNull().orEmpty()
            val n = TE_DIGITS[before] ?: HI_DIGITS[before] ?: 1
            return n * unit
        }
        return null
    }

    fun route(query: String): BrainCall {
        val q = query.lowercase()
        val amt = amount(query)
        fun has(vararg w: String) = w.any { it in q }
        val whenWord = when {
            has("salary", "జీతం", "శాలరీ", "सैलरी", "तनख्वाह") -> "after_salary"
            has("tomorrow", "repu", "రేపు") -> "tomorrow"
            else -> null
        }
        return when {
            amt != null && has("cash", "క్యాష్", "कैश", "auto", "ఆటో", "ऑटो") ->
                BrainCall("log_cash", mapOf("amount" to amt, "category" to if (has("auto", "ఆటో", "ऑटो", "bus", "cab")) "transport" else "other"))
            amt != null -> BrainCall("check_spend", buildMap { put("amount", amt); whenWord?.let { put("when", it) } })
            has("goa", "గోవా", "गोवा", "goal", "గోల్", "गोल") -> BrainCall("goal_status", if (has("goa", "గోవా", "गोवा")) mapOf("goal" to "goa") else emptyMap())
            has("emi", "rent", "card", "బిల్", "बिल", "అద్దె", "किराया") -> BrainCall("check_bill", mapOf("bill" to when {
                has("bike", "బైక్", "बाइक") -> "bike emi"; has("phone", "ఫోన్", "फ़ोन") -> "phone emi"; has("rent", "అద్దె", "किराया", "రెంట్") -> "rent"
                has("card", "కార్డ్", "कार्ड") -> "card"; else -> "all_emis" }))
            has("netflix", "నెట్‌ఫ్లిక్స్", "नेटफ़्लिक्स") -> BrainCall("explain", mapOf("item" to "netflix"))
            has("spend", "kharch", "ఖర్చు", "खर्च", "budget", "free") -> BrainCall("free_to_spend", emptyMap())
            else -> BrainCall("clarify", mapOf("options" to listOf("free_to_spend", "check_bill", "goal_status")))
        }
    }
}
