package com.againstdefault.bounceguard.ask

import com.againstdefault.bounceguard.engine.Alert
import com.againstdefault.bounceguard.engine.BillKind
import com.againstdefault.bounceguard.engine.BrainCall
import com.againstdefault.bounceguard.engine.Money
import com.againstdefault.bounceguard.engine.NumberWords
import com.againstdefault.bounceguard.engine.Paise
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.engine.SpendCheck
import com.againstdefault.bounceguard.engine.SpendVerdict
import com.againstdefault.bounceguard.engine.CheckIn
import com.againstdefault.bounceguard.engine.DayPoint
import com.againstdefault.bounceguard.engine.Goal
import com.againstdefault.bounceguard.engine.GoalMath
import com.againstdefault.bounceguard.engine.Level
import com.againstdefault.bounceguard.engine.Merchants
import com.againstdefault.bounceguard.engine.Meter
import com.againstdefault.bounceguard.engine.MeterId
import com.againstdefault.bounceguard.engine.PlanChoice
import com.againstdefault.bounceguard.engine.Pot
import com.againstdefault.bounceguard.engine.SalaryPlanner
import com.againstdefault.bounceguard.engine.Shortfall
import java.time.LocalTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * Turns the Money Brain's action into an answer card. Every number comes from the engines;
 * the words come from fixed templates in English, Telugu and Hindi (build spec 7.3).
 * The whole answer (title, body, chips, safe date) is in one language: [lang], the language the question was asked in.
 */
data class AskAnswer(
    val tone: Tone,
    val title: String,
    val body: String,
    val chips: List<String> = emptyList(),
    val safeDate: String? = null,
    /** "te", "hi" or "en": the language of every text above, and of the voice. */
    val lang: String = "en",
    /** Optional button under the answer: (label, target for AskScreen's onOpen, e.g. "health" or "what_if:5:0"). */
    val action: Pair<String, String>? = null,
    /** A change the user must say Yes to first (the model can mishear, so nothing is written silently). */
    val confirm: Pending? = null,
    /** Tappable questions (clarify). */
    val options: List<String> = emptyList(),
) { enum class Tone { GOOD, WARN, BAD, INFO } }

/** What the Yes button on a confirm card writes. Numbers come from the question (amount guard) or the engines, never invented. */
sealed interface Pending {
    data class LogCash(val amount: Paise, val note: String) : Pending
    data class AddGoal(val name: String, val target: Paise, val byEpochDay: Long) : Pending
    data class SetProfile(val values: Map<String, Any?>) : Pending
    /** [at] = demo/app time it rings; [onSalary] = an if-then rule that rings when the salary SMS comes. */
    data class Reminder(val text: String, val at: LocalDateTime?, val onSalary: Boolean, val amount: Paise?) : Pending
    /** Salary-plan pot change ("goal" or "buffer") for the pay cycle of [salaryDayEpoch]; [choice] = the saved choice after the change (set on Yes). */
    data class PlanPot(val pot: String, val amount: Paise, val salaryDayEpoch: Long, val choice: PlanChoice? = null) : Pending
}

object Answers {
    private val TENGLISH = setOf("ki", "lo", "entha", "enta", "enduku", "endhuku", "undi", "unda", "undha", "chesanu", "chesa", "kavali", "saripotunda", "saripothunda",
        "cheyyali", "cheyali", "nenu", "naaku", "naku", "vachindi", "eppudu", "ela", "enti", "perigindi", "kontanu", "konocha", "konacha", "ivvu", "cheppu", "inka", "ayyindi")
    private val HINGLISH = setOf("kya", "hai", "hoon", "hu", "kitna", "kitne", "kitni", "kar", "sakta", "sakti", "mera", "meri", "mujhe", "kab", "kyun", "kyon", "nahi", "aaj",
        "kal", "paisa", "paise", "bacha", "bachaya", "batao", "lena", "lu", "kharch", "badha", "gaya", "chahiye", "abhi")

    /** The answer's language: Telugu/Hindi script, or Telugu/Hindi written in English letters ("bike EMI ki balance saripotunda?"). */
    fun languageOf(query: String): String {
        if (query.any { it in 'ఀ'..'౿' }) return "te"
        if (query.any { it in 'ऀ'..'ॿ' }) return "hi"
        val words = query.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        val te = words.count { it in TENGLISH }; val hi = words.count { it in HINGLISH }
        return when { te == 0 && hi == 0 -> "en"; te >= hi -> "te"; else -> "hi" }
    }

    // ---- dates, times and money in the answer's own language ----
    private val TE_MONTHS = listOf("జనవరి", "ఫిబ్రవరి", "మార్చి", "ఏప్రిల్", "మే", "జూన్", "జూలై", "ఆగస్టు", "సెప్టెంబర్", "అక్టోబర్", "నవంబర్", "డిసెంబర్")
    private val HI_MONTHS = listOf("जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून", "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर")
    private val TE_DAYS = listOf("సోమవారం", "మంగళవారం", "బుధవారం", "గురువారం", "శుక్రవారం", "శనివారం", "ఆదివారం")
    private val HI_DAYS = listOf("सोमवार", "मंगलवार", "बुधवार", "गुरुवार", "शुक्रवार", "शनिवार", "रविवार")

    /** 5 Feb / 5 ఫిబ్రవరి / 5 फ़रवरी */
    internal fun dLocal(d: LocalDate, lang: String) = when (lang) {
        "te" -> "${d.dayOfMonth} ${TE_MONTHS[d.monthValue - 1]}"; "hi" -> "${d.dayOfMonth} ${HI_MONTHS[d.monthValue - 1]}"
        else -> "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
    }
    internal fun day(d: LocalDate, lang: String) = when (lang) {
        "te" -> TE_DAYS[d.dayOfWeek.value - 1]; "hi" -> HI_DAYS[d.dayOfWeek.value - 1]; else -> d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    }
    /** Fri 5 Feb / శుక్రవారం, 5 ఫిబ్రవరి / शुक्रवार, 5 फ़रवरी */
    internal fun wdm(d: LocalDate, lang: String) = if (lang == "en") "${day(d, lang)} ${dLocal(d, lang)}" else "${day(d, lang)}, ${dLocal(d, lang)}"
    /** Thu 6 pm / గురువారం సాయంత్రం 6 గంటలు / गुरुवार शाम 6 बजे */
    internal fun deadline(t: LocalDateTime, lang: String): String {
        val hh = if (t.hour % 12 == 0) 12 else t.hour % 12
        val mm = if (t.minute == 0) "" else ":%02d".format(t.minute)
        val d = day(t.toLocalDate(), lang)
        return when (lang) {
            "te" -> "$d ${when { t.hour < 12 -> "ఉదయం"; t.hour < 16 -> "మధ్యాహ్నం"; t.hour < 19 -> "సాయంత్రం"; else -> "రాత్రి" }} $hh$mm గంటలు"
            "hi" -> "$d ${when { t.hour < 12 -> "सुबह"; t.hour < 16 -> "दोपहर"; t.hour < 19 -> "शाम"; else -> "रात" }} $hh$mm बजे"
            else -> "$d $hh$mm ${if (t.hour < 12) "am" else "pm"}"
        }
    }
    internal fun rs(p: Paise) = Money.format(p)
    internal fun rsW(p: Paise) = Money.whole(p)
    /** Picks the text for the answer's language. */
    internal fun t(lang: String, en: String, te: String, hi: String) = when (lang) { "te" -> te; "hi" -> hi; else -> en }

    fun build(call: BrainCall, s: Snapshot, query: String, lang: String = languageOf(query)): AskAnswer {
        val l = if (lang == "te" || lang == "hi") lang else "en"
        return localNames(route(call, s, query, l), s, l)
    }

    // ---- bill and goal names in Telugu / Hindi: no card endings, generic words translated, brands kept ----
    private val ENDING = Regex("""\s*(?:XX|xx|X{2,}|••|\*{2,})\s?\d{2,6}\b""")
    private val WORDS_TE = listOf("credit card" to "క్రెడిట్ కార్డ్", "card" to "కార్డ్", "rent" to "అద్దె", "bike" to "బైక్", "phone" to "ఫోన్", "laptop" to "ల్యాప్‌టాప్",
        "insurance" to "ఇన్సూరెన్స్", "premium" to "ప్రీమియం", "trip" to "ట్రిప్", "goa" to "గోవా", "loan" to "లోన్", "electricity" to "కరెంట్", "mobile" to "మొబైల్",
        "recharge" to "రీఛార్జ్", "home" to "ఇంటి", "car" to "కార్", "emergency fund" to "ఎమర్జెన్సీ ఫండ్", "sms charges" to "SMS చార్జీలు", "charges" to "చార్జీలు", "bill" to "బిల్")
    private val WORDS_HI = listOf("credit card" to "क्रेडिट कार्ड", "card" to "कार्ड", "rent" to "किराया", "bike" to "बाइक", "phone" to "फ़ोन", "laptop" to "लैपटॉप",
        "insurance" to "इंश्योरेंस", "premium" to "प्रीमियम", "trip" to "ट्रिप", "goa" to "गोवा", "loan" to "लोन", "electricity" to "बिजली", "mobile" to "मोबाइल",
        "recharge" to "रिचार्ज", "home" to "घर", "car" to "कार", "emergency fund" to "इमरजेंसी फ़ंड", "sms charges" to "SMS चार्ज", "charges" to "चार्ज", "bill" to "बिल")

    /** "Credit card XX9012" → "క్రెడిట్ కార్డ్" / "क्रेडिट कार्ड"; "Netflix", "SBI", "EMI" stay. English is unchanged. */
    fun localName(name: String, lang: String): String {
        if (lang != "te" && lang != "hi") return name
        var out = name.replace(ENDING, "").trim()
        for ((en, loc) in if (lang == "te") WORDS_TE else WORDS_HI) out = out.replace(Regex("""(?i)\b${Regex.escape(en)}\b"""), loc)
        return out
    }

    private fun localNames(a: AskAnswer, s: Snapshot, l: String): AskAnswer {
        if (l == "en") return a
        val names = (s.bills.map { it.name } + s.profile.goals.map { it.name }).distinct().sortedByDescending { it.length }
        fun fix(x: String): String { var o = x; names.forEach { n -> o = o.replace(n, localName(n, l)) }; return o }
        return a.copy(title = fix(a.title), body = fix(a.body), safeDate = a.safeDate?.let(::fix), chips = a.chips.map(::fix))
    }

    private fun route(call: BrainCall, s: Snapshot, query: String, l: String): AskAnswer {
        return when (call.name) {
            "check_spend" -> spend(call, s, query, l)
            "free_to_spend" -> freeToSpend(s, l, withStep = true)
            "check_bill" -> bill(call, s, l, withStep = true)
            "goal_status" -> goal(call, s, l)
            "explain" -> explain(call, s, query, l)
            "list_bills" -> listBills(call, s, l)
            "bounce_status" -> bounce(s, l)
            "health_status" -> More.health(call, s, l)
            "what_if" -> More.whatIf(call, s, query, l)
            "log_cash", "record_transaction" -> More.logCash(call, s, query, l)
            "salary_plan" -> More.salaryPlan(call, s, query, l)
            "add_reminder" -> More.reminder(call, s, query, l)
            "coach" -> More.coach(call, s, l)
            "set_profile" -> More.setProfile(call, s, l)
            "add_goal" -> More.addGoal(call, s, query, l)
            else -> More.clarify(call, l)
        }
    }

    /** The answer after the user said Yes on a confirm card, from the fresh snapshot. */
    fun done(p: Pending, s: Snapshot, lang: String): AskAnswer = localNames(More.done(p, s, lang), s, lang)

    // ---- amount guard: the amount must be one the user actually said or typed ----
    private val UNIT = Regex("""(?<![\d.,])(\d+(?:\.\d+)?)\s?(k|thousand|hazaar|hazar|velu|vela|veyyi|వేలు|వేల|వెయ్యి|ह\u095Bार|ह\u091C\u093Cार|हजार|""" +
        """lakhs?|lacs?|laksha|లక్షలు|లక్షల|లక్ష|लाख|crores?|కోట్లు|కోట్ల|కోటి|करो\u095C|करो\u0921\u093C|करोड|hundred|vandalu|vanda|sau|వందలు|వందల|వంద|सौ)(?![\p{L}\p{M}])""")
    private val PLAIN = Regex("""(?<![\d.,])\d[\d,]*+(?:\.\d+)?+(?!\s?(?:st|nd|rd|th|%)(?![\p{L}]))""")

    /**
     * Every amount written or spoken in the question, in paise: "15000", "15,000", "₹15,000", "1,00,000", "2k", "2 k",
     * "1.5 lakh", "15 thousand", "పదిహేను వేల", "do hazaar". Dates like "25th" are not amounts.
     */
    internal fun amountsIn(text: String): Set<Paise> {
        val out = LinkedHashSet<Paise>()
        // Telugu and Hindi digits → 0-9
        var s = text.lowercase().map { c -> when (c) { in '०'..'९' -> '0' + (c - '०'); in '౦'..'౯' -> '0' + (c - '౦'); else -> c } }.joinToString("")
        // number + unit first, then blank it out so "2k" is not also read as 2
        s = UNIT.replace(s) { m ->
            val n = m.groupValues[1].toDouble()
            val u = m.groupValues[2]
            val mul = when {
                u == "hundred" || u.startsWith("vanda") || u == "sau" || u.startsWith("వంద") || u == "सौ" -> 100.0
                u.startsWith("lakh") || u.startsWith("lac") || u == "laksha" || u.startsWith("లక్ష") || u == "लाख" -> 1_00_000.0
                u.startsWith("crore") || u.startsWith("కోట") || u.startsWith("కోటి") || u.startsWith("करो") -> 1_00_00_000.0
                else -> 1_000.0
            }
            out += Math.round(n * mul * 100); " "
        }
        // plain written numbers next, blanked too, so a word before them ("a 15000 phone") can't merge into them
        fun plain(text: String) = PLAIN.replace(text) { m -> m.value.replace(",", "").toDoubleOrNull()?.let { out += Math.round(it * 100) }; " " }
        s = plain(s)
        // last, amounts said in words: "fifteen thousand", "పదిహేను వేల", "do hazaar"
        plain(NumberWords.toDigits(s))
        return out
    }

