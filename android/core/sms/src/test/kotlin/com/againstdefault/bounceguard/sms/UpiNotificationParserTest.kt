package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.AccountRef
import com.againstdefault.bounceguard.engine.Channel
import com.againstdefault.bounceguard.engine.Direction
import com.againstdefault.bounceguard.engine.rupees
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class UpiNotificationParserTest {
    private val gpay = "com.google.android.apps.nbu.paisa.user"
    private val phonepe = "com.phonepe.app"
    private val paytm = "net.one97.paytm"
    private val bhim = "in.org.npci.upiapp"
    private val t0 = Instant.parse("2027-02-03T08:15:00Z")

    private fun p(pkg: String, title: String, text: String = "", at: Instant = t0) =
        UpiNotificationParser.parse(UpiNotificationParser.Notif(pkg, title, text, at))

    private fun check(pkg: String, title: String, text: String, dir: Direction, rs: Long, payee: String) {
        val r = p(pkg, title, text) ?: error("not parsed: $title | $text")
        assertEquals("$title | $text", dir, r.direction)
        assertEquals("$title | $text", rupees(rs), r.amount)
        assertEquals("$title | $text", payee, r.payee)
    }

    @Test fun googlePay() {
        check(gpay, "₹250 paid to Ramesh Tea Stall", "Paid via UPI", Direction.OUT, 250, "Ramesh Tea Stall")
        check(gpay, "Suresh Kumar paid you ₹500", "Tap to view", Direction.IN, 500, "Suresh Kumar")
        assertEquals("Priya Sharma", p(gpay, "Received ₹1,200.50", "from Priya Sharma")!!.payee)
        assertEquals(120050L, p(gpay, "Received ₹1,200.50", "from Priya Sharma")!!.amount)
    }

    @Test fun phonePe() {
        check(phonepe, "Payment Successful", "Paid ₹499 to Swiggy from your HDFC Bank account", Direction.OUT, 499, "Swiggy")
        check(phonepe, "Received ₹500 from Anil Kumar", "in your SBI account", Direction.IN, 500, "Anil Kumar")
        check(phonepe, "₹40 sent to Raju Kirana", "", Direction.OUT, 40, "Raju Kirana")
    }

    @Test fun paytm() {
        check(paytm, "You paid ₹120 to Uber", "UPI Ref 703912345678", Direction.OUT, 120, "Uber")
        check(paytm, "Rs.85 paid successfully to Chai Point", "", Direction.OUT, 85, "Chai Point")
        check(paytm, "Received Rs 300 from Kiran", "in your bank account", Direction.IN, 300, "Kiran")
    }

    @Test fun bhim() {
        check(bhim, "Debited ₹100 to ramesh@okaxis", "Transaction successful", Direction.OUT, 100, "ramesh@okaxis")
        check(bhim, "Credited ₹200 from mohan@ybl", "", Direction.IN, 200, "mohan@ybl")
    }

    @Test fun hindi() {
        check(phonepe, "₹250 का भुगतान रमेश टी स्टॉल को किया गया", "", Direction.OUT, 250, "रमेश टी स्टॉल")
        check(gpay, "आपने Uber को ₹120 का भुगतान किया", "", Direction.OUT, 120, "Uber")
        check(paytm, "आपको सुरेश से ₹500 मिले", "", Direction.IN, 500, "सुरेश")
    }

    @Test fun ignoresPromosRequestsRemindersAndFailures() {
        listOf(
            "Ramesh requested ₹200" to "Pay now",
            "Get ₹50 cashback offer" to "On your next recharge",
            "Cashback of ₹10 received" to "Added to your account",
            "Electricity bill of ₹1,450 is due" to "Pay now",
            "Reminder: pay ₹999 to Netflix" to "",
            "Payment of ₹300 to Zomato failed" to "Money will not be debited",
            "₹499 payment pending" to "Swiggy",
            "Payment declined" to "₹200 to Raju",
            "You won a scratch card" to "Worth up to ₹100",
            "₹500 added to wallet" to "",
            "रमेश ने ₹200 का अनुरोध किया" to "",
            "₹300 का भुगतान विफल" to "",
        ).forEach { (title, text) -> assertNull("$title | $text", p(phonepe, title, text)) }
    }

    @Test fun ignoresOtherAppsAndNoAmount() {
        assertNull(p("com.whatsapp", "₹250 paid to Ramesh", ""))
        assertNull(p(gpay, "Your weekly summary", "See where your money went"))
    }

    @Test fun makesTheSameEventAsSms() {
        val r = p(gpay, "₹250 paid to Ramesh Tea Stall")!!
        val e = r.toEvent(AccountRef("SBI", "5678"))
        assertEquals(Channel.UPI, e.channel)
        assertEquals(rupees(250), e.amount)
        assertEquals(t0, e.at)
        assertNull(e.balanceAfter)
        assertTrue("notification ids never collide with SMS ids", e.smsId < 0)
    }

    @Test fun repostedNotificationHasSameHash() {
        val a = p(gpay, "₹250 paid to Ramesh Tea Stall", "", t0)!!
        val b = p(gpay, "₹250 paid to Ramesh Tea Stall", "Paid via UPI", t0.plusSeconds(5))!!
        val c = p(gpay, "₹250 paid to Ramesh Tea Stall", "", t0.plusSeconds(3600))!!
        assertEquals(a.hash, b.hash)
        assertNotEquals(a.hash, c.hash)
    }
}

