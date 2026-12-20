package com.againstdefault.bounceguard.engine

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

data class DayPoint(val date: LocalDate, val balance: Paise)

data class Shortfall(val bill: Bill, val account: AccountRef, val due: LocalDate, val balanceDayBefore: Paise, val amount: Paise)

data class Fix(
    val shortfall: Shortfall,
    val from: AccountRef, val to: AccountRef, val amount: Paise,
    val deadline: LocalDateTime,
    val fromBalance: Paise, val toBalance: Paise,
    /** null = no monthly average entered for the source account. */
    val keepsMab: Boolean?, val mab: Paise?,
)

/** When no account has enough: what to keep paying first (spec 11.3.4). */
data class Triage(val shortBy: Paise, val order: List<Bill>)

data class FreeToSpend(
    val balances: Paise, val billsBeforeSalary: Paise, val goalThisMonth: Paise, val buffer: Paise,
    /** Locked Salary-Day Plan buffer pot (spec 13.3: locked pots are removed from free-to-spend). */
    val lockedPots: Paise = 0,
    val value: Paise, val daysToSalary: Int, val perDay: Paise, val usualDaily: Paise, val nextSalary: LocalDate?,
) {
    enum class Colour { GREEN, AMBER, RED }
    val colour: Colour get() = when { value <= 0 -> Colour.RED; perDay >= usualDaily -> Colour.GREEN; else -> Colour.AMBER }
    /** How many days the usual pace lasts (Home runway bar). */
    val runwayDays: Int get() = if (usualDaily <= 0) daysToSalary else minOf(daysToSalary, (value / usualDaily).toInt().coerceAtLeast(0))
}

