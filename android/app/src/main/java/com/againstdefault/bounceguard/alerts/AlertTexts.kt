package com.againstdefault.bounceguard.alerts

import com.againstdefault.bounceguard.engine.Fix
import com.againstdefault.bounceguard.engine.Money
import com.againstdefault.bounceguard.engine.Profile
import com.againstdefault.bounceguard.engine.Shortfall
import java.time.DayOfWeek
import java.time.LocalDateTime

/**
 * Fixed alert templates in Telugu, Hindi and English (spec 11.4: "Alert and call text come from templates;
 * the numbers come from the engine"). Telugu and Hindi lines still need a native-speaker check.
 */
object AlertTexts {
    val languages = listOf("te", "hi", "en")
    val languageNames = listOf("తెలుగు", "हिंदी", "English")

    internal val te = mapOf(DayOfWeek.MONDAY to "సోమవారం", DayOfWeek.TUESDAY to "మంగళవారం", DayOfWeek.WEDNESDAY to "బుధవారం",
        DayOfWeek.THURSDAY to "గురువారం", DayOfWeek.FRIDAY to "శుక్రవారం", DayOfWeek.SATURDAY to "శనివారం", DayOfWeek.SUNDAY to "ఆదివారం")
    internal val hi = mapOf(DayOfWeek.MONDAY to "सोमवार", DayOfWeek.TUESDAY to "मंगलवार", DayOfWeek.WEDNESDAY to "बुधवार",
        DayOfWeek.THURSDAY to "गुरुवार", DayOfWeek.FRIDAY to "शुक्रवार", DayOfWeek.SATURDAY to "शनिवार", DayOfWeek.SUNDAY to "रविवार")
    internal fun en(d: DayOfWeek) = d.name.lowercase().replaceFirstChar { it.uppercase() }

    private fun billName(label: String, lang: String): String = when (lang) {
        "te" -> label.replace("Bike", "బైక్").replace("Phone", "ఫోన్").replace("Health insurance", "హెల్త్ ఇన్సూరెన్స్").replace("Credit card", "క్రెడిట్ కార్డ్")
        "hi" -> label.replace("Bike", "बाइक").replace("Phone", "फ़ोन").replace("Health insurance", "हेल्थ इंश्योरेंस").replace("Credit card", "क्रेडिट कार्ड")
        else -> label.replaceFirstChar { it.lowercase() }.let { if (it.startsWith("credit")) it else it }
    }

    private fun hour12(t: LocalDateTime) = (t.hour % 12).let { if (it == 0) 12 else it }

    /** The spoken call line. */
    fun call(lang: String, p: Profile, s: Shortfall, f: Fix?): String {
        val amt = Money.format(s.bill.amount); val short = Money.format(s.amount)
        val acct = s.account.bank
        val from = f?.from?.bank
        val dl = f?.deadline
        return when (lang) {
            "te" -> buildString {
                append("${p.nameTe ?: p.name}, మీ ${billName(s.bill.name, lang)} $amt ${te[s.due.dayOfWeek]} ఉంది. $acct లో $short తక్కువ ఉంది.")
                if (from != null && dl != null) append(" ${te[dl.dayOfWeek]} సాయంత్రం ${hour12(dl)} లోపు $from నుండి పంపండి.")
            }
            "hi" -> buildString {
                append("${p.nameHi ?: p.name}, आपकी ${billName(s.bill.name, lang)} $amt ${hi[s.due.dayOfWeek]} को है। $acct में $short कम हैं।")
                if (from != null && dl != null) append(" ${hi[dl.dayOfWeek]} शाम ${hour12(dl)} बजे तक $from से भेज दीजिए।")
            }
            else -> buildString {
                append("${p.name}, your ${billName(s.bill.name, lang)} of $amt is on ${en(s.due.dayOfWeek)}. $acct is $short short.")
                if (from != null && dl != null) append(" Move it from $from by ${en(dl.dayOfWeek)} ${hour12(dl)} ${if (dl.hour < 12) "am" else "pm"}.")
            }
        }
    }

    /** Notification title + text. */
    fun notification(lang: String, s: Shortfall, f: Fix?): Pair<String, String> {
        val short = Money.format(s.amount); val acct = s.account.bank
        return when (lang) {
            "te" -> "$acct లో $short తక్కువ · ${billName(s.bill.name, lang)}" to
                (f?.let { "${te[it.deadline.dayOfWeek]} సాయంత్రం ${hour12(it.deadline)} లోపు ${it.from.bank} నుండి ${Money.format(it.amount)} పంపండి." } ?: "ఏ బిల్లు ముందు కట్టాలో చూడండి.")
            "hi" -> "$acct में $short कम · ${billName(s.bill.name, lang)}" to
                (f?.let { "${hi[it.deadline.dayOfWeek]} शाम ${hour12(it.deadline)} बजे तक ${it.from.bank} से ${Money.format(it.amount)} भेजें।" } ?: "देखें कौन सा बिल पहले भरना है।")
            else -> "$acct is $short short for ${s.bill.name}" to
                (f?.let { "Move ${Money.format(it.amount)} from ${it.from.bank} to $acct by ${en(it.deadline.dayOfWeek)} ${hour12(it.deadline)} pm." } ?: "See which bill to keep first.")
        }
    }

    /** Share card: no balances, no transactions (spec 11.3.5). */
    /** The Share status line: only the amount, the account and the day (no balances, no bill details). */
    fun share(lang: String, s: Shortfall, f: Fix?): String {
        val amt = Money.format(f?.amount ?: s.amount); val acct = s.account.bank
        val d = (f?.deadline?.dayOfWeek ?: s.due.minusDays(1).dayOfWeek)
        return when (lang) {
            "te" -> "స్థితి: ${te[d]} లోపు నా $acct ఖాతాలో $amt కావాలి."
            "hi" -> "स्थिति: ${hi[d]} तक मेरे $acct खाते में $amt चाहिए।"
            else -> "Status: I need $amt in my $acct account by ${en(d)}."
        }
    }
}
