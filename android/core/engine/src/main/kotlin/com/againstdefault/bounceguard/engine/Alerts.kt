package com.againstdefault.bounceguard.engine

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** How loud a shortfall warning is right now (spec 11.3.5). */
enum class AlertLevel { NONE, CARD, NOTIFICATION, CALL, FINAL }

sealed interface Alert {
    data class PriceHike(val bill: Bill) : Alert
    data class TrialEnding(val trial: Trial) : Alert
    data class Zombie(val lender: String, val amount: Paise, val on: LocalDate, val account: AccountRef, val closedOn: LocalDate) : Alert
    data class UnknownDebit(val merchant: String, val raw: String, val amount: Paise, val on: LocalDate, val reportBy: LocalDate, val card: String?) : Alert
    /** Card bill paid only about the minimum, or more than the minimum but less than the total (spec 5.1). [minDue] is the statement's minimum. */
    data class CardMinimum(val card: String, val paid: Paise, val of: Paise, val minDue: Paise? = null) : Alert {
        /** Paid within ±5% of the minimum due. */
        val onlyMinimum: Boolean get() = minDue != null && paid * 100 >= minDue * 95 && paid * 100 <= minDue * 105
    }
    data class Bounced(val bounce: MoneyEvent.Bounce, val on: LocalDate, val bankCharge: Paise?, val lenderCharge: Paise?) : Alert {
        val total: Paise get() = (bankCharge ?: 0) + (lenderCharge ?: 0)
    }
    data class Drift(val salaryAccount: AccountRef, val bill: Bill, val months: Int) : Alert
}

/** RBI: zero liability if third-party fraud is reported within 3 working days (weekends skipped). */
fun workingDaysAfter(d: LocalDate, n: Int): LocalDate {
    var x = d; var left = n
    while (left > 0) { x = x.plusDays(1); if (x.dayOfWeek.value <= 5) left-- }
    return x
}

