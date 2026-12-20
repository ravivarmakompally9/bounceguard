package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.BillKind
import com.againstdefault.bounceguard.engine.BillSentence
import com.againstdefault.bounceguard.engine.DemoTime
import com.againstdefault.bounceguard.engine.MoneyEvent
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.engine.StatedSalary
import com.againstdefault.bounceguard.engine.UserBill
import com.againstdefault.bounceguard.engine.rupees
import com.againstdefault.bounceguard.sms.DemoInbox.toRawSms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Bills and salary the user adds by hand feed the forecast exactly once (Bills tab, money profile). */
class UserMoneyTest {
    private val events = SmsPipeline.run(DemoInbox.load().toRawSms()).events
    private val clock = DemoTime.clockAt(DemoTime.TODAY)
    private val base = Snapshot(events, DemoProfile.profile, clock)
    private val sbi = base.ledger.accounts.first { it.bank == "SBI" }
    private val icici = base.ledger.accounts.first { it.bank == "ICICI" }
    private val today = base.today
    private fun with(vararg b: UserBill) = Snapshot(events, DemoProfile.profile.copy(userBills = b.toList()), clock)

    @Test fun baseStaysAtTheAnswerSheet() = assertEquals(rupees(6_300), base.forecast.freeToSpend.value)

    @Test fun laptopEmiLowersFreeToSpendByItsAmount() {
        val s = with(UserBill(1, "Laptop EMI", BillKind.EMI, rupees(2_500), 10, sbi, today))
        assertEquals(rupees(6_300 - 2_500), s.forecast.freeToSpend.value)
        assertTrue(s.bills.any { it.name == "Laptop EMI" && it.nextDue == LocalDate.of(2027, 2, 10) })
        // it is in SBI's balance line: the 10 Feb drop is ₹2,500 deeper than without it
        fun on(snap: Snapshot, d: LocalDate) = snap.forecast.lines[sbi]!!.first { it.date == d }.balance
        val d = LocalDate.of(2027, 2, 10)
        assertEquals(rupees(2_500), on(base, d) - on(s, d))
    }

    @Test fun reAddingABillFromSmsIsNotCountedTwice() {
        val s = with(UserBill(2, "Bike loan", BillKind.EMI, rupees(3_450), 5, icici, today))
        assertEquals(rupees(6_300), s.forecast.freeToSpend.value)
        assertEquals(base.bills.size, s.bills.size)
    }

    @Test fun statedSalaryIsUsedWhenSmsHaveNone() {
        val noSalary = events.filterNot { it is MoneyEvent.AccountTxn && "SALARY" in it.counterparty.uppercase() }
        val s = Snapshot(noSalary, DemoProfile.profile.copy(statedSalary = StatedSalary(rupees(42_000), 1, icici)), clock)
        assertTrue(s.salary!!.stated && s.salary!!.reliable)
        assertEquals(LocalDate.of(2027, 3, 1), s.forecast.freeToSpend.nextSalary)
        assertEquals(LocalDate.of(2027, 2, 1), s.salary!!.lastDate(s.today))        // no SMS date: the latest pay day
        com.againstdefault.bounceguard.engine.SalaryPlanner.plan(s)                   // must not crash without an SMS date
    }

    @Test fun sentencesBecomeDrafts() {
        BillSentence.parse("laptop EMI 2,500 on the 10th").let {
            assertEquals("Laptop EMI", it.name); assertEquals(2_500L, it.amount); assertEquals(10, it.day); assertEquals(BillKind.EMI, it.kind)
        }
        BillSentence.parse("rent 12k every 1st").let {
            assertEquals("Rent", it.name); assertEquals(12_000L, it.amount); assertEquals(1, it.day); assertEquals(BillKind.RENT, it.kind)
        }
        BillSentence.parse("Netflix ₹649 on 8th").let {
            assertEquals("Netflix", it.name); assertEquals(649L, it.amount); assertEquals(8, it.day); assertEquals(BillKind.SUBSCRIPTION, it.kind)
        }
        BillSentence.parse("bike insurance 8400").let { assertEquals(8_400L, it.amount); assertEquals(null, it.day); assertEquals(BillKind.INSURANCE, it.kind) }
    }
}
