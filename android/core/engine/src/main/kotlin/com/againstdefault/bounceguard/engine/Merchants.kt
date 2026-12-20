package com.againstdefault.bounceguard.engine

/** Merchant cleaning and lookup (spec 6.2 step 9 and 11.3.1 step 1). The lookup table comes first; the model only helps later. */
object Merchants {
    enum class Category { FOOD, GROCERY, TRAVEL, FUEL, SHOPPING, VEHICLE, CASH, OTHER }

    private val PREFIXES = listOf("UPI AUTOPAY", "ACH D-", "ACH D ", "NACH-DR-", "NACH DR ", "NACH-", "ECS-", "UPI/", "MANDATE")

    /** "ACH D- BAJAJ FIN" -> "BAJAJ FIN"; "UPI AutoPay NETFLIX COM mandate" -> "NETFLIX COM". */
    fun key(raw: String): String {
        var s = raw.uppercase()
        for (p in PREFIXES) s = s.replace(p, " ")
        s = s.replace(Regex("""\d+"""), " ").replace(Regex("""[^A-Z*&\- ]"""), " ")
        return s.replace(Regex("""\s+"""), " ").trim(' ', '-', '*')
    }

    private val NAMES = mapOf(
        "BAJAJ FIN" to "Bajaj Finance", "HDB FIN SERV EMI" to "HDB Financial", "ICCL-MF SIP" to "Mutual fund SIP",
        "NETFLIX COM" to "Netflix", "SPOTIFY INDIA" to "Spotify", "YT PREMIUM" to "YouTube Premium", "FASTCREDIT" to "FastCredit",
        "CCAVENUE*PLAYMAX" to "PlayMax (via CCAvenue)", "CULTFIT" to "Cult.fit", "LAKSHMI K" to "Lakshmi K", "SMS ALERT CHGS QTR" to "SMS alert charge",
        "SWIGGY" to "Swiggy", "ZOMATO" to "Zomato", "UBER INDIA" to "Uber", "RAPIDO" to "Rapido", "BLINKIT" to "Blinkit",
        "DMART HYDERABAD" to "DMart", "HYD METRO RAIL" to "Metro", "CHAI POINT" to "Chai Point", "RAMESH KIRANA STORES" to "Kirana store",
    )
    /** Display name: exact table entry first, then strip payment-aggregator prefixes and map short codes (spec 2.1). */
    fun displayName(key: String): String {
        NAMES[key]?.let { return it }
        val cleaned = clean(key)
        NAMES[cleaned]?.let { return it }
        SHORT_CODES.firstOrNull { (re, _) -> re.containsMatchIn(cleaned) }?.let { return it.second }
        return cleaned.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    }

    // "BILLDESK*SPTFY" -> "SPTFY", "RAZORPAY*SWIGGY" -> "SWIGGY", "POS AMAZON" -> "AMAZON". Never returns empty.
    private val AGGREGATOR = Regex("""^(?:(?:BILLDESK|RAZORPAY|RZP|PAYU|CCAVENUE|PAYTM|CASHFREE|PHONEPE|PINELABS)\s*\*\s*|UPI\s*/\s*|UPI-|POS\s+|NACH\s*-\s*|ACH\s*D\s*-\s*|ECS\s*-\s*)+""")
    fun clean(key: String): String {
        val s = key.uppercase().trim()
        val stripped = AGGREGATOR.replace(s, "").replace(Regex("""\s+"""), " ").trim(' ', '-', '*', '/')
        return stripped.ifEmpty { s }
    }

    /** Common short codes on bank SMS, matched as whole words so OLA never matches MOTOROLA. */
    private fun w(vararg codes: String) = Regex("""(?<![A-Z])(?:${codes.joinToString("|")})(?![A-Z])""")
    private val SHORT_CODES = listOf(
        w("SPTFY", "SPOTIFY") to "Spotify", w("NFLX", "NETFLIX") to "Netflix", w("AMZN", "AMAZON", "AMAZON PAY") to "Amazon",
        w("SWIGGY") to "Swiggy", w("ZOMATO") to "Zomato", w("UBER") to "Uber", w("OLA", "OLACABS", "ANI TECHNOLOGIES") to "Ola",
        w("JIO", "RELIANCE JIO", "JIO PREPAID", "JIOFIBER") to "Jio", w("AIRTEL", "BHARTI AIRTEL") to "Airtel",
        w("ACT FIBERNET", "ACTFIBERNET", "ACT FIBER") to "ACT Fibernet", w("BESCOM") to "BESCOM electricity",
        w("TSSPDCL", "TGSPDCL") to "TSSPDCL electricity", w("APSPDCL") to "APSPDCL electricity", w("MSEDCL") to "MSEDCL electricity",
        w("TATA PLAY", "TATASKY") to "Tata Play", w("HOTSTAR", "JIOHOTSTAR") to "JioHotstar", w("YT PREMIUM", "YOUTUBE") to "YouTube Premium",
        w("FLIPKART") to "Flipkart", w("MYNTRA") to "Myntra", w("BLINKIT") to "Blinkit", w("ZEPTO") to "Zepto", w("IRCTC") to "IRCTC",
    )

    private val CATEGORY_WORDS = listOf(
        Category.FOOD to listOf("SWIGGY", "ZOMATO", "CHAI", "CAFE", "RESTAURANT", "DOMINOS"),
        Category.GROCERY to listOf("BLINKIT", "DMART", "KIRANA", "ZEPTO", "BIGBASKET", "MART"),
        Category.TRAVEL to listOf("UBER", "RAPIDO", "OLA", "METRO", "TSRTC", "IRCTC", "MAKEMYTRIP"),
        Category.FUEL to listOf("PETROL", "FUEL", "HPCL", "BPCL", "IOCL"),
        Category.SHOPPING to listOf("AMAZON", "MYNTRA", "FLIPKART", "LENSKART", "TANISHQ", "MALL"),
        Category.VEHICLE to listOf("MOTORS", "SERVICE CENTRE"),
        Category.CASH to listOf("ATM"),
    )
    fun category(key: String): Category =
        CATEGORY_WORDS.firstOrNull { (_, words) -> words.any { it in key } }?.first ?: Category.OTHER

    /** Spec 11.3.1 step 6: groceries, fuel, food delivery (and everyday travel/shopping/cash) are never bills. */
    fun neverBill(key: String) = category(key) != Category.OTHER

    val LENDER_WORDS = listOf("BAJAJ", "HDB", "FASTCREDIT", "LOAN", "EMI", "FINANCE", "FIN SERV", "CAPITAL", "MUTHOOT")
    val SIP_WORDS = listOf("SIP", "MF", "MUTUAL", "AMC")
    val INSURER_WORDS = listOf("INSURANCE", "PREMIUM", "LIC", "STAR HEALTH", "HDFC ERGO", "POLICY")
    val APP_WORDS = listOf("NETFLIX", "SPOTIFY", "PRIME", "HOTSTAR", "YT PREMIUM", "YOUTUBE", "APPLE", "GOOGLE", "CULTFIT", "ZEE")
    val CHARGE_WORDS = listOf("SMS ALERT", "ANNUAL FEE", "AMC CHG", "MIN BAL", "NON MAINT", "PENALTY")
    val BOUNCE_CHARGE_WORDS = listOf("RTN CHG", "RETURN CHG", "BOUNCE CHG")
}
