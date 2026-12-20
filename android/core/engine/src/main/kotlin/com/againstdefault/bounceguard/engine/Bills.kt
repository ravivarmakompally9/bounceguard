package com.againstdefault.bounceguard.engine

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

enum class BillKind { EMI, SIP, INSURANCE, SUBSCRIPTION, RENT, CARD, CHARGE, OTHER }
enum class Cadence(val label: String) { WEEKLY("weekly"), MONTHLY("monthly"), QUARTERLY("quarterly"), YEARLY("yearly") }

data class Bill(
    val name: String,
    val merchantKey: String,
    val kind: BillKind,
    val account: AccountRef?,          // null = we don't know which account pays it yet
    val amount: Paise,
    val cadence: Cadence,
    val nextDue: LocalDate,
    val lastPaid: LocalDate?,
    val previousAmount: Paise? = null, // set when the price changed (price hike)
    val minDue: Paise? = null,         // card bills
    val channel: Channel? = null,
) {
    val priceUp: Boolean get() = previousAmount != null && amount > previousAmount

    /** Every due date of this bill from [from] to [to], inclusive. */
    fun occurrences(from: LocalDate, to: LocalDate): List<LocalDate> =
        generateSequence(0L) { it + 1 }.map { i ->
            when (cadence) {
                Cadence.WEEKLY -> nextDue.plusWeeks(i)
                Cadence.MONTHLY -> nextDue.plusMonths(i)
                Cadence.QUARTERLY -> nextDue.plusMonths(3 * i)
                Cadence.YEARLY -> nextDue.plusYears(i)
            }
        }.takeWhile { !it.isAfter(to) }.filter { !it.isBefore(from) }.toList()
}

/** A repeating payment made by hand (UPI) that might be a bill: the user is asked before it counts. */
data class Candidate(val merchantKey: String, val name: String, val account: AccountRef, val amount: Paise, val dates: List<LocalDate>, val cadence: Cadence)

data class Trial(val merchantKey: String, val name: String, val account: AccountRef?, val trialDebit: Paise, val paidAmount: Paise?, val startedOn: LocalDate, val turnsPaidOn: LocalDate)

data class Salary(val payerKey: String, val amount: Paise, val usualDay: Int, val accountHistory: List<AccountRef>, val dates: List<LocalDate>,
                  /** Told by the user rather than found in SMS: there are no past credits to check, so it is trusted. */
                  val stated: Boolean = false) {
    val account: AccountRef get() = accountHistory.last()
    fun nextDate(today: LocalDate): LocalDate {
        val thisMonth = today.withDayOfMonth(minOf(usualDay, today.lengthOfMonth()))
        val paidThisMonth = dates.any { it.year == today.year && it.month == today.month }
        return if (paidThisMonth || thisMonth.isBefore(today)) today.plusMonths(1).let { it.withDayOfMonth(minOf(usualDay, it.lengthOfMonth())) } else thisMonth
    }
    /** The last pay day: the last salary SMS, or for a salary the user told us, the latest pay day up to [today]. */
    fun lastDate(today: LocalDate): LocalDate = dates.lastOrNull() ?: today.withDayOfMonth(minOf(usualDay, today.lengthOfMonth())).let {
        if (it.isAfter(today)) today.minusMonths(1).let { m -> m.withDayOfMonth(minOf(usualDay, m.lengthOfMonth())) } else it
    }
    /** Spec 11.3.2: count on salary only if it came on time in 2 of the last 3 months. */
    val reliable: Boolean get() = stated || dates.takeLast(3).count { it.dayOfMonth <= usualDay + 2 } >= 2
}

/** Bill detection (spec 11.3.1), salary detection and the usual daily spend. Pure maths, no AI. */
class BillEngine(private val ledger: Ledger, private val profile: Profile, private val zone: ZoneId = IST) {

    private fun day(t: MoneyEvent) = t.at.atZone(zone).toLocalDate()

    private val spendDebits = ledger.txns.filter {
        it.direction == Direction.OUT && !ledger.isOwnTransfer(it) && !ledger.isCardPayment(it)
    }

    val salary: Salary? by lazy {
        val credits = ledger.txns.filter { it.direction == Direction.IN && !ledger.isOwnTransfer(it) && "SALARY" in it.counterparty.uppercase() }
        if (credits.isEmpty()) {
            // no salary in the SMS: use what the user told us (money profile), if anything
            return@lazy profile.statedSalary?.let { st ->
                val acct = st.account ?: ledger.accounts.firstOrNull() ?: return@let null
                Salary("YOU", st.amount, st.day, listOf(acct), emptyList(), stated = true)
            }
        }
        val payer = Merchants.key(credits.last().counterparty.uppercase().substringBefore("SALARY")).removePrefix("NEFT").trim(' ', '-')
        val days = credits.map { day(it).dayOfMonth }.sorted()
        Salary(payer, profile.salaryFix?.takeIf { profile.salaryFixFor == day(credits.last()) } ?: planAmount(credits.map { it.amount }, profile.job), days[days.size / 2], credits.map { it.account }, credits.map { day(it) })
    }

