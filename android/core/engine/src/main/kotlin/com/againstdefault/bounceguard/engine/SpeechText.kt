package com.againstdefault.bounceguard.engine

/**
 * Indian-system number words (Telugu, Hindi, English) and the reverse.
 * The voices say digits badly: in the 20 Dec listening test rohan read "6522 रुपये" as "चार हज़ार…" (a wrong number),
 * while written-out words came out exactly. So the app writes every number out itself.
 */
object NumberWords {
    private val TE_0_19 = listOf("సున్నా", "ఒకటి", "రెండు", "మూడు", "నాలుగు", "ఐదు", "ఆరు", "ఏడు", "ఎనిమిది", "తొమ్మిది", "పది",
        "పదకొండు", "పన్నెండు", "పదమూడు", "పద్నాలుగు", "పదిహేను", "పదహారు", "పదిహేడు", "పద్దెనిమిది", "పందొమ్మిది")
    private val TE_TENS = listOf("", "", "ఇరవై", "ముప్పై", "నలభై", "యాభై", "అరవై", "డెబ్బై", "ఎనభై", "తొంభై")
    private val HI_0_99 = ("शून्य एक दो तीन चार पाँच छह सात आठ नौ दस ग्यारह बारह तेरह चौदह पंद्रह सोलह सत्रह अठारह उन्नीस " +
        "बीस इक्कीस बाईस तेईस चौबीस पच्चीस छब्बीस सत्ताईस अट्ठाईस उनतीस तीस इकतीस बत्तीस तैंतीस चौंतीस पैंतीस छत्तीस सैंतीस अड़तीस उनतालीस " +
        "चालीस इकतालीस बयालीस तैंतालीस चवालीस पैंतालीस छियालीस सैंतालीस अड़तालीस उनचास पचास इक्यावन बावन तिरपन चौवन पचपन छप्पन सत्तावन अट्ठावन उनसठ " +
        "साठ इकसठ बासठ तिरसठ चौंसठ पैंसठ छियासठ सड़सठ अड़सठ उनहत्तर सत्तर इकहत्तर बहत्तर तिहत्तर चौहत्तर पचहत्तर छिहत्तर सतहत्तर अठहत्तर उन्यासी " +
        "अस्सी इक्यासी बयासी तिरासी चौरासी पचासी छियासी सत्तासी अट्ठासी नवासी नब्बे इक्यानवे बानवे तिरानवे चौरानवे पंचानवे छियानवे सत्तानवे अट्ठानवे निन्यानवे").split(" ")
    private val EN_0_19 = ("zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen").split(" ")
    private val EN_TENS = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

    fun say(n: Long, lang: String): String = when (lang) { "te" -> te(n); "hi" -> hi(n); else -> en(n) }

    private fun te99(n: Int): String = if (n < 20) TE_0_19[n] else TE_TENS[n / 10] + (if (n % 10 != 0) " " + TE_0_19[n % 10] else "")
    private fun te(n: Long): String {
        if (n < 0) return "మైనస్ " + te(-n)
        if (n < 100) return te99(n.toInt())
        fun part(q: Long, rest: Long, one: String, joined: String, alone: String): String =
            (if (q == 1L && one.isNotEmpty()) one else te(q) + " " + (if (rest > 0) joined else alone)) + (if (rest > 0) " " + te(rest) else "")
        return when {
            n < 1_000 -> { val h = n / 100; val r = n % 100
                (if (h == 1L) (if (r > 0) "నూట" else "వంద") else te99(h.toInt()) + if (r > 0) " వందల" else " వందలు") + (if (r > 0) " " + te99(r.toInt()) else "") }
            n < 1_00_000 -> part(n / 1_000, n % 1_000, "వెయ్యి", "వేల", "వేలు")
            n < 1_00_00_000 -> part(n / 1_00_000, n % 1_00_000, "లక్ష", "లక్షల", "లక్షలు")
            else -> part(n / 1_00_00_000, n % 1_00_00_000, "కోటి", "కోట్ల", "కోట్లు")
        }
    }

