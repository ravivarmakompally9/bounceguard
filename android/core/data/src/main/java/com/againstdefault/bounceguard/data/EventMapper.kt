package com.againstdefault.bounceguard.data

import com.againstdefault.bounceguard.engine.AccountRef
import com.againstdefault.bounceguard.engine.BounceReason
import com.againstdefault.bounceguard.engine.Channel
import com.againstdefault.bounceguard.engine.Direction
import com.againstdefault.bounceguard.engine.MoneyEvent
import java.time.Instant
import java.time.LocalDate

/** MoneyEvent <-> one row of the txn table. */
object EventMapper {
    fun toEntity(e: MoneyEvent, source: String): TxnEntity {
        val base = TxnEntity(smsId = e.smsId, type = "", bank = null, last4 = null, direction = null, amountPaise = null,
            counterparty = null, channel = null, date = e.at.toEpochMilli(), balanceAfterPaise = null, source = source)
        return when (e) {
            is MoneyEvent.AccountTxn -> base.copy(type = "txn", bank = e.account.bank, last4 = e.account.last4, direction = e.direction.name,
                amountPaise = e.amount, counterparty = e.counterparty, channel = e.channel.name, balanceAfterPaise = e.balanceAfter)
            is MoneyEvent.Bounce -> base.copy(type = "bounce", bank = e.account.bank, last4 = e.account.last4, amountPaise = e.amount,
                counterparty = e.counterparty, reason = e.reason.name, balanceAfterPaise = e.balanceAfter)
            is MoneyEvent.CardSpend -> base.copy(type = "card_spend", bank = e.bank, cardLast4 = e.cardLast4, amountPaise = e.amount, counterparty = e.merchant)
            is MoneyEvent.CardStatement -> base.copy(type = "card_statement", bank = e.bank, cardLast4 = e.cardLast4, amountPaise = e.totalDue,
                minDuePaise = e.minDue, dueEpochDay = e.dueDate.toEpochDay())
            is MoneyEvent.CardPayment -> base.copy(type = "card_payment", bank = e.bank, cardLast4 = e.cardLast4, amountPaise = e.amount)
            is MoneyEvent.LenderNotice -> base.copy(type = "lender", counterparty = e.lender, amountPaise = e.emi, extraPaise = e.bounceCharge)
            is MoneyEvent.MandateCreated -> base.copy(type = "mandate", bank = e.account?.bank, last4 = e.account?.last4, counterparty = e.merchant, extraPaise = e.maxAmount)
            is MoneyEvent.LoanClosed -> base.copy(type = "loan_closed", counterparty = e.lender)
            is MoneyEvent.PremiumDue -> base.copy(type = "premium_due", counterparty = e.insurer, amountPaise = e.amount, dueEpochDay = e.dueDate.toEpochDay())
        }
    }

    fun toEvent(t: TxnEntity): MoneyEvent? {
        val at = Instant.ofEpochMilli(t.date)
        val acct = if (t.bank != null && t.last4 != null) AccountRef(t.bank, t.last4) else null
        return when (t.type) {
            "txn" -> MoneyEvent.AccountTxn(t.smsId, at, acct ?: return null, Direction.valueOf(t.direction!!), t.amountPaise!!, t.counterparty.orEmpty(),
                Channel.valueOf(t.channel ?: Channel.OTHER.name), t.balanceAfterPaise)
            "bounce" -> MoneyEvent.Bounce(t.smsId, at, acct ?: return null, t.amountPaise!!, t.counterparty.orEmpty(), BounceReason.valueOf(t.reason!!), t.balanceAfterPaise)
            "card_spend" -> MoneyEvent.CardSpend(t.smsId, at, t.bank.orEmpty(), t.cardLast4!!, t.amountPaise!!, t.counterparty.orEmpty())
            "card_statement" -> MoneyEvent.CardStatement(t.smsId, at, t.bank.orEmpty(), t.cardLast4!!, t.amountPaise!!, t.minDuePaise!!, LocalDate.ofEpochDay(t.dueEpochDay!!))
            "card_payment" -> MoneyEvent.CardPayment(t.smsId, at, t.bank.orEmpty(), t.cardLast4!!, t.amountPaise!!)
            "lender" -> MoneyEvent.LenderNotice(t.smsId, at, t.counterparty.orEmpty(), t.amountPaise, t.extraPaise)
            "mandate" -> MoneyEvent.MandateCreated(t.smsId, at, acct, t.counterparty.orEmpty(), t.extraPaise)
            "loan_closed" -> MoneyEvent.LoanClosed(t.smsId, at, t.counterparty.orEmpty())
            "premium_due" -> MoneyEvent.PremiumDue(t.smsId, at, t.counterparty.orEmpty(), t.amountPaise!!, LocalDate.ofEpochDay(t.dueEpochDay!!))
            else -> null
        }
    }
}
