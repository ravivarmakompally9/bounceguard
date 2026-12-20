package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.Alert
import com.againstdefault.bounceguard.engine.AlertLevel
import com.againstdefault.bounceguard.engine.DemoTime
import com.againstdefault.bounceguard.engine.Direction
import com.againstdefault.bounceguard.engine.FreeToSpend
import com.againstdefault.bounceguard.engine.MoneyEvent
import com.againstdefault.bounceguard.engine.Money
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.sms.DemoInbox.toRawSms
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The engines against the hand-made answer sheet (spec 6.4, 11.7, 12.7, 15). */
class AnswerSheetTest {
    private val file = DemoInbox.load()
    private val raw = file.toRawSms()
    private val labels = file.messages.associate { it.id to it.label }
    private val out = SmsPipeline.run(raw)
    private val sheet = Json.parseToJsonElement(DemoInbox.answerSheetText()).jsonObject
    private val snap = Snapshot(out.events, DemoProfile.profile, DemoTime.clockAt(DemoTime.TODAY))
    private fun JsonObject.p(k: String) = Math.round(this[k]!!.jsonPrimitive.double * 100)

    @Test fun regexReadsEveryBankSms() {
        assertTrue("not understood: ${out.notUnderstood.map { it.body }}", out.notUnderstood.isEmpty())
        assertEquals(1, out.duplicates)
        assertEquals(4, out.ignored) // 3 promos + 1 OTP
    }

    @Test fun eachSmsBecomesTheRightKind() {
        val byId = out.hashes.keys.zip(out.events.map { it }).toMap() // order differs; check via smsId instead
        out.events.forEach { e ->
            val want = labels[e.smsId]
            val ok = when (e) {
                is MoneyEvent.AccountTxn -> (e.direction == Direction.OUT && want in setOf("debit", "charge", "transfer")) || (e.direction == Direction.IN && want == "credit")
                is MoneyEvent.Bounce -> want == "bounce"
                is MoneyEvent.CardSpend -> want == "card_spend"
                is MoneyEvent.CardStatement -> want == "card_statement"
                is MoneyEvent.CardPayment -> want == "card_payment"
                is MoneyEvent.LenderNotice -> want == "lender"
                is MoneyEvent.MandateCreated -> want == "mandate"
                is MoneyEvent.LoanClosed -> want == "loan_closed"
                is MoneyEvent.PremiumDue -> want == "premium_due"
            }
            assertTrue("SMS ${e.smsId} labelled $want parsed as $e", ok)
        }
        assertTrue(byId.isNotEmpty())
    }

    @Test fun balancesChainExactly() {
        // every debit/credit must take the previous balance to the next one: proves amounts and balances are read right
        snap.ledger.accounts.forEach { a ->
            val txns = snap.ledger.txns.filter { it.account == a && it.balanceAfter != null }
            txns.zipWithNext().forEach { (p, n) ->
                val expect = p.balanceAfter!! + (if (n.direction == Direction.IN) n.amount else -n.amount)
                assertEquals("$a after SMS ${n.smsId}", expect, n.balanceAfter)
            }
        }
    }

    @Test fun balancesMatch() {
        sheet["accounts"]!!.jsonArray.forEach { j ->
            val o = j.jsonObject
            val acct = snap.ledger.accounts.first { it.bank == o["bank"]!!.jsonPrimitive.content }
            assertEquals(o.p("balance"), snap.ledger.latestBalance[acct]!!.amount)
        }
    }

    @Test fun salaryAndDrift() {
        val s = snap.salary!!
        assertEquals(4200000L, s.amount); assertEquals(1, s.usualDay)
        assertEquals(listOf("ICICI", "SBI", "SBI"), s.accountHistory.map { it.bank })
        assertEquals(LocalDate.of(2027, 3, 1), s.nextDate(snap.today))
    }

