package com.againstdefault.bounceguard.engine

/**
 * The Money Brain proposes an action; this guard checks it against the words actually said (20 Dec, after measuring
 * round 3 on spoken questions). It only overrides the model when the question carries an unambiguous cue the model
 * missed (a bounce word, a health word, a past-tense spend with an amount, …), and otherwise leaves the call alone.
 * Every rule was designed on spoken validation/training transcripts, never on the test sets, and is measured by
 * CallGuardReplayTest: the clean test set must not lose a single question.
 */
object CallGuard {
    private fun has(q: String, vararg w: String) = w.any { it in q }

    private val HEALTH = arrayOf("health", "హెల్త్", "ఆరోగ్య", "हेल्थ", "सेहत", "स्वास्थ्य", "score", "స్కోర్", "स्कोर", "meter", "మీటర్", "मीटर")
    private val BOUNCE = arrayOf("bounce", "బౌన్స్", "बाउंस", "బౌన్", "बाउन")
    private val BOUNCED_PAST = arrayOf("bounced", "did ", "got returned", "అయింది", "అయిందా", "ఐంది", "హుआ", "हुआ", "हुई", "हो गया", "हो गई", "ayyinda", "ayindi", "hua", "hui")
    private val MOTIVATE = arrayOf("motivat", "మోటివేట్", "మోటివేషన్", "मोटिवेट", "हिम्मत", "encourage", "cheer me", "push me", "ధైర్యం")
    private val QUESTION = arrayOf("?", "can i", "should i", "afford", "can we", "kya ", "क्या", "सकता", "सकती", "సకతా", "కొనొచ్చా", "కొనచ్చా", "పెట్టొచ్చా",
        "చేయొచ్చా", "ఓకేనా", "ok na", "konocha", "konacha", "lena chahiye", "ले लूं", "ले लू", "लूँ", "lu kya", "thik rahega", "ठीक रहेगा", "చేయవచ్చా")
    private val PAST_SPEND = arrayOf("spent", "paid", "gave", "kharch kiye", "kharch kiya", "kharcha kiya", "खर्च किए", "खर्च किया", "खर्च हुए", "दिए", "दिये",
        "ఖర్చు పెట్టాను", "ఖర్చు అయింది", "ఖర్చైంది", "కట్టాను", "ఇచ్చాను", "ఇచ్చను", "ఇచ్చా", "pettanu", "pettesa", "kattanu", "ichanu", "chesanu")
    private val BOUNCE_FUTURE = arrayOf("will ", "అవుతుంద", "అవుద్దా", "అవ్వదు", "होगा", "होगी", "हो जाएगा", "avtunda", "avuthunda", "hoga")
    private val BOUNCE_COST = arrayOf("penalty", "పెనాల్టీ", "जुर्माना", "पेनल्टी", "fee", "ఫీజు", "फ़ीस", "फीस", "charge", "చార్జ్", "चार्ज")
    private val SUBS = arrayOf("subscription", "సబ్‌స్క్రిప్షన్", "సబ్స్క్రిప్షన్", "सब्सक्रिप्शन", "subscriptions")
    private val SHOW = arrayOf("show", "list", "dikha", "दिखा", "दिखो", "చూపించు", "చూపు", "చూపి")
    private val FOR_MY_AGE = arrayOf("for my age", "उम्र के हिसाब", "वय के हिसाब", "के हिसाब से", "నా వయసుకి", "వయస్సుకి", "వయస్సుకు", "వయసుకి", "నా వయసుకు", "వయసు ప్రకారం", "umar ke hisaab", "age ke hisaab")
    private val BURDEN = arrayOf("బరం", "భారం", "बोझ", "बोज", "burden", "load")
    private val CASHY = arrayOf("cash", "క్యాష్", "కాష్", "कैश", "नकद", "auto", "ఆటో", "ऑटो", "chai", "చాయ్", "टी ", "tea", "atm")
    private val BUY = arrayOf("buy", "కొన", "కొనా", "खरीद", "ख़रीद", "लेना", "ले लू", "konal", "kharid")
    private val GOALISH = arrayOf("goal", "గోల్", "गोल", "save for", "సేవ్", "सेव", "బచత్", "बचत", "lakshyam", "లక్ష్య")
    private val BILLISH = arrayOf("emi", "ఈఎంఐ", "ఈ ఎమ్ ఐ", "ఎనై", "ఈనై", "ఈయన", "ఏనయ్", "ఎనలు", "ईएमआई", "rent", "రెంట", "అద్దె", "किराया", "रेंट",
        "sip", "సిప్", "सिप", "బిల్", "बिल", "bill", "card", "కార్డ్", "कार्ड", "బౌన్స్", "बाउंस")
    private val ENOUGH = arrayOf("సరిపడా", "సరిపద", "సరిపోతుంద", "సరిపోతాయా", "ఉందా", "ఉంద", "उतना", "काफी", "काफ़ी", "enough", "covered", "safe", "सेफ")
    private val POT = arrayOf("pot", "పాట్", "కుండ", "पॉट", "बचत में", "savings pot", "goals pot", "ఖర్చుల పాట్")