    private fun hi(n: Long): String {
        if (n < 0) return "माइनस " + hi(-n)
        if (n < 100) return HI_0_99[n.toInt()]
        fun part(q: Long, rest: Long, unit: String) = hi(q) + " " + unit + (if (rest > 0) " " + hi(rest) else "")
        return when {
            n < 1_000 -> part(n / 100, n % 100, "सौ")
            n < 1_00_000 -> part(n / 1_000, n % 1_000, "हज़ार")
            n < 1_00_00_000 -> part(n / 1_00_000, n % 1_00_000, "लाख")
            else -> part(n / 1_00_00_000, n % 1_00_00_000, "करोड़")
        }
    }

    private fun en(n: Long): String {
        if (n < 0) return "minus " + en(-n)
        if (n < 20) return EN_0_19[n.toInt()]
        if (n < 100) return EN_TENS[(n / 10).toInt()] + (if (n % 10 != 0L) " " + EN_0_19[(n % 10).toInt()] else "")
        fun part(q: Long, rest: Long, unit: String) = en(q) + " " + unit + (if (rest > 0) " " + en(rest) else "")
        return when {
            n < 1_000 -> part(n / 100, n % 100, "hundred")
            n < 1_00_000 -> part(n / 1_000, n % 1_000, "thousand")
            n < 1_00_00_000 -> part(n / 1_00_000, n % 1_00_000, "lakh")
            else -> part(n / 1_00_00_000, n % 1_00_00_000, "crore")
        }
    }

