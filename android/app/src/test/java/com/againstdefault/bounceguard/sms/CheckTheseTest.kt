package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.ask.Answers
import com.againstdefault.bounceguard.data.SmsMask
import com.againstdefault.bounceguard.engine.RawSms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** "Check these" (spec 2.1): odd-format bank SMS fail the regex, reach the Money Brain step, and only a masked preview is kept. */
class CheckTheseTest {
    private val coop = RawSms(1, "AX-SARASB-S", Instant.parse("2027-02-02T10:15:00Z"),
        "Acct XX12 debited by INR 1,250.00 towards POS PURCHASE at DMART HYD on 02-02-27. Bal INR 22,118.00. Not you? Call 18002091234 -Saraswat Bank")
    private val imps = RawSms(2, "AD-HDFCBK-S", Instant.parse("2027-02-01T08:40:00Z"),
        "Money Sent! INR 2,400.00 from HDFC Bank AC **4321 to RAHUL K via IMPS Ref 412345678901")

    @Test fun regexCannotReadThem() {
        val out = SmsPipeline.run(listOf(coop, imps))
        assertEquals(2, out.notUnderstood.size)
        assertTrue(out.events.isEmpty())
    }

    @Test fun previewMasksAccountAndReferenceDigits() {
        val p = SmsMask.preview(coop.body)
        assertTrue(p, "Acct XXXX debited" in p)
        assertFalse(p, "18002091234" in p)
        assertTrue(p, "INR 1,250.00" in p)
        assertEquals("12", SmsMask.last4(coop.body))
        val q = SmsMask.preview(imps.body)
        assertTrue(q, "AC **XXXX" in q)
        assertFalse(q, "412345678901" in q)
        assertEquals("4321", SmsMask.last4(imps.body))
    }

    @Test fun amountCheckFindsTheWrittenAmount() {
        assertTrue(125_000L in Answers.amountsIn(coop.body))
        assertTrue(240_000L in Answers.amountsIn(imps.body))
        assertFalse(99_900L in Answers.amountsIn(coop.body))
    }
}
