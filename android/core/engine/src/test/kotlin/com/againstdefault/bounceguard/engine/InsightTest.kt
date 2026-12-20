package com.againstdefault.bounceguard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class InsightTest {
    private val acct = AccountRef("HDFC", "1234")
    private val today = DemoTime.TODAY.toLocalDate() // Wed 3 Feb 2027
    private var id = 0L
    private fun out(daysAgo: Long, rs: Long, who: String) =
        MoneyEvent.AccountTxn(++id, DemoTime.TODAY.minusDays(daysAgo).toInstant(), acct, Direction.OUT, rupees(rs), who, Channel.UPI, rupees(20000))
    private val start = MoneyEvent.AccountTxn(++id, DemoTime.TODAY.minusDays(20).toInstant(), acct, Direction.IN, rupees(2000), "MOM", Channel.UPI, rupees(25000))
    private val goa = Goal("Goa trip", rupees(20000), rupees(8800), LocalDate.of(2027, 5, 31), 0)

    @Test fun foodDownVsLastWeek() {
        val events = listOf(start, out(10, 600, "SWIGGY"), out(9, 400, "ZOMATO"), out(2, 500, "SWIGGY"), out(1, 320, "ZOMATO"))
        val s = Snapshot(events, Profile(), DemoTime.clockAt(DemoTime.TODAY))
        val i = Insights.pick(s)!!
        assertEquals(Insight.Kind.CATEGORY_DOWN, i.kind)
        assertEquals(Merchants.Category.FOOD, i.category)
        assertEquals(rupees(180), i.amount)
        assertEquals(18, i.percent)
    }

    @Test fun smallChangesAreNotSaid() {
        val c = Insights.categoryChange(mapOf(Merchants.Category.FOOD to rupees(950)), mapOf(Merchants.Category.FOOD to rupees(1000)))
        assertNull(c) // ₹50 less: under ₹100
        val up = Insights.categoryChange(mapOf(Merchants.Category.FUEL to rupees(1500)), mapOf(Merchants.Category.FUEL to rupees(1000)))!!
        assertEquals(Insight.Kind.CATEGORY_UP, up.kind)
        assertEquals(50, up.percent)
    }

    @Test fun goalWhenNothingElse() {
        val s = Snapshot(listOf(start), Profile(goals = listOf(goa)), DemoTime.clockAt(DemoTime.TODAY))
        val i = Insights.pick(s)!!
        assertEquals(Insight.Kind.GOAL, i.kind)
        assertEquals("Goa trip", i.name)
        assertEquals(44, i.percent)
        assertEquals(UserMoney.weekly(GoalMath.monthlyNeeded(goa, today)), i.amount)
    }

    @Test fun shortfallBeatsEverything() {
        val low = MoneyEvent.AccountTxn(++id, DemoTime.TODAY.minusDays(1).toInstant(), acct, Direction.IN, rupees(500), "MOM", Channel.UPI, rupees(3000))
        val profile = Profile(
            statedSalary = StatedSalary(rupees(40000), 10, acct),
            userBills = listOf(UserBill(1, "Bike EMI", BillKind.EMI, rupees(8000), 8, acct, today)),
            goals = listOf(goa),
        )
        val s = Snapshot(listOf(start, low), profile, DemoTime.clockAt(DemoTime.TODAY))
        val i = Insights.pick(s)!!
        assertEquals(Insight.Kind.SHORTFALL, i.kind)
        assertEquals("Bike EMI", i.name)
        assertEquals(s.forecast.shortfalls.first().amount, i.amount)
    }
}