    private fun spend(c: BrainCall, s: Snapshot, query: String, lang: String): AskAnswer {
        val heard = amountsIn(query)
        val example = t(lang, "“Can I spend ₹2,000 today?”", "“ఈరోజు ₹2,000 ఖర్చు పెట్టొచ్చా?”", "“आज ₹2,000 खर्च कर सकता हूँ?”")
        // "How much?" offers tappable amounts: the question's own numbers if it had several, else common round ones
        fun pick(amounts: List<Paise>) = amounts.map { a -> t(lang, "Can I spend ${rsW(a)} today?", "ఈరోజు ${rsW(a)} ఖర్చు చేయొచ్చా?", "आज ${rsW(a)} खर्च कर सकता हूँ?") }
        if (heard.isEmpty()) return AskAnswer(AskAnswer.Tone.INFO, t(lang, "How much?", "ఎంత?", "कितने?"),
            t(lang, "Say the amount, for example $example", "ఎంత అమౌంట్ అనేది కూడా చెప్పండి. ఉదాహరణకి: $example", "कितने पैसे, वो भी बोलिए। जैसे: $example"), lang = lang,
            options = pick(listOf(500L, 2_000L, 5_000L).map { it * 100 }))
        val model = c.paise("amount")
        val amt = when {
            model != null && model in heard -> model
            heard.size == 1 -> heard.first()      // the model misread it: the amount in the question wins
            else -> return AskAnswer(AskAnswer.Tone.INFO, t(lang, "How much?", "ఎంత?", "कितने?"),
                t(lang, "I'm not sure about the amount. Say it once more, for example $example",
                    "అమౌంట్ ఎంతో సరిగ్గా అర్థం కాలేదు. ఇంకోసారి చెప్పండి. ఉదాహరణకి: $example",
                    "रकम ठीक से समझ नहीं आई। एक बार फिर बोलिए। जैसे: $example"), lang = lang, options = pick(heard.take(3)))
        }
        val v = SpendCheck.check(s, amt, c.string("when"), c.string("from_account"))
            ?: return AskAnswer(AskAnswer.Tone.INFO, t(lang, "No account yet", "ఇంకా అకౌంట్ లేదు", "अभी कोई अकाउंट नहीं"),
                t(lang, "Turn on demo mode or let BounceGuard read your bank SMS first.",
                    "ముందు డెమో మోడ్ ఆన్ చేయండి, లేదా BounceGuard కి మీ బ్యాంక్ SMS చదవనివ్వండి.",
                    "पहले डेमो मोड चालू कीजिए, या BounceGuard को अपने बैंक के SMS पढ़ने दीजिए।"), lang = lang)
        val whenChip = when (c.string("when")) {
            "after_salary" -> t(lang, "after salary", "జీతం పడ్డాక", "सैलरी के बाद"); "tomorrow" -> t(lang, "tomorrow", "రేపు", "कल")
            "next_month" -> t(lang, "next month", "వచ్చే నెల", "अगले महीने"); else -> t(lang, "today", "ఈరోజు", "आज")
        }
        val chips = listOf("${rsW(amt)} · $whenChip")
        val dayWord = if (v.on == s.today) t(lang, "today", "ఈరోజు", "आज") else t(lang, "on ${wdm(v.on, lang)}", "${wdm(v.on, lang)} న", "${wdm(v.on, lang)} को")
        val safe = v.earliestSafe?.takeIf { v.kind != SpendVerdict.Kind.YES }?.let { d ->
            val afterSalary = s.salary?.nextDate(s.today) == d
            t(lang, "Earliest safe date: ${wdm(d, lang)}" + if (afterSalary) ", after salary" else "",
                "సేఫ్‌గా ఖర్చు పెట్టగలిగే మొదటి రోజు: ${wdm(d, lang)}" + if (afterSalary) ", జీతం పడ్డాక" else "",
                "सबसे पहला सेफ़ दिन: ${wdm(d, lang)}" + if (afterSalary) ", सैलरी आने के बाद" else "")
        }
        return when (v.kind) {
            SpendVerdict.Kind.NOT_NOW -> {
                val sb = v.shortBill!!
                val due = wdm(sb.due, lang)
                val body = t(lang,
                    "If you buy it $dayWord, ${sb.account.bank} will be ${rs(sb.amount)} short for your ${sb.bill.name.replaceFirstChar { it.lowercase() }} on $due.",
                    "$dayWord ఖర్చు పెడితే, $due న ఉన్న ${sb.bill.name} కి ${sb.account.bank} లో ${rs(sb.amount)} తక్కువ పడుతుంది.",
                    "$dayWord खर्च करेंगे तो $due वाले ${sb.bill.name} के लिए ${sb.account.bank} में ${rs(sb.amount)} कम पड़ जाएँगे।")
                val wait = v.earliestSafe
                val step = if (wait != null) More.step(s, lang,
                    "Wait till ${wdm(wait, lang)}; meanwhile keep ${rs(sb.bill.amount)} in ${sb.account.bank} for the ${sb.bill.name}.",
                    "${wdm(wait, lang)} వరకు ఆగండి; అప్పటి వరకు ${sb.bill.name} కోసం ${sb.account.bank} లో ${rs(sb.bill.amount)} ఉంచండి.",
                    "${wdm(wait, lang)} तक रुकिए; तब तक ${sb.bill.name} के लिए ${sb.account.bank} में ${rs(sb.bill.amount)} रखिए।")
                else More.step(s, lang, "Skip it this month and keep ${rs(sb.bill.amount)} in ${sb.account.bank} for the ${sb.bill.name}.",
                    "ఈ నెల ఇది వదిలేయండి, ${sb.bill.name} కోసం ${sb.account.bank} లో ${rs(sb.bill.amount)} ఉంచండి.",
                    "इस महीने इसे छोड़िए, ${sb.bill.name} के लिए ${sb.account.bank} में ${rs(sb.bill.amount)} रखिए।")
                AskAnswer(AskAnswer.Tone.BAD, t(lang, "Not now", "ఇప్పుడు వద్దు", "अभी नहीं"), "$body\n$step", chips, safe, lang,
                    action = t(lang, "Try the sliders", "స్లైడర్లతో చూడండి", "स्लाइडर से देखिए") to "what_if:0:${amt / 100}")
            }
            SpendVerdict.Kind.YES_BUT -> {
                val g = v.goal; val w = v.goalWeeks
                val body = if (g != null && w != null) t(lang,
                    "You can, but ${g.name} moves back $w week${if (w == 1) "" else "s"}.",
                    "ఖర్చు పెట్టొచ్చు, కానీ ${g.name} గోల్ $w ${if (w == 1) "వారం" else "వారాలు"} ఆలస్యం అవుతుంది.",
                    "खर्च कर सकते हैं, पर ${g.name} वाला गोल $w ${if (w == 1) "हफ़्ता" else "हफ़्ते"} देर से पूरा होगा।")
                else t(lang, "You can, but it's more than your free money till salary.",
                    "ఖర్చు పెట్టొచ్చు, కానీ జీతం వచ్చే వరకు మీ దగ్గర ఉన్న ఫ్రీ డబ్బు కంటే ఇది ఎక్కువ.",
                    "खर्च कर सकते हैं, पर ये सैलरी आने तक के आपके फ़्री पैसों से ज़्यादा है।")
                val wait = v.earliestSafe
                val f = s.forecast.freeToSpend
                val step = if (wait != null && g != null) More.step(s, lang, "Waiting till ${wdm(wait, lang)} keeps ${g.name} on time.",
                    "${wdm(wait, lang)} వరకు ఆగితే ${g.name} గోల్ టైమ్ కి పూర్తవుతుంది.", "${wdm(wait, lang)} तक रुकेंगे तो ${g.name} वाला गोल समय पर पूरा होगा।")
                else More.step(s, lang, "If you buy it, keep the rest of the month under ${rsW(f.perDay)} a day.",
                    "కొంటే, నెలంతా రోజుకి ${rsW(f.perDay)} లోపే ఖర్చు పెట్టండి.", "लेते हैं तो बाकी महीना रोज़ ${rsW(f.perDay)} से कम खर्च कीजिए।")
                AskAnswer(AskAnswer.Tone.WARN, t(lang, "Yes, but…", "సరే, కానీ…", "हाँ, पर…"), "$body\n$step", chips, safe, lang)
            }
            SpendVerdict.Kind.YES -> {
                val left = rsW((s.forecast.freeToSpend.value - amt).coerceAtLeast(0))
                val body = t(lang, "No bill falls short. You still have $left free till salary after this.",
                    "ఏ బిల్లుకీ డబ్బు తక్కువ పడదు. ఇది అయ్యాక కూడా జీతం వచ్చే వరకు $left ఫ్రీగా ఉంటుంది.",
                    "किसी बिल में पैसे कम नहीं पड़ेंगे। इसके बाद भी सैलरी आने तक $left फ़्री बचेंगे।")
                val f = s.forecast.freeToSpend
                val perDay = rsW(((f.value - amt).coerceAtLeast(0)) / f.daysToSalary)
                val step = More.step(s, lang, "After this, keep spending under $perDay a day till salary.",
                    "ఇది అయ్యాక, జీతం వచ్చే వరకు రోజుకి $perDay లోపే ఖర్చు పెట్టండి.", "इसके बाद सैलरी तक रोज़ $perDay से कम खर्च कीजिए।")
                AskAnswer(AskAnswer.Tone.GOOD, t(lang, "Yes", "పర్వాలేదు", "हाँ"), "$body\n$step", chips, null, lang)
            }
        }
    }

    private fun freeToSpend(s: Snapshot, lang: String, withStep: Boolean = false): AskAnswer {
        val f = s.forecast.freeToSpend
        val d = f.nextSalary
        val free = rsW(f.value.coerceAtLeast(0))
        val body = t(lang,
            "$free free till salary${d?.let { " on ${dLocal(it, lang)}" } ?: ""}: ${rsW(f.perDay)} a day. " +
                "That's ${rsW(f.balances)} in your accounts − ${rsW(f.billsBeforeSalary)} bills − ${rsW(f.goalThisMonth)} goals − ${rsW(f.buffer)} safety buffer.",
            "${d?.let { "${dLocal(it, lang)} న " } ?: ""}జీతం వచ్చే వరకు $free ఫ్రీగా ఖర్చు పెట్టొచ్చు, అంటే రోజుకి ${rsW(f.perDay)}. " +
                "అకౌంట్లలో ${rsW(f.balances)} ఉంది. అందులో బిల్లులకి ${rsW(f.billsBeforeSalary)}, గోల్స్ కి ${rsW(f.goalThisMonth)}, సేఫ్టీ బఫర్ కి ${rsW(f.buffer)} పక్కన పెట్టాం.",
            "${d?.let { "${dLocal(it, lang)} को " } ?: ""}सैलरी आने तक $free खर्च कर सकते हैं, यानी रोज़ ${rsW(f.perDay)}। " +
                "अकाउंट्स में ${rsW(f.balances)} हैं। उसमें से ${rsW(f.billsBeforeSalary)} बिलों के लिए, ${rsW(f.goalThisMonth)} गोल्स के लिए और ${rsW(f.buffer)} सेफ़्टी बफ़र के लिए अलग रखे हैं।")
        val tone = when (f.colour) { com.againstdefault.bounceguard.engine.FreeToSpend.Colour.GREEN -> AskAnswer.Tone.GOOD
            com.againstdefault.bounceguard.engine.FreeToSpend.Colour.AMBER -> AskAnswer.Tone.WARN; else -> AskAnswer.Tone.BAD }
        if (!withStep) return AskAnswer(tone, t(lang, "$free free", "$free ఫ్రీ", "$free फ़्री"), body, lang = lang)
        val fix = s.forecast.fix
        val g = s.profile.goals.firstOrNull()
        val step = when {
            fix != null -> More.step(s, lang, "Move ${rs(fix.amount)} from ${fix.from.bank} to ${fix.to.bank} by ${deadline(fix.deadline, lang)} for the ${fix.shortfall.bill.name}.",
                "${fix.shortfall.bill.name} కోసం ${deadline(fix.deadline, lang)} లోపు ${fix.from.bank} నుంచి ${fix.to.bank} కి ${rs(fix.amount)} వేయండి.",
                "${fix.shortfall.bill.name} के लिए ${deadline(fix.deadline, lang)} तक ${fix.from.bank} से ${fix.to.bank} में ${rs(fix.amount)} डालिए।")
            f.value <= 0 -> More.step(s, lang, "Pause extra spends till salary${d?.let { " on ${wdm(it, lang)}" } ?: ""}.",
                "${d?.let { "${wdm(it, lang)} న " } ?: ""}జీతం వచ్చే వరకు అదనపు ఖర్చులు ఆపండి.", "${d?.let { "${wdm(it, lang)} को " } ?: ""}सैलरी आने तक फ़ालतू खर्च रोकिए।")
            g != null -> More.step(s, lang, "Stay under ${rsW(f.perDay)} a day and ${g.name} stays on track.",
                "రోజుకి ${rsW(f.perDay)} లోపే ఉంటే ${g.name} గోల్ ట్రాక్ లో ఉంటుంది.", "रोज़ ${rsW(f.perDay)} से कम रखें तो ${g.name} वाला गोल ट्रैक पर रहेगा।")
            else -> More.step(s, lang, "Stay under ${rsW(f.perDay)} a day till salary.", "జీతం వచ్చే వరకు రోజుకి ${rsW(f.perDay)} లోపే ఉండండి.", "सैलरी तक रोज़ ${rsW(f.perDay)} से कम रखिए।")
        }
        return AskAnswer(tone, t(lang, "$free free", "$free ఫ్రీ", "$free फ़्री"), "$body\n$step", lang = lang,
            action = if (fix != null) t(lang, "Fix it now", "ఇప్పుడే సరిచేయండి", "अभी ठीक करें") to "fix" else t(lang, "See forecast", "ఫోర్‌కాస్ట్ చూడండి", "फ़ोरकास्ट देखें") to "forecast")
    }