    @Test fun billsMatch() {
        val want = sheet["bills"]!!.jsonArray.map { it.jsonObject }
        val got = snap.bills.associateBy { it.name }
        assertEquals("names: ${got.keys}", want.map { it["name"]!!.jsonPrimitive.content }.toSet(), got.keys)
        want.forEach { w ->
            val b = got[w["name"]!!.jsonPrimitive.content]!!
            assertEquals(b.name, w.p("amount"), b.amount)
            assertEquals(b.name, LocalDate.parse(w["nextDue"]!!.jsonPrimitive.content), b.nextDue)
            assertEquals(b.name, w["cadence"]!!.jsonPrimitive.content, b.cadence.label)
            val acct = w["account"]!!.let { if (it is kotlinx.serialization.json.JsonNull) null else it.jsonPrimitive.content }
            assertEquals(b.name, acct, b.account?.bank)
            w["previousAmount"]?.let { assertEquals(b.name, Math.round(it.jsonPrimitive.double * 100), b.previousAmount) }
            w["minDue"]?.let { assertEquals(b.name, Math.round(it.jsonPrimitive.double * 100), b.minDue) }
        }
    }

    @Test fun shortfallAndFix() {
        val sf = sheet["shortfall"]!!.jsonObject
        val s = snap.forecast.shortfalls.first()
        assertEquals("Bike EMI", s.bill.name)
        assertEquals(LocalDate.parse(sf["due"]!!.jsonPrimitive.content), s.due)
        assertEquals(sf.p("amount"), s.amount)
        val fix = assertNotNullAnd(snap.forecast.fix)
        assertEquals("SBI", fix.from.bank); assertEquals("ICICI", fix.to.bank)
        assertEquals(sf.p("amount"), fix.amount)
        assertEquals("2027-02-04T18:00", fix.deadline.toString())
        assertEquals(true, fix.keepsMab)
        // simulate rescue: the ICICI line no longer goes below zero before the EMI is paid
        val rescued = snap.forecast.rescued(fix)[fix.to]!!
        assertTrue(rescued.filter { !it.date.isAfter(s.due) }.all { it.balance >= 0 })
    }

    @Test fun freeToSpendMatches() {
        val f = sheet["freeToSpend"]!!.jsonObject
        val got = snap.forecast.freeToSpend
        assertEquals(f.p("balances"), got.balances)
        assertEquals(f.p("billsBeforeSalary"), got.billsBeforeSalary)
        assertEquals(f.p("goalThisMonth"), got.goalThisMonth)
        assertEquals(f.p("buffer"), got.buffer)
        assertEquals(f.p("value"), got.value)
        assertEquals(f["daysToSalary"]!!.jsonPrimitive.int, got.daysToSalary)
        assertEquals("₹242", Money.whole(got.perDay))
        assertEquals(f.p("usualDaily"), got.usualDaily)
        assertEquals(FreeToSpend.Colour.AMBER, got.colour)
    }

    @Test fun eachSampleAlertFiresOnce() {
        val a = snap.alerts
        assertEquals(1, a.count { it is Alert.PriceHike })
        assertEquals(1, a.count { it is Alert.TrialEnding })
        assertEquals(1, a.count { it is Alert.Zombie })
        assertEquals(1, a.count { it is Alert.UnknownDebit })
        assertEquals(1, a.count { it is Alert.CardMinimum })
        assertEquals(1, a.count { it is Alert.Bounced })
        assertEquals(1, a.count { it is Alert.Drift })
        val b = a.filterIsInstance<Alert.Bounced>().single()
        assertEquals(129800L, b.total)
        val u = a.filterIsInstance<Alert.UnknownDebit>().single()
        assertEquals(LocalDate.of(2027, 2, 5), u.reportBy)
    }

    @Test fun alertEscalates() {
        val morning = snap.shortfallLevel()!!.second
        assertEquals(AlertLevel.NOTIFICATION, morning)            // Wed 9:14, EMI on Fri
        val evening = Snapshot(out.events, DemoProfile.profile, DemoTime.clockAt(DemoTime.FAST_FORWARD)).shortfallLevel()!!.second
        assertEquals(AlertLevel.CALL, evening)                    // Wed 7 pm: the phone rings
        val late = Snapshot(out.events, DemoProfile.profile, DemoTime.clockAt(DemoTime.FAST_FORWARD.withHour(22))).shortfallLevel()!!.second
        assertEquals(AlertLevel.NOTIFICATION, late)               // never call after 9 pm
    }

    @Test fun moneyFormat() {
        assertEquals("₹2,350", Money.format(235000))
        assertEquals("₹17.70", Money.format(1770))
        assertEquals("₹1,23,456", Money.format(12345600))
        assertEquals("−₹1,850", Money.format(-185000))
    }

    private fun <T> assertNotNullAnd(v: T?): T { assertNotNull(v); return v!! }
}
