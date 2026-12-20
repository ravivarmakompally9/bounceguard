package com.againstdefault.bounceguard.engine

import java.time.LocalDate
import java.time.ZoneId

/**
 * The one coaching line on Home ("Money Brain" card). The engine picks the fact and its numbers; the app picks the words.
 * [amount] is in paise; [name] is a bill or goal name from the data; [category] only for a category change.
 */
data class Insight(
    val kind: Kind,
    val amount: Paise = 0,
    val percent: Int = 0,
    val name: String? = null,
    val category: Merchants.Category? = null,
    val previous: Paise? = null,
) {
    enum class Kind {
        /** A bill will fall short: [amount] short for bill [name]. */
        SHORTFALL,
        /** A bill's price went up by [amount] (from [previous]) for bill [name]. */
        PRICE_UP,
        /** Everyday spending in [category] is [percent]% lower than last week ([amount] less). */
        CATEGORY_DOWN,
        /** Everyday spending in [category] is [percent]% higher than last week ([amount] more). */
        CATEGORY_UP,
        /** Goal [name] is [percent]% done; [amount] a week keeps it on track. */
        GOAL,
    }
}

/** Fixed priority: shortfall > price hike > category change vs last week > goal progress. Plain maths, no AI. */
object Insights {
    /** Smallest week (either side) that counts for a category change, and the smallest change worth saying. */
    val MIN_WEEK: Paise = rupees(300)
    val MIN_CHANGE: Paise = rupees(100)
    const val MIN_PERCENT = 10

    fun pick(s: Snapshot, zone: ZoneId = IST): Insight? {
        s.forecast.shortfalls.firstOrNull()?.let { return Insight(Insight.Kind.SHORTFALL, it.amount, name = it.bill.name) }
        s.bills.filter { it.priceUp && it.previousAmount != null }.maxByOrNull { it.amount - it.previousAmount!! }?.let { b ->
            return Insight(Insight.Kind.PRICE_UP, b.amount - b.previousAmount!!, name = b.name, previous = b.previousAmount)
        }
        categoryChange(weekByCategory(s, s.today, zone), weekByCategory(s, s.today.minusDays(7), zone))
            ?.takeIf { s.ledger.events.firstOrNull()?.let { e -> !e.at.atZone(zone).toLocalDate().isAfter(s.today.minusDays(13)) } == true }
            ?.let { return it }
        return s.profile.goals.firstOrNull { !GoalMath.reached(it) && !GoalMath.datePassed(it, s.today) }?.let { g ->
            val week = UserMoney.weekly(GoalMath.monthlyNeeded(g, s.today))
            if (week > 0) Insight(Insight.Kind.GOAL, week, GoalMath.percent(g), name = g.name) else null
        }
    }

    /** The biggest everyday-category change between two weeks (by rupees), or null if none is big enough. */
    fun categoryChange(thisWeek: Map<Merchants.Category, Paise>, lastWeek: Map<Merchants.Category, Paise>): Insight? =
        (thisWeek.keys + lastWeek.keys).filter { it != Merchants.Category.OTHER && it != Merchants.Category.CASH }.mapNotNull { c ->
            val now = thisWeek[c] ?: 0; val before = lastWeek[c] ?: 0
            val delta = now - before
            val absDelta = kotlin.math.abs(delta)
            if (before < MIN_WEEK || absDelta < MIN_CHANGE) return@mapNotNull null
            val pct = ((absDelta * 100 + before / 2) / before).toInt()
            if (pct < MIN_PERCENT) null
            else Insight(if (delta < 0) Insight.Kind.CATEGORY_DOWN else Insight.Kind.CATEGORY_UP, absDelta, pct, category = c)
        }.maxByOrNull { it.amount }

    /** Everyday (not bill, not own transfer, not card bill) spending per category over the 7 days ending [end]. */
    fun weekByCategory(s: Snapshot, end: LocalDate, zone: ZoneId = IST): Map<Merchants.Category, Paise> {
        val from = end.minusDays(6)
        val billKeys = s.bills.map { it.merchantKey }.toSet()
        return s.ledger.txns.filter { t ->
            val d = t.at.atZone(zone).toLocalDate()
            t.direction == Direction.OUT && !d.isBefore(from) && !d.isAfter(end) && !s.ledger.isOwnTransfer(t) && !s.ledger.isCardPayment(t) &&
                s.ledger.key(t) !in billKeys && t.channel != Channel.NACH && t.channel != Channel.AUTOPAY
        }.groupBy { Merchants.category(s.ledger.key(it)) }.mapValues { (_, l) -> l.sumOf { it.amount } }
    }
}