    private fun bill(c: BrainCall, s: Snapshot, lang: String, withStep: Boolean = false): AskAnswer {
        val want = c.string("bill").orEmpty().lowercase()
        val bills = when (want) {
            "all_emis" -> s.bills.filter { it.kind == BillKind.EMI }
            "all" -> s.bills
            else -> s.bills.filter { it.name.lowercase().contains(want) || want.contains(it.name.lowercase()) ||
                (want == "card" && it.kind == BillKind.CARD) || (want == "rent" && it.kind == BillKind.RENT) || (want == "sip" && it.kind == BillKind.SIP) ||
                (want == "insurance" && it.kind == BillKind.INSURANCE) }
        }
        if (bills.isEmpty()) return AskAnswer(AskAnswer.Tone.INFO, t(lang, "No such bill", "ఈ బిల్ లేదు", "ऐसा कोई बिल नहीं"),
            t(lang, "I couldn't find “$want” in your bills.", "మీ బిల్లుల్లో “$want” కనపడలేదు.", "आपके बिलों में “$want” नहीं मिला।"), lang = lang)
        val lines = bills.map { b ->
            val sf = s.forecast.shortfalls.firstOrNull { it.bill.merchantKey == b.merchantKey }
            if (sf != null) {
                val due = wdm(sf.due, lang)
                val fix = s.forecast.fix?.takeIf { it.shortfall == sf }?.let {
                    t(lang, " Move ${rs(it.amount)} from ${it.from.bank} by ${deadline(it.deadline, lang)}.",
                        " ${deadline(it.deadline, lang)} లోపు ${it.from.bank} నుంచి ${rs(it.amount)} ట్రాన్స్‌ఫర్ చేయండి.",
                        " ${deadline(it.deadline, lang)} तक ${it.from.bank} से ${rs(it.amount)} ट्रांसफ़र कर दीजिए।")
                } ?: ""
                t(lang, "${b.name} ${rs(b.amount)} on $due: ${sf.account.bank} is ${rs(sf.amount)} short.",
                    "${b.name} ${rs(b.amount)}, $due న: ${sf.account.bank} లో ${rs(sf.amount)} తక్కువ ఉంది.",
                    "${b.name} ${rs(b.amount)}, $due को: ${sf.account.bank} में ${rs(sf.amount)} कम हैं।") + fix
            } else {
                val due = wdm(b.nextDue, lang)
                t(lang, "${b.name} ${rs(b.amount)} on $due: covered.", "${b.name} ${rs(b.amount)}, $due న: డబ్బు సరిపోతుంది.", "${b.name} ${rs(b.amount)}, $due को: पैसे पूरे हैं।")
            }
        }
        val anyShort = bills.any { b -> s.forecast.shortfalls.any { it.bill.merchantKey == b.merchantKey } }
        val title = if (anyShort) t(lang, "Short", "డబ్బు తక్కువ", "पैसे कम हैं") else t(lang, "Covered", "సరిపోతుంది", "पैसे पूरे हैं")
        if (!withStep) return AskAnswer(if (anyShort) AskAnswer.Tone.BAD else AskAnswer.Tone.GOOD, title, lines.joinToString("\n"), lang = lang)
        val fix = s.forecast.fix?.takeIf { f -> bills.any { it.merchantKey == f.shortfall.bill.merchantKey } }
        val tri = s.forecast.triage?.order?.firstOrNull()
        val first = bills.minByOrNull { it.nextDue }!!
        val step = when {
            fix != null -> More.step(s, lang, "Do the move today; it takes a minute in your ${fix.from.bank} app.",
                "ఈరోజే ట్రాన్స్‌ఫర్ చేసేయండి; ${fix.from.bank} యాప్ లో ఒక్క నిమిషం పడుతుంది.", "आज ही ट्रांसफ़र कर दीजिए; ${fix.from.bank} ऐप में एक मिनट लगेगा।")
            anyShort && tri != null -> More.step(s, lang, "Pay the ${tri.name} first; keep the rest for after salary.",
                "ముందు ${tri.name} కట్టండి; మిగతావి జీతం వచ్చాక.", "पहले ${tri.name} भरिए; बाकी सैलरी के बाद।")
            anyShort -> More.step(s, lang, "Add money to the account before the due date.", "డ్యూ డేట్ కంటే ముందే అకౌంట్ లో డబ్బు వేయండి.", "ड्यू डेट से पहले अकाउंट में पैसे डालिए।")
            else -> More.step(s, lang, "Nothing to do. Just keep ${rs(first.amount)} in ${first.account?.bank ?: "the account"} till ${wdm(first.nextDue, lang)}.",
                "ఏమీ చేయక్కర్లేదు. ${wdm(first.nextDue, lang)} వరకు ${first.account?.bank ?: "అకౌంట్"} లో ${rs(first.amount)} ఉంచండి చాలు.",
                "कुछ करने की ज़रूरत नहीं। बस ${wdm(first.nextDue, lang)} तक ${first.account?.bank ?: "अकाउंट"} में ${rs(first.amount)} रखिए।", plain = true)
        }
        return AskAnswer(if (anyShort) AskAnswer.Tone.BAD else AskAnswer.Tone.GOOD, title, lines.joinToString("\n") + "\n" + step, lang = lang,
            action = if (anyShort) t(lang, "Fix it now", "ఇప్పుడే సరిచేయండి", "अभी ठीक करें") to "fix" else t(lang, "See bills", "బిల్లులు చూడండి", "बिल देखें") to "bills")
    }

    private fun goal(c: BrainCall, s: Snapshot, lang: String): AskAnswer {
        val g = More.goalFor(c, s) ?: return AskAnswer(AskAnswer.Tone.INFO, t(lang, "No goal yet", "ఇంకా గోల్ లేదు", "अभी कोई गोल नहीं"),
            t(lang, "Say “I want to save ₹40,000 for Goa by June”.", "ఇలా చెప్పండి: “జూన్ కల్లా గోవా ట్రిప్ కోసం ₹40,000 సేవ్ చేయాలి”.",
                "ऐसे बोलिए: “जून तक गोवा के लिए ₹40,000 बचाने हैं”।"), lang = lang)
        val pct = GoalMath.percent(g)
        val by = dLocal(g.byDate, lang)
        val body = t(lang,
            "${g.name}: ${rsW(g.saved)} of ${rsW(g.target)} saved ($pct%). ${rsW(g.monthly)} a month gets you there by $by.",
            "${g.name} కోసం ${rsW(g.target)} లో ${rsW(g.saved)} సేవ్ చేశారు ($pct%). నెలకి ${rsW(g.monthly)} పక్కన పెడితే $by కల్లా గోల్ పూర్తవుతుంది.",
            "${g.name} के लिए ${rsW(g.target)} में से ${rsW(g.saved)} बचा लिए ($pct%)। हर महीने ${rsW(g.monthly)} डालते रहें तो $by तक पूरा हो जाएगा।")
        val week = com.againstdefault.bounceguard.engine.UserMoney.weekly((g.monthly - g.savedThisMonth).coerceAtLeast(0))
        val step = if (week <= 0) More.step(s, lang, "This month's share is already set aside. Keep going!", "ఈ నెల వాటా ఇప్పటికే పక్కన పెట్టారు. ఇలాగే కొనసాగించండి!", "इस महीने का हिस्सा पहले ही अलग रख दिया। ऐसे ही चलते रहिए!", plain = true)
            else More.step(s, lang, "Put ${rsW(week)} aside this Sunday to stay on track.", "ట్రాక్ లో ఉండాలంటే ఈ ఆదివారం ${rsW(week)} పక్కన పెట్టండి.", "ट्रैक पर रहने के लिए इस रविवार ${rsW(week)} अलग रखिए।")
        return AskAnswer(AskAnswer.Tone.GOOD, t(lang, "$pct% saved", "$pct% సేవ్ అయింది", "$pct% बच गया"), "$body\n$step", lang = lang,
            action = t(lang, "Open goals", "గోల్స్ చూడండి", "गोल्स देखें") to "goals")
    }

    private fun explain(c: BrainCall, s: Snapshot, query: String, lang: String): AskAnswer {
        val item = c.string("item").orEmpty().lowercase()
        val a = s.alerts
        return when {
            "netflix" in item || "spotify" in item -> a.filterIsInstance<Alert.PriceHike>().firstOrNull { item.take(5) in it.bill.name.lowercase() }?.let {
                val was = rs(it.bill.previousAmount!!); val now = rs(it.bill.amount); val next = wdm(it.bill.nextDue, lang)
                AskAnswer(AskAnswer.Tone.WARN, t(lang, "Price went up", "ధర పెరిగింది", "दाम बढ़ गया"),
                    t(lang, "${it.bill.name} went from $was to $now. Next charge $next.",
                        "${it.bill.name} $was నుంచి $now కి పెరిగింది. తర్వాత $next న కట్ అవుతుంది.",
                        "${it.bill.name} $was से $now हो गया। अगली बार $next को कटेगा।") + "\n" +
                        More.step(s, lang, "Still using it? If not, cancel before $next and save $now.", "ఇంకా వాడుతున్నారా? లేకపోతే $next లోపు క్యాన్సిల్ చేసి $now ఆదా చేయండి.",
                            "अभी भी इस्तेमाल करते हैं? नहीं तो $next से पहले कैंसल करके $now बचाइए।"), lang = lang,
                    action = t(lang, "See bills", "బిల్లులు చూడండి", "बिल देखें") to "bills")
            } ?: AskAnswer(AskAnswer.Tone.INFO, item, t(lang, "No change seen in this bill.", "ఈ బిల్లులో ఏ మార్పూ కనపడలేదు.", "इस बिल में कोई बदलाव नहीं दिखा।"), lang = lang)
            "playmax" in item -> a.filterIsInstance<Alert.UnknownDebit>().firstOrNull()?.let {
                val on = wdm(it.on, lang); val by = wdm(it.reportBy, lang)
                AskAnswer(AskAnswer.Tone.BAD, t(lang, "New merchant", "కొత్త మర్చంట్", "नया मर्चेंट"),
                    t(lang, "${rs(it.amount)} at ${com.againstdefault.bounceguard.engine.Merchants.displayName(it.merchant)} on $on, not seen in the last 90 days. If it wasn't you, report it to your bank by $by.",
                        "$on న ${com.againstdefault.bounceguard.engine.Merchants.displayName(it.merchant)} లో ${rs(it.amount)} కట్ అయింది. గత 90 రోజుల్లో ఎప్పుడూ కనపడలేదు. ఇది మీరు చేయకపోతే, $by లోపు మీ బ్యాంక్ కి చెప్పండి.",
                        "$on को ${com.againstdefault.bounceguard.engine.Merchants.displayName(it.merchant)} पर ${rs(it.amount)} कटे। पिछले 90 दिनों में ये कभी नहीं दिखा। अगर ये आपने नहीं किया, तो $by तक अपने बैंक को बताइए।"), lang = lang)
            } ?: AskAnswer(AskAnswer.Tone.INFO, item, t(lang, "Nothing unusual found.", "కొత్తగా ఏమీ కనపడలేదు, అంతా మామూలుగానే ఉంది.", "कुछ अजीब नहीं मिला, सब ठीक है।"), lang = lang)
            "free" in item -> freeToSpend(s, lang)
            "sms" in item -> s.bills.firstOrNull { it.kind == BillKind.CHARGE }?.let {
                val next = wdm(it.nextDue, lang)
                AskAnswer(AskAnswer.Tone.INFO, t(lang, "Bank charge", "బ్యాంక్ చార్జ్", "बैंक चार्ज"),
                    t(lang, "${it.account?.bank ?: "Your bank"} charges ${rs(it.amount)} every quarter for SMS alerts. Next on $next.",
                        "SMS అలర్ట్స్ కోసం ${it.account?.bank ?: "మీ బ్యాంక్"} ప్రతి మూడు నెలలకి ${rs(it.amount)} కట్ చేస్తుంది. తర్వాత $next న.",
                        "SMS अलर्ट के लिए ${it.account?.bank ?: "आपका बैंक"} हर तीन महीने में ${rs(it.amount)} काटता है। अगली बार $next को।"), lang = lang)
            } ?: AskAnswer(AskAnswer.Tone.INFO, item, t(lang, "No SMS charge found.", "SMS చార్జ్ ఏదీ కనపడలేదు.", "कोई SMS चार्ज नहीं मिला।"), lang = lang)
            "emi" in item -> bill(BrainCall("check_bill", mapOf("bill" to item)), s, lang, withStep = true)
            else -> More.explainOther(item, s, query, lang)
        }
    }

    private fun listBills(c: BrainCall, s: Snapshot, lang: String): AskAnswer {
        val until = if (c.string("period") == "week") s.today.plusDays(7) else s.today.plusDays(30)
        val type = c.string("type")
        val items = s.bills.flatMap { b -> b.occurrences(s.today, until).map { b to it } }
            .filter { (b, _) -> when (type) { "emi" -> b.kind == BillKind.EMI; "subscription" -> b.kind == BillKind.SUBSCRIPTION; "card" -> b.kind == BillKind.CARD; else -> true } }
            .sortedBy { it.second }
        val body = if (items.isEmpty()) t(lang, "Nothing due.", "కట్టాల్సినవి ఏమీ లేవు.", "अभी कुछ भी भरना बाकी नहीं।")
            else items.joinToString("\n") { (b, d) -> "${wdm(d, lang)} · ${b.name} ${rs(b.amount)}" }
        val big = items.maxByOrNull { it.first.amount }
        val step = big?.let { (b, d) -> More.step(s, lang, "Biggest: ${b.name} ${rs(b.amount)} on ${wdm(d, lang)}. Keep it ready in ${b.account?.bank ?: "the account"}.",
            "పెద్దది: ${wdm(d, lang)} న ${b.name} ${rs(b.amount)}. ${b.account?.bank ?: "అకౌంట్"} లో రెడీగా ఉంచండి.",
            "सबसे बड़ा: ${wdm(d, lang)} को ${b.name} ${rs(b.amount)}। ${b.account?.bank ?: "अकाउंट"} में तैयार रखिए।") }
        return AskAnswer(AskAnswer.Tone.INFO, t(lang, "${items.size} bills", "${items.size} బిల్లులు", "${items.size} बिल"), body + (step?.let { "\n$it" } ?: ""), lang = lang,
            action = t(lang, "See bills", "బిల్లులు చూడండి", "बिल देखें") to "bills")
    }

