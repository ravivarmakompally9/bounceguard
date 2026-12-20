package com.againstdefault.bounceguard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AfterBounceTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun nextReportDateIsTheNextOf9th16th23rdOrMonthEnd() {
        assertEquals(d("2026-12-09"), AfterBounce.nextReportDate(d("2026-12-05")))
        assertEquals(d("2026-12-16"), AfterBounce.nextReportDate(d("2026-12-09")))
        assertEquals(d("2026-12-23"), AfterBounce.nextReportDate(d("2026-12-20")))
        assertEquals(d("2026-12-31"), AfterBounce.nextReportDate(d("2026-12-23")))
        assertEquals(d("2027-01-09"), AfterBounce.nextReportDate(d("2026-12-31")))
        assertEquals(d("2027-02-28"), AfterBounce.nextReportDate(d("2027-02-24")))
    }

    @Test fun retryNeedAndDefaults() {
        assertEquals(d("2026-12-09"), AfterBounce.defaultRetry(d("2026-12-05")))
        assertEquals(rupees(2500), AfterBounce.neededForRetry(rupees(3450), rupees(950)))
        assertEquals(0L, AfterBounce.neededForRetry(rupees(3450), rupees(5000)))
        assertEquals(rupees(3450), AfterBounce.neededForRetry(rupees(3450), null))
        assertEquals(rupees(1298) to false, AfterBounce.totalCost(rupees(590), rupees(708)))
        assertEquals(rupees(1298) to true, AfterBounce.totalCost(null, rupees(708)))
    }

    @Test fun timingMismatchWhenSalaryComesAfterTheEmi() {
        val acct = AccountRef("ICICI", "1234")
        val emi = Bill("Bike EMI", "BAJAJ FIN", BillKind.EMI, acct, rupees(3450), Cadence.MONTHLY, d("2027-01-05"), d("2026-12-09"))
        val late = Salary("ACME", rupees(30000), 7, listOf(acct), listOf(d("2026-12-07")))
        val early = late.copy(usualDay = 1)
        assertTrue(AfterBounce.timingMismatch(late, emi))
        assertFalse(AfterBounce.timingMismatch(early, emi))
        assertEquals(9, AfterBounce.suggestedEmiDay(late))
    }
}