    // ---- words → number (for what the microphone heard) ----
    private val VALUES: Map<String, Long> by lazy {
        val m = HashMap<String, Long>()
        TE_0_19.forEachIndexed { i, w -> m[w] = i.toLong() }
        TE_TENS.forEachIndexed { i, w -> if (w.isNotEmpty()) m[w] = i * 10L }
        HI_0_99.forEachIndexed { i, w -> m[w] = i.toLong() }
        EN_0_19.forEachIndexed { i, w -> m[w] = i.toLong() }
        EN_TENS.forEachIndexed { i, w -> if (w.isNotEmpty()) m[w] = i * 10L }
        // common spoken / heard variants
        mapOf("ఒక" to 1L, "ఓ" to 1L, "ఐదు" to 5L, "అయిదు" to 5L, "రెండ్" to 2L, "నూరు" to 100L, "छः" to 6L, "छे" to 6L, "पांच" to 5L, "a" to 1L, "an" to 1L,
            "ek" to 1L, "do" to 2L, "teen" to 3L, "char" to 4L, "paanch" to 5L, "panch" to 5L, "chhe" to 6L, "saat" to 7L, "aath" to 8L, "nau" to 9L, "das" to 10L,
            "okati" to 1L, "rendu" to 2L, "moodu" to 3L, "mudu" to 3L, "naalugu" to 4L, "nalugu" to 4L, "aidu" to 5L, "aaru" to 6L, "edu" to 7L, "enimidi" to 8L,
            "tommidi" to 9L, "padi" to 10L, "padihenu" to 15L, "iravai" to 20L, "muppai" to 30L, "nalabhai" to 40L, "yabhai" to 50L, "pachaas" to 50L, "bees" to 20L,
            "pandrah" to 15L, "pachchis" to 25L, "tees" to 30L, "chalis" to 40L)
            .forEach { (k, v) -> m.putIfAbsent(k, v) }
        // English number words as the Telugu/Hindi listeners write them when someone speaks English (measured in model/voice/num_spellings.py)
        INDIC_EN.forEach { (k, v) -> m.putIfAbsent(k, v) }
        m
    }
    private val INDIC_EN: Map<String, Long> = buildMap {
        fun put(v: Long, vararg ws: String) = ws.forEach { put(it, v) }
        put(0, "జీరో", "जीरो", "ज़ीरो"); put(1, "వన్", "वन"); put(2, "టూ", "टू"); put(3, "త్రీ", "थ्री"); put(4, "ఫోర్", "फोर", "फ़ोर")
        put(5, "ఫైవ్", "फाइव", "फ़ाइव"); put(6, "సిక్స్", "सिक्स"); put(7, "సెవెన్", "सेवन"); put(8, "ఎయిట్", "एट"); put(9, "నైన్", "नाइन")
        put(10, "టెన్", "टेन"); put(11, "ఎలెవెన్", "ఇలెవెన్", "इलेवन"); put(12, "ట్వెల్వ్", "ట్వల్వ్", "ट्वेल्व", "ट्वेलव")
        put(13, "థర్టీన్", "थर्टीन"); put(14, "ఫోర్టీన్", "फोर्टीन", "फ़ोर्टीन", "फोर्तीन")
        put(15, "ఫిఫ్టీన్", "ఫిఫ్తీన్", "फिफ्टीन", "फिफ़्टीन", "फ़िफ्टीन", "फिफ्तीन", "फ़िफ़्टीन"); put(16, "సిక్స్టీన్", "सिक्सटीन", "सिक्स्टीन")
        put(17, "సెవెంటీన్", "सेवनटीन", "सेवंटीन"); put(18, "ఎయిటీన్", "एटीन"); put(19, "నైన్టీన్", "नाइनटीन")
        put(20, "ట్వంటీ", "ట్వెంటీ", "ट्वेंटी"); put(30, "థర్టీ", "थर्टी"); put(40, "ఫోర్టీ", "ఫార్టీ", "फ़ोर्टी", "फोर्टी")
        put(50, "ఫిఫ్టీ", "ఫిఫ్టి", "फिफ्टी", "फ़िफ्टी"); put(60, "సిక్స్టీ", "सिक्सटी", "सिक्स्टी"); put(70, "సెవెంటీ", "सेवेंटी", "सेवनटी", "सेवंटी")
        put(80, "ఎయిటీ", "एटी"); put(90, "నైన్టీ", "నైటీ", "नाइनटी", "नाइंटी", "नाइन्टी")
    }
    /** Heard words that are also ordinary words ("టూ"/"टू" = to, "ఫోర్" ≈ for, "वन" = forest): a number only right before hundred/thousand/lakh. */
    private val AMBIGUOUS = setOf("టూ", "टू", "ఫోర్", "फोर", "फ़ोर", "वन", "a", "an")
    private val MULT: Map<String, Long> = mapOf(
        "వంద" to 100, "వందలు" to 100, "వందల" to 100, "నూట" to 100, "వెయ్యి" to 1_000, "వేలు" to 1_000, "వేల" to 1_000,
        "లక్ష" to 1_00_000, "లక్షలు" to 1_00_000, "లక్షల" to 1_00_000, "కోటి" to 1_00_00_000, "కోట్లు" to 1_00_00_000, "కోట్ల" to 1_00_00_000,
        "सौ" to 100, "हज़ार" to 1_000, "हजार" to 1_000, "लाख" to 1_00_000, "करोड़" to 1_00_00_000, "करोड" to 1_00_00_000,
        "hundred" to 100, "thousand" to 1_000, "lakh" to 1_00_000, "lakhs" to 1_00_000, "lac" to 1_00_000, "crore" to 1_00_00_000, "crores" to 1_00_00_000,
        "హండ్రెడ్" to 100, "हंड्रेड" to 100, "हंडरेड" to 100, "థౌజండ్" to 1_000, "థౌసండ్" to 1_000, "థౌజెండ్" to 1_000, "थाउज़ेंड" to 1_000, "थाउजेंड" to 1_000,
        "थाउज़ड" to 1_000, "थाउजनद" to 1_000, "थौसन्द" to 1_000, "थौजेंड" to 1_000, "థౌసన్డ్" to 1_000, "ల్యాక్" to 1_00_000,
        "vandalu" to 100, "vanda" to 100, "velu" to 1_000, "vela" to 1_000, "veyyi" to 1_000, "sau" to 100, "hazaar" to 1_000, "hazar" to 1_000, "laksha" to 1_00_000,
    )

