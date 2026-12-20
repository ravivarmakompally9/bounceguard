package com.againstdefault.bounceguard.engine

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** After a bounce (spec 5.4) and fix the cause (5.5). Plain date and rupee maths for the After-bounce screen. */
object AfterBounce {
    /** Lenders usually retry a returned debit a few days later (demo: bounce 5 Dec, retry 9 Dec). The user can change it. */
    const val RETRY_GAP_DAYS = 4L

    fun defaultRetry(bounceDay: LocalDate): LocalDate = bounceDay.plusDays(RETRY_GAP_DAYS)

    /** Usual return charge (₹500 + 18% GST) when the SMS don't show it yet. Shown as an estimate. */
    val ESTIMATED_CHARGE: Paise = rupees(590)

    /** Bank fee + lender charge; a charge not seen in SMS is the estimate. Second value = some part is an estimate. */
    fun totalCost(bankCharge: Paise?, lenderCharge: Paise?): Pair<Paise, Boolean> =
        ((bankCharge ?: ESTIMATED_CHARGE) + (lenderCharge ?: ESTIMATED_CHARGE)) to (bankCharge == null || lenderCharge == null)

    /** Credit bureaus get lender data on the 9th, 16th, 23rd and the last day of the month: the next one after [today]. */
    fun nextReportDate(today: LocalDate): LocalDate {
        val m = today.withDayOfMonth(1)
        val dates = (0L..1L).flatMap { i ->
            val x = m.plusMonths(i)
            listOf(x.withDayOfMonth(9), x.withDayOfMonth(16), x.withDayOfMonth(23), x.withDayOfMonth(x.lengthOfMonth()))
        }
        return dates.first { it.isAfter(today) }
    }

    fun daysUntil(today: LocalDate, d: LocalDate): Long = ChronoUnit.DAYS.between(today, d)

    /** Money still to add so the retry goes through: bill amount minus what the account holds now (never below 0). */
    fun neededForRetry(billAmount: Paise, balanceNow: Paise?): Paise = (billAmount - (balanceNow ?: 0)).coerceAtLeast(0)

    /** The bill the bounced debit belongs to (same merchant), if we know it. */
    fun billFor(b: MoneyEvent.Bounce, bills: List<Bill>): Bill? {
        val k = Merchants.key(b.counterparty)
        return bills.firstOrNull { it.merchantKey == k } ?: bills.firstOrNull { k.isNotEmpty() && (k in it.merchantKey || it.merchantKey in k) }
    }

    /** The retry already went through: a debit to the same merchant, same amount, within 14 days after the bounce
     *  (so next month's normal EMI is not taken for the retry). */
    fun retryPaid(b: MoneyEvent.Bounce, ledger: Ledger, zone: ZoneId = IST): LocalDate? {
        val k = Merchants.key(b.counterparty)
        val bounceDay = b.at.atZone(zone).toLocalDate()
        return ledger.txns.firstOrNull {
            it.direction == Direction.OUT && it.at.isAfter(b.at) && it.amount == b.amount && ledger.key(it) == k &&
                ChronoUnit.DAYS.between(bounceDay, it.at.atZone(zone).toLocalDate()) <= 14
        }?.at?.atZone(zone)?.toLocalDate()
    }

    /** Timing mismatch: the salary usually lands after the EMI date, so the EMI debits an empty account. */
    fun timingMismatch(salary: Salary?, bill: Bill?): Boolean =
        salary != null && bill != null && bill.cadence == Cadence.MONTHLY && salary.usualDay > bill.nextDue.dayOfMonth

    /** A safe new EMI date: 2 days after the usual salary day (capped at the 28th so it exists every month). */
    fun suggestedEmiDay(salary: Salary): Int = minOf(salary.usualDay + 2, 28)
}