/** Forecast engine (spec 11.3.2), the fix (11.3.3), triage (11.3.4) and free-to-spend (12.3.1). */
class ForecastEngine(
    private val ledger: Ledger,
    private val billsEngine: BillEngine,
    private val profile: Profile,
    private val today: LocalDate,
    val horizonDays: Int = 35,
) {
    private val bills get() = billsEngine.bills
    private val salary get() = billsEngine.salary
    private val buffer get() = profile.safetyBuffer
    val end: LocalDate = today.plusDays(horizonDays.toLong())

    private val planned = ledger.accounts.filter { it !in profile.notMineToPlan && ledger.latestBalance[it] != null }
    private val daily = planned.associateWith { billsEngine.dailySpend(today, it) }

    /** Projected balance for each day, today..today+35. [extra] = money moved in (+) or out (−) from a date. */
    fun project(account: AccountRef, extra: List<Pair<LocalDate, Paise>> = emptyList()): List<DayPoint> {
        val start = ledger.latestBalance[account]?.amount ?: return emptyList()
        val dues = bills.filter { it.account == account }.flatMap { b -> b.occurrences(today, end).map { it to b.amount } }
        val sal = salary?.takeIf { it.account == account && it.reliable }
        val salDates = sal?.let { s -> generateSequence(s.nextDate(today)) { d -> d.plusMonths(1).withDayOfMonth(minOf(s.usualDay, d.plusMonths(1).lengthOfMonth())) }.takeWhile { !it.isAfter(end) }.toList() } ?: emptyList()
        val perDay = daily[account] ?: 0
        return (0..horizonDays).map { i ->
            val d = today.plusDays(i.toLong())
            var bal = start - perDay * i
            bal -= dues.filter { !it.first.isAfter(d) }.sumOf { it.second }
            bal += salDates.count { !it.isAfter(d) } * (sal?.amount ?: 0)
            bal += extra.filter { !it.first.isAfter(d) }.sumOf { it.second }
            DayPoint(d, bal)
        }
    }

    val lines: Map<AccountRef, List<DayPoint>> by lazy { planned.associateWith { project(it) } }

    private fun balanceOn(line: List<DayPoint>, d: LocalDate): Paise =
        line.lastOrNull { !it.date.isAfter(d) }?.balance ?: line.first().balance

    /** shortfall(bill) = bill + safety buffer − projected balance the day before (spec 11.3.2). */
    val shortfalls: List<Shortfall> by lazy {
        planned.flatMap { a ->
            val line = lines[a]!!
            bills.filter { it.account == a }.flatMap { b ->
                b.occurrences(today, end).mapNotNull { due ->
                    val before = if (due == today) line.first().balance else balanceOn(line, due.minusDays(1))
                    // the day-before balance already includes bills due that day? no: only bills up to due-1
                    val amt = b.amount + buffer - before
                    if (amt > 0) Shortfall(b, a, due, before, amt) else null
                }
            }
        }.sortedBy { it.due }
    }

    private fun spare(a: AccountRef): Paise = (lines[a]?.minOf { it.balance } ?: 0) - buffer

    /** The fix for the first shortfall: move from the account with the most spare money (spec 11.3.3). */
    val fix: Fix? by lazy {
        val s = shortfalls.firstOrNull() ?: return@lazy null
        val from = planned.filter { it != s.account }.maxByOrNull(::spare)?.takeIf { spare(it) >= s.amount } ?: return@lazy null
        val mab = profile.mab[from]
        val keeps = mab?.let { m ->
            val line = lines[from]!!.filter { it.date.month == today.month }
            line.map { it.balance - s.amount }.average() >= m
        }
        Fix(s, from, s.account, s.amount, LocalDateTime.of(s.due.minusDays(1), LocalTime.of(18, 0)),
            ledger.latestBalance[from]!!.amount, ledger.latestBalance[s.account]!!.amount, keeps, mab)
    }

    /** No account has enough: keep money for the most important bills first. */
    val triage: Triage? by lazy {
        val s = shortfalls.firstOrNull() ?: return@lazy null
        if (fix != null) return@lazy null
        val rank = listOf(BillKind.EMI, BillKind.CARD, BillKind.INSURANCE, BillKind.RENT, BillKind.SIP, BillKind.SUBSCRIPTION)
        val soon = bills.filter { it.account == s.account && !it.nextDue.isAfter(s.due.plusDays(7)) }
        Triage(s.amount, soon.sortedBy { rank.indexOf(it.kind).let { i -> if (i < 0) 99 else i } })
    }

    /** Simulate rescue: the same lines as if the fix was made. */
    fun rescued(f: Fix): Map<AccountRef, List<DayPoint>> = planned.associateWith { a ->
        when (a) {
            f.to -> project(a, listOf(f.deadline.toLocalDate() to f.amount))
            f.from -> project(a, listOf(f.deadline.toLocalDate() to -f.amount))
            else -> lines[a]!!
        }
    }

    val freeToSpend: FreeToSpend by lazy {
        val nextSalary = salary?.nextDate(today)
        val until = nextSalary ?: today.plusDays(30)
        val balances = planned.sumOf { ledger.latestBalance[it]!!.amount }
        val due = bills.flatMap { b -> b.occurrences(today, until.minusDays(1)).map { b } }
        val billsBefore = due.sumOf { it.amount }
        val locked = profile.lockedPlan?.takeIf { it.locked }
        val goal = locked?.goalPot?.let { (it - profile.goals.sumOf { g -> g.savedThisMonth }).coerceAtLeast(0) }
            ?: profile.goals.sumOf { (it.monthly - it.savedThisMonth).coerceAtLeast(0) }
        val lockedPots = locked?.bufferPot ?: 0
        val accountsWithBill = bills.mapNotNull { it.account }.filter { it in planned }.distinct().size
        val buf = buffer * accountsWithBill
        val value = balances - billsBefore - goal - buf - lockedPots
        val days = ChronoUnit.DAYS.between(today, until).toInt().coerceAtLeast(1)
        FreeToSpend(balances, billsBefore, goal, buf, lockedPots, value, days, if (value > 0) value / days else 0, billsEngine.dailySpend(today), nextSalary)
    }
}