    companion object {
        /**
         * Uneven income (self-employed, gig, or pay that moves more than 20%): plan with the lowest of the last 3
         * salary credits. Steady salary: the last one.
         */
        fun planAmount(amounts: List<Paise>, job: String?): Paise {
            val last3 = amounts.takeLast(3)
            if (last3.size < 2) return amounts.last()
            val uneven = job?.replace('-', '_')?.lowercase() in setOf("self_employed", "gig") ||
                (last3.max() - last3.min()) * 5 > last3.max()
            return if (uneven) last3.min() else last3.last()
        }
    }

    private fun kindOf(key: String, channel: Channel, amount: Paise): BillKind {
        val k = key.uppercase()
        return when {
            Merchants.CHARGE_WORDS.any { it in k } -> BillKind.CHARGE
            Merchants.SIP_WORDS.any { Regex("""\b$it\b""").containsMatchIn(k) } -> BillKind.SIP
            Merchants.INSURER_WORDS.any { it in k } -> BillKind.INSURANCE
            channel == Channel.NACH && Merchants.LENDER_WORDS.any { it in k } -> BillKind.EMI
            Merchants.APP_WORDS.any { it in k } || (channel == Channel.AUTOPAY && amount <= rupees(2000)) -> BillKind.SUBSCRIPTION
            profile.rent != null && abs(amount - profile.rent) <= profile.rent / 10 -> BillKind.RENT
            else -> BillKind.OTHER
        }
    }

