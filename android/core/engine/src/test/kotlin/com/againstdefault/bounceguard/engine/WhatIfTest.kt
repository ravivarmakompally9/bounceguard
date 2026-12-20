package com.againstdefault.bounceguard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WhatIfTest {
    private val acct = AccountRef("HDFC", "1234")
    private val today = DemoTime.TODAY.toLocalDate() // Wed 3 Feb 2027
    private val events = listOf(
        MoneyEvent.AccountTxn(1, DemoTime.TODAY.minusDays(1).toInstant(), acct, Direction.IN, rupees(2000), "MOM", Channel.UPI, rupees(12000)),
    )
    private val profile = Profile(
        statedSalary = StatedSalary(rupees(40000), 7, acct),
        userBills = listOf(UserBill(1, "Bike EMI", BillKind.EMI, rupees(8000), 8, acct, today)),
    )
    private val s = Snapshot(events, profile, DemoTime.clockAt(DemoTime.TODAY))

    @Test fun noChangeGivesTheSameForecast() {
        val w = WhatIf.run(s, 0, 0)
        assertEquals(s.forecast.lines, w.lines)
        assertEquals(s.forecast.shortfalls, w.shortfalls)
        assertEquals(s.forecast.freeToSpend, w.free)
        assertTrue(w.shortfalls.isEmpty())
        assertEquals(rupees(11500), w.free.value) // 12,000 − ₹500 buffer
    }

    @Test fun surpriseBillComesOffToday() {
        val w = WhatIf.run(s, 0, rupees(5000))
        assertEquals(rupees(7000), w.lines[acct]!!.first().balance)
        assertEquals(rupees(6500), w.free.value)
        assertEquals(acct, w.billAccount)
        assertTrue(w.shortfalls.isEmpty()) // salary on 7 Feb still covers the 8 Feb EMI
    }

    @Test fun lateSalaryMovesTheJumpAndCountsTheBillsBeforeIt() {
        val w = WhatIf.run(s, 3, 0)
        val line = w.lines[acct]!!
        assertEquals(rupees(12000), line.first { it.date == LocalDate.of(2027, 2, 7) }.balance)
        assertEquals(rupees(44000), line.first { it.date == LocalDate.of(2027, 2, 10) }.balance) // 12,000 − 8,000 EMI + 40,000
        assertEquals(LocalDate.of(2027, 2, 10), w.free.nextSalary)
        assertEquals(7, w.free.daysToSalary)
        assertEquals(rupees(3500), w.free.value) // 12,000 − 8,000 EMI − 500 buffer
        assertTrue(w.shortfalls.isEmpty())
    }

    @Test fun bothTogetherMakeTheEmiFallShort() {
        val w = WhatIf.run(s, 3, rupees(5000))
        val first = w.shortfalls.first()
        assertEquals("Bike EMI", first.bill.name)
        assertEquals(LocalDate.of(2027, 2, 8), first.due)
        assertEquals(rupees(1500), first.amount) // 8,000 + 500 buffer − 7,000
        assertEquals(-rupees(1500), w.free.value)
    }
}
