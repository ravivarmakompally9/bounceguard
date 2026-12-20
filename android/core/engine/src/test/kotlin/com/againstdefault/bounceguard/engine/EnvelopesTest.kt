package com.againstdefault.bounceguard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZonedDateTime

class EnvelopesTest {
    private val acct = AccountRef("HDFC", "1234")
    private var id = 0L
    private fun out(d: LocalDate, r: Long, who: String, ch: Channel = Channel.UPI) =
        MoneyEvent.AccountTxn(++id, ZonedDateTime.of(d.atTime(12, 0), IST).toInstant(), acct, Direction.OUT, rupees(r), who, ch, null)
    private fun inn(d: LocalDate, r: Long) =
        MoneyEvent.AccountTxn(++id, ZonedDateTime.of(d.atTime(9, 0), IST).toInstant(), acct, Direction.IN, rupees(r), "MOM", Channel.UPI, rupees(50000))
    private fun snap(events: List<MoneyEvent>) = Snapshot(events, Profile(), DemoTime.clockAt(DemoTime.TODAY)) // today = 3 Feb 2027

    private fun d(m: Int, day: Int) = LocalDate.of(if (m >= 11) 2026 else 2027, m, day)

    private val full = listOf(
        inn(d(11, 1), 30000),
        out(d(11, 5), 900, "SWIGGY"), out(d(12, 5), 1200, "SWIGGY"), out(d(1, 5), 1500, "SWIGGY"),
        out(d(11, 9), 300, "UBER"), out(d(12, 9), 300, "UBER"), out(d(1, 9), 300, "UBER"),
        out(d(1, 20), 2000, "LOAN EMI", Channel.NACH),      // a bill: never in an envelope
        out(d(1, 21), 5000, "SELF TRANSFER"),                // own money moving: not spending
        out(d(2, 2), 400, "SWIGGY"), out(d(2, 3), 500, "UBER"), out(d(2, 3), 2000, "ATM WDL"),
    )

    @Test fun usualIsTheAverageOfTheFullMonths() {
        val r = Envelopes.of(snap(full))
        assertEquals(3, r.monthsUsed)
        val food = r.envelopes.first { it.category == Merchants.Category.FOOD }
        assertEquals(rupees(1200), food.usual)                // (900 + 1,200 + 1,500) / 3
        assertEquals(rupees(400), food.spent)
        assertEquals(rupees(800), food.left)
        assertEquals(33, food.percentUsed)
        assertFalse(food.over)
    }

    @Test fun overAndNewCategories() {
        val r = Envelopes.of(snap(full))
        val travel = r.envelopes.first { it.category == Merchants.Category.TRAVEL }
        assertTrue(travel.over)
        assertEquals(-rupees(200), travel.left)
        val cash = r.envelopes.first { it.category == Merchants.Category.CASH }
        assertEquals(0L, cash.usual)                          // no cash in earlier months
        assertEquals(100, cash.percentUsed)
    }

    @Test fun billsAndOwnTransfersStayOut() {
        val r = Envelopes.of(snap(full))
        assertTrue(r.envelopes.none { it.category == Merchants.Category.OTHER })
        assertEquals(rupees(2900), r.everydaySpent)          // 400 + 500 + 2,000
        assertEquals(rupees(1500), r.everydayUsual)          // 1,200 food + 300 travel
    }

    @Test fun onlyFullyCoveredMonthsCount() {
        val r = Envelopes.of(snap(listOf(inn(d(12, 15), 30000), out(d(12, 20), 5000, "SWIGGY"), out(d(1, 5), 1500, "SWIGGY"))))
        assertEquals(1, r.monthsUsed)                         // December starts mid-month, so only January
        assertEquals(rupees(1500), r.envelopes.single().usual)
    }

    @Test fun noHistoryMeansNoUsual() {
        val r = Envelopes.of(snap(listOf(inn(d(2, 1), 30000), out(d(2, 2), 300, "SWIGGY"))))
        assertEquals(0, r.monthsUsed)
        assertNull(r.envelopes.single().usual)
        assertNull(r.everydayUsual)
    }
}
