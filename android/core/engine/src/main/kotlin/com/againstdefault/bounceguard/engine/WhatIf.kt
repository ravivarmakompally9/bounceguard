package com.againstdefault.bounceguard.engine

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What-if result (spec 6): the same forecast numbers, as if salary came late and a surprise bill was paid today. */
data class WhatIfResult(
    val delayDays: Int,
    val surprise: Paise,
    /** Free-to-spend today, without the change. */
    val freeNow: FreeToSpend,
    /** Free-to-spend with the change. */
    val free: FreeToSpend,
    /** 35-day balance line per account, with the change. */
    val lines: Map<AccountRef, List<DayPoint>>,
    /** Bills that fall short with the change, first one first. */
    val shortfalls: List<Shortfall>,
    /** The account the surprise bill is paid from (null = no account with a balance). */
    val billAccount: AccountRef?,
    /** The salary's new date (null = no salary found). */
    val salaryDate: LocalDate?,
)

/** What-if sliders: re-runs the forecast engine's own projection with the salary shifted and an extra bill today. Plain maths. */
object WhatIf {
    fun run(s: Snapshot, delayDays: Int, surprise: Paise): WhatIfResult {
        val f = s.forecast
        val today = s.today
        val accounts = f.lines.keys.toList()
        val extras = HashMap<AccountRef, MutableList<Pair<LocalDate, Paise>>>()

        // salary late: the projection counts salary only when it is reliable and on its own account
        val sal = s.salary
        if (delayDays > 0 && sal != null && sal.reliable && sal.account in accounts) {
            val due = sal.nextDate(today)
            if (!due.isAfter(f.end)) {
                extras.getOrPut(sal.account) { mutableListOf() } += due to -sal.amount
                extras.getOrPut(sal.account) { mutableListOf() } += due.plusDays(delayDays.toLong()) to sal.amount
            }
        }
        // surprise bill: paid today from the salary account, else the account with the most money
        val billAccount = sal?.account?.takeIf { it in accounts }
            ?: accounts.maxByOrNull { s.ledger.latestBalance[it]?.amount ?: Long.MIN_VALUE }
        if (surprise > 0 && billAccount != null) extras.getOrPut(billAccount) { mutableListOf() } += today to -surprise

        val lines = accounts.associateWith { a -> extras[a]?.let { f.project(a, it) } ?: f.lines[a]!! }

        // shortfall(bill) = bill + safety buffer − projected balance the day before (same rule as ForecastEngine)
        val buffer = s.profile.safetyBuffer
        val shortfalls = accounts.flatMap { a ->
            val line = lines[a]!!
            s.bills.filter { it.account == a }.flatMap { b ->
                b.occurrences(today, f.end).mapNotNull { due ->
                    val before = if (due == today) line.first().balance
                    else line.lastOrNull { !it.date.isAfter(due.minusDays(1)) }?.balance ?: line.first().balance
                    val amt = b.amount + buffer - before
                    if (amt > 0) Shortfall(b, a, due, before, amt) else null
                }
            }
        }.sortedBy { it.due }

        // free-to-spend: same parts, the salary day moved and the surprise bill taken off
        val now = f.freeToSpend
        val shift = if (now.nextSalary != null) delayDays.toLong() else 0L
        val nextSalary = now.nextSalary?.plusDays(shift)
        val extraBills = if (now.nextSalary != null && shift > 0)
            s.bills.flatMap { b -> b.occurrences(now.nextSalary, nextSalary!!.minusDays(1)).map { b.amount } }.sum() else 0L
        val value = now.value - surprise - extraBills
        val days = if (nextSalary != null) ChronoUnit.DAYS.between(today, nextSalary).toInt().coerceAtLeast(1) else now.daysToSalary
        val free = now.copy(
            balances = now.balances - surprise, billsBeforeSalary = now.billsBeforeSalary + extraBills,
            value = value, daysToSalary = days, perDay = if (value > 0) value / days else 0, nextSalary = nextSalary,
        )
        return WhatIfResult(delayDays, surprise, now, free, lines, shortfalls, billAccount, nextSalary)
    }
}
