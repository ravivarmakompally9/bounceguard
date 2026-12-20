package com.againstdefault.bounceguard.engine

import java.time.Instant

/** Money is always whole paise (Long). ₹1 = 100 paise. The AI never makes these numbers. */
typealias Paise = Long

fun rupees(r: Long): Paise = r * 100

/** One bank account, e.g. ICICI ••1234. */
data class AccountRef(val bank: String, val last4: String) {
    val label: String get() = "$bank ••$last4"
    override fun toString() = "$bank-$last4"
}

enum class Direction { OUT, IN }

enum class Channel { UPI, AUTOPAY, NACH, ATM, TRANSFER, CARD_PAYMENT, OTHER }

/** What one bank SMS said, after parsing. Each kind keeps only what the engines need. */
sealed interface MoneyEvent {
    val smsId: Long
    val at: Instant

    /** Money left or entered a bank account. */
    data class AccountTxn(
        override val smsId: Long, override val at: Instant,
        val account: AccountRef, val direction: Direction, val amount: Paise,
        val counterparty: String, val channel: Channel, val balanceAfter: Paise?,
    ) : MoneyEvent

    /** A debit the bank returned (bounce). No money moved. */
    data class Bounce(
        override val smsId: Long, override val at: Instant,
        val account: AccountRef, val amount: Paise, val counterparty: String,
        val reason: BounceReason, val balanceAfter: Paise?,
    ) : MoneyEvent

    /** Card spends never touch a bank balance until the card bill is paid. */
    data class CardSpend(override val smsId: Long, override val at: Instant, val bank: String, val cardLast4: String, val amount: Paise, val merchant: String) : MoneyEvent
    data class CardStatement(override val smsId: Long, override val at: Instant, val bank: String, val cardLast4: String, val totalDue: Paise, val minDue: Paise, val dueDate: java.time.LocalDate) : MoneyEvent
    data class CardPayment(override val smsId: Long, override val at: Instant, val bank: String, val cardLast4: String, val amount: Paise) : MoneyEvent

    /** Lender says an EMI is unpaid; may name a bounce charge. */
    data class LenderNotice(override val smsId: Long, override val at: Instant, val lender: String, val emi: Paise?, val bounceCharge: Paise?) : MoneyEvent
    data class MandateCreated(override val smsId: Long, override val at: Instant, val account: AccountRef?, val merchant: String, val maxAmount: Paise?) : MoneyEvent
    data class LoanClosed(override val smsId: Long, override val at: Instant, val lender: String) : MoneyEvent
    data class PremiumDue(override val smsId: Long, override val at: Instant, val insurer: String, val amount: Paise, val dueDate: java.time.LocalDate) : MoneyEvent
}

enum class BounceReason { FUNDS, TECHNICAL }