    private fun bounce(s: Snapshot, lang: String): AskAnswer {
        val b = s.alerts.filterIsInstance<Alert.Bounced>().lastOrNull() ?: return AskAnswer(AskAnswer.Tone.GOOD, t(lang, "No bounces", "బౌన్స్ ఏమీ లేవు", "कोई बाउंस नहीं"),
            t(lang, "No payment bounced in the last 90 days.", "గత 90 రోజుల్లో ఏ పేమెంటూ బౌన్స్ కాలేదు.", "पिछले 90 दिनों में कोई पेमेंट बाउंस नहीं हुआ।"), lang = lang)
        val on = wdm(b.on, lang)
        val body = t(lang,
            "${b.bounce.counterparty} bounced on $on: ${b.bankCharge?.let(::rs) ?: "?"} bank charge + ${b.lenderCharge?.let(::rs) ?: "estimate"} lender charge = ${rs(b.total)}. " +
                "Lenders report on the 9th, 16th, 23rd and month-end, so pay before the next date.",
            "$on న ${b.bounce.counterparty} పేమెంట్ బౌన్స్ అయింది. బ్యాంక్ చార్జ్ ${b.bankCharge?.let(::rs) ?: "తెలియదు"}, లెండర్ చార్జ్ ${b.lenderCharge?.let(::rs) ?: "అంచనా మాత్రమే"}, మొత్తం ${rs(b.total)}. " +
                "లెండర్లు ప్రతి నెలా 9, 16, 23 తేదీల్లో, నెలాఖరున రిపోర్ట్ చేస్తారు. అందుకే తర్వాతి తేదీ లోపే కట్టేయండి.",
            "$on को ${b.bounce.counterparty} का पेमेंट बाउंस हुआ। बैंक चार्ज ${b.bankCharge?.let(::rs) ?: "पता नहीं"}, लेंडर चार्ज ${b.lenderCharge?.let(::rs) ?: "सिर्फ़ अंदाज़ा"}, कुल ${rs(b.total)}। " +
                "लेंडर हर महीने 9, 16, 23 तारीख और महीने के आख़िर में रिपोर्ट करते हैं, इसलिए अगली तारीख से पहले भर दीजिए।")
        val rep = More.nextReportDate(s.today)
        val step = More.step(s, lang, "Pay ${b.bounce.counterparty} before ${wdm(rep, lang)}, the next report date.",
            "తర్వాతి రిపోర్ట్ తేదీ ${wdm(rep, lang)} లోపే ${b.bounce.counterparty} కట్టేయండి.", "अगली रिपोर्ट तारीख ${wdm(rep, lang)} से पहले ${b.bounce.counterparty} भर दीजिए।")
        return AskAnswer(AskAnswer.Tone.BAD, t(lang, "Bounce cost ${rs(b.total)}", "బౌన్స్ వల్ల ${rs(b.total)} పోయింది", "बाउंस से ${rs(b.total)} का नुकसान"), "$body\n$step", lang = lang,
            action = t(lang, "What to do now", "ఇప్పుడు ఏం చేయాలి", "अब क्या करें") to "bounce")
    }
}

/** The Money Brain's other actions: health, what-if, cash, plan, reminders, coach, profile, goals, explain, clarify. Numbers from the engines only. */
internal object More {
    private fun t(l: String, en: String, te: String, hi: String) = Answers.t(l, en, te, hi)
    private fun rs(p: Paise) = Answers.rs(p)
    private fun rsW(p: Paise) = Answers.rsW(p)
    private fun wdm(d: LocalDate, l: String) = Answers.wdm(d, l)
    private fun dm(d: LocalDate, l: String) = Answers.dLocal(d, l)

    fun tone(s: Snapshot, override: String? = null) = (override ?: s.profile.tone).takeIf { it in setOf("gentle", "strict", "funny") } ?: "gentle"

    /** One short "what to do next" line in the user's coach tone. */
    fun step(s: Snapshot, l: String, en: String, te: String, hi: String, plain: Boolean = false): String {
        val lead = if (plain) "" else when (tone(s)) {
            "strict" -> t(l, "Do this now: ", "ఇప్పుడే చేయండి: ", "अभी यह कीजिए: ")
            "funny" -> t(l, "Pro move: ", "స్మార్ట్ మూవ్: ", "स्मार्ट चाल: ")
            else -> t(l, "Next step: ", "తర్వాత చేయాల్సింది: ", "अगला कदम: ")
        }
        return lead + t(l, en, te, hi)
    }

    /** Lenders report on the 9th, 16th, 23rd and month-end: the next of those from today. */
    fun nextReportDate(today: LocalDate): LocalDate =
        (listOf(9, 16, 23).map { today.withDayOfMonth(it) } + today.withDayOfMonth(today.lengthOfMonth())).firstOrNull { !it.isBefore(today) }
            ?: today.plusMonths(1).withDayOfMonth(9)

    /** The goal the question names (goal_status{goal:"goa"}), else the first. */
    fun goalFor(c: BrainCall, s: Snapshot): Goal? {
        val want = (c.string("goal") ?: c.string("name")).orEmpty().lowercase().trim()
        val gs = s.profile.goals
        return gs.firstOrNull { want.isNotEmpty() && (it.name.lowercase().contains(want) || want.contains(it.name.lowercase().substringBefore(" "))) } ?: gs.firstOrNull()
    }

    private fun info(l: String, en: Pair<String, String>, te: Pair<String, String>, hi: Pair<String, String>) =
        AskAnswer(AskAnswer.Tone.INFO, t(l, en.first, te.first, hi.first), t(l, en.second, te.second, hi.second), lang = l)

    private fun noData(l: String) = info(l, "No data yet" to "Turn on demo mode or let BounceGuard read your bank SMS first.",
        "ఇంకా డేటా లేదు" to "ముందు డెమో మోడ్ ఆన్ చేయండి, లేదా BounceGuard కి మీ బ్యాంక్ SMS చదవనివ్వండి.",
        "अभी डेटा नहीं" to "पहले डेमो मोड चालू कीजिए, या BounceGuard को अपने बैंक के SMS पढ़ने दीजिए।")

    /** The amount the user said: the model's if it is one of them, else the only one heard. Null = ask again. */
    private fun heardAmount(c: BrainCall, key: String, query: String): Paise? {
        val heard = Answers.amountsIn(query)
        val model = c.paise(key)
        return when { model != null && model in heard -> model; heard.size == 1 -> heard.first(); else -> null }
    }

    // ---------------- health_status ----------------
    private val METER_ARG = mapOf("emi_income" to MeterId.EMI, "rent_income" to MeterId.RENT, "savings_rate" to MeterId.SAVINGS, "buffer" to MeterId.BUFFER,
        "bills_on_time" to MeterId.BILLS, "insurance" to MeterId.INSURANCE, "investing" to MeterId.INVESTING)

    fun meterName(id: MeterId, l: String) = when (id) {
        MeterId.EMI -> t(l, "EMIs / income", "EMIలు / జీతం", "EMI / आमदनी"); MeterId.RENT -> t(l, "Rent / income", "అద్దె / జీతం", "किराया / आमदनी")
        MeterId.SAVINGS -> t(l, "Savings rate", "సేవింగ్స్ రేటు", "बचत दर"); MeterId.BUFFER -> t(l, "Emergency buffer", "ఎమర్జెన్సీ బఫర్", "इमरजेंसी बफ़र")
        MeterId.BILLS -> t(l, "Bills on time", "బిల్లులు టైమ్ కి", "बिल समय पर"); MeterId.INSURANCE -> t(l, "Insurance", "ఇన్సూరెన్స్", "इंश्योरेंस")
        MeterId.INVESTING -> t(l, "Investing monthly", "ప్రతి నెల పెట్టుబడి", "हर महीने निवेश")
    }
    private fun levelWord(lv: Level, l: String) = when (lv) {
        Level.GREEN -> t(l, "green", "ఆకుపచ్చ (బాగుంది)", "हरा (ठीक)"); Level.AMBER -> t(l, "amber", "పసుపు (జాగ్రత్త)", "पीला (ध्यान दें)")
        Level.RED -> t(l, "red", "ఎరుపు (ప్రమాదం)", "लाल (ख़तरा)"); Level.UNKNOWN -> t(l, "not known yet", "ఇంకా తెలియదు", "अभी पता नहीं")
    }
    private val RUPEES = Regex("""₹[\d,]+""")

    /** The engine's "3 things to do" line for a meter, in the answer's language (same numbers as the engine's English line). */
    private fun actionLine(m: Meter, engineLine: String?, s: Snapshot, l: String): String {
        if (l == "en" && engineLine != null) return engineLine
        val amt = engineLine?.let { RUPEES.find(it)?.value } ?: ""
        val bank = s.salary?.account?.bank ?: t(l, "your main account", "మీ మెయిన్ అకౌంట్", "आपके मेन अकाउंट")
        val deps = s.profile.dependants ?: 0
        return when (m.id) {
            MeterId.BILLS -> t(l, "Turn on EMI Guard alerts for all EMIs.", "అన్ని EMIలకి EMI గార్డ్ అలర్ట్స్ ఆన్ చేయండి.", "सभी EMI के लिए EMI गार्ड अलर्ट चालू कीजिए।")
            MeterId.BUFFER -> t(l, "Keep $amt more in $bank this month.", "ఈ నెల $bank లో ఇంకో $amt ఉంచండి.", "इस महीने $bank में $amt और रखिए।")
            MeterId.SAVINGS -> t(l, "Put aside 10% of salary this month: $amt.", "ఈ నెల జీతంలో 10% పక్కన పెట్టండి: $amt.", "इस महीने सैलरी का 10% अलग रखिए: $amt।")
            MeterId.INSURANCE -> if (deps > 0) t(l, "$deps people depend on you. Look into term insurance.", "మీ మీద $deps మంది ఆధారపడ్డారు. టర్మ్ ఇన్సూరెన్స్ గురించి చూడండి.", "आप पर $deps लोग निर्भर हैं। टर्म इंश्योरेंस देखिए।")
                else t(l, "Look into a health cover.", "హెల్త్ కవర్ గురించి చూడండి.", "हेल्थ कवर देखिए।")
            MeterId.EMI -> t(l, "Avoid any new EMI until EMIs are under 50% of income.", "EMIలు జీతంలో 50% కంటే తగ్గే వరకు కొత్త EMI వద్దు.", "जब तक EMI आमदनी के 50% से कम न हो, नई EMI मत लीजिए।")
            MeterId.INVESTING -> t(l, "Start any monthly investing, even ₹500.", "ప్రతి నెల ఏదో ఒక పెట్టుబడి మొదలుపెట్టండి, ₹500 అయినా సరే.", "हर महीने कुछ निवेश शुरू कीजिए, ₹500 ही सही।")
            MeterId.RENT -> t(l, "When you next move, aim for rent under 30% of income.", "ఈసారి ఇల్లు మారినప్పుడు, అద్దె జీతంలో 30% లోపు ఉండేలా చూడండి.", "अगली बार घर बदलें तो किराया आमदनी के 30% से कम रखिए।")
        }
    }

    /** A meter in a few words: English uses the engine's own value text; Telugu/Hindi say its name and colour. */
    private fun meterLine(m: Meter, l: String) = if (l == "en") "${m.id.title}: ${m.value} (${levelWord(m.level, l)})" else "${meterName(m.id, l)}: ${levelWord(m.level, l)}"

    fun health(c: BrainCall, s: Snapshot, l: String): AskAnswer {
        if (s.isEmpty) return noData(l)
        val r = s.health
        val btn = t(l, "See my health", "నా హెల్త్ చూడండి", "मेरी हेल्थ देखें") to "health"
        val order = listOf(MeterId.BILLS, MeterId.BUFFER, MeterId.SAVINGS, MeterId.INSURANCE, MeterId.EMI, MeterId.INVESTING, MeterId.RENT)
        val worst = r.meters.filter { it.level == Level.RED || it.level == Level.AMBER }
            .sortedWith(compareBy({ if (it.level == Level.RED) 0 else 1 }, { order.indexOf(it.id) })).take(3)
        val band = when (r.band) { "Healthy" -> t(l, "Healthy", "బాగుంది", "अच्छी"); "Coping" -> t(l, "Coping", "పర్వాలేదు", "ठीक-ठाक")
            "Vulnerable" -> t(l, "Vulnerable", "జాగ్రత్త పడాలి", "कमज़ोर"); else -> t(l, "Not known yet", "ఇంకా తెలియదు", "अभी पता नहीं") }
        val sc = r.score
        val tone = when { sc == null -> AskAnswer.Tone.INFO; sc >= 80 -> AskAnswer.Tone.GOOD; sc >= 40 -> AskAnswer.Tone.WARN; else -> AskAnswer.Tone.BAD }
        val title = r.score?.let { t(l, "Health $it/100 · $band", "హెల్త్ $it/100 · $band", "हेल्थ $it/100 · $band") } ?: band
        // a meter the question named
        METER_ARG[c.string("meter")]?.let { id -> r.meters.firstOrNull { it.id == id } }?.let { m ->
            val why = if (l == "en") "\n${m.why}" else ""
            val act = worst.indexOf(m).takeIf { it >= 0 }?.let { r.actions.getOrNull(it) }
            val step = if (m.level == Level.RED || m.level == Level.AMBER) "\n" + step(s, l, actionLine(m, act, s, "en"), actionLine(m, act, s, "te"), actionLine(m, act, s, "hi")) else ""
            return AskAnswer(when (m.level) { Level.GREEN -> AskAnswer.Tone.GOOD; Level.AMBER -> AskAnswer.Tone.WARN; Level.RED -> AskAnswer.Tone.BAD; else -> AskAnswer.Tone.INFO },
                meterName(m.id, l), meterLine(m, l) + why + step, lang = l, action = btn)
        }
        if (worst.isEmpty()) return AskAnswer(tone, title, t(l, "All meters are green. Keep paying bills on time and saving every month.",
            "అన్ని మీటర్లు ఆకుపచ్చగా ఉన్నాయి. బిల్లులు టైమ్ కి కట్టడం, ప్రతి నెల సేవ్ చేయడం ఇలాగే కొనసాగించండి.",
            "सारे मीटर हरे हैं। बिल समय पर भरना और हर महीने बचाना ऐसे ही जारी रखिए।"), lang = l, action = btn)
        val acts = worst.mapIndexed { i, m -> "${i + 1}. " + actionLine(m, r.actions.getOrNull(i), s, l) }
        val body = t(l, "Weakest: ", "బలహీనంగా ఉన్నది: ", "सबसे कमज़ोर: ") + meterLine(worst.first(), l) + "\n" +
            t(l, "3 things to do this month:", "ఈ నెల చేయాల్సిన పనులు:", "इस महीने करने वाले काम:") + "\n" + acts.joinToString("\n")
        return AskAnswer(tone, title, body, lang = l, action = btn)
    }

    // ---------------- what_if ----------------
    private fun shortfalls(s: Snapshot, a: com.againstdefault.bounceguard.engine.AccountRef, line: List<DayPoint>): List<Shortfall> =
        s.bills.filter { it.account == a }.flatMap { b ->
            b.occurrences(s.today, s.forecast.end).mapNotNull { due ->
                val before = line.lastOrNull { !it.date.isAfter(due.minusDays(1)) }?.balance ?: line.first().balance
                val amt = b.amount + s.profile.safetyBuffer - before
                if (amt > 0) Shortfall(b, a, due, before, amt) else null
            }
        }.sortedBy { it.due }