object AlertRules {
    /** Shortfall escalation: 7 days card, 3 days notification, 2 days 7 pm call (EMI, card, insurance), due day 7 am final. */
    fun level(s: Shortfall, now: LocalDateTime, callsOn: Boolean = true, calledToday: Boolean = false): AlertLevel {
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), s.due)
        val callKind = s.bill.kind in setOf(BillKind.EMI, BillKind.CARD, BillKind.INSURANCE)
        val quiet = now.hour >= 21 || now.hour < 8
        return when {
            days < 0 -> AlertLevel.NONE
            days == 0L && now.hour >= 7 -> AlertLevel.FINAL
            days == 2L && now.hour >= 19 && callKind && callsOn && !calledToday && !quiet -> AlertLevel.CALL
            days <= 3 -> AlertLevel.NOTIFICATION
            days <= 7 -> AlertLevel.CARD
            else -> AlertLevel.NONE
        }
    }

    /** "Who charged me?" looks back this far for an earlier payment to the same merchant. */
    const val SEEN_DAYS = 90L

    private val BUSINESS_WORDS = listOf("STORE", "SHOP", "MART", "MALL", "PVT", "LTD", "LIMITED", "LLP", "TRADERS", "TRADING", "ENTERPRISE",
        "SERVICE", "SOLUTION", "TECH", "INDIA", "QR", "PAY", "MERCHANT", "AGENC", "HOTEL", "RESTAURANT", "MEDICAL", "PHARMA", "HOSPITAL",
        "CLINIC", "CENTRE", "CENTER", "MOTORS", "ELECTRIC", "COM", "ONLINE", "BHARATPE", "RAZORPAY", "RZP", "BILLDESK", "CCAVENUE")

    /** A UPI payee that looks like a person: a VPA (name or phone number before "@") or 2–3 plain name words, with no business words. */
    internal fun looksLikePerson(counterparty: String): Boolean {
        val raw = counterparty.uppercase().trim()
        val local = raw.substringAfterLast(' ').takeIf { '@' in it }?.substringBefore('@') ?: raw.takeIf { '@' in it }?.substringBefore('@')
        val words = Merchants.key(local ?: raw).split(' ').filter { it.isNotBlank() }
        val k = words.joinToString(" ")
        val business = Merchants.category(k) != Merchants.Category.OTHER ||
            (BUSINESS_WORDS + Merchants.LENDER_WORDS + Merchants.APP_WORDS + Merchants.SIP_WORDS + Merchants.INSURER_WORDS + Merchants.CHARGE_WORDS)
                .any { w -> words.any { it.startsWith(w) } || (' ' in w && w in k) }
        if (business) return false
        if (local != null) return true                           // ravi.k@okaxis, 98xxxxxx10@ybl
        return words.size in 2..3 && words.all { it.all(Char::isLetter) }
    }

    fun detect(ledger: Ledger, bills: BillEngine, today: LocalDate, zone: ZoneId = IST): List<Alert> {
        fun day(e: MoneyEvent) = e.at.atZone(zone).toLocalDate()
        val out = mutableListOf<Alert>()
        bills.bills.filter { it.priceUp }.forEach { out += Alert.PriceHike(it) }
        bills.trials.filter { !it.turnsPaidOn.isBefore(today) }.forEach { out += Alert.TrialEnding(it) }

        // zombie: a lender still debits after the loan was closed
        ledger.events.filterIsInstance<MoneyEvent.LoanClosed>().forEach { c ->
            val lk = c.lender.uppercase().replace(" ", "")
            ledger.txns.filter { it.direction == Direction.OUT && it.at.isAfter(c.at) && ledger.key(it).replace(" ", "").contains(lk) }
                .forEach { out += Alert.Zombie(c.lender, it.amount, day(it), it.account, day(c)) }
        }

        // unknown debit ("Who charged me?"): ₹1,000+ in the last 7 days at a merchant not seen in the 90 days before.
        // UPI payments to people (P2P) are left out: you know who you sent money to.
        val known = bills.bills.map { it.merchantKey }.toSet()
        data class Spend(val key: String, val amount: Paise, val on: LocalDate, val card: String?, val p2p: Boolean = false)
        val spends = ledger.cardSpends.map { Spend(Merchants.key(it.merchant), it.amount, day(it), it.cardLast4) } +
            ledger.txns.filter { it.direction == Direction.OUT && !ledger.isOwnTransfer(it) && !ledger.isCardPayment(it) }
                .map { Spend(ledger.key(it), it.amount, day(it), null, it.channel == Channel.UPI && looksLikePerson(it.counterparty)) }
        spends.filter { s ->
            s.amount >= rupees(1000) && !s.on.isBefore(today.minusDays(7)) && s.key !in known && !s.p2p &&
                Merchants.category(s.key) == Merchants.Category.OTHER &&
                spends.none { o -> o.key == s.key && o.on.isBefore(s.on) && !o.on.isBefore(s.on.minusDays(SEEN_DAYS)) } &&
                Merchants.CHARGE_WORDS.none { it in s.key } && Merchants.BOUNCE_CHARGE_WORDS.none { it in s.key } &&
                ledger.events.filterIsInstance<MoneyEvent.LoanClosed>().none { c -> s.key.replace(" ", "").contains(c.lender.uppercase().replace(" ", "")) }
        }.forEach { out += Alert.UnknownDebit(Merchants.displayName(it.key), it.key, it.amount, it.on, workingDaysAfter(it.on, 3), it.card) }

        // card minimum (spec 5.1 "warn if only the minimum is paid"): the previous statement got about the minimum
        // (within ±5%) or more than the minimum but less than the total. Whole paise, no floats.
        ledger.cardStatements.groupBy { it.cardLast4 }.forEach { (card, sts) ->
            if (sts.size < 2) return@forEach
            val prev = sts[sts.size - 2]; val latest = sts.last()
            val paid = ledger.cardPayments.filter { it.cardLast4 == card && it.at.isAfter(prev.at) && it.at.isBefore(latest.at) }.sumOf { it.amount }
            // any part payment warns (below the minimum too); onlyMinimum picks the wording
            if (paid < prev.totalDue) out += Alert.CardMinimum(card, paid, prev.totalDue, prev.minDue)
        }

        // bounces in the last 90 days, with the charges we can see
        ledger.bounces.filter { !day(it).isBefore(today.minusDays(90)) }.forEach { b ->
            val bankCharge = ledger.txns.firstOrNull { t ->
                t.account == b.account && t.direction == Direction.OUT && !t.at.isBefore(b.at) &&
                    ChronoUnit.DAYS.between(day(b), day(t)) <= 3 && Merchants.BOUNCE_CHARGE_WORDS.any { it in ledger.key(t) }
            }?.amount
            val lenderCharge = ledger.events.filterIsInstance<MoneyEvent.LenderNotice>()
                .firstOrNull { !it.at.isBefore(b.at) && ChronoUnit.DAYS.between(day(b), day(it)) <= 3 }?.bounceCharge
            out += Alert.Bounced(b, day(b), bankCharge, lenderCharge)
        }

        // account drift: salary now lands elsewhere, but an EMI still debits the old account
        bills.salary?.let { s ->
            val recent = s.accountHistory.takeLast(2)
            if (recent.size == 2 && recent.distinct().size == 1) {
                bills.bills.filter { it.kind == BillKind.EMI && it.account != null && it.account != recent.last() }
                    .forEach { out += Alert.Drift(recent.last(), it, 2) }
            }
        }
        return out
    }
}
