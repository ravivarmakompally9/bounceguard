package com.againstdefault.bounceguard.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/* Tables from the build spec, section 5 (data model). Amounts are stored in paise (Long) to avoid rounding. */

@Entity(tableName = "account")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bank: String, val last4: String, val nickname: String? = null,
    val isSalaryAccount: Boolean = false, val isSpendingAccount: Boolean = true,
    val lastBalancePaise: Long? = null, val lastBalanceAt: Long? = null,
    val mabRequiredPaise: Long? = null, val bankAppPackage: String? = null,
    val notMineToPlan: Boolean = false,
)

@Entity(tableName = "sms_seen", indices = [Index(value = ["smsHash"], unique = true)])
data class SmsSeenEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val smsHash: String, val sender: String, val receivedAt: Long,
    val parseStatus: String, // regex / model / unknown / ignored
    val source: String = "sms",
)

/**
 * One parsed money event from an SMS (debit, credit, bounce, card statement, ...). The SMS text itself is
 * never stored. [type] says which fields are used. Amounts in paise.
 */
@Entity(tableName = "txn", indices = [Index("date"), Index("source")])
data class TxnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val smsId: Long,
    val type: String,          // txn / bounce / card_spend / card_statement / card_payment / lender / mandate / loan_closed / premium_due
    val bank: String?, val last4: String?,
    val direction: String?,    // OUT / IN
    val amountPaise: Long?,
    val counterparty: String?, // raw merchant / lender / insurer text
    val channel: String?,
    val date: Long,            // epoch millis
    val balanceAfterPaise: Long?,
    val cardLast4: String? = null,
    val minDuePaise: Long? = null,
    val dueEpochDay: Long? = null,
    val extraPaise: Long? = null, // bounce charge, mandate max
    val reason: String? = null,
    val source: String,        // sms / notification / voice / manual / demo
)

@Entity(tableName = "bill_series")
data class BillSeriesEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val merchantKey: String, val kind: String, // emi / sip / insurance / subscription / rent / card / utility / charge
    val accountId: Long?, val amountPaise: Long, val amountTolerancePct: Int = 10,
    val cadence: String, val nextDue: Long?, val lastPaid: Long?, val status: String, // active / trial / zombie / cancelled / closed
    val userConfirmed: Boolean = false, val trialEnds: Long? = null,
)

@Entity(tableName = "card_statement")
data class CardStatementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cardLast4: String, val totalDuePaise: Long, val minDuePaise: Long, val dueDate: Long,
    val paidAmountPaise: Long? = null, val paidAt: Long? = null,
)

@Entity(tableName = "bounce")
data class BounceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val billId: Long?, val date: Long, val reason: String, // funds / technical
    val chargesPaise: Long, val retryExpectedBy: Long?, val reportedByDate: Long?, val status: String,
)

@Entity(tableName = "forecast_day", primaryKeys = ["accountId", "date"])
data class ForecastDayEntity(val accountId: Long, val date: Long, val projectedBalancePaise: Long, val shortfallPaise: Long)

@Entity(tableName = "alert")
data class AlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // shortfall / trial / price_hike / zombie / unknown_debit / card_min / bounce / retry / drift / timing
    val targetId: Long?, val level: String, // card / notification / call
    val shownAt: Long?, val userAction: String? = null,
)

@Entity(tableName = "goal")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val targetPaise: Long, val byDate: Long, val photoUri: String? = null,
    val savedSoFarPaise: Long = 0, val monthlyNeededPaise: Long = 0, val status: String = "active",
)

@Entity(tableName = "salary_plan")
data class SalaryPlanEntity(@PrimaryKey val month: String, val salaryPaise: Long, val potsJson: String, val lockedAt: Long?)

@Entity(tableName = "reminder_rule")
data class ReminderRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trigger: String, val actionText: String, val amountPaise: Long?, val enabled: Boolean = true,
)

@Entity(tableName = "checkin")
data class CheckinEntity(@PrimaryKey val week: String, val onTrack: Boolean, val savedThisWeekPaise: Long, val templateId: String)

@Entity(tableName = "voice_clip")
data class VoiceClipEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val purpose: String, val fileUri: String, val linkedBillId: Long?)

@Entity(tableName = "result_log")
data class ResultLogEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val alertId: Long, val actedOn: Boolean, val amountMovedPaise: Long?, val date: Long)

/**
 * A bank SMS neither the rules nor the Money Brain could read, waiting in "Check these" (spec 2.1).
 * The SMS text is NOT kept: only a short preview with account / reference digits masked, and only until the user decides.
 */
@Entity(tableName = "sms_check", indices = [Index(value = ["smsHash"], unique = true)])
data class SmsCheckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val smsHash: String, val smsId: Long, val sender: String, val receivedAt: Long,
    val preview: String,              // masked, at most 200 chars
    val last4: String? = null,        // account digits from the SMS, so a confirmed payment lands on the right account
    val brainTried: Boolean = false,
    val brainType: String? = null,    // what the Money Brain thought: debit / credit
    val brainAmountPaise: Long? = null, // only if that amount is written in the SMS
    val brainMerchant: String? = null,
    val source: String = "sms",       // sms / demo
)
