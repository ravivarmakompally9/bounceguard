package com.againstdefault.bounceguard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset

class UnevenIncomeTest {
    private val acct = AccountRef("SBI", "4321")

    private fun credit(id: Long, date: String, amount: Long) = MoneyEvent.AccountTxn(id, LocalDate.parse(date).atTime(10, 0).atZone(IST).toInstant(),
        acct, Direction.IN, rupees(amount), "NEFT-ACME SALARY", Channel.TRANSFER, rupees(amount + 1000))

    private fun salary(job: String?, vararg amounts: Long): Paise? {
        val ev = amounts.mapIndexed { i, a -> credit(i + 1L, LocalDate.of(2026, 9 + i, 1).toString(), a) }
        return BillEngine(Ledger(ev), Profile(job = job)).salary?.amount
    }

    @Test fun gigWorkerPlansWithTheLowestOfTheLast3Months() {
        assertEquals(rupees(18000), salary("gig", 25000, 18000, 22000))
        assertEquals(rupees(18000), salary("self-employed", 25000, 18000, 19000))
    }

    @Test fun salariedWithPayThatMovesMoreThan20PercentAlsoUsesTheLowest() {
        assertEquals(rupees(20000), salary("salaried", 30000, 20000, 30000))
        assertEquals(rupees(20000), salary(null, 30000, 20000, 30000))
    }

    @Test fun steadySalaryUsesTheLastCredit() {
        assertEquals(rupees(31000), salary("salaried", 30000, 30000, 31000))
        assertEquals(rupees(30000), salary("gig", 30000))
    }

    @Test fun planAmountOnlyLooksAtTheLast3() {
        assertEquals(rupees(31000), BillEngine.planAmount(listOf(rupees(5000), rupees(30000), rupees(30000), rupees(31000)), "salaried"))
        assertEquals(rupees(30000), BillEngine.planAmount(listOf(rupees(5000), rupees(30000), rupees(30000), rupees(31000)), "gig"))
    }

    /** SMS refused: one opening-balance row + what the user typed must give a real free-to-spend and a health score. */
    @Test fun manualEntryGivesFreeToSpendAndHealth() {
        val today = LocalDate.parse("2026-12-20")
        val clock = Clock.fixed(today.atTime(9, 0).atZone(IST).toInstant(), IST)
        val manual = AccountRef("SBI", "0000")
        val opening = MoneyEvent.AccountTxn(-1, clock.instant(), manual, Direction.IN, 0, "OPENING BALANCE", Channel.OTHER, rupees(20000))
        val profile = Profile(job = "salaried", rent = rupees(8000),
            statedSalary = StatedSalary(rupees(40000), 1, manual),
            userBills = listOf(
                UserBill(1, "Rent", BillKind.RENT, rupees(8000), 5, manual, today),
                UserBill(2, "Bike EMI", BillKind.EMI, rupees(3000), 25, manual, today),
            ))
        val s = Snapshot(listOf(opening), profile, clock)
        assertFalse(s.isEmpty)
        assertNotNull(s.salary)
        assertEquals(rupees(40000), s.salary!!.amount)
        val f = s.forecast.freeToSpend
        assertEquals(rupees(20000), f.balances)
        assertTrue("bills before salary counted", f.billsBeforeSalary >= rupees(3000))
        assertTrue(f.value < rupees(20000))
        val h = s.health
        assertTrue(h.meters.isNotEmpty())
        assertTrue(h.meters.any { it.id == MeterId.EMI && it.level != Level.UNKNOWN })
    }

    @Test fun aCorrectedSalaryCountsUntilTheNextSalaryArrives() {
        val ev = listOf(credit(1, "2026-11-01", 30000), credit(2, "2026-12-01", 30000))
        val fixed = Profile(salaryFix = rupees(28000), salaryFixFor = LocalDate.parse("2026-12-01"))
        assertEquals(rupees(28000), BillEngine(Ledger(ev), fixed).salary?.amount)
        assertEquals(rupees(31000), BillEngine(Ledger(ev + credit(3, "2027-01-01", 31000)), fixed).salary?.amount)
    }
}