    /**
     * Replaces runs of number words with digits: "పదిహేను వేల ఫోన్" → "15000 ఫోన్", "do hazaar" → "2000",
     * "2 వేలు" → "2000". Words that aren't part of a number are left alone.
     */
    fun toDigits(text: String): String {
        val toks = text.split(" ").filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        var i = 0
        while (i < toks.size) {
            var total = 0L; var cur = 0L; var j = i; var any = false; var mult = false
            while (j < toks.size) {
                val w = toks[j].lowercase().trimEnd(',', '.', '?', '!')
                val digit = w.replace(",", "").toLongOrNull()
                val v = digit ?: VALUES[w]
                val m = MULT[w]
                val nextMult = toks.getOrNull(j + 1)?.lowercase()?.trimEnd(',', '.', '?', '!')?.let { MULT[it] } != null
                when {
                    digit == null && w in AMBIGUOUS && !nextMult -> break
                    v != null -> { cur += v; any = true }
                    m != null && (any || m >= 100) -> { if (cur == 0L) cur = 1; if (m >= 1_000) { total += cur * m; cur = 0 } else cur *= m; any = true; mult = true }
                    else -> break
                }
                j++
            }
            // a lone small word ("ఒక", "a", "do") is usually not an amount: keep it as said
            // …unless a currency word follows ("चालीस रुपये", "అరవై రూపాయలు", "forty rupees")
            val currency = toks.getOrNull(j)?.lowercase()?.trimEnd(',', '.', '?', '!')?.let { c -> CURRENCY.any { c.startsWith(it) } } == true
            if (any && (mult || j - i > 1 || toks[i].any(Char::isDigit) || currency)) { out += (total + cur).toString() + trailing(toks[j - 1]); i = j }
            else { out += toks[i]; i++ }
        }
        return out.joinToString(" ")
    }
    private val CURRENCY = listOf("రూపాయ", "రూపాయి", "रुपय", "रुपए", "रुपये", "रूपये", "rupee", "rupaye", "rupay", "rs", "₹")
    private fun trailing(w: String) = w.takeLastWhile { it in ",.?!" }
}

/**
 * What the voice should say (the screen keeps the original text): numbers in words, "₹" as రూపాయలు/रुपये/rupees,
 * bank names and English words spelled the way the voice says them most clearly (picked by a speak-and-listen-back test),
 * and card or account endings left out.
 */
object SpeechText {
    private val TE = linkedMapOf(
        "credit card" to "క్రెడిట్ కార్డ్", "debit card" to "డెబిట్ కార్డ్", "salary" to "సాలరీ", "emis" to "ఈ ఎమ్ ఐ లు", "emi" to "ఈ ఎమ్ ఐ",
        "sbi" to "ఎస్ బీ ఐ", "icici" to "ఐ సీ ఐ సీ ఐ", "hdfc" to "హెచ్ డీ ఎఫ్ సీ", "axis" to "యాక్సిస్", "kotak" to "కోటక్", "upi" to "యూ పీ ఐ",
        "bajaj finance" to "బజాజ్ ఫైనాన్స్", "bike" to "బైక్", "phone" to "ఫోన్", "netflix" to "నెట్‌ఫ్లిక్స్", "goa" to "గోవా", "rent" to "రెంట్",
        "bill" to "బిల్", "bills" to "బిల్లులు", "ok" to "ఓకే", "buffer" to "బఫర్", "plan" to "ప్లాన్", "bank" to "బ్యాంక్", "app" to "యాప్",
        "cultfit" to "కల్ట్ ఫిట్", "spotify" to "స్పాటిఫై", "jio" to "జియో", "airtel" to "ఎయిర్‌టెల్", "trip" to "ట్రిప్",
    )
    private val HI = linkedMapOf(
        "credit card" to "क्रेडिट कार्ड", "debit card" to "डेबिट कार्ड", "salary" to "सैलरी", "emis" to "ईएमआई", "emi" to "ईएमआई",
        "sbi" to "एसबीआई", "icici" to "आईसीआईसीआई", "hdfc" to "एचडीएफसी", "axis" to "ऐक्सिस", "kotak" to "कोटक", "upi" to "यूपीआई",
        "bajaj finance" to "बजाज फ़ाइनेंस", "bike" to "बाइक", "phone" to "फ़ोन", "netflix" to "नेटफ्लिक्स", "goa" to "गोवा", "rent" to "किराया",
        "bill" to "बिल", "bills" to "बिल", "ok" to "ओके", "buffer" to "बफ़र", "plan" to "प्लान", "bank" to "बैंक", "app" to "ऐप",
        "cultfit" to "कल्ट फ़िट", "spotify" to "स्पॉटिफ़ाई", "jio" to "जियो", "airtel" to "एयरटेल", "trip" to "ट्रिप",
    )
    private val EN_SHORT = mapOf("Mon" to "Monday", "Tue" to "Tuesday", "Wed" to "Wednesday", "Thu" to "Thursday", "Fri" to "Friday", "Sat" to "Saturday", "Sun" to "Sunday",
        "Jan" to "January", "Feb" to "February", "Mar" to "March", "Apr" to "April", "Jun" to "June", "Jul" to "July", "Aug" to "August", "Sep" to "September",
        "Oct" to "October", "Nov" to "November", "Dec" to "December")
    private val RUPEES = mapOf("te" to "రూపాయలు", "hi" to "रुपये", "en" to "rupees")
    private val TE_TIME = mapOf("am" to "ఉదయం", "pm" to "సాయంత్రం"); private val HI_TIME = mapOf("am" to "सुबह", "pm" to "शाम")