    fun whatIf(c: BrainCall, s: Snapshot, query: String, l: String): AskAnswer {
        if (s.isEmpty) return noData(l)
        val event = c.string("event")
        val amt = heardAmount(c, "amount", query)
        val sliders = t(l, "Try the sliders", "స్లైడర్లతో చూడండి", "स्लाइडर से देखिए")
        if (event == "big_expense" || (event == null && amt != null)) {
            val a = amt ?: return info(l, "How much?" to "Say the amount, for example “What if I spend ₹10,000 today?”",
                "ఎంత?" to "అమౌంట్ కూడా చెప్పండి. ఉదాహరణకి: “ఈరోజు ₹10,000 ఖర్చు అయితే?”", "कितने?" to "रकम भी बोलिए। जैसे: “आज ₹10,000 खर्च हो जाएँ तो?”")
            val v = SpendCheck.check(s, a, c.string("when"), null) ?: return noData(l)
            val btn = sliders to "what_if:0:${a / 100}"
            return when (v.kind) {
                SpendVerdict.Kind.NOT_NOW -> { val sb = v.shortBill!!
                    AskAnswer(AskAnswer.Tone.BAD, t(l, "A bill falls short", "ఒక బిల్లుకి డబ్బు తక్కువ", "एक बिल में पैसे कम"),
                        t(l, "A ${rs(a)} surprise bill leaves ${sb.account.bank} ${rs(sb.amount)} short for the ${sb.bill.name} on ${wdm(sb.due, l)}.",
                            "${rs(a)} అనుకోని ఖర్చు వస్తే, ${wdm(sb.due, l)} న ${sb.bill.name} కి ${sb.account.bank} లో ${rs(sb.amount)} తక్కువ పడుతుంది.",
                            "${rs(a)} का अचानक खर्च आए तो ${wdm(sb.due, l)} वाले ${sb.bill.name} के लिए ${sb.account.bank} में ${rs(sb.amount)} कम पड़ेंगे।") + "\n" +
                            step(s, l, "Keep ${rs(sb.amount)} extra in ${sb.account.bank} before ${wdm(sb.due.minusDays(1), l)}.",
                                "${wdm(sb.due.minusDays(1), l)} లోపు ${sb.account.bank} లో ఇంకో ${rs(sb.amount)} ఉంచండి.",
                                "${wdm(sb.due.minusDays(1), l)} से पहले ${sb.account.bank} में ${rs(sb.amount)} और रखिए।"), lang = l, action = btn) }
                SpendVerdict.Kind.YES_BUT -> AskAnswer(AskAnswer.Tone.WARN, t(l, "Bills safe, goal slips", "బిల్లులు సేఫ్, గోల్ ఆలస్యం", "बिल सेफ़, गोल में देरी"),
                    (v.goal?.let { g -> v.goalWeeks?.let { w -> t(l, "Every bill stays covered, but ${g.name} moves back $w week${if (w == 1) "" else "s"}.",
                        "అన్ని బిల్లులు సేఫ్, కానీ ${g.name} గోల్ $w వారాలు ఆలస్యం అవుతుంది.", "सारे बिल सेफ़ रहेंगे, पर ${g.name} वाला गोल $w हफ़्ते पीछे जाएगा।") } }
                        ?: t(l, "Every bill stays covered, but it eats more than your free money till salary.", "అన్ని బిల్లులు సేఫ్, కానీ జీతం వరకు ఉన్న ఫ్రీ డబ్బు కంటే ఎక్కువ.", "सारे बिल सेफ़ रहेंगे, पर ये सैलरी तक के फ़्री पैसों से ज़्यादा है।")) + "\n" +
                        step(s, l, "Cut back for a few weeks to catch up.", "కొన్ని వారాలు ఖర్చు తగ్గించి గోల్ ని అందుకోండి.", "कुछ हफ़्ते खर्च कम करके गोल को पकड़िए।"), lang = l, action = btn)
                SpendVerdict.Kind.YES -> { val left = rsW((s.forecast.freeToSpend.value - a).coerceAtLeast(0))
                    AskAnswer(AskAnswer.Tone.GOOD, t(l, "You'd be fine", "పర్వాలేదు", "आप ठीक रहेंगे"),
                        t(l, "Every bill stays covered. Free to spend drops to $left.", "అన్ని బిల్లులు సేఫ్. ఫ్రీ డబ్బు $left కి తగ్గుతుంది.", "सारे बिल सेफ़ रहेंगे। फ़्री पैसे $left रह जाएँगे।"), lang = l, action = btn) }
            }
        }
        // salary late by N days
        val n = (c.number("days")?.toInt() ?: Answers.amountsIn(query).map { (it / 100).toInt() }.firstOrNull { it in 1..30 } ?: 5).coerceIn(1, 30)
        val sal = s.salary ?: return info(l, "No salary found" to "I haven't seen a salary SMS yet, so I can't move it.",
            "జీతం కనపడలేదు" to "ఇంకా జీతం SMS రాలేదు, అందుకే లెక్క వేయలేను.", "सैलरी नहीं मिली" to "अभी तक सैलरी का SMS नहीं दिखा, इसलिए हिसाब नहीं लगा सकता।")
        val acct = sal.account
        val payDay = sal.nextDate(s.today); val late = payDay.plusDays(n.toLong())
        val btn = sliders to "what_if:$n:0"
        if (acct !in s.forecast.lines.keys) return info(l, "Not planned" to "Your salary account isn't in the plan.", "ప్లాన్ లో లేదు" to "మీ జీతం అకౌంట్ ప్లాన్ లో లేదు.", "प्लान में नहीं" to "आपका सैलरी अकाउंट प्लान में नहीं है।")
        val extra = if (sal.reliable) listOf(payDay to -sal.amount, late to sal.amount) else emptyList()
        val base = s.forecast.shortfalls.filter { it.account == acct }.associateBy { it.bill.merchantKey to it.due }
        val hurt = shortfalls(s, acct, s.forecast.project(acct, extra)).filter { (base[it.bill.merchantKey to it.due]?.amount ?: 0) < it.amount }
        if (hurt.isEmpty()) return AskAnswer(AskAnswer.Tone.GOOD, t(l, "You'd be fine", "పర్వాలేదు", "आप ठीक रहेंगे"),
            t(l, "Even if salary comes $n days late (${wdm(late, l)}), every bill on ${acct.bank} stays covered.",
                "జీతం $n రోజులు లేట్ గా (${wdm(late, l)}) వచ్చినా, ${acct.bank} లోని అన్ని బిల్లులకి డబ్బు సరిపోతుంది.",
                "सैलरी $n दिन लेट (${wdm(late, l)}) आए तब भी ${acct.bank} के सारे बिल सेफ़ रहेंगे।") + "\n" +
                step(s, l, "Keep your safety buffer as it is.", "మీ సేఫ్టీ బఫర్ ని అలాగే ఉంచండి.", "अपना सेफ़्टी बफ़र वैसे ही रखिए।", plain = true), lang = l, action = btn)
        val h = hurt.first()
        val more = hurt.size - 1
        val body = t(l, "If salary comes $n days late (${wdm(late, l)}), the ${h.bill.name} on ${wdm(h.due, l)} is ${rs(h.amount)} short in ${acct.bank}" + if (more > 0) ", and $more more bill${if (more == 1) "" else "s"}." else ".",
            "జీతం $n రోజులు లేట్ గా (${wdm(late, l)}) వస్తే, ${wdm(h.due, l)} న ఉన్న ${h.bill.name} కి ${acct.bank} లో ${rs(h.amount)} తక్కువ పడుతుంది" + if (more > 0) ", ఇంకా $more బిల్లులకి కూడా." else ".",
            "सैलरी $n दिन लेट (${wdm(late, l)}) आए तो ${wdm(h.due, l)} वाले ${h.bill.name} के लिए ${acct.bank} में ${rs(h.amount)} कम पड़ेंगे" + if (more > 0) ", और $more बिलों में भी।" else "।")
        return AskAnswer(AskAnswer.Tone.BAD, t(l, "${h.bill.name} falls short", "${h.bill.name} కి డబ్బు తక్కువ", "${h.bill.name} में पैसे कम"), body + "\n" +
            step(s, l, "Keep ${rs(h.amount)} extra in ${acct.bank} before ${wdm(h.due.minusDays(1), l)}.",
                "${wdm(h.due.minusDays(1), l)} లోపు ${acct.bank} లో ఇంకో ${rs(h.amount)} ఉంచండి.", "${wdm(h.due.minusDays(1), l)} से पहले ${acct.bank} में ${rs(h.amount)} और रखिए।"), lang = l, action = btn)
    }

    // ---------------- log_cash / record_transaction ----------------
    private fun catWord(c: String, l: String) = when (c) {
        "food" -> t(l, "food", "భోజనం", "खाना"); "transport" -> t(l, "transport", "ప్రయాణం", "आना-जाना"); "groceries" -> t(l, "groceries", "కిరాణా", "राशन")
        "shopping" -> t(l, "shopping", "షాపింగ్", "शॉपिंग"); "health" -> t(l, "health", "ఆరోగ్యం", "सेहत"); "bills" -> t(l, "bills", "బిల్లులు", "बिल")
        "other" -> t(l, "other", "ఇతర", "दूसरा"); else -> c
    }

    fun logCash(c: BrainCall, s: Snapshot, query: String, l: String): AskAnswer {
        if (s.isEmpty) return noData(l)
        if (c.string("type") == "credit") return info(l, "Money in comes from SMS" to "I log only cash you spent. Money coming in is read from your bank SMS.",
            "వచ్చిన డబ్బు SMS నుంచి" to "నేను మీరు ఖర్చు పెట్టిన క్యాష్ మాత్రమే రాస్తాను. వచ్చే డబ్బు బ్యాంక్ SMS నుంచి చదువుతాను.",
            "आया पैसा SMS से" to "मैं सिर्फ़ आपका कैश खर्च लिखता हूँ। आने वाला पैसा बैंक SMS से पढ़ता हूँ।")
        val amt = heardAmount(c, "amount", query) ?: return info(l, "How much?" to "Say the amount, for example “₹200 cash on auto”.",
            "ఎంత?" to "అమౌంట్ కూడా చెప్పండి. ఉదాహరణకి: “ఆటో కి ₹200 క్యాష్”.", "कितने?" to "रकम भी बोलिए। जैसे: “ऑटो पर ₹200 कैश”।")
        val cat = c.string("category")?.takeIf { it in setOf("food", "transport", "groceries", "shopping", "health", "bills", "other") } ?: "other"
        val note = c.string("note")?.takeIf { it.isNotBlank() } ?: c.string("merchant")?.takeIf { it.isNotBlank() } ?: cat
        val f = s.forecast.freeToSpend
        val after = (f.value - amt).coerceAtLeast(0)
        return AskAnswer(AskAnswer.Tone.INFO, t(l, "Add ${rs(amt)} cash?", "${rs(amt)} క్యాష్ రాయనా?", "${rs(amt)} कैश लिखूँ?"),
            t(l, "${rs(amt)} cash · ${catWord(cat, l)}. Say Yes and free to spend goes from ${rsW(f.value.coerceAtLeast(0))} to ${rsW(after)}.",
                "${rs(amt)} క్యాష్ · ${catWord(cat, l)}. అవును అంటే ఫ్రీ డబ్బు ${rsW(f.value.coerceAtLeast(0))} నుంచి ${rsW(after)} కి తగ్గుతుంది.",
                "${rs(amt)} कैश · ${catWord(cat, l)}। हाँ कहें तो फ़्री पैसे ${rsW(f.value.coerceAtLeast(0))} से ${rsW(after)} हो जाएँगे।"),
            chips = listOf("${rsW(amt)} · ${catWord(cat, l)}"), lang = l, confirm = Pending.LogCash(amt, note))
    }

    // ---------------- salary_plan ----------------
    private fun potName(p: Pot, l: String) = when (p.id) {
        "emis" -> t(l, "EMIs", "EMIలు", "EMI"); "rent" -> t(l, "Rent", "అద్దె", "किराया"); "bills" -> t(l, "Bills", "బిల్లులు", "बिल")
        "buffer" -> t(l, "Buffer", "బఫర్", "बफ़र"); "free" -> t(l, "Free", "ఫ్రీ", "फ़्री"); else -> Answers.localName(p.label, l)
    }

    fun salaryPlan(c: BrainCall, s: Snapshot, query: String, l: String): AskAnswer {
        val btn = t(l, "Open salary plan", "జీతం ప్లాన్ చూడండి", "सैलरी प्लान खोलें") to "plan"
        val p = SalaryPlanner.plan(s, s.profile.lockedPlan ?: PlanChoice()) ?: return info(l, "No salary found" to "I haven't seen a salary SMS yet.",
            "జీతం కనపడలేదు" to "ఇంకా జీతం SMS రాలేదు.", "सैलरी नहीं मिली" to "अभी तक सैलरी का SMS नहीं दिखा।")
        val pots = p.pots.filter { it.amount != 0L || it.id == "free" }.joinToString(" · ") { "${potName(it, l)} ${rsW(it.amount)}" }
        val head = t(l, "Salary ${rsW(p.salary)} (${dm(p.salaryDate, l)}): ", "జీతం ${rsW(p.salary)} (${dm(p.salaryDate, l)}): ", "सैलरी ${rsW(p.salary)} (${dm(p.salaryDate, l)}): ")
        val gap = if (p.gap > 0) "\n" + t(l, "The bills are ${rs(p.gap)} more than the salary.", "బిల్లులు జీతం కంటే ${rs(p.gap)} ఎక్కువ.", "बिल सैलरी से ${rs(p.gap)} ज़्यादा हैं।") else ""
        val locked = s.profile.lockedPlan?.locked == true
        // "put ₹3,000 in my goal pot": a confirm card that really changes the plan (only the goal and buffer pots can change)
        if (c.string("action") == "change") {
            val potId = when (c.string("pot")) { null, "goals", "goal", "savings" -> "goal"; "buffer" -> "buffer"; else -> null }
            val amt = heardAmount(c, "amount", query)
            val pot = potId?.let { p.pot(it) }
            if (pot != null && amt != null) {
                if (locked) return AskAnswer(AskAnswer.Tone.INFO, t(l, "Plan is locked", "ప్లాన్ లాక్ అయింది", "प्लान लॉक है"),
                    t(l, "Unlock the plan first, then change the pots.", "ముందు ప్లాన్ అన్‌లాక్ చేయండి, తర్వాత పాట్స్ మార్చండి.", "पहले प्लान अनलॉक कीजिए, फिर हिस्से बदलिए।"), lang = l, action = btn)
                val name = potName(pot, l)
                return AskAnswer(AskAnswer.Tone.INFO, t(l, "Set the $name pot to ${rsW(amt)}?", "$name పాట్ ${rsW(amt)} కి మార్చనా?", "$name हिस्सा ${rsW(amt)} कर दूँ?"),
                    t(l, "Nothing moves in the bank. The Free pot changes so the pots still add up to your salary.",
                        "బ్యాంక్‌లో డబ్బు కదలదు. పాట్స్ మీ జీతానికి సమానంగా ఉండేలా ఫ్రీ పాట్ మారుతుంది.",
                        "बैंक में पैसा नहीं हिलता। हिस्से आपकी सैलरी के बराबर रहें, इसलिए फ़्री हिस्सा बदल जाएगा।"),
                    chips = listOf("$name · ${rsW(amt)}"), lang = l, confirm = Pending.PlanPot(pot.id, amt, p.salaryDate.toEpochDay()))
            }
        }
        val st = when (c.string("action")) {
            "change" -> step(s, l, "Open the plan and move the ${c.string("pot") ?: "goal"} slider; the pots always add up to your salary.",
                "ప్లాన్ ఓపెన్ చేసి స్లైడర్ జరపండి; పాట్స్ ఎప్పుడూ మీ జీతానికి సమానంగానే ఉంటాయి.", "प्लान खोलकर स्लाइडर खिसकाइए; हिस्से हमेशा आपकी सैलरी के बराबर रहेंगे।")
            else -> if (locked) step(s, l, "Your plan is locked. Spend only from the Free pot: ${rsW(p.free)}.", "మీ ప్లాన్ లాక్ అయింది. ఫ్రీ పాట్ ${rsW(p.free)} నుంచే ఖర్చు పెట్టండి.", "आपका प्लान लॉक है। सिर्फ़ फ़्री हिस्से ${rsW(p.free)} से खर्च कीजिए।")
                else step(s, l, "Lock the plan so the goal and buffer money stay out of free to spend.", "ప్లాన్ లాక్ చేయండి, అప్పుడు గోల్, బఫర్ డబ్బు ఫ్రీ డబ్బులో కలవదు.", "प्लान लॉक कीजिए, तब गोल और बफ़र के पैसे फ़्री पैसों में नहीं मिलेंगे।")
        }
        return AskAnswer(if (p.gap > 0) AskAnswer.Tone.BAD else AskAnswer.Tone.GOOD, t(l, "Salary plan", "జీతం ప్లాన్", "सैलरी प्लान"), head + pots + gap + "\n" + st, lang = l, action = btn)
    }

