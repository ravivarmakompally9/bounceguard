package com.againstdefault.bounceguard.engine

import java.time.LocalDate

/** One pot of the Salary-Day Plan. Pots are virtual: no money moves (spec 13.3). */
data class Pot(val id: String, val label: String, val amount: Paise, val adjustable: Boolean = false)

data class SalaryPlanView(
    val salary: Paise, val salaryDate: LocalDate, val account: AccountRef, val nextSalary: LocalDate,
    val pots: List<Pot>, val bufferReason: String?,
) {
    val free: Paise get() = pots.first { it.id == "free" }.amount
    val gap: Paise get() = (-free).coerceAtLeast(0)
    fun pot(id: String) = pots.firstOrNull { it.id == id }
}

/** User's changes to the suggested plan, and whether it is locked (kept per salary month). */
data class PlanChoice(val goalPot: Paise? = null, val bufferPot: Paise? = null, val locked: Boolean = false)

object SalaryPlanner {
    /**
     * Suggested pots (spec 13.3): EMIs, rent and bills = what's due from this salary to the next one (paid ones included);
     * goal = the goals' monthly amount; buffer = 5% of salary if the buffer meter is red or amber, else 0;
     * free to spend = the rest, so the pots always add up exactly to the salary.
     */
    fun plan(s: Snapshot, choice: PlanChoice = PlanChoice()): SalaryPlanView? {
        val sal = s.salary ?: return null
        val salaryDate = sal.lastDate(s.today)
        val next = sal.nextDate(salaryDate.plusDays(1)).let { if (!it.isAfter(salaryDate)) salaryDate.plusMonths(1) else it }
        val until = next.minusDays(1)
        val due = s.bills.filter { b ->
            b.occurrences(salaryDate, until).isNotEmpty() || (b.lastPaid != null && !b.lastPaid.isBefore(salaryDate) && !b.lastPaid.isAfter(until))
        }
        fun sum(vararg k: BillKind) = due.filter { it.kind in k }.sumOf { it.amount }
        val emis = sum(BillKind.EMI); val rent = sum(BillKind.RENT)
        val bills = due.filter { it.kind != BillKind.EMI && it.kind != BillKind.RENT }.sumOf { it.amount }
        val goals = s.profile.goals
        val goalSuggested = goals.sumOf { it.monthly }
        val bufferLevel = s.health.meters.firstOrNull { it.id == MeterId.BUFFER }?.level
        val bufferSuggested = if (bufferLevel == Level.RED || bufferLevel == Level.AMBER) sal.amount * 5 / 100 else 0
        val goalPot = choice.goalPot ?: goalSuggested
        val bufferPot = choice.bufferPot ?: bufferSuggested
        val free = sal.amount - emis - rent - bills - goalPot - bufferPot
        val goalLabel = goals.firstOrNull()?.name?.substringBefore(" trip") ?: "Goals"
        return SalaryPlanView(sal.amount, salaryDate, sal.account, next, listOf(
            Pot("emis", "EMIs", emis), Pot("rent", "Rent", rent), Pot("bills", "Bills", bills),
            Pot("goal", goalLabel, goalPot, adjustable = true), Pot("buffer", "Buffer", bufferPot, adjustable = true), Pot("free", "Free", free),
        ), bufferReason = when (bufferLevel) { Level.RED -> "red"; Level.AMBER -> "amber"; else -> null })
    }
}

/** Fresh-start days (spec 13.3): the 1st, salary day and festivals. 2027 dates; check against the official state list. */
object FreshStart {
    val FESTIVALS_2027 = mapOf(
        LocalDate.of(2027, 1, 1) to "New Year", LocalDate.of(2027, 1, 14) to "Sankranti",
        LocalDate.of(2027, 4, 7) to "Ugadi", LocalDate.of(2027, 10, 29) to "Diwali",
    )
    fun reason(today: LocalDate, salaryDay: LocalDate?): String? = when {
        FESTIVALS_2027.containsKey(today) -> FESTIVALS_2027[today]
        salaryDay == today -> "Salary day"
        today.dayOfMonth == 1 -> "New month"
        else -> null
    }
}
