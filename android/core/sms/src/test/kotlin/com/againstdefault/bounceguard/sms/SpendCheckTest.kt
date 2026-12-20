package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.DemoTime
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.engine.SpendCheck
import com.againstdefault.bounceguard.engine.SpendVerdict.Kind
import com.againstdefault.bounceguard.engine.rupees
import com.againstdefault.bounceguard.sms.DemoInbox.toRawSms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import java.time.LocalDate

/** "Can I spend this?" on Ravi's sample data (spec 12.7: all three verdicts correct). */
class SpendCheckTest {
    private val snap = Snapshot(SmsPipeline.run(DemoInbox.load().toRawSms()).events, DemoProfile.profile, DemoTime.clockAt(DemoTime.TODAY))

    @Test fun smallSpendIsYes() {
        val v = SpendCheck.check(snap, rupees(500), "today", null)!!
        assertEquals(Kind.YES, v.kind); assertEquals("SBI", v.account.bank)
    }

    @Test fun moreThanFreeToSpendIsYesBut() {
        val v = SpendCheck.check(snap, rupees(6000) + rupees(500), "today", null)!!   // free to spend is ₹6,300
        assertEquals(Kind.YES_BUT, v.kind); assertEquals("Goa trip", v.goal!!.name); assertEquals(1, v.goalWeeks)
    }

    @Test fun phoneTodayIsNotNowWithEarliestSafeDate() {
        val v = SpendCheck.check(snap, rupees(15000), "today", null)!!
        assertEquals(Kind.NOT_NOW, v.kind)
        assertNotNull(v.shortBill)
        assertEquals(LocalDate.of(2027, 3, 1), v.earliestSafe)          // after salary on the 1st
        assertEquals(Kind.YES, SpendCheck.check(snap, rupees(15000), "after_salary", null)!!.kind)
    }
}

class CandidateTest {
    private val events = SmsPipeline.run(DemoInbox.load().toRawSms()).events
    @Test fun handPaidRepeatIsAskedNotCounted() {
        val s = Snapshot(events, DemoProfile.profile, DemoTime.clockAt(DemoTime.TODAY))
        assertEquals(listOf("CULTFIT"), s.billEngine.candidates.map { it.merchantKey })
        assertEquals(rupees(6300), s.forecast.freeToSpend.value)
        val yes = Snapshot(events, DemoProfile.profile.copy(confirmedBills = setOf("CULTFIT")), DemoTime.clockAt(DemoTime.TODAY))
        assertEquals(LocalDate.of(2027, 2, 4), yes.bills.first { it.merchantKey == "CULTFIT" }.nextDue)
        assertEquals(rupees(6300 - 1299), yes.forecast.freeToSpend.value)   // counted once confirmed
    }
}

/** Spec 10.9: all seven meters match the answer sheet; changing dependants changes targets and colours. */
class HealthTest {
    private val events = SmsPipeline.run(DemoInbox.load().toRawSms()).events
    private val sheet = kotlinx.serialization.json.Json.parseToJsonElement(DemoInbox.answerSheetText()).jsonObject["health"]!!.jsonObject

    @Test fun metersAndScoreMatchAnswerSheet() {
        val h = Snapshot(events, DemoProfile.profile, DemoTime.clockAt(DemoTime.TODAY)).health
        val want = sheet["meters"]!!.jsonObject
        val map = mapOf("emiToIncome" to com.againstdefault.bounceguard.engine.MeterId.EMI, "rentToIncome" to com.againstdefault.bounceguard.engine.MeterId.RENT,
            "savingsRate" to com.againstdefault.bounceguard.engine.MeterId.SAVINGS, "buffer" to com.againstdefault.bounceguard.engine.MeterId.BUFFER,
            "billsOnTime" to com.againstdefault.bounceguard.engine.MeterId.BILLS, "insurance" to com.againstdefault.bounceguard.engine.MeterId.INSURANCE,
            "investing" to com.againstdefault.bounceguard.engine.MeterId.INVESTING)
        map.forEach { (k, id) -> assertEquals(k, want[k]!!.jsonObject["level"]!!.jsonPrimitive.content.uppercase(), h.meter(id).level.name) }
        assertEquals(sheet["score"]!!.jsonPrimitive.int, h.score)
        assertEquals("Coping", h.band)
        assertEquals(4, h.bufferMonthsTarget)
        assertEquals(listOf("Turn on EMI Guard alerts for all EMIs.", "Keep ₹5,000 more in SBI this month.", "Put aside 10% of salary this month: ₹4,200."), h.actions)
    }