    // ---------------- add_reminder ----------------
    private val REMIND_PREFIX = Regex("""^(please\s+)?(can you\s+)?(remind me(\s+(to|about|that)\b)?|set a reminder(\s+(to|for)\b)?)\s*""", RegexOption.IGNORE_CASE)
    private val WHEN_PREFIX = Regex("""^(tomorrow|tonight|today|this evening|on salary day|after salary|when salary comes)\b\s*(to\b\s*)?""", RegexOption.IGNORE_CASE)

    /** The user's own words (the model's text is unreliable in Telugu/Hindi), lightly trimmed. */
    fun reminderText(query: String): String = query.trim().replace(REMIND_PREFIX, "").trim().replace(WHEN_PREFIX, "").trim().replaceFirstChar { it.uppercase() }.trimEnd('?', '.', '!', '।').trim()
        .replaceFirstChar { it.uppercase() }.ifBlank { query.trim() }

    private fun whenText(p: Pending.Reminder, l: String): String = if (p.onSalary) t(l, "when your salary comes", "జీతం పడగానే", "सैलरी आते ही")
        else p.at?.let { "${dm(it.toLocalDate(), l)}, ${Answers.deadline(it, l)}" } ?: ""

    fun reminder(c: BrainCall, s: Snapshot, query: String, l: String): AskAnswer {
        val q = query.lowercase()
        val text = reminderText(query)
        val trig = c.string("trigger")
        val amount = Answers.amountsIn(query).singleOrNull()
        val tonight = listOf("tonight", "ఈ రాత్రి", "ఈరోజు రాత్రి", "आज रात", "aaj raat").any { it in q }
        val salaryWords = listOf("salary", "జీతం", "శాలరీ", "सैलरी", "तनख्वाह").any { it in q }
        var onSalary = false
        val at: LocalDateTime? = when {
            tonight -> LocalDateTime.of(s.today, LocalTime.of(20, 0)).let { if (it.isAfter(s.now)) it else s.now.plusMinutes(5) }
            trig == "salary_day" || trig == "after_salary" || (trig == null && salaryWords) -> { onSalary = s.salary != null
                if (onSalary) null else LocalDateTime.of(s.today.plusDays(1), LocalTime.of(9, 0)) }
            trig == "weekly" -> LocalDateTime.of(s.today.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SUNDAY)), LocalTime.of(19, 0))
                .let { if (it.isAfter(s.now)) it else it.plusWeeks(1) }
            trig == "before_bill" -> {
                val named = s.bills.filter { b -> b.name.lowercase().split(" ").any { w -> w.length > 2 && w in q } }
                val b = (named.ifEmpty { s.bills }).filter { !it.nextDue.isBefore(s.today) }.minByOrNull { it.nextDue }
                b?.let { LocalDateTime.of(it.nextDue.minusDays(1), LocalTime.of(18, 0)).let { d -> if (d.isAfter(s.now)) d else s.now.plusMinutes(5) } }
                    ?: LocalDateTime.of(s.today.plusDays(1), LocalTime.of(9, 0))
            }
            else -> LocalDateTime.of(s.today.plusDays(1), LocalTime.of(9, 0))
        }
        val p = Pending.Reminder(text, at, onSalary, amount)
        return AskAnswer(AskAnswer.Tone.INFO, t(l, "Set this reminder?", "ఈ రిమైండర్ పెట్టనా?", "ये रिमाइंडर लगाऊँ?"),
            "“$text”\n" + t(l, "Rings: ${whenText(p, l)}.", "ఎప్పుడు: ${whenText(p, l)}.", "कब: ${whenText(p, l)}।"), lang = l, confirm = p)
    }

    // ---------------- coach: the motivator ----------------
    fun coach(c: BrainCall, s: Snapshot, l: String): AskAnswer {
        if (s.isEmpty) return noData(l)
        val tone = tone(s, c.string("tone"))
        val g = goalFor(c, s)
        val f = s.forecast.freeToSpend
        val streak = runCatching { CheckIn.streak(s.ledger.events, s.profile, s.now) }.getOrDefault(emptyList()).reversed().takeWhile { it }.size
        val next = s.bills.flatMap { b -> b.occurrences(s.today, s.today.plusDays(30)).map { b to it } }.minByOrNull { it.second }
        val fix = s.forecast.fix
        val week = g?.let { com.againstdefault.bounceguard.engine.UserMoney.weekly((it.monthly - it.savedThisMonth).coerceAtLeast(0)) } ?: 0
        val free = rsW(f.value.coerceAtLeast(0)); val perDay = rsW(f.perDay)
        // one concrete action for this week, from the engines
        val action = when {
            fix != null -> t(l, "move ${rs(fix.amount)} from ${fix.from.bank} to ${fix.to.bank} by ${Answers.deadline(fix.deadline, l)}",
                "${Answers.deadline(fix.deadline, l)} లోపు ${fix.from.bank} నుంచి ${fix.to.bank} కి ${rs(fix.amount)} వేయండి",
                "${Answers.deadline(fix.deadline, l)} तक ${fix.from.bank} से ${fix.to.bank} में ${rs(fix.amount)} डालिए")
            g != null && week > 0 -> t(l, "put ${rsW(week)} into ${g.name} this Sunday", "ఈ ఆదివారం ${g.name} కోసం ${rsW(week)} పక్కన పెట్టండి", "इस रविवार ${g.name} के लिए ${rsW(week)} अलग रखिए")
            else -> t(l, "keep spending under $perDay a day", "రోజుకి $perDay లోపే ఖర్చు పెట్టండి", "रोज़ $perDay से कम खर्च कीजिए")
        }
        val pct = g?.let { GoalMath.percent(it) }
        val goalEn = g?.let { "${it.name} is $pct% done (${rsW(it.saved)} of ${rsW(it.target)})" }
        val goalTe = g?.let { "${it.name} $pct% పూర్తయింది (${rsW(it.target)} లో ${rsW(it.saved)})" }
        val goalHi = g?.let { "${it.name} $pct% पूरा हो गया (${rsW(it.target)} में से ${rsW(it.saved)})" }
        val billEn = next?.let { " ${it.first.name} ${rs(it.first.amount)} comes on ${wdm(it.second, l)}." } ?: ""
        val billTe = next?.let { " ${wdm(it.second, l)} న ${it.first.name} ${rs(it.first.amount)} ఉంది." } ?: ""
        val billHi = next?.let { " ${wdm(it.second, l)} को ${it.first.name} ${rs(it.first.amount)} है।" } ?: ""
        val kind = c.string("kind").orEmpty()
        val behind = kind == "goal_behind" || kind.startsWith("overspend")
        val catch = (if (kind.startsWith("overspend")) t(l, "Spending ran a bit high, and that's fixable. ", "ఖర్చు కొంచెం ఎక్కువైంది, సరిచేయొచ్చు. ", "खर्च थोड़ा ज़्यादा हुआ, ठीक हो सकता है। ") else "") +
            if (g != null && week > 0) t(l, "A bit behind on ${g.name}, and it's fixable: ${rsW(week)} a week gets you back. ",
                "${g.name} లో కొంచెం వెనకబడ్డారు, సరిచేయొచ్చు: వారానికి ${rsW(week)} పెడితే మళ్ళీ ట్రాక్ లోకి వస్తారు. ",
                "${g.name} में थोड़ा पीछे हैं, ठीक हो सकता है: हफ़्ते के ${rsW(week)} डालें तो वापस ट्रैक पर। ") else ""
        val body0 = when (l) {
            "te" -> when (tone) {
                "strict" -> "${goalTe?.let { "లెక్క ఇది: $it. " } ?: ""}${if (streak > 0) "వరుసగా $streak వారాలు ట్రాక్ లో ఉన్నారు. " else "ఈ వారం నుంచి ట్రాక్ లోకి రావాలి. "}జీతం వరకు $free మాత్రమే, రోజుకి $perDay దాటొద్దు.$billTe ఈ వారం సాకులు వద్దు: $action."
                "funny" -> "${goalTe?.let { "$it, గమ్యం దగ్గరకి వస్తోంది! " } ?: ""}${if (streak > 0) "$streak వారాల స్ట్రీక్, మీరు సూపర్ స్టార్! " else ""}జీతం వరకు $free, అంటే రోజుకి $perDay, ఒక్క రూపాయి ఎక్కువ కాదు.$billTe ఈ వారం మిషన్: $action."
                else -> "${goalTe?.let { "మీరు బాగా చేస్తున్నారు: $it. " } ?: "మీరు బాగానే ఉన్నారు. "}${if (streak > 0) "వరుసగా $streak వారాలు ట్రాక్ లో ఉన్నారు. " else ""}జీతం వరకు $free ఫ్రీగా ఉంది, రోజుకి $perDay.$billTe ఈ వారం ఒక్క పని: $action. చిన్న అడుగులే పెద్ద గమ్యం!"
            }
            "hi" -> when (tone) {
                "strict" -> "${goalHi?.let { "हिसाब ये है: $it। " } ?: ""}${if (streak > 0) "लगातार $streak हफ़्ते ट्रैक पर हैं। " else "इस हफ़्ते से ट्रैक पर आना है। "}सैलरी तक सिर्फ़ $free, रोज़ $perDay से ज़्यादा नहीं।$billHi इस हफ़्ते कोई बहाना नहीं: $action।"
                "funny" -> "${goalHi?.let { "$it, मंज़िल पास आ रही है! " } ?: ""}${if (streak > 0) "$streak हफ़्ते की स्ट्रीक, आप तो सुपरस्टार हैं! " else ""}सैलरी तक $free, यानी रोज़ $perDay, एक रुपया भी ज़्यादा नहीं।$billHi इस हफ़्ते का मिशन: $action।"
                else -> "${goalHi?.let { "आप बढ़िया कर रहे हैं: $it। " } ?: "आप ठीक चल रहे हैं। "}${if (streak > 0) "लगातार $streak हफ़्ते ट्रैक पर हैं। " else ""}सैलरी तक $free फ़्री हैं, रोज़ $perDay।$billHi इस हफ़्ते बस एक काम: $action। छोटे कदम, बड़ी मंज़िल!"
            }
            else -> when (tone) {
                "strict" -> "${goalEn?.let { "Facts: $it. " } ?: ""}${if (streak > 0) "$streak weeks on track in a row. " else "You're off track; fix it this week. "}$free free till salary, no more than $perDay a day.$billEn This week, no excuses: $action."
                "funny" -> "${goalEn?.let { "$it. Getting there! " } ?: ""}${if (streak > 0) "$streak-week streak, look at you go! " else ""}$free free till salary, that's $perDay a day, not a rupee more.$billEn Your mission this week: $action."
                else -> "${goalEn?.let { "You're doing well: $it. " } ?: "You're doing okay. "}${if (streak > 0) "$streak weeks on track in a row. " else ""}You have $free free till salary, $perDay a day.$billEn One thing this week: $action. Small steps, big wins!"
            }
        }
        // behind or overspent: no praise opener, one honest catch-up line first (numbers from the engines)
        val praise = listOf("You're doing well: ", "You're doing okay. ", "మీరు బాగా చేస్తున్నారు: ", "మీరు బాగానే ఉన్నారు. ", "आप बढ़िया कर रहे हैं: ", "आप ठीक चल रहे हैं। ", "Facts: ", "లెక్క ఇది: ", "हिसाब ये है: ")
        val body = if (behind && catch.isNotEmpty()) catch + praise.fold(body0) { b, p -> b.removePrefix(p) }
            .replace("look at you go! ", "").replace("మీరు సూపర్ స్టార్! ", "").replace("आप तो सुपरस्टार हैं! ", "") else body0
        val title = when (tone) { "strict" -> t(l, "No excuses", "సాకులు వద్దు", "कोई बहाना नहीं"); "funny" -> t(l, "Coach time!", "కోచ్ టైమ్!", "कोच टाइम!")
            else -> t(l, "You've got this", "మీరు చేయగలరు", "आप कर सकते हैं") }
        return AskAnswer(if (fix != null) AskAnswer.Tone.WARN else AskAnswer.Tone.GOOD, title, body, lang = l,
            chips = listOfNotNull(pct?.let { "${g.name} $it%" }, if (streak > 0) t(l, "$streak-week streak", "$streak వారాల స్ట్రీక్", "$streak हफ़्ते की स्ट्रीक") else null),
            action = when {
                fix != null -> t(l, "Fix it now", "ఇప్పుడే సరిచేయండి", "अभी ठीक करें") to "fix"
                kind == "salary_day" -> t(l, "Open salary plan", "జీతం ప్లాన్ చూడండి", "सैलरी प्लान खोलें") to "plan"
                else -> t(l, "Open goals", "గోల్స్ చూడండి", "गोल्स देखें") to "goals"
            })
    }

    // ---------------- set_profile / add_goal ----------------
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    private val TE_M = listOf("జనవరి", "ఫిబ్రవరి", "మార్చి", "ఏప్రిల్", "మే", "జూన్", "జూలై", "ఆగస్టు", "సెప్టెంబర్", "అక్టోబర్", "నవంబర్", "డిసెంబర్")
    private val HI_M = listOf("जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून", "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर")
    /** A month said in the question ("by June", "జూన్ కల్లా", "जून तक"), 0-based, or -1. */
    private fun monthIn(query: String): Int {
        val words = query.lowercase().split(Regex("""[^\p{L}\p{M}]+"""))
        words.forEach { w -> if (w.length >= 3) MONTHS.indexOf(w.take(3)).takeIf { it >= 0 && (w.length == 3 || w.startsWith(MONTHS[it])) }?.let { return it } }
        TE_M.forEachIndexed { i, n -> if (n in query) return i }; HI_M.forEachIndexed { i, n -> if (n in query) return i }
        return if ("फरवरी" in query) 1 else -1
    }

    /** Same fields Talk-to-Start saves (onboarding fromCall). */
    private fun profileValues(c: BrainCall): Map<String, Any?> = buildMap {
        c.number("age")?.let { put("age", it.toInt()) }; c.string("city")?.let { put("city", it) }; c.string("job")?.let { put("job", it) }
        c.number("dependants")?.let { put("dependants", it.toInt()) }; c.bool("health_ins")?.let { put("health_ins", it) }; c.bool("term_ins")?.let { put("term_ins", it) }
        c.bool("invests_monthly")?.let { put("invests_monthly", it) }; c.string("tone")?.takeIf { it in setOf("gentle", "strict", "funny") }?.let { put("tone", it) }
        c.string("language")?.takeIf { it in setOf("te", "hi", "en") }?.let { put("language", it) }
    }

    private fun profileChip(k: String, v: Any?, l: String): String {
        fun yn(b: Any?) = if (b == true) t(l, "yes", "ఉంది", "है") else t(l, "no", "లేదు", "नहीं")
        return when (k) {
            "age" -> t(l, "Age $v", "వయసు $v", "उम्र $v"); "city" -> "$v"
            "job" -> when (v) { "salaried" -> t(l, "Salaried", "జీతం ఉద్యోగం", "नौकरी"); "self_employed" -> t(l, "Self-employed", "సొంత వ్యాపారం", "अपना काम")
                "gig" -> t(l, "Gig work", "గిగ్ పని", "गिग काम"); "student" -> t(l, "Student", "విద్యార్థి", "छात्र"); "homemaker" -> t(l, "Homemaker", "గృహిణి", "गृहिणी"); else -> "$v" }
            "dependants" -> t(l, "$v depending on you", "మీ మీద $v మంది", "आप पर $v लोग"); "health_ins" -> t(l, "Health cover: ${yn(v)}", "హెల్త్ కవర్: ${yn(v)}", "हेल्थ कवर: ${yn(v)}")
            "term_ins" -> t(l, "Term cover: ${yn(v)}", "టర్మ్ కవర్: ${yn(v)}", "टर्म कवर: ${yn(v)}"); "invests_monthly" -> t(l, "Invests monthly: ${yn(v)}", "ప్రతి నెల పెట్టుబడి: ${yn(v)}", "हर महीने निवेश: ${yn(v)}")
            "tone" -> { val w = when (v) { "strict" -> t(l, "strict", "కఠినంగా", "सख़्त"); "funny" -> t(l, "funny", "సరదాగా", "मज़ेदार"); else -> t(l, "gentle", "మృదువుగా", "नरम") }; t(l, "Coach: $w", "కోచ్: $w", "कोच: $w") }; "language" -> when (v) { "te" -> "తెలుగు"; "hi" -> "हिंदी"; else -> "English" }
            else -> "$k: $v"
        }
    }

    fun setProfile(c: BrainCall, s: Snapshot, l: String): AskAnswer {
        val v = profileValues(c)
        if (v.isEmpty()) return info(l, "Tell me about you" to "For example: “I'm 27, salaried, in Hyderabad, 2 people depend on me”.",
            "మీ గురించి చెప్పండి" to "ఉదాహరణకి: “నా వయసు 27, ఉద్యోగం చేస్తాను, హైదరాబాద్ లో ఉంటాను”.", "अपने बारे में बताइए" to "जैसे: “मेरी उम्र 27 है, नौकरी करता हूँ, हैदराबाद में रहता हूँ”।")
        return AskAnswer(AskAnswer.Tone.INFO, t(l, "Save to your profile?", "మీ ప్రొఫైల్ లో సేవ్ చేయనా?", "प्रोफ़ाइल में सेव करूँ?"),
            v.entries.joinToString(" · ") { (k, x) -> profileChip(k, x, l) } + "\n" + t(l, "Your health check and coach use this.", "మీ హెల్త్ చెక్, కోచ్ దీన్ని వాడతాయి.", "आपकी हेल्थ चेक और कोच इसे इस्तेमाल करेंगे।"),
            lang = l, confirm = Pending.SetProfile(v))
    }

    fun addGoal(c: BrainCall, s: Snapshot, query: String, l: String): AskAnswer {
        val name = (c.string("name") ?: c.string("goal"))?.trim()?.replaceFirstChar { it.uppercase() }?.takeIf { it.isNotEmpty() } ?: t(l, "Goal", "గోల్", "गोल")
        if (s.profile.goals.size >= GoalMath.MAX_ACTIVE) return info(l, "3 goals already" to "You have ${GoalMath.MAX_ACTIVE} goals. Finish or remove one first; focus wins.",
            "ఇప్పటికే 3 గోల్స్" to "మీకు ఇప్పటికే ${GoalMath.MAX_ACTIVE} గోల్స్ ఉన్నాయి. ముందు ఒకటి పూర్తి చేయండి.", "पहले से 3 गोल" to "आपके पहले से ${GoalMath.MAX_ACTIVE} गोल हैं। पहले एक पूरा कीजिए।")
        val target = heardAmount(c, "target_amount", query) ?: return info(l, "How much for $name?" to "Say the amount and month, for example “$name ₹60,000 by June”.",
            "${Answers.localName(name, l)} కి ఎంత?" to "అమౌంట్, నెల చెప్పండి. ఉదాహరణకి: “జూన్ కల్లా ${Answers.localName(name, l)} కి ₹60,000”.", "${Answers.localName(name, l)} के लिए कितना?" to "रकम और महीना बोलिए। जैसे: “जून तक ${Answers.localName(name, l)} के लिए ₹60,000”।")
        val m = MONTHS.indexOf(c.string("by_date")?.take(3)?.lowercase()).takeIf { it >= 0 } ?: monthIn(query)
        val by = if (m >= 0) { var d = LocalDate.of(s.today.year, m + 1, 1); if (d.isBefore(s.today.withDayOfMonth(1))) d = d.plusYears(1); d.withDayOfMonth(d.lengthOfMonth()) }
            else s.today.plusMonths(6)
        val monthly = GoalMath.monthlyNeeded(Goal(name, target, 0, by, 0), s.today)
        val shown = Answers.localName(name, l)
        return AskAnswer(AskAnswer.Tone.INFO, t(l, "New goal: $name?", "కొత్త గోల్: $shown?", "नया गोल: $shown?"),
            t(l, "${rsW(target)} by ${dm(by, l)} ${by.year}: about ${rsW(monthly)} a month.", "${dm(by, l)} ${by.year} కల్లా ${rsW(target)}: నెలకి దాదాపు ${rsW(monthly)}.",
                "${dm(by, l)} ${by.year} तक ${rsW(target)}: हर महीने लगभग ${rsW(monthly)}।"), lang = l, confirm = Pending.AddGoal(name, target, by.toEpochDay()))
    }

    // ---------------- after Yes ----------------
    fun done(p: Pending, s: Snapshot, l: String): AskAnswer = when (p) {
        is Pending.LogCash -> { val f = s.forecast.freeToSpend
            AskAnswer(AskAnswer.Tone.GOOD, t(l, "Added ${rs(p.amount)} cash", "${rs(p.amount)} క్యాష్ రాశాను", "${rs(p.amount)} कैश लिख दिया"),
                t(l, "Free to spend is now ${rsW(f.value.coerceAtLeast(0))}, ${rsW(f.perDay)} a day till salary.", "ఇప్పుడు ఫ్రీ డబ్బు ${rsW(f.value.coerceAtLeast(0))}, జీతం వరకు రోజుకి ${rsW(f.perDay)}.",
                    "अब फ़्री पैसे ${rsW(f.value.coerceAtLeast(0))} हैं, सैलरी तक रोज़ ${rsW(f.perDay)}।") + "\n" +
                    step(s, l, "Log every cash spend like this; small ones add up.", "ప్రతి క్యాష్ ఖర్చు ఇలాగే చెప్పండి; చిన్నవే పెద్దవి అవుతాయి.", "हर कैश खर्च ऐसे ही बताइए; छोटे खर्च ही बड़े बनते हैं।"), lang = l) }
        is Pending.AddGoal -> { val g = s.profile.goals.firstOrNull { it.name == p.name }
            val monthly = g?.monthly ?: GoalMath.monthlyNeeded(Goal(p.name, p.target, 0, LocalDate.ofEpochDay(p.byEpochDay), 0), s.today)
            AskAnswer(AskAnswer.Tone.GOOD, t(l, "Goal added!", "గోల్ పెట్టాం!", "गोल जुड़ गया!"),
                t(l, "${p.name}: ${rsW(p.target)} by ${dm(LocalDate.ofEpochDay(p.byEpochDay), l)}, about ${rsW(monthly)} a month.",
                    "${p.name}: ${dm(LocalDate.ofEpochDay(p.byEpochDay), l)} కల్లా ${rsW(p.target)}, నెలకి దాదాపు ${rsW(monthly)}.",
                    "${p.name}: ${dm(LocalDate.ofEpochDay(p.byEpochDay), l)} तक ${rsW(p.target)}, हर महीने लगभग ${rsW(monthly)}।") + "\n" +
                    step(s, l, "Put ${rsW(com.againstdefault.bounceguard.engine.UserMoney.weekly(monthly))} aside this Sunday to start strong.",
                        "బలంగా మొదలుపెట్టడానికి ఈ ఆదివారం ${rsW(com.againstdefault.bounceguard.engine.UserMoney.weekly(monthly))} పక్కన పెట్టండి.",
                        "अच्छी शुरुआत के लिए इस रविवार ${rsW(com.againstdefault.bounceguard.engine.UserMoney.weekly(monthly))} अलग रखिए।"),
                lang = l, action = t(l, "Open goals", "గోల్స్ చూడండి", "गोल्स देखें") to "goals") }
        is Pending.SetProfile -> AskAnswer(AskAnswer.Tone.GOOD, t(l, "Saved", "సేవ్ చేశాను", "सेव कर दिया"),
            p.values.entries.joinToString(" · ") { (k, x) -> profileChip(k, x, l) } + "\n" +
                s.health.score?.let { t(l, "Your money health is now $it/100.", "మీ మనీ హెల్త్ ఇప్పుడు $it/100.", "आपकी मनी हेल्थ अब $it/100 है।") }.orEmpty(),
            lang = l, action = t(l, "See my health", "నా హెల్త్ చూడండి", "मेरी हेल्थ देखें") to "health")
        is Pending.PlanPot -> {
            val ch = p.choice ?: (s.profile.lockedPlan ?: PlanChoice()).let { if (p.pot == "goal") it.copy(goalPot = p.amount) else it.copy(bufferPot = p.amount) }
            val v = SalaryPlanner.plan(s, ch)
            val name = v?.pot(p.pot)?.let { potName(it, l) } ?: p.pot
            val rest = when {
                v == null -> ""
                v.free >= 0 -> "\n" + t(l, "Free to spend from this salary: ${rsW(v.free)}.", "ఈ జీతంలో ఫ్రీ డబ్బు: ${rsW(v.free)}.", "इस सैलरी में फ़्री पैसे: ${rsW(v.free)}।")
                else -> "\n" + t(l, "The bills are ${rs(v.gap)} more than the salary.", "బిల్లులు జీతం కంటే ${rs(v.gap)} ఎక్కువ.", "बिल सैलरी से ${rs(v.gap)} ज़्यादा हैं।")
            }
            AskAnswer(AskAnswer.Tone.GOOD, t(l, "Plan updated", "ప్లాన్ మార్చాను", "प्लान बदल दिया"),
                t(l, "$name pot: ${rsW(p.amount)}.", "$name పాట్: ${rsW(p.amount)}.", "$name हिस्सा: ${rsW(p.amount)}।") + rest,
                lang = l, action = t(l, "Open salary plan", "జీతం ప్లాన్ చూడండి", "सैलरी प्लान खोलें") to "plan")
        }
        is Pending.Reminder -> AskAnswer(AskAnswer.Tone.GOOD, t(l, "Reminder set", "రిమైండర్ పెట్టాను", "रिमाइंडर लग गया"),
            "“${p.text}”\n" + t(l, "I'll remind you ${whenText(p, l)}.", "${whenText(p, l)} గుర్తు చేస్తాను.", "${whenText(p, l)} याद दिलाऊँगा।"),
            lang = l, action = if (p.onSalary) t(l, "See reminders", "రిమైండర్లు చూడండి", "रिमाइंडर देखें") to "reminders" else null)
    }

    // ---------------- explain (anything else) ----------------
    private val METER_WORDS = listOf(
        MeterId.EMI to listOf("emi ratio", "emi/income", "emis / income", "emi income"), MeterId.RENT to listOf("rent ratio", "rent / income", "rent income"),
        MeterId.SAVINGS to listOf("saving", "సేవింగ్", "बचत"), MeterId.BUFFER to listOf("buffer", "emergency", "బఫర్", "बफ़र"),
        MeterId.BILLS to listOf("on time", "late fee", "bounce"), MeterId.INSURANCE to listOf("insurance", "ఇన్సూరెన్స్", "इंश्योरेंस", "cover"),
        MeterId.INVESTING to listOf("invest", "sip", "పెట్టుబడి", "निवेश"))

    fun explainOther(item: String, s: Snapshot, query: String, l: String): AskAnswer {
        val it0 = item.trim()
        // a bill by name
        s.bills.firstOrNull { b -> it0.isNotEmpty() && (b.name.lowercase().contains(it0) || it0.contains(b.name.lowercase()) || b.merchantKey.lowercase().contains(it0)) }?.let { b ->
            val sf = s.forecast.shortfalls.firstOrNull { it.bill.merchantKey == b.merchantKey }
            val kind = when (b.kind) { BillKind.EMI -> t(l, "a loan EMI", "లోన్ EMI", "लोन की EMI"); BillKind.SUBSCRIPTION -> t(l, "a subscription", "సబ్‌స్క్రిప్షన్", "सब्सक्रिप्शन")
                BillKind.RENT -> t(l, "rent", "అద్దె", "किराया"); BillKind.CARD -> t(l, "a card bill", "కార్డ్ బిల్", "कार्ड बिल"); BillKind.INSURANCE -> t(l, "an insurance premium", "ఇన్సూరెన్స్ ప్రీమియం", "इंश्योरेंस प्रीमियम")
                BillKind.SIP -> t(l, "an SIP", "SIP", "SIP"); BillKind.CHARGE -> t(l, "a bank charge", "బ్యాంక్ చార్జ్", "बैंक चार्ज"); else -> t(l, "a regular payment", "రెగ్యులర్ పేమెంట్", "नियमित पेमेंट") }
            val body = t(l, "${b.name} is $kind of ${rs(b.amount)} (${b.cadence.label}) from ${b.account?.bank ?: "your account"}. Next on ${wdm(b.nextDue, l)}.",
                "${b.name} అనేది ${b.account?.bank ?: "మీ అకౌంట్"} నుంచి కట్ అయ్యే ${rs(b.amount)} $kind. తర్వాత ${wdm(b.nextDue, l)} న.",
                "${b.name} ${b.account?.bank ?: "आपके अकाउंट"} से कटने वाला ${rs(b.amount)} का $kind है। अगली बार ${wdm(b.nextDue, l)} को।") + "\n" +
                (if (sf != null) step(s, l, "It is ${rs(sf.amount)} short; fix it before ${wdm(sf.due, l)}.", "దీనికి ${rs(sf.amount)} తక్కువ ఉంది; ${wdm(sf.due, l)} లోపు సరిచేయండి.", "इसमें ${rs(sf.amount)} कम हैं; ${wdm(sf.due, l)} से पहले ठीक कीजिए।")
                else step(s, l, "It's covered. Nothing to do.", "డబ్బు సరిపోతుంది. ఏమీ చేయక్కర్లేదు.", "पैसे पूरे हैं। कुछ करने की ज़रूरत नहीं।", plain = true))
            return AskAnswer(if (sf != null) AskAnswer.Tone.BAD else AskAnswer.Tone.INFO, b.name, body, lang = l,
                action = if (sf != null) t(l, "Fix it now", "ఇప్పుడే సరిచేయండి", "अभी ठीक करें") to "fix" else t(l, "See bills", "బిల్లులు చూడండి", "बिल देखें") to "bills")
        }
        // a health meter ("why is my buffer red?")
        val ql = (it0 + " " + query.lowercase())
        METER_WORDS.firstOrNull { (_, w) -> w.any { it in ql } }?.let { (id, _) -> s.health.meters.firstOrNull { it.id == id } }?.let { m ->
            return health(BrainCall("health_status", mapOf("meter" to METER_ARG.entries.first { it.value == m.id }.key)), s, l)
        }
        if ("health" in ql || "score" in ql || "హెల్త్" in ql || "हेल्थ" in ql) return health(BrainCall("health_status", emptyMap()), s, l)
        // a merchant seen in the bank SMS
        if (it0.length >= 3) {
            val up = it0.uppercase()
            val paid = s.ledger.txns.filter { it.direction == com.againstdefault.bounceguard.engine.Direction.OUT && it.counterparty.uppercase().contains(up) && !it.at.isBefore(s.now.minusDays(90).atZone(com.againstdefault.bounceguard.engine.IST).toInstant()) }
            if (paid.isNotEmpty()) {
                val name = Merchants.displayName(s.ledger.key(paid.last()))
                val last = paid.last().at.atZone(com.againstdefault.bounceguard.engine.IST).toLocalDate()
                return AskAnswer(AskAnswer.Tone.INFO, name,
                    t(l, "You paid $name ${paid.size} time${if (paid.size == 1) "" else "s"} in the last 90 days: ${rs(paid.sumOf { it.amount })} in all. Last on ${wdm(last, l)}.",
                        "గత 90 రోజుల్లో $name కి ${paid.size} సార్లు కట్టారు: మొత్తం ${rs(paid.sumOf { it.amount })}. చివరిగా ${wdm(last, l)} న.",
                        "पिछले 90 दिनों में $name को ${paid.size} बार पैसे दिए: कुल ${rs(paid.sumOf { it.amount })}। आख़िरी बार ${wdm(last, l)} को।"), lang = l,
                    action = t(l, "See bills", "బిల్లులు చూడండి", "बिल देखें") to "bills")
            }
        }
        return clarify(BrainCall("clarify", emptyMap()), l, it0)
    }

    // ---------------- clarify ----------------
    private fun example(fn: String, l: String): String? = when (fn) {
        "free_to_spend" -> t(l, "How much can I spend?", "ఎంత ఖర్చు పెట్టొచ్చు?", "कितना खर्च कर सकता हूँ?")
        "check_bill" -> t(l, "Is my bike EMI covered?", "బైక్ EMI కి బ్యాలెన్స్ సరిపోతుందా?", "बाइक EMI के लिए बैलेंस है?")
        "goal_status" -> t(l, "How is my goal going?", "నా గోల్ ఎలా ఉంది?", "मेरा गोल कैसा चल रहा है?")
        "health_status" -> t(l, "How is my money health?", "నా మనీ హెల్త్ ఎలా ఉంది?", "मेरी मनी हेल्थ कैसी है?")
        "list_bills" -> t(l, "Which bills are due this week?", "ఈ వారం ఏ బిల్లులు ఉన్నాయి?", "इस हफ़्ते कौन से बिल हैं?")
        "coach" -> t(l, "Motivate me", "నాకు మోటివేషన్ ఇవ్వు", "मुझे मोटिवेट करो")
        "salary_plan" -> t(l, "Show my salary plan", "నా జీతం ప్లాన్ చూపించు", "मेरा सैलरी प्लान दिखाओ")
        "bounce_status" -> t(l, "Did any payment bounce?", "ఏదైనా పేమెంట్ బౌన్స్ అయిందా?", "कोई पेमेंट बाउंस हुआ?")
        "what_if" -> t(l, "What if my salary is late?", "జీతం లేట్ అయితే?", "सैलरी लेट आए तो?")
        "check_spend" -> t(l, "Can I spend ₹2,000 today?", "ఈరోజు ₹2,000 ఖర్చు పెట్టొచ్చా?", "आज ₹2,000 खर्च कर सकता हूँ?")
        "log_cash" -> t(l, "₹200 cash on auto", "ఆటో కి ₹200 క్యాష్", "ऑटो पर ₹200 कैश")
        "add_reminder" -> t(l, "Remind me to pay rent tomorrow", "రేపు రెంట్ కట్టమని గుర్తు చేయి", "कल किराया भरने की याद दिलाना")
        else -> null
    }

    fun clarify(c: BrainCall, l: String, item: String? = null): AskAnswer {
        val fromModel = c.list("options").mapNotNull { o -> example(o, l) ?: o.takeIf { it.length > 6 && it.contains(' ') } }
        val opts = (fromModel + listOf("free_to_spend", "check_bill", "coach").mapNotNull { example(it, l) }).distinct().take(3)
        val head = item?.takeIf { it.isNotBlank() }?.let { t(l, "I don't see “$it” in your bills or payments. ", "మీ బిల్లుల్లో, పేమెంట్లలో “$it” కనపడలేదు. ", "आपके बिलों या पेमेंट में “$it” नहीं मिला। ") } ?: ""
        return AskAnswer(AskAnswer.Tone.INFO, t(l, "Did you mean…", "మీరు అడిగింది ఇదా…", "क्या आप ये पूछ रहे हैं…"),
            head + t(l, "Tap a question below, or ask again.", "కింద ఒక ప్రశ్న నొక్కండి, లేదా మళ్ళీ అడగండి.", "नीचे कोई सवाल दबाइए या फिर से पूछिए।"), lang = l, options = opts)
    }
}