    /** Corrects [call] when the question clearly says otherwise. [hasAmount]: an amount is written or spoken in the question. */
    fun check(call: BrainCall, query: String, hasAmount: Boolean): BrainCall {
        val q = query.lowercase()
        val n = call.name
        // a payment that already bounced (past) — not "will it bounce", which is a bill check
        if (has(q, *BOUNCE) && has(q, *BOUNCED_PAST) && n !in setOf("bounce_status", "add_reminder", "what_if"))
            return BrainCall("bounce_status", emptyMap())
        // "will my EMI bounce?" is a bill check (spec 7.3), when the model wandered off
        if (has(q, *BOUNCE) && has(q, *BOUNCE_FUTURE) && n !in setOf("check_bill", "bounce_status", "add_reminder", "what_if"))
            return BrainCall("check_bill", mapOf("bill" to "all_emis"))
        // the cost of a bounce
        if (has(q, *BOUNCE) && has(q, *BOUNCE_COST) && n !in setOf("bounce_status", "explain"))
            return BrainCall("bounce_status", emptyMap())
        // "show my subscriptions"
        if (has(q, *SUBS) && has(q, *SHOW) && n in setOf("set_profile", "clarify", "coach", "goal_status"))
            return BrainCall("list_bills", mapOf("type" to "subscription"))
        // "is my EMI load OK for my age" is a health question, not a profile update
        if (has(q, *FOR_MY_AGE) && n in setOf("set_profile", "check_bill") && !hasAmount) return BrainCall("health_status", emptyMap())
        // "is my EMI burden OK" is a health question
        if (has(q, *BURDEN) && n in setOf("set_profile", "check_bill") && !hasAmount) return BrainCall("health_status", emptyMap())
        // health / score / meter questions
        if (has(q, *HEALTH) && n in setOf("check_bill", "free_to_spend") && !hasAmount)
            return BrainCall("health_status", emptyMap())
        // "motivate me" is the coach, not an explanation
        if (has(q, *MOTIVATE) && n in setOf("explain", "goal_status", "clarify", "check_bill"))
            return BrainCall("coach", buildMap { call.string("goal")?.let { put("goal", it) }; put("kind", "goal_behind") })
        // an amount + a past-tense spend + no question = a cash log, not "can I spend" (or a stray profile / coach / plan)
        if (n in setOf("check_spend", "set_profile", "coach", "salary_plan") && hasAmount && has(q, *PAST_SPEND) && !has(q, *QUESTION) && !has(q, *POT))
            return BrainCall("log_cash", buildMap { call.args["amount"]?.let { put("amount", it) }; put("category", "other") })
        // and the other way round: a question about spending is not a log
        if (n == "log_cash" && hasAmount && has(q, *QUESTION) && !has(q, *PAST_SPEND))
            return BrainCall("check_spend", buildMap { call.args["amount"]?.let { put("amount", it) } })
        // "is there money to buy X" is a spend check, not a new goal
        if (n == "add_goal" && hasAmount && has(q, *BUY) && !has(q, *GOALISH))
            return BrainCall("check_spend", buildMap { call.args["target_amount"]?.let { put("amount", it) } })
        // "enough for my EMI / rent / SIP?" with no amount is a bill check
        if (n == "check_spend" && !hasAmount && has(q, *BILLISH) && has(q, *ENOUGH))
            return BrainCall("check_bill", mapOf("bill" to "all_emis"))
        // salary-plan pots heard as a cash log / a new goal
        if (n in setOf("log_cash", "add_goal") && has(q, *POT))
            return BrainCall("salary_plan", buildMap { put("action", "change"); call.args["amount"]?.let { put("amount", it) } })
        return call
    }
}
