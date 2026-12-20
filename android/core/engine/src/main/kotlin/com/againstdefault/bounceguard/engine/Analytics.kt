package com.againstdefault.bounceguard.engine

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** One slice of "where the money went". */
data class SpendSlice(val label: String, val amount: Paise, val isBill: Boolean, val percent: Int = 0)

/** Money in and out of the bank accounts in one calendar month (own transfers left out). */
data class MonthFlow(val month: YearMonth, val moneyIn: Paise, val moneyOut: Paise, val partial: Boolean) {
    /** In minus out (negative = more went out than came in). */
    val net: Paise get() = moneyIn - moneyOut
}

/** One EMI or loan and its next due date, and whether the account is short for it. */
data class EmiLine(val bill: Bill, val due: LocalDate, val short: Boolean)

/**
 * The money-analytics dashboard (Health tab and widget): plain sums over the ledger, no AI.
 * "Spent" = every debit from the user's bank accounts except moves between their own accounts.
 */
class Analytics(private val s: Snapshot, private val zone: ZoneId = IST) {
    private val today = s.today
    private val ledger = s.ledger
    private fun day(t: MoneyEvent) = t.at.atZone(zone).toLocalDate()
    private val outs = ledger.txns.filter { it.direction == Direction.OUT && !ledger.isOwnTransfer(it) }
    private val ins = ledger.txns.filter { it.direction == Direction.IN && !ledger.isOwnTransfer(it) }
    private val billKind = s.bills.associate { it.merchantKey to it.kind }
    private val firstDay: LocalDate? = ledger.events.firstOrNull()?.let(::day)

    val monthStart: LocalDate = today.withDayOfMonth(1)

    /** Everything spent from the bank accounts since the 1st of this month. */
    val spentThisMonth: Paise get() = outs.filter { !day(it).isBefore(monthStart) && !day(it).isAfter(today) }.sumOf { it.amount }

    /** Of that, bills, EMIs, rent and card bills. */
    val billsThisMonth: Paise get() = outs.filter { !day(it).isBefore(monthStart) && !day(it).isAfter(today) && isBill(it) }.sumOf { it.amount }
    val everydayThisMonth: Paise get() = spentThisMonth - billsThisMonth
    val moneyInThisMonth: Paise get() = ins.filter { !day(it).isBefore(monthStart) && !day(it).isAfter(today) }.sumOf { it.amount }

    /**
     * What the user usually had spent by this day of the month: the average, over up to 3 earlier months that
     * the SMS fully cover, of the spending from the 1st to the same day. Null when no such month exists yet.
     */
    val usualByNow: Paise? get() {
        val months = (1..3).map { YearMonth.from(today).minusMonths(it.toLong()) }
            .filter { m -> firstDay != null && !firstDay.isAfter(m.atDay(1)) }
        if (months.isEmpty()) return null
        return months.sumOf { m ->
            val end = m.atDay(minOf(today.dayOfMonth, m.lengthOfMonth()))
            outs.filter { val d = day(it); !d.isBefore(m.atDay(1)) && !d.isAfter(end) }.sumOf { it.amount }
        } / months.size
    }

    /** Where the money went in the last 30 days: bills by kind, then everyday spending by category. Largest first. */
    val last30: List<SpendSlice> get() {
        val from = today.minusDays(29)
        val recent = outs.filter { val d = day(it); !d.isBefore(from) && !d.isAfter(today) }
        val total = recent.sumOf { it.amount }.coerceAtLeast(1)
        return recent.groupBy { sliceOf(it) }.map { (k, l) -> l.sumOf { it.amount }.let { a -> SpendSlice(k.first, a, k.second, ((a * 100 + total / 2) / total).toInt()) } }
            .filter { it.amount >= rupees(10) }.sortedByDescending { it.amount }   // drop ₹1–₹9 checks (e.g. a ₹2 trial verification)
    }

    /** Everything spent in the last 30 days (the total of [last30]). */
    val last30Total: Paise get() = last30.sumOf { it.amount }

    /** Spent this month as a whole percent of the usual by this day, or null without history. */
    val vsUsualPercent: Int? get() = usualByNow?.takeIf { it > 0 }?.let { ((spentThisMonth * 100 + it / 2) / it).toInt() }

    /** Everyday spending (not bills) per place in the last [days] days, largest first. */
    fun topPlaces(days: Int = 30, n: Int = 5): List<Pair<String, Paise>> {
        val from = today.minusDays(days - 1L)
        return outs.filter { val d = day(it); !d.isBefore(from) && !d.isAfter(today) && !isBill(it) }
            .groupBy { ledger.key(it) }.map { (k, l) -> Merchants.displayName(k) to l.sumOf { it.amount } }
            .filter { it.second >= rupees(10) }.sortedByDescending { it.second }.take(n)
    }

