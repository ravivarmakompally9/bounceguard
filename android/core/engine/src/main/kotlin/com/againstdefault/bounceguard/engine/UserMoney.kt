package com.againstdefault.bounceguard.engine

import java.time.LocalDate

/**
 * Money facts the user tells us (Bills tab → "Add a bill", Goals tab → money profile). They feed the same
 * forecast as the bills found in SMS. Amounts are whole rupees typed or read by a plain parser, never by the AI.
 */
data class UserBill(
    val id: Long,
    val name: String,
    val kind: BillKind,
    val amount: Paise,
    /** Day of the month it is paid (1–31; short months use their last day). */
    val day: Int,
    /** The account that pays it; without one the bill still counts in free-to-spend but not in an account's line. */
    val account: AccountRef?,
    /** The day it was added: the first due date is the first [day] on or after this. */
    val addedOn: LocalDate,
) {
    val key: String get() = "YOU:$id"

    /** The first due date on or after [from]. */
    fun dueOnOrAfter(from: LocalDate): LocalDate {
        val inMonth = from.withDayOfMonth(minOf(day, from.lengthOfMonth()))
        if (!inMonth.isBefore(from)) return inMonth
        val next = from.plusMonths(1)
        return next.withDayOfMonth(minOf(day, next.lengthOfMonth()))
    }

    fun toBill(): Bill = Bill(name, key, kind, account, amount, Cadence.MONTHLY, dueOnOrAfter(addedOn), null)
}

/** The salary the user told us, used only when no salary is found in the SMS. */
data class StatedSalary(val amount: Paise, val day: Int, val account: AccountRef?)

/** How the user likes to save (money profile). */
enum class SavingStyle(val label: String, val line: String) {
    SALARY_DAY("On salary day", "Set money aside the day salary comes"),
    SIP("SIP / auto-invest", "A fixed amount goes out automatically every month"),
    WEEKLY("A little every week", "Put something aside every Sunday"),
    LEFTOVER("Whatever is left", "Save what's left at the end of the month"),
}

object UserMoney {
    /** A monthly amount as a weekly one (a month is about 4.3 weeks), rounded up to ₹10. */
    fun weekly(monthly: Paise): Paise = ((monthly * 10 / 43 + 999) / 1000) * 1000

    /** Two bills are the same if the amount is within 5% and the due day within 3 days (across month ends). */
    fun sameBill(amount: Paise, day: Int, otherAmount: Paise, otherDay: Int): Boolean {
        if (otherAmount <= 0) return false
        val close = kotlin.math.abs(amount - otherAmount) * 20 <= otherAmount
        val d = kotlin.math.abs(day - otherDay)
        return close && minOf(d, 31 - d) <= 3
    }
}

/**
 * Reads a typed or spoken sentence like "laptop EMI 2,500 on the 10th" or "rent 12k every 1st" into a draft the
 * user checks before saving. Plain word rules; the AI is not involved.
 */
object BillSentence {
    data class Draft(val name: String?, val amount: Long?, val day: Int?, val kind: BillKind)

    private val DAY = Regex("""(?:on|every|by|date|due)?\s*(?:the\s+)?(\d{1,2})\s*(st|nd|rd|th|తేదీ|तारीख)\b""", RegexOption.IGNORE_CASE)
    private val DAY_PLAIN = Regex("""\b(?:on|every|date|due on)\s+(?:the\s+)?(\d{1,2})\b""", RegexOption.IGNORE_CASE)
    private val STOP = setOf("on", "every", "the", "by", "date", "due", "is", "my", "a", "of", "for", "rs", "inr", "rupees", "month", "monthly",
        "per", "add", "pay", "paying", "i", "have", "to", "st", "nd", "rd", "th", "each", "and")

    fun parse(text: String): Draft {
        var t = text.trim()
        // the day first, so "on the 10th" is never read as ₹10
        val dm = DAY.find(t) ?: DAY_PLAIN.find(t)
        val day = dm?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..31 }
        if (dm != null) t = t.removeRange(dm.range)
        val amount = RuleRouter.amount(t)?.takeIf { it > 0 }
        val low = t.lowercase()
        val kind = when {
            listOf("emi", "loan").any { it in low } -> BillKind.EMI
            "rent" in low || "అద్దె" in low || "किराया" in low -> BillKind.RENT
            listOf("netflix", "spotify", "prime", "hotstar", "youtube", "subscription", "ott", "gym").any { it in low } -> BillKind.SUBSCRIPTION
            "card" in low -> BillKind.CARD
            listOf("insurance", "premium", "lic", "policy").any { it in low } -> BillKind.INSURANCE
            listOf("sip", "mutual fund", "invest").any { it in low } -> BillKind.SIP
            else -> BillKind.OTHER
        }
        val words = low.replace(Regex("""(₹|rs\.?|inr)?\s*\d[\d,.]*\s*(k|l|lakh|lakhs|thousand)?\b"""), " ")
            .split(Regex("""[^\p{L}]+""")).filter { it.isNotBlank() && it !in STOP }
        val name = words.joinToString(" ") { w -> if (w == "emi" || w == "sip" || w == "lic") w.uppercase() else w.replaceFirstChar { it.uppercase() } }
            .ifBlank { null }
        return Draft(name, amount, day, kind)
    }
}
