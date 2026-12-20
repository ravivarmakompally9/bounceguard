package com.againstdefault.bounceguard.ui.i18n

import java.util.Locale

/**
 * One language for the whole app (user decision, 20 Dec): the onboarding choice — English, Telugu or Hindi — sets
 * every screen. Screens write English and wrap it in [tr]; the tables in [Te] and [Hi] give the translation, and
 * anything missing falls back to English. Numbers are passed as {0}, {1}… so they are never part of a translation.
 * Sentences the engine builds with numbers inside (health meters, "3 things to do") are matched by [PATTERNS], and
 * long engine texts are translated piece by piece (" · " parts, then sentences). The engine itself stays English.
 * The Telugu and Hindi still need a native speaker's check.
 */
object I18n {
    /** "en", "te" or "hi". Set by the app shell from the onboarding choice before the screens draw. */
    @Volatile var lang: String = "en"

    val locale: Locale get() = when (lang) { "te" -> Locale.forLanguageTag("te-IN"); "hi" -> Locale.forLanguageTag("hi-IN"); else -> Locale.ENGLISH }

    private const val A = "(−?₹[\\d,]+(?:\\.\\d+)?)"
    private const val P = "([-−]?\\d+%)"
    private const val N = "(\\d+(?:\\.\\d+)?)"

    /** Engine texts with numbers or names inside, translated by their fixed part. Key = the table entry. */
    internal val PATTERNS: List<Pair<Regex, String>> = listOf(
        "Credit card (.+)" to "Credit card {0}",
        "$A of $A = $P" to "{0} of {1} = {2}",
        "(.+) = $P of your income\\." to "{0} = {1} of your income.",
        "Rent is $P of income\\." to "Rent is {0} of income.",
        "$P a month \\(3-month average\\)" to "{0} a month (3-month average)",
        "$N months" to "{0} months",
        "target $N months" to "target {0} months",
        "You kept about $A a month out of $A over the last 3 months\\." to "You kept about {0} a month out of {1} over the last 3 months.",
        "You spent about $A a month more than came in over the last 3 months\\." to "You spent about {0} a month more than came in over the last 3 months.",
        "Your balances \\($A\\) cover about $N months of your usual spending \\(about $A\\)\\." to "Your balances ({0}) cover about {1} months of your usual spending (about {2}).",
        "(\\d+) bounce in 3 months \\((.+)\\)" to "{0} bounce in 3 months ({1})",
        "(\\d+) late fee in 3 months" to "{0} late fee in 3 months",
        "(\\d+) people depend on you, so you need health and term cover\\." to "{0} people depend on you, so you need health and term cover.",
        "(\\d+) people depend on you\\." to "{0} people depend on you.",
        "SIP $A for (3\\+|\\d+) months" to "SIP {0} for {1} months",
        "Keep $A more in (.+) this month\\." to "Keep {0} more in {1} this month.",
        "Put aside 10% of salary this month: $A\\." to "Put aside 10% of salary this month: {0}.",
        "(.+?) $A" to "{0} {1}",
    ).map { (re, key) -> Regex(re) to key }

    private val SENTENCE = Regex("(?<=[.!?]) (?=[A-Z0-9₹])")
    private val DAY_MONTH = Regex("(\\d{1,2}) (Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)")
    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    /** English texts with no translation, logged once each (debug check that the whole app follows the language). */
    private val missed = java.util.Collections.synchronizedSet(HashSet<String>())

    private fun table(): Map<String, String>? = when (lang) { "te" -> Te.map; "hi" -> Hi.map; else -> null }

    fun t(en: String, args: Array<out Any?>): String {
        val table = table()
        var s = if (table == null) en else look(en, table, 0) ?: en.also { miss(it) }
        args.forEachIndexed { i, a -> s = s.replace("{$i}", a.toString()) }
        return if (lang == "te") unglue(s) else s
    }

    /** Telugu: "5 డిసెం" + "న" would read "5 డిసెంన"; keep a space between a date's month and the word after it. */
    private val teDate: Regex by lazy {
        val te = Locale.forLanguageTag("te-IN")
        val names = java.time.Month.values().flatMap { m -> listOf(java.time.format.TextStyle.FULL, java.time.format.TextStyle.SHORT).map { m.getDisplayName(it, te) } }
            .distinct().sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        val days = java.time.DayOfWeek.values().joinToString("|") { Regex.escape(it.getDisplayName(java.time.format.TextStyle.FULL, te)) }
        Regex("(\\d{1,2} (?:$names)|(?:$days))(?=[\u0C00-\u0C7F])")
    }
    internal fun unglue(s: String) = if (s.none { it in '\u0C00'..'\u0C7F' }) s else teDate.replace(s, "$1 ")

    /** The translation of [en], or null when nothing matches. */
    internal fun look(en: String, table: Map<String, String>, depth: Int): String? {
        if (en.isBlank() || !en.any { it in 'A'..'Z' || it in 'a'..'z' }) return en
        table[en]?.let { return it }
        if (depth > 4) return null
        // a word in a sentence ("bike", "health") may be listed capitalised
        table[en.replaceFirstChar { it.uppercase() }]?.let { return it }
        DAY_MONTH.matchEntire(en)?.let { m ->
            val d = java.time.LocalDate.of(2027, MONTHS.indexOf(m.groupValues[2]) + 1, 1)
            return "${m.groupValues[1]} ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, locale)}"
        }
        for ((re, key) in PATTERNS) {
            val m = re.matchEntire(en) ?: continue
            val tpl = table[key] ?: continue
            var out = tpl
            m.groupValues.drop(1).forEachIndexed { i, g -> out = out.replace("{$i}", part(g, table, depth)) }
            return out
        }
        for (sep in listOf(" · ", " + ", ", ")) if (sep in en) {
            val parts = en.split(sep).map { look(it, table, depth + 1) }
            if (parts.all { it != null }) return parts.joinToString(sep)
        }
        val sentences = en.split(SENTENCE)
        if (sentences.size > 1) {
            val parts = sentences.map { look(it, table, depth + 1) }
            if (parts.all { it != null }) return parts.joinToString(" ")
        }
        return null
    }

    private fun part(g: String, table: Map<String, String>, depth: Int) = look(g, table, depth + 1) ?: g.also { miss(it) }

    private fun miss(en: String) {
        if (lang == "en" || !en.any { it in 'a'..'z' } || !missed.add(en)) return
        runCatching { android.util.Log.w("I18N_MISS", "[$lang] $en") }
    }
}

/** Translate an English screen text into the app language; {0}, {1}… are filled from [args]. */
fun tr(en: String, vararg args: Any?): String = I18n.t(en, args)
