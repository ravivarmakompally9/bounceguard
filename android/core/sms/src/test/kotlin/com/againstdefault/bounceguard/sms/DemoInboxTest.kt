package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.DemoTime
import com.againstdefault.bounceguard.sms.DemoInbox.toRawSms
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

/** Build step 1 check: "Sample data loads" (spec section 22). */
class DemoInboxTest {
    private val file = DemoInbox.load()
    private val sms = file.toRawSms()
    private val answer = Json.parseToJsonElement(DemoInbox.answerSheetText()).jsonObject
    private val counts = answer["counts"]!!.jsonObject

    @Test fun loadsAboutOneHundredTwentyMessages() {
        assertEquals(counts["total"]!!.jsonPrimitive.int, sms.size)
        assertTrue("spec asks for about 120", sms.size in 100..140)
    }

    @Test fun covers90DaysEndingAtDemoToday() {
        val first = sms.minOf { it.receivedAt }; val last = sms.maxOf { it.receivedAt }
        assertEquals(DemoTime.TODAY.toInstant(), last)
        val days = Duration.between(first, last).toDays()
        assertTrue("span was $days days", days in 85..91)
    }

    @Test fun idsAreUniqueSoNothingIsCountedTwice() {
        assertEquals(sms.size, sms.map { it.id }.toSet().size)
    }

    @Test fun senderFilterDropsPromotionsAndOtp() {
        val kept = sms.filter { SenderFilter.check(it.sender) == SenderFilter.Verdict.KEEP && !SenderFilter.isOtp(it.body) }
        assertEquals(counts["bankKept"]!!.jsonPrimitive.int, kept.size)
        assertEquals(counts["promo"]!!.jsonPrimitive.int, sms.count { SenderFilter.check(it.sender) == SenderFilter.Verdict.PROMOTIONAL })
    }

    @Test fun includesHindiScriptSms() {
        assertEquals(counts["hindi"]!!.jsonPrimitive.int, sms.count { "उपलब्ध" in it.body })
    }

    @Test fun duplicateGuardCountsTheRepeatedSmsOnce() {
        val unique = sms.map { Triple(it.sender, it.receivedAt, it.body) }.toSet().size
        assertEquals(sms.size - counts["duplicates"]!!.jsonPrimitive.int, unique)
    }
}