class UpiDedupTest {
    private val t0 = Instant.parse("2027-02-03T08:15:00Z")
    private fun item(id: Long, rs: Long, sec: Long, d: Direction = Direction.OUT) = UpiDedup.Item(id, d, rupees(rs), t0.plusSeconds(sec))

    @Test fun sameAmountWithinTenMinutesIsOnePayment() {
        assertEquals(setOf(-1L), UpiDedup.notifDuplicates(listOf(item(1, 250, 120)), listOf(item(-1, 250, 0))))
    }

    @Test fun exactlyTenMinutesMatchesTenMinutesOneSecondDoesNot() {
        assertEquals(setOf(-1L), UpiDedup.notifDuplicates(listOf(item(1, 250, 600)), listOf(item(-1, 250, 0))))
        assertTrue(UpiDedup.notifDuplicates(listOf(item(1, 250, 601)), listOf(item(-1, 250, 0))).isEmpty())
    }

    @Test fun differentAmountOrDirectionIsNotATwin() {
        assertTrue(UpiDedup.notifDuplicates(listOf(item(1, 251, 10)), listOf(item(-1, 250, 0))).isEmpty())
        assertTrue(UpiDedup.notifDuplicates(listOf(item(1, 250, 10, Direction.IN)), listOf(item(-1, 250, 0))).isEmpty())
    }

    @Test fun oneSmsCancelsOnlyOneNotification() {
        val drop = UpiDedup.notifDuplicates(listOf(item(1, 20, 60)), listOf(item(-1, 20, 0), item(-2, 20, 300)))
        assertEquals(1, drop.size)
    }

    @Test fun smsBeforeOrAfterGivesSameResult() {
        assertEquals(setOf(-1L), UpiDedup.notifDuplicates(listOf(item(1, 499, -300)), listOf(item(-1, 499, 0))))
        assertEquals(setOf(-1L), UpiDedup.notifDuplicates(listOf(item(1, 499, 300)), listOf(item(-1, 499, 0))))
    }

    @Test fun anSmsUsedOnAnEarlierRunIsNotUsedAgain() {
        val sms = listOf(item(1, 20, 60))
        val first = UpiDedup.matchTwins(sms, listOf(item(-1, 20, 0)))
        assertEquals(mapOf(-1L to 1L), first)
        // next run: tea 1 is already marked, tea 2 arrives; the same SMS must not cancel it too
        assertTrue(UpiDedup.notifDuplicates(sms, listOf(item(-2, 20, 300)), usedSms = first.values.toSet()).isEmpty())
    }

    @Test fun amazonShoppingIsNotRead() {
        assertNull(UpiNotificationParser.parse(UpiNotificationParser.Notif("in.amazon.mShop.android.shopping", "Refund of ₹499 received", "", t0)))
    }

    @Test fun smallPaymentWithNoSmsStays() {
        assertTrue(UpiDedup.notifDuplicates(emptyList(), listOf(item(-1, 40, 0))).isEmpty())
    }
}
