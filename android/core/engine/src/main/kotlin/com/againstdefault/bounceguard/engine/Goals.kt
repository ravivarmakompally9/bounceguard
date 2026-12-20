package com.againstdefault.bounceguard.engine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Goals Coach and weekly check-in maths (build spec 14.3). The AI only picks words; these are the numbers. */
object GoalMath {
    const val MAX_ACTIVE = 3

    /** Whole months from today to the goal date, at least 1. */
    fun monthsLeft(g: Goal, today: LocalDate): Long {
        val m = ChronoUnit.MONTHS.between(today.withDayOfMonth(1), g.byDate.withDayOfMonth(1)) + 1
        return m.coerceAtLeast(1)
    }

    /** Monthly needed = (target − saved so far) ÷ months left, rounded up to ₹100. */
    fun monthlyNeeded(g: Goal, today: LocalDate): Paise {
        val left = (g.target - g.saved).coerceAtLeast(0)
        val raw = left / monthsLeft(g, today)
        return (raw + 9_999) / 10_000 * 10_000
    }

    fun percent(g: Goal): Int = if (g.target <= 0) 0 else Math.round(g.saved * 100.0 / g.target).toInt().coerceIn(0, 100)
    fun left(g: Goal): Paise = (g.target - g.saved).coerceAtLeast(0)
    fun reached(g: Goal) = g.saved >= g.target
    fun datePassed(g: Goal, today: LocalDate) = today.isAfter(g.byDate) && !reached(g)

    /** The last Sunday 7 pm at or before [now] (when the weekly check-in plays). */
    fun lastCheckin(now: LocalDateTime): LocalDateTime {
        val sunday = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        val at = LocalDateTime.of(sunday, LocalTime.of(19, 0))
        return if (at.isAfter(now)) at.minusWeeks(1) else at
    }
}

/** What happened in one check-in week (Sunday 7 pm to Sunday 7 pm). */
data class WeekSummary(
    val end: LocalDateTime,
    val moneyIn: Paise, val moneyOut: Paise,
    val topCategory: Merchants.Category?, val topCategoryAmount: Paise, val topMerchant: String?,
    val usualCategoryWeek: Paise,
    val nextWeekBills: Paise, val nextWeekBillCount: Int,
    val nextShortfall: Shortfall?, val fix: Fix?,
)

object CheckIn {
    /** Builds the week ending at [end] from the events known then (so "next week's bills" are as they were that Sunday). */
    fun week(events: List<MoneyEvent>, profile: Profile, end: LocalDateTime, zone: ZoneId = IST): WeekSummary {
        val endInstant = end.atZone(zone).toInstant()
        val start = end.minusWeeks(1).atZone(zone).toInstant()
        val known = events.filter { !it.at.isAfter(endInstant) }
        val s = Snapshot(known, profile, java.time.Clock.fixed(endInstant, zone))
        val wk = s.ledger.txns.filter { it.at.isAfter(start) && !it.at.isAfter(endInstant) && !s.ledger.isOwnTransfer(it) }
        val spends = wk.filter { it.direction == Direction.OUT && !s.ledger.isCardPayment(it) }
        val billKeys = s.bills.map { it.merchantKey }.toSet()
        val byCat = spends.filter { s.ledger.key(it) !in billKeys }.groupBy { Merchants.category(s.ledger.key(it)) }
            .filterKeys { it != Merchants.Category.OTHER && it != Merchants.Category.CASH }
        val top = byCat.maxByOrNull { (_, l) -> l.sumOf { it.amount } }
        val topMerchant = top?.value?.groupBy { s.ledger.key(it) }?.maxByOrNull { (_, l) -> l.sumOf { it.amount } }?.key
        // usual week for that category: the last 8 weeks' average
        val usual = top?.let { (cat, _) ->
            val from = end.minusWeeks(8).atZone(zone).toInstant()
            s.ledger.txns.filter { it.direction == Direction.OUT && it.at.isAfter(from) && !it.at.isAfter(endInstant) && Merchants.category(s.ledger.key(it)) == cat }
                .sumOf { it.amount } / 8
        } ?: 0
        val nextFrom = end.toLocalDate().plusDays(1); val nextTo = end.toLocalDate().plusDays(7)
        val nextBills = s.bills.flatMap { b -> b.occurrences(nextFrom, nextTo).map { b } }
        return WeekSummary(end, wk.filter { it.direction == Direction.IN }.sumOf { it.amount }, spends.sumOf { it.amount },
            top?.key, top?.value?.sumOf { it.amount } ?: 0, topMerchant?.let(Merchants::displayName), usual,
            nextBills.sumOf { it.amount }, nextBills.size, s.forecast.shortfalls.firstOrNull { !it.due.isAfter(nextTo) }, s.forecast.fix)
    }

    /**
     * Forgiving streak (spec 14.3): a week is on track if the user saved at least monthly ÷ 4.3 that week,
     * or free-to-spend stayed above zero. Returns the last [n] weeks, oldest first.
     */
    fun streak(events: List<MoneyEvent>, profile: Profile, now: LocalDateTime, n: Int = 5, zone: ZoneId = IST): List<Boolean> {
        val last = GoalMath.lastCheckin(now)
        val goal = profile.goals.firstOrNull()
        return (n - 1 downTo 0).map { i ->
            val end = last.minusWeeks(i.toLong())
            val known = events.filter { !it.at.isAfter(end.atZone(zone).toInstant()) }
            if (known.isEmpty()) return@map false
            val s = Snapshot(known, profile, java.time.Clock.fixed(end.atZone(zone).toInstant(), zone))
            val needWeek = goal?.let { (GoalMath.monthlyNeeded(it, end.toLocalDate()) / 4.3).toLong() } ?: 0
            val saved = goal?.savedBetween(end.toLocalDate().minusWeeks(1), end.toLocalDate()) ?: 0
            (goal != null && needWeek > 0 && saved >= needWeek) || s.forecast.freeToSpend.value > 0
        }
    }
}