    fun forSpeech(lang: String, text: String): String {
        val l = if (lang == "te" || lang == "hi") lang else "en"
        var s = text
            .replace(Regex("""(?i)\b(?:XX|x{2,})\s?\d{2,4}\b|••\s?\d{2,4}"""), "")
            .replace("→", when (l) { "te" -> " నుంచి "; "hi" -> " से "; else -> " to " })
            .replace("·", ",").replace("₹ ", "₹")
        // "6 pm" → "సాయంత్రం ఆరు" / "शाम छह" / "six p m"
        s = s.replace(Regex("""(?i)\b(\d{1,2})\s?(am|pm)\b""")) { m ->
            val h = m.groupValues[1].toLong(); val ap = m.groupValues[2].lowercase()
            when (l) { "te" -> "${TE_TIME[ap]} ${NumberWords.say(h, l)}"; "hi" -> "${HI_TIME[ap]} ${NumberWords.say(h, l)} बजे"; else -> "${NumberWords.say(h, l)} ${ap.toCharArray().joinToString(" ")}" }
        }
        // amounts: ₹6,522 / ₹1,299.50 → words + rupees
        s = s.replace(Regex("""₹\s?(\d[\d,]*)(?:\.\d+)?""")) { m -> NumberWords.say(m.groupValues[1].replace(",", "").toLong(), l) + " " + RUPEES[l] }
        // "2k" → 2000 → words
        s = s.replace(Regex("""(?i)\b(\d+)\s?k\b""")) { m -> NumberWords.say(m.groupValues[1].toLong() * 1000, l) }
        // any other number (dates, counts, percentages) → words
        s = s.replace(Regex("""(\d[\d,]*)(%?)""")) { m ->
            val n = m.groupValues[1].replace(",", "").toLongOrNull() ?: return@replace m.value
            NumberWords.say(n, l) + if (m.groupValues[2] == "%") (when (l) { "te" -> " శాతం"; "hi" -> " प्रतिशत"; else -> " percent" }) else ""
        }
        if (l == "en") EN_SHORT.forEach { (k, v) -> s = s.replace(Regex("""\b$k\b"""), v) }
        if (l != "en") (if (l == "te") TE else HI).forEach { (en, local) -> s = s.replace(Regex("""(?i)(?<![\p{L}])${Regex.escape(en)}(?![\p{L}])"""), local) }
        return s.replace(Regex("""\s+([,.?!।])"""), "$1").replace(Regex("""\s+"""), " ").trim()
    }
}

/**
 * Cleans what the speech-to-text heard before the Money Brain reads it: number words to digits, spelled-out or
 * mis-heard bank names and "EMI" to their usual form, and English-letter spellings of the user's own bill and
 * merchant names. Only fixes the money words the app knows; everything else is left as heard.
 */