    @Test fun dependantsChangeTargetsAndColours() {
        val h = Snapshot(events, DemoProfile.profile.copy(dependants = 2), DemoTime.clockAt(DemoTime.TODAY)).health
        assertEquals(6, h.bufferMonthsTarget)
        assertEquals(com.againstdefault.bounceguard.engine.Level.AMBER, h.meter(com.againstdefault.bounceguard.engine.MeterId.INSURANCE).level)   // term cover now needed
    }
}

/** Spec 14.7: goal monthly amount, check-in numbers and streak on the sample data. */
class GoalsTest {
    private val events = SmsPipeline.run(DemoInbox.load().toRawSms()).events
    private val goa = DemoProfile.profile.goals.first()

    @Test fun monthlyAmountAndProgress() {
        assertEquals(rupees(4500), com.againstdefault.bounceguard.engine.GoalMath.monthlyNeeded(goa, LocalDate.of(2027, 2, 3)))
        assertEquals(44, com.againstdefault.bounceguard.engine.GoalMath.percent(goa))
        assertEquals(rupees(22500), com.againstdefault.bounceguard.engine.GoalMath.left(goa))
    }

    @Test fun lastSundayCheckinWeek() {
        val now = DemoTime.TODAY.toLocalDateTime()
        val end = com.againstdefault.bounceguard.engine.GoalMath.lastCheckin(now)
        assertEquals(java.time.LocalDateTime.of(2027, 1, 31, 19, 0), end)
        val w = com.againstdefault.bounceguard.engine.CheckIn.week(events, DemoProfile.profile, end)
        assertEquals(rupees(15450), w.nextWeekBills); assertEquals(2, w.nextWeekBillCount)     // rent 2 Feb + bike EMI 5 Feb
        println("week: in=${w.moneyIn} out=${w.moneyOut} top=${w.topCategory} ${w.topCategoryAmount} ${w.topMerchant} usual=${w.usualCategoryWeek} short=${w.nextShortfall?.amount}")
        assertEquals(listOf(true, true, false, true, true), com.againstdefault.bounceguard.engine.CheckIn.streak(events, DemoProfile.profile, now))
    }
}

/** Spec 13.7: pots add up to the salary; locking the plan changes free-to-spend. */
class SalaryPlanTest {
    private val events = SmsPipeline.run(DemoInbox.load().toRawSms()).events
    private val snap = Snapshot(events, DemoProfile.profile, DemoTime.clockAt(DemoTime.TODAY))

    @Test fun potsMatchTheFrameAndAddUp() {
        val p = com.againstdefault.bounceguard.engine.SalaryPlanner.plan(snap)!!
        assertEquals(LocalDate.of(2027, 2, 1), p.salaryDate); assertEquals("SBI", p.account.bank)
        assertEquals(listOf(5550L, 12000L, 11618L, 4500L, 2100L, 6232L), p.pots.map { it.amount / 100 })
        assertEquals(p.salary, p.pots.sumOf { it.amount })
        val changed = com.againstdefault.bounceguard.engine.SalaryPlanner.plan(snap, com.againstdefault.bounceguard.engine.PlanChoice(goalPot = rupees(5000)))!!
        assertEquals(rupees(6232 - 500), changed.free); assertEquals(changed.salary, changed.pots.sumOf { it.amount })
    }

    @Test fun lockingRemovesPotsFromFreeToSpend() {
        val locked = Snapshot(events, DemoProfile.profile.copy(lockedPlan = com.againstdefault.bounceguard.engine.PlanChoice(rupees(4500), rupees(2100), locked = true)),
            DemoTime.clockAt(DemoTime.TODAY))
        assertEquals(rupees(6300 - 2100), locked.forecast.freeToSpend.value)
    }
}