    /** Everything spent each day over the last [days] days (oldest first), split into (bills, everyday). */
    fun daily(days: Int = 30): List<Triple<LocalDate, Paise, Paise>> = (days - 1 downTo 0).map { i ->
        val d = today.minusDays(i.toLong())
        val dayOuts = outs.filter { day(it) == d }
        Triple(d, dayOuts.filter(::isBill).sumOf { it.amount }, dayOuts.filterNot(::isBill).sumOf { it.amount })
    }

    /** Average everyday (non-bill) spending per day over the last 30 days. */
    val everydayPerDay30: Paise get() = daily(30).sumOf { it.third } / 30

    /** The last [n] calendar months, oldest first; the current month is marked partial. */
    fun months(n: Int = 4): List<MonthFlow> = (n - 1 downTo 0).map { i ->
        val m = YearMonth.from(today).minusMonths(i.toLong())
        fun inMonth(t: MoneyEvent) = YearMonth.from(day(t)) == m && !day(t).isAfter(today)
        MonthFlow(m, ins.filter(::inMonth).sumOf { it.amount }, outs.filter(::inMonth).sumOf { it.amount },
            partial = i == 0 || (firstDay != null && firstDay.isAfter(m.atDay(1))))
    }

    /** EMIs and loans with their next due date, soonest first. */
    val emis: List<EmiLine> get() {
        val shorts = s.forecast.shortfalls.map { it.bill.merchantKey to it.due }.toSet()
        return s.bills.filter { it.kind == BillKind.EMI }.mapNotNull { b ->
            b.occurrences(today, today.plusDays(40)).firstOrNull()?.let { d -> EmiLine(b, d, (b.merchantKey to d) in shorts) }
        }.sortedBy { it.due }
    }

    /** All EMIs for one month (monthly ones as they are). */
    val emiPerMonth: Paise get() = s.bills.filter { it.kind == BillKind.EMI && it.cadence == Cadence.MONTHLY }.sumOf { it.amount }

    /** All monthly bills together (EMIs, rent, subscriptions, SIP, and the ones the user added). */
    val fixedPerMonth: Paise get() = s.bills.filter { it.cadence == Cadence.MONTHLY }.sumOf { it.amount }

    /** EMIs as a whole percent of salary, or null without a known salary. */
    val emiShareOfSalary: Int? get() = s.salary?.amount?.takeIf { it > 0 }?.let { ((emiPerMonth * 100 + it / 2) / it).toInt() }

    /** Bills still to pay before the next salary (or in the next 30 days), soonest first. */
    val billsBeforeSalary: List<Pair<Bill, LocalDate>> get() {
        val until = s.forecast.freeToSpend.nextSalary ?: today.plusDays(30)
        return s.bills.flatMap { b -> b.occurrences(today, until.minusDays(1)).map { b to it } }.sortedBy { it.second }
    }

    private fun isBill(t: MoneyEvent.AccountTxn) = ledger.isCardPayment(t) || ledger.key(t) in billKind ||
        t.channel == Channel.NACH || t.channel == Channel.AUTOPAY

    /** (label, is a bill) for one debit. */
    private fun sliceOf(t: MoneyEvent.AccountTxn): Pair<String, Boolean> {
        val key = ledger.key(t)
        if (ledger.isCardPayment(t)) return "Card bill" to true
        if (Merchants.CHARGE_WORDS.any { it in key } || Merchants.BOUNCE_CHARGE_WORDS.any { it in key }) return "Bank charges" to true
        billKind[key]?.let { k ->
            return when (k) {
                BillKind.RENT -> "Rent"; BillKind.EMI -> "EMIs"; BillKind.SIP -> "Investing (SIP)"; BillKind.INSURANCE -> "Insurance"
                BillKind.SUBSCRIPTION -> "Subscriptions"; BillKind.CARD -> "Card bill"; BillKind.CHARGE -> "Bank charges"; BillKind.OTHER -> "Other bills"
            } to true
        }
        if (t.channel == Channel.NACH || t.channel == Channel.AUTOPAY) return "Other auto-debits" to true
        return when (Merchants.category(key)) {
            Merchants.Category.FOOD -> "Food"; Merchants.Category.GROCERY -> "Groceries"; Merchants.Category.TRAVEL -> "Travel"
            Merchants.Category.FUEL -> "Fuel"; Merchants.Category.SHOPPING -> "Shopping"; Merchants.Category.VEHICLE -> "Vehicle"
            Merchants.Category.CASH -> "Cash"; Merchants.Category.OTHER -> "Other spending"
        } to false
    }
}