object HeardText {
    private val FIXES: List<Pair<Regex, String>> = listOf(
        // letters spoken one by one: "s b i", "e m i", "i c i c i", "h d f c"
        """(?i)\bs\.?\s?b\.?\s?i\b""" to "SBI", """(?i)\bi\.?\s?c\.?\s?i\.?\s?c\.?\s?i\b""" to "ICICI", """(?i)\bh\.?\s?d\.?\s?f\.?\s?c\b""" to "HDFC",
        """(?i)\be\.?\s?m\.?\s?i\b""" to "EMI", """(?i)\bu\.?\s?p\.?\s?i\b""" to "UPI", """(?i)\bemis?\b""" to "EMI",
        // the same in Telugu and Hindi letters
        "ఎస్\\s?\u200C?బ[ిీ]?\\s?ఐ" to "SBI", "ఐ\\s?స[ిీ]?\\s?ఐ\\s?స[ిీ]?\\s?ఐ" to "ICICI", "హెచ్\\s?\u200C?డ[ిీ]?\\s?ఎఫ్\\s?స[ిీ]?" to "HDFC",
        "ఈ\\s?ఎ[మం]్?\\s?ఐ" to "EMI", "ఈఎంఐ" to "EMI", "యూ\\s?ప[ిీ]\\s?ఐ" to "UPI",
        "(?:बाइक|बाईक|बा|बाई)\\s*(?:एमी|ईमी|एमआई|ईएमआई|इमी|एमई|ईएमई|एमाई)(?![\\p{L}\\p{M}])" to "bike EMI", "(?<![\\p{L}\\p{M}])(?:एमी|ईमी|इमी|एमई|ईएमई|ईएमआई|एमआई)(?![\\p{L}\\p{M}])" to "EMI",
        "एस\\s?बी\\s?आई" to "SBI", "आई\\s?सी\\s?आई\\s?सी\\s?आई" to "ICICI", "एच\\s?डी\\s?एफ\\s?सी" to "HDFC", "ई\\s?एम\\s?आई" to "EMI", "यू\\s?पी\\s?आई" to "UPI",
        // "EMI" heard as one blurred word after "bike": "bikeyamaiki", "by kiyamaigi", "bike eni", "బైక్ ఎనయ్"
        """(?i)\bb(?:y|ai|i)\s?k[ei]?\s?(?!emi\b)(?:y?[ae]?m+a?[iy]|e\s?n\s?i|ee?mi)((?:[gk]i)?)\b""" to "bike EMI $1",
        """(?i)\bbike EMI gi\b""" to "bike EMI ki",
        """(?i)\bbike\s(?:eni|ani|emai|yemi|amy|ammi)\b""" to "bike EMI",
        "(?i)(?:బైక్|bike)\\s?(?:ఎనయ్|ఎనై|ఎమై|ఈమై|యమై|ఎమ్మై|ఎం ఐ|ఈనై|ఈనా|ఈన|ఈఎమై)(?![\\p{L}\\p{M}])" to "bike EMI",
        // "saripotunda" / "saripothunda" often comes back split
        """(?i)\bsari\s?po\s?th?unda\b""" to "saripotunda",
    ).map { (p, r) -> Regex(p) to r }

    fun clean(heard: String, knownNames: List<String> = emptyList()): String {
        var s = heard.trim()
        FIXES.forEach { (re, r) -> s = s.replace(re, r) }
        s = NumberWords.toDigits(s)
        s = s.replace(Regex("""(\d+)\s?(?:k|K)\b"""), "$1k")
        // the user's own names (bills, merchants, goals) heard with small spelling slips: "netflics" → "Netflix"
        if (knownNames.isNotEmpty()) s = s.split(" ").joinToString(" ") { w -> closest(w, knownNames) ?: w }
        return s.replace(Regex("""\s+"""), " ").trim()
    }

    private fun closest(word: String, names: List<String>): String? {
        val w = word.lowercase().filter(Char::isLetter)
        if (w.length < 4 || w.any { it !in 'a'..'z' }) return null
        return names.map { it to it.lowercase().filter(Char::isLetter) }
            .filter { (_, n) -> n.length >= 4 && n != w }
            .map { (orig, n) -> Triple(orig, n, distance(w, n)) }
            .filter { (_, n, d) -> d in 1..(if (n.length >= 6) 2 else 1) }
            .minByOrNull { it.third }?.first
    }

    private fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length)
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        return d[a.length][b.length]
    }
}
