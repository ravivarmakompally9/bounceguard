package com.againstdefault.bounceguard.engine

import java.time.Instant
import java.time.LocalDate

/** What the user told us (onboarding answers, confirmations). Everything is optional. */
data class Profile(
    val name: String = "",
    /** Name written in Telugu and Hindi script, for spoken alerts. */
    val nameTe: String? = null,
    val nameHi: String? = null,
    /** "te", "hi" or "en". */
    val language: String = "en",
    /** Coach tone: gentle, strict or funny. */
    val tone: String = "gentle",
    val age: Int? = null,
    val job: String? = null,              // salaried / self-employed / gig
    val dependants: Int? = null,
    val rent: Paise? = null,              // confirmed rent, if any
    val hasHealthCover: Boolean? = null,
    val hasTermCover: Boolean? = null,
    val investsMonthly: Boolean? = null,
    val safetyBuffer: Paise = rupees(500),
    /** User-confirmed bill names by merchant key, e.g. "BAJAJ FIN" -> "Bike EMI". */
    val billLabels: Map<String, String> = emptyMap(),
    /** Monthly average balance the user entered, per account. */
    val mab: Map<AccountRef, Paise> = emptyMap(),
    val notMineToPlan: Set<AccountRef> = emptySet(),
    val goals: List<Goal> = emptyList(),
    val bufferTargetMonthsOverride: Int? = null,
    /** "Is this a bill?" answers, by merchant key (spec 11.3.1 step 6: answers are remembered). */
    val confirmedBills: Set<String> = emptySet(),
    val rejectedBills: Set<String> = emptySet(),
    /** The locked Salary-Day Plan for this pay cycle, if any (its pots come out of free to spend). */
    val lockedPlan: PlanChoice? = null,
    /** Bills the user added by hand (Bills tab), counted like the ones found in SMS. */
    val userBills: List<UserBill> = emptyList(),
    /** Salary the user told us; used only when the SMS show no salary. */
    val statedSalary: StatedSalary? = null,
    /** How the user likes to save (money profile). */
    val savingStyle: SavingStyle? = null,
    /** Salary amount the user corrected on the Talk-to-Start confirm step (wins over the SMS amount). */
    val salaryFix: Paise? = null,
    /** The salary credit (its date) that [salaryFix] corrects; the fix stops counting once a newer salary arrives. */
    val salaryFixFor: LocalDate? = null,
)

data class Goal(val name: String, val target: Paise, val saved: Paise, val byDate: LocalDate, val monthly: Paise, val savedThisMonth: Paise = 0,
                /** Sunday "Did you put money aside?" answers: (date, amount). */
                val saves: List<Pair<LocalDate, Paise>> = emptyList(), val photoUri: String? = null) {
    fun savedBetween(fromExclusive: LocalDate, to: LocalDate) = saves.filter { it.first.isAfter(fromExclusive) && !it.first.isAfter(to) }.sumOf { it.second }
}

/**
 * The cleaned ledger built from parsed SMS events: accounts, latest balances, own transfers marked.
 * Every engine reads from here.
 */
class Ledger(events: List<MoneyEvent>) {
    val events: List<MoneyEvent> = events.distinctBy { it.smsId }.sortedBy { it.at }

    val txns: List<MoneyEvent.AccountTxn> = this.events.filterIsInstance<MoneyEvent.AccountTxn>()
    val bounces = this.events.filterIsInstance<MoneyEvent.Bounce>()
    val cardStatements = this.events.filterIsInstance<MoneyEvent.CardStatement>()
    val cardPayments = this.events.filterIsInstance<MoneyEvent.CardPayment>()
    val cardSpends = this.events.filterIsInstance<MoneyEvent.CardSpend>()

    val accounts: List<AccountRef> =
        (txns.map { it.account } + bounces.map { it.account }).distinct().sortedBy { it.bank }

    data class Balance(val amount: Paise, val seenAt: Instant)

    /** Latest balance per account = the last SMS that carried an available balance. */
    val latestBalance: Map<AccountRef, Balance> = accounts.associateWith { a ->
        this.events.lastOrNull { (it as? MoneyEvent.AccountTxn)?.let { t -> t.account == a && t.balanceAfter != null } == true ||
            (it as? MoneyEvent.Bounce)?.let { b -> b.account == a && b.balanceAfter != null } == true }
            ?.let { e ->
                val bal = (e as? MoneyEvent.AccountTxn)?.balanceAfter ?: (e as MoneyEvent.Bounce).balanceAfter!!
                Balance(bal, e.at)
            }
    }.filterValues { it != null }.mapValues { it.value!! }

    /** Money moved between the user's own accounts (never income, never spending, never a bill). */
    fun isOwnTransfer(t: MoneyEvent.AccountTxn): Boolean {
        val cp = t.counterparty.uppercase()
        if ("SELF" in cp) return true
        return accounts.any { it != t.account && Regex("""X+${it.last4}\b""").containsMatchIn(cp) }
    }

    fun key(t: MoneyEvent.AccountTxn) = Merchants.key(t.counterparty)

    /** Card bills paid from a bank account mention the card number. */
    fun isCardPayment(t: MoneyEvent.AccountTxn) =
        t.channel == Channel.CARD_PAYMENT || cardStatements.any { s -> Regex("""X+${s.cardLast4}\b""").containsMatchIn(t.counterparty.uppercase()) }
}