/**
 * "How much did I spend on food?" (envelopes): the Money Brain has no per-category function, so when its call is a
 * general one (free_to_spend / clarify / explain / check_spend without an amount) and the question names a spending
 * category, the answer comes from the envelope numbers (engine Envelopes). Words only here; numbers from the engine.
 */
object CategoryAnswer {
    private val WORDS: Map<com.againstdefault.bounceguard.engine.Merchants.Category, List<String>> = mapOf(
        com.againstdefault.bounceguard.engine.Merchants.Category.FOOD to listOf("food", "eating", "swiggy", "zomato", "restaurant", "ఫుడ్", "తిండి", "భోజనం", "खाना", "फूड"),
        com.againstdefault.bounceguard.engine.Merchants.Category.GROCERY to listOf("grocer", "dmart", "kirana", "కిరాణా", "సరుకు", "గ్రోసరీ", "किराना", "राशन", "ग्रॉसरी"),
        com.againstdefault.bounceguard.engine.Merchants.Category.TRAVEL to listOf("travel", "auto", "cab", "uber", "ola", "rapido", "ప్రయాణ", "ఆటో", "ट्रैवल", "यात्रा", "ऑटो"),
        com.againstdefault.bounceguard.engine.Merchants.Category.FUEL to listOf("fuel", "petrol", "diesel", "పెట్రోల్", "పెట్రోలు", "पेट्रोल", "डीज़ल"),
        com.againstdefault.bounceguard.engine.Merchants.Category.SHOPPING to listOf("shopping", "amazon", "flipkart", "myntra", "షాపింగ్", "शॉपिंग"),
        com.againstdefault.bounceguard.engine.Merchants.Category.CASH to listOf("cash", "atm", "క్యాష్", "నగదు", "कैश", "नकद"),
        com.againstdefault.bounceguard.engine.Merchants.Category.VEHICLE to listOf("vehicle", "service", "వెహికల్", "बाइक सर्विस", "गाड़ी"),
    )

