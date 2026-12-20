package com.againstdefault.bounceguard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Who charged me?": UPI to people is left out, and "seen before" means seen in the last 90 days. */
class AlertsTest {
    private val acct = AccountRef("HDFC", "1234")
    private var id = 0L
    private fun out(daysAgo: Long, rs: Long, who: String, ch: Channel = Channel.UPI) =
        MoneyEvent.AccountTxn(++id, DemoTime.TODAY.minusDays(daysAgo).toInstant(), acct, Direction.OUT, rupees(rs), who, ch, rupees(20000))

    private fun unknown(vararg events: MoneyEvent): List<Alert.UnknownDebit> {
        val s = Snapshot(events.toList(), Profile(), DemoTime.clockAt(DemoTime.TODAY))
        return s.alerts.filterIsInstance<Alert.UnknownDebit>()
    }

    @Test fun upiToAPersonIsNotAnUnknownCharge() {
        assertTrue(unknown(out(1, 5000, "RAMESH KUMAR")).isEmpty())
        assertTrue(unknown(out(1, 5000, "UPI/ravi.k@okaxis")).isEmpty())
        assertTrue(unknown(out(1, 5000, "9876543210@ybl")).isEmpty())
    }

    @Test fun unknownMerchantStillAlerts() {
        assertEquals(1, unknown(out(1, 5000, "PLAYMAX")).size)
        assertEquals(1, unknown(out(1, 5000, "SHREE TRADERS")).size)
        assertEquals(1, unknown(out(1, 5000, "RAMESH KUMAR", Channel.OTHER)).size)   // not UPI: still asked
    }

    @Test fun seenOnlyLongAgoCountsAsNew() {
        assertEquals(1, unknown(out(120, 2000, "PLAYMAX"), out(1, 5000, "PLAYMAX")).size)
        assertTrue(unknown(out(40, 2000, "PLAYMAX"), out(1, 5000, "PLAYMAX")).isEmpty())
    }

    @Test fun personCheck() {
        assertTrue(AlertRules.looksLikePerson("LAKSHMI K"))
        assertFalse(AlertRules.looksLikePerson("CMR SHOPPING MALL"))
        assertFalse(AlertRules.looksLikePerson("swiggy@icici"))
        assertFalse(AlertRules.looksLikePerson("PLAYMAX"))
    }
}
