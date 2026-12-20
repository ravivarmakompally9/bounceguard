package com.againstdefault.bounceguard.engine

/**
 * One action the Money Brain asked for, e.g. check_spend(amount=15000, when="after_salary").
 * The model only names the action and its values; the engines compute every number.
 */
data class BrainCall(val name: String, val args: Map<String, Any?>) {
    fun string(k: String): String? = args[k] as? String
    fun number(k: String): Double? = when (val v = args[k]) { is Number -> v.toDouble(); is String -> v.toDoubleOrNull(); else -> null }
    /** Rupees as exact paise. */
    fun paise(k: String): Paise? = number(k)?.let { Math.round(it * 100) }
    fun bool(k: String): Boolean? = args[k] as? Boolean
    @Suppress("UNCHECKED_CAST") fun list(k: String): List<String> = (args[k] as? List<Any?>)?.mapNotNull { it as? String } ?: emptyList()

    companion object {
        /** Every function the app knows (build spec 7.4). Anything else from the model is ignored. */
        val KNOWN = setOf(
            "set_profile", "add_goal", "health_status", "explain", "check_bill", "list_bills", "bounce_status", "free_to_spend",
            "check_spend", "what_if", "log_cash", "salary_plan", "add_reminder", "goal_status", "record_transaction", "coach", "clarify",
        )

        /**
         * Reads FunctionGemma output: <start_function_call>call:name{key:value,...}<end_function_call>.
         * Strings are wrapped in <escape>…<escape>; numbers, true/false and [lists] are plain. Returns null if unreadable.
         */
        fun parse(text: String): BrainCall? {
            val m = Regex("""call:(\w+)\{""").find(text) ?: return null
            val name = m.groupValues[1]
            if (name !in KNOWN) return null
            val p = P(text, m.range.last + 1)
            val args = LinkedHashMap<String, Any?>()
            runCatching {
                while (p.i < text.length && text[p.i] != '}') {
                    val key = Regex("""\w+""").find(text, p.i)?.takeIf { it.range.first == p.i } ?: break
                    p.i = key.range.last + 1
                    if (text.getOrNull(p.i) != ':') break
                    p.i++
                    args[key.value] = p.value()
                    if (text.getOrNull(p.i) == ',') p.i++
                }
            }
            return BrainCall(name, args)
        }

        private const val ESC = "<escape>"

        private class P(val s: String, var i: Int) {
            fun value(): Any? {
                if (s.startsWith(ESC, i)) {
                    val end = s.indexOf(ESC, i + ESC.length)
                    val v = s.substring(i + ESC.length, end); i = end + ESC.length; return v
                }
                if (s[i] == '[') {
                    i++
                    val out = mutableListOf<Any?>()
                    while (i < s.length && s[i] != ']') { out += value(); if (s.getOrNull(i) == ',') i++ }
                    i++; return out
                }
                val start = i
                while (i < s.length && s[i] != ',' && s[i] != '}' && s[i] != ']') i++
                val raw = s.substring(start, i).trim()
                return when {
                    raw == "true" -> true
                    raw == "false" -> false
                    raw.toLongOrNull() != null -> raw.toLong()
                    raw.toDoubleOrNull() != null -> raw.toDouble()
                    else -> raw
                }
            }
        }
    }
}