    private val LABELS = mapOf(com.againstdefault.bounceguard.engine.Merchants.Category.FOOD to "Food", com.againstdefault.bounceguard.engine.Merchants.Category.GROCERY to "Groceries",
        com.againstdefault.bounceguard.engine.Merchants.Category.TRAVEL to "Travel", com.againstdefault.bounceguard.engine.Merchants.Category.FUEL to "Fuel",
        com.againstdefault.bounceguard.engine.Merchants.Category.SHOPPING to "Shopping", com.againstdefault.bounceguard.engine.Merchants.Category.CASH to "Cash",
        com.againstdefault.bounceguard.engine.Merchants.Category.VEHICLE to "Vehicle")

    fun answer(callName: String, hasAmount: Boolean, q: String, s: com.againstdefault.bounceguard.engine.Snapshot, lang: String): AskAnswer? {
        val low = q.lowercase()
        // a "how much did I spend on X" question with no amount in it (so "spent 200 cash on auto" still logs cash)
        val asksHowMuch = listOf("how much", "spent on", "spend on", "spending on", "ఎంత", "कितना", "कितने", "कितनी").any { it in low }
        if (!asksHowMuch || Answers.amountsIn(q).isNotEmpty() || callName in setOf("log_cash", "record_transaction", "add_goal", "add_reminder", "set_profile")) return null
        val report = com.againstdefault.bounceguard.engine.Envelopes.of(s)
        val e = report.envelopes.firstOrNull { env ->
            WORDS[env.category].orEmpty().any { it in low } || com.againstdefault.bounceguard.ui.i18n.tr(env.label).lowercase().let { it.length > 2 && it in low }
        } ?: WORDS.entries.firstOrNull { (_, ws) -> ws.any { it in low } }?.key?.let { c ->
            // a category with no spending at all: say ₹0 rather than guess
            com.againstdefault.bounceguard.engine.Envelope(c, LABELS[c] ?: "Other spending", 0L, null)
        } ?: return null
        val name = when (lang) { "te" -> com.againstdefault.bounceguard.ui.i18n.Te.map[e.label] ?: e.label; "hi" -> com.againstdefault.bounceguard.ui.i18n.Hi.map[e.label] ?: e.label; else -> e.label }
        val spent = Answers.rsW(e.spent)
        val usual = e.usual
        val title = Answers.t(lang, "$name: $spent this month", "$name: ఈ నెల $spent", "$name: इस महीने $spent")
        val body = if (usual == null) Answers.t(lang, "No earlier months to compare yet.", "పోల్చడానికి పాత నెలలు ఇంకా లేవు.", "तुलना के लिए पिछले महीने अभी नहीं हैं।")
            else if (e.spent <= usual) Answers.t(lang, "Usually ${Answers.rsW(usual)} a month, so ${Answers.rsW(usual - e.spent)} left. Nice.",
                "మామూలుగా నెలకు ${Answers.rsW(usual)}, ఇంకా ${Answers.rsW(usual - e.spent)} మిగిలింది. బాగుంది.",
                "आम तौर पर महीने में ${Answers.rsW(usual)}, तो ${Answers.rsW(usual - e.spent)} बाकी है। बढ़िया।")
            else Answers.t(lang, "Usually ${Answers.rsW(usual)} a month: ${Answers.rsW(e.spent - usual)} over. Go slow till salary.",
                "మామూలుగా నెలకు ${Answers.rsW(usual)}: ${Answers.rsW(e.spent - usual)} ఎక్కువ. జీతం వరకు నెమ్మదిగా.",
                "आम तौर पर महीने में ${Answers.rsW(usual)}: ${Answers.rsW(e.spent - usual)} ज़्यादा। सैलरी तक धीरे चलें।")
        val tone = if (usual != null && e.spent > usual) AskAnswer.Tone.WARN else AskAnswer.Tone.GOOD
        return AskAnswer(tone, title, body, lang = if (lang == "te" || lang == "hi") lang else "en",
            action = Answers.t(lang, "See envelopes", "ఎన్వలప్‌లు చూడండి", "लिफ़ाफ़े देखें") to "envelopes")
    }
}