    private fun cadenceOf(dates: List<LocalDate>): Cadence? {
        if (dates.size < 2) return null
        val gaps = dates.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b) }.sorted()
        val m = if (gaps.size % 2 == 1) gaps[gaps.size / 2].toDouble() else (gaps[gaps.size / 2 - 1] + gaps[gaps.size / 2]) / 2.0
        return when (m) {
            in 6.0..8.0 -> Cadence.WEEKLY
            in 26.0..35.0 -> Cadence.MONTHLY
            in 85.0..95.0 -> Cadence.QUARTERLY
            in 350.0..380.0 -> Cadence.YEARLY
            else -> null
        }
    }

    private fun nextDue(dates: List<LocalDate>, cadence: Cadence): LocalDate {
        val last = dates.last()
        return when (cadence) {
            Cadence.MONTHLY -> {
                // usual day of month = the most common one (a late retry, like 9 Dec, doesn't move it)
                val usual = dates.groupingBy { it.dayOfMonth }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key }).first().key
                val n = last.plusMonths(1); n.withDayOfMonth(minOf(usual, n.lengthOfMonth()))
            }
            Cadence.WEEKLY -> last.plusWeeks(1)
            Cadence.QUARTERLY -> last.plusMonths(3).let { if (last.dayOfMonth == last.lengthOfMonth()) it.withDayOfMonth(it.lengthOfMonth()) else it }
            Cadence.YEARLY -> last.plusYears(1)
        }
    }

    private fun label(key: String, kind: BillKind): String = profile.billLabels[key] ?: when (kind) {
        BillKind.RENT -> "Rent"
        BillKind.SIP -> "SIP"
        else -> Merchants.displayName(key)
    }

    val trials: List<Trial> by lazy {
        val mandates = ledger.events.filterIsInstance<MoneyEvent.MandateCreated>()
        spendDebits.filter { it.amount <= rupees(10) }.mapNotNull { d ->
            val k = ledger.key(d)
            val m = mandates.firstOrNull { Merchants.key(it.merchant) == k && abs(ChronoUnit.HOURS.between(d.at, it.at)) <= 24 } ?: return@mapNotNull null
            Trial(k, Merchants.displayName(k), d.account, d.amount, m.maxAmount, day(d), day(d).plusDays(7))
        }
    }

    private val _candidates = mutableListOf<Candidate>()
    /** Repeating hand-made payments waiting for "Is this a bill?" (not counted until confirmed). */
    val candidates: List<Candidate> get() { bills; return _candidates }

    val bills: List<Bill> by lazy {
        val out = mutableListOf<Bill>()
        val trialKeys = trials.map { it.merchantKey }.toSet()
        val usable = spendDebits.filter { d ->
            val k = ledger.key(d)
            k.isNotBlank() && !Merchants.neverBill(k) && k !in trialKeys && Merchants.BOUNCE_CHARGE_WORDS.none { it in k }
        }
        // bank charges are seen rarely (quarterly / yearly): one SMS is enough, by keyword
        usable.filter { kindOf(ledger.key(it), it.channel, it.amount) == BillKind.CHARGE }.groupBy { ledger.key(it) }.forEach { (k, list) ->
            val last = list.last()
            val cadence = if ("QTR" in k || "QUARTER" in k) Cadence.QUARTERLY else Cadence.YEARLY
            out += Bill(label(k, BillKind.CHARGE), k, BillKind.CHARGE, last.account, last.amount, cadence, nextDue(list.map(::day), cadence), day(last), channel = last.channel)
        }
        usable.filter { kindOf(ledger.key(it), it.channel, it.amount) != BillKind.CHARGE }.groupBy { ledger.key(it) }.forEach { (k, list) ->
            if (list.size < 2) return@forEach
            val mandated = list.all { it.channel == Channel.NACH || it.channel == Channel.AUTOPAY }
            val last = list.last()
            // ±10% amount rule; a mandated debit may change price (that is the price-hike alert)
            val series = if (mandated) list else list.filter { abs(it.amount - last.amount) <= last.amount / 10 }
            if (series.size < 2) return@forEach
            val dates = series.map(::day)
            val cadence = cadenceOf(dates) ?: return@forEach
            val prev = series[series.size - 2].amount
            val kind = kindOf(k, last.channel, last.amount)
            if (k in profile.rejectedBills) return@forEach
            // payments made by hand count only once the user says "Yes, it's a bill" (confirmed rent counts)
            // a bill the user added that matches this payment confirms it (and is not counted twice, see below)
            val toldByUser = profile.userBills.any { UserMoney.sameBill(it.amount, it.day, last.amount, dates.last().dayOfMonth) }
            if (!mandated && kind != BillKind.RENT && k !in profile.confirmedBills && !toldByUser) {
                _candidates += Candidate(k, Merchants.displayName(k), last.account, last.amount, dates, cadence); return@forEach
            }
            out += Bill(
                label(k, kind), k, kind, last.account, last.amount, cadence, nextDue(dates, cadence), dates.last(),
                previousAmount = prev.takeIf { last.amount > it && (last.amount - it) * 20 > it }, channel = last.channel,   // price hike: more than 5% up (spec 11.3.8)
            )
        }
        // card bills come from the latest statement; the paying account is the one that paid it before
        ledger.cardStatements.groupBy { it.cardLast4 }.forEach { (card, sts) ->
            val st = sts.last()
            val payer = ledger.txns.lastOrNull { it.direction == Direction.OUT && Regex("""X+$card\b""").containsMatchIn(it.counterparty.uppercase()) }?.account
            out += Bill("Credit card XX$card", "CARD $card", BillKind.CARD, payer, st.totalDue, Cadence.MONTHLY, st.dueDate,
                ledger.cardPayments.lastOrNull { it.cardLast4 == card }?.let(::day), minDue = st.minDue)
        }
        // yearly premiums: insurers send a "due on" reminder
        ledger.events.filterIsInstance<MoneyEvent.PremiumDue>().groupBy { it.insurer }.forEach { (ins, list) ->
            val p = list.last()
            out += Bill(profile.billLabels[ins] ?: "Health insurance", ins.uppercase(), BillKind.INSURANCE, null, p.amount, Cadence.YEARLY, p.dueDate, null)
        }
        // bills the user added by hand, unless the SMS already show the same bill (same amount ±5%, day ±3)
        profile.userBills.filter { u -> out.none { b -> UserMoney.sameBill(u.amount, u.day, b.amount, b.nextDue.dayOfMonth) } }
            .forEach { out += it.toBill() }
        out.sortedBy { it.nextDue }
    }

    /**
     * Usual daily spend = median, over the last 60 days (days with no spend count as zero), of everyday
     * spending: UPI, cash and other debits that are not bills, rent, charges, card payments or own transfers.
     */
    fun dailySpend(today: LocalDate, account: AccountRef? = null): Paise {
        val billKeys = bills.map { it.merchantKey }.toSet() + trials.map { it.merchantKey }
        val perDay = HashMap<LocalDate, Long>()
        spendDebits.filter { d ->
            (account == null || d.account == account) &&
                d.channel != Channel.NACH && d.channel != Channel.AUTOPAY &&
                ledger.key(d) !in billKeys &&
                Merchants.CHARGE_WORDS.none { it in ledger.key(d) } && Merchants.BOUNCE_CHARGE_WORDS.none { it in ledger.key(d) }
        }.forEach { perDay.merge(day(it), it.amount, Long::plus) }
        val values = (1..60).map { perDay[today.minusDays(it.toLong())] ?: 0L }.sorted()
        return (values[29] + values[30]) / 2
    }
}
