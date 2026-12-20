package com.againstdefault.bounceguard.engine

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * One spending envelope: an everyday category (bills and EMIs are never in one), what went out this month so far,
 * and the usual for a whole month. [usual] is null until the SMS fully cover at least one earlier month.
 */
data class Envelope(val category: Merchants.Category, val label: String, val spent: Paise, val usual: Paise?) {
    /** What is still in the envelope (negative = over). */
    val left: Paise get() = (usual ?: 0) - spent
    val over: Boolean get() = spent > (usual ?: 0)
    /** Spent as a whole percent of the usual (100 when there is no usual but something was spent). */
    val percentUsed: Int get() = when {
        usual != null && usual > 0 -> ((spent * 100 + usual / 2) / usual).toInt()
        spent > 0 -> 100
        else -> 0
    }
}

/** All envelopes for this month plus their totals. */
data class EnvelopeReport(val envelopes: List<Envelope>, val monthsUsed: Int) {
    val everydaySpent: Paise get() = envelopes.sumOf { it.spent }
    val everydayUsual: Paise? get() = if (monthsUsed == 0) null else envelopes.sumOf { it.usual ?: 0 }
}

/**
 * Spending envelopes (plain sums over the ledger, no AI). Same rules as [Analytics]: debits from the bank accounts,
 * own transfers left out, and bills (card bills, detected bills, NACH/autopay, bank charges) left out.
 * The envelope size is the user's usual month in that category: the average over up to 3 earlier calendar months
 * that the SMS fully cover (first SMS on or before the 1st).
 */
object Envelopes {
    /** Order of the envelope labels (also their English screen text). Vehicle has its own envelope. */
    val LABELS = linkedMapOf(
        Merchants.Category.FOOD to "Food", Merchants.Category.GROCERY to "Groceries", Merchants.Category.TRAVEL to "Travel",
        Merchants.Category.FUEL to "Fuel", Merchants.Category.SHOPPING to "Shopping", Merchants.Category.VEHICLE to "Vehicle",
        Merchants.Category.CASH to "Cash", Merchants.Category.OTHER to "Other spending",
    )

    fun of(s: Snapshot, zone: ZoneId = IST): EnvelopeReport {
        val ledger = s.ledger
        val today = s.today
        fun day(t: MoneyEvent) = t.at.atZone(zone).toLocalDate()
        val billKeys = s.bills.map { it.merchantKey }.toSet()
        fun isBill(t: MoneyEvent.AccountTxn): Boolean {
            val key = ledger.key(t)
            return ledger.isCardPayment(t) || key in billKeys || t.channel == Channel.NACH || t.channel == Channel.AUTOPAY ||
                Merchants.CHARGE_WORDS.any { it in key } || Merchants.BOUNCE_CHARGE_WORDS.any { it in key }
        }
        val everyday = ledger.txns.filter { it.direction == Direction.OUT && !ledger.isOwnTransfer(it) && !isBill(it) }
        val byCat = everyday.groupBy { Merchants.category(ledger.key(it)) }

        val firstDay: LocalDate? = ledger.events.firstOrNull()?.let(::day)
        val months = (1..3).map { YearMonth.from(today).minusMonths(it.toLong()) }
            .filter { m -> firstDay != null && !firstDay.isAfter(m.atDay(1)) }
        val monthStart = today.withDayOfMonth(1)

        val list = LABELS.map { (cat, label) ->
            val l = byCat[cat].orEmpty()
            val spent = l.filter { val d = day(it); !d.isBefore(monthStart) && !d.isAfter(today) }.sumOf { it.amount }
            val usual = if (months.isEmpty()) null else months.sumOf { m -> l.filter { YearMonth.from(day(it)) == m }.sumOf { it.amount } } / months.size
            Envelope(cat, label, spent, usual)
        }.filter { it.spent > 0 || (it.usual ?: 0) > 0 }
            .sortedByDescending { it.usual ?: 0 }
        return EnvelopeReport(list, months.size)
    }
}
