package com.againstdefault.bounceguard.engine

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** "Can I spend this?" (build spec 12.3.2). The yes/no always comes from the forecast, never from the AI. */
data class SpendVerdict(
    val kind: Kind,
    val amount: Paise,
    val on: LocalDate,
    val account: AccountRef,
    /** Not now: the bill that would fall short and by how much. */
    val shortBill: Shortfall? = null,
    /** Yes, but: how many weeks the first goal moves back. */
    val goal: Goal? = null,
    val goalWeeks: Int? = null,
    /** First day the same purchase gets "Yes" (null if none within 35 days). */
    val earliestSafe: LocalDate? = null,
) { enum class Kind { YES, YES_BUT, NOT_NOW } }

object SpendCheck {
    /** "today" / "tomorrow" / "this_week" / "after_salary" / "next_month" → a date. */
    fun dayFor(whenWord: String?, today: LocalDate, salary: Salary?): LocalDate = when (whenWord) {
        "tomorrow" -> today.plusDays(1)
        "after_salary" -> salary?.nextDate(today) ?: today.withDayOfMonth(1).plusMonths(1)
        "next_month" -> today.withDayOfMonth(1).plusMonths(1)
        else -> today
    }

    /** The account money usually leaves from: the one with the most everyday spending, else the biggest balance. */
    fun spendingAccount(s: Snapshot, named: String?): AccountRef? {
        val planned = s.forecast.lines.keys
        named?.let { n -> planned.firstOrNull { it.bank.equals(n, ignoreCase = true) }?.let { return it } }
        return planned.maxWithOrNull(compareBy<AccountRef>({ s.billEngine.dailySpend(s.today, it) }, { s.ledger.latestBalance[it]?.amount ?: 0 }))
    }

    fun check(s: Snapshot, amount: Paise, whenWord: String?, fromAccount: String?): SpendVerdict? {
        val acct = spendingAccount(s, fromAccount) ?: return null
        val day = dayFor(whenWord, s.today, s.salary)
        val v = verdictOn(s, acct, amount, day)
        val safe = if (v.kind == SpendVerdict.Kind.YES) day else
            (0..s.forecast.horizonDays).asSequence().map { s.today.plusDays(it.toLong()) }.filter { !it.isBefore(day) }
                .firstOrNull { verdictOn(s, acct, amount, it).kind == SpendVerdict.Kind.YES }
        return v.copy(earliestSafe = safe)
    }

    private fun shortfallsOn(s: Snapshot, a: AccountRef, line: List<DayPoint>): List<Shortfall> {
        val buffer = s.profile.safetyBuffer
        return s.bills.filter { it.account == a }.flatMap { b ->
            b.occurrences(s.today, s.forecast.end).mapNotNull { due ->
                val before = line.lastOrNull { !it.date.isAfter(due.minusDays(1)) }?.balance ?: line.first().balance
                val amt = b.amount + buffer - before
                if (amt > 0) Shortfall(b, a, due, before, amt) else null
            }
        }.sortedBy { it.due }
    }

    private fun verdictOn(s: Snapshot, acct: AccountRef, amount: Paise, day: LocalDate): SpendVerdict {
        val before = shortfallsOn(s, acct, s.forecast.lines[acct]!!).associateBy { it.bill.merchantKey to it.due }
        val after = shortfallsOn(s, acct, s.forecast.project(acct, listOf(day to -amount)))
        // a bill newly short, or shorter than before, because of this purchase
        val hurt = after.firstOrNull { sf -> !sf.due.isBefore(day) && (before[sf.bill.merchantKey to sf.due]?.amount ?: 0) < sf.amount }
        if (hurt != null) return SpendVerdict(SpendVerdict.Kind.NOT_NOW, amount, day, acct, shortBill = hurt)
        // spending before salary comes out of free-to-spend; past it, it eats goal money
        val f = s.forecast.freeToSpend
        val beforeSalary = f.nextSalary == null || day.isBefore(f.nextSalary)
        if (beforeSalary && amount > f.value) {
            val g = s.profile.goals.firstOrNull()
            val weeks = g?.takeIf { it.monthly > 0 }?.let { Math.ceil((amount - f.value.coerceAtLeast(0)) / (it.monthly / 4.3)).toInt() }
            return SpendVerdict(SpendVerdict.Kind.YES_BUT, amount, day, acct, goal = g, goalWeeks = weeks)
        }
        return SpendVerdict(SpendVerdict.Kind.YES, amount, day, acct)
    }

    fun daysBetween(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b)
}
