package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.BounceReason
import com.againstdefault.bounceguard.engine.MoneyEvent
import com.againstdefault.bounceguard.engine.RawSms
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Spec 2.1: Hindi-script SMS for card spend, statement, bounce, mandate and premium. */
class HindiSmsTest {
    private fun ev(sender: String, body: String): MoneyEvent =
        (SmsParser.parse(RawSms(1, sender, Instant.parse("2026-12-20T04:00:00Z"), body)) as SmsParser.Result.Parsed).event

    @Test fun cardSpend() {
        val e = ev("AD-ICICIT-S", "आपके ICICI बैंक कार्ड XX9012 से 14-12-26 को AMAZON पर रु.1,250.00 खर्च किए गए। उपलब्ध सीमा रु.60,000.00") as MoneyEvent.CardSpend
        assertEquals("9012", e.cardLast4); assertEquals(125_000L, e.amount); assertEquals("AMAZON", e.merchant)
    }
    @Test fun statement() {
        val e = ev("AX-HDFCBK-S", "आपके HDFC बैंक क्रेडिट कार्ड XX4521 का स्टेटमेंट: कुल देय राशि रु.12,450.00, न्यूनतम देय राशि रु.620.00, अंतिम तिथि 05-01-2027।") as MoneyEvent.CardStatement
        assertEquals(1_245_000L, e.totalDue); assertEquals(62_000L, e.minDue); assertEquals(LocalDate.of(2027, 1, 5), e.dueDate); assertEquals("HDFC", e.bank)
    }
    @Test fun bounce() {
        val e = ev("VM-SBIINB-S", "आपके खाते XX5678 से BAJAJ FIN को रु.3,450.00 का NACH भुगतान अपर्याप्त शेष के कारण वापस हो गया। -SBI") as MoneyEvent.Bounce
        assertEquals(345_000L, e.amount); assertEquals("5678", e.account.last4); assertEquals("BAJAJ FIN", e.counterparty); assertEquals(BounceReason.FUNDS, e.reason)
    }
    @Test fun mandate() {
        val e = ev("AD-ICICIT-S", "आपके खाते XX1234 पर NETFLIX के लिए रु.649.00 तक का UPI ऑटोपे मैंडेट बनाया गया है। -ICICI बैंक") as MoneyEvent.MandateCreated
        assertEquals(64_900L, e.maxAmount); assertEquals("NETFLIX", e.merchant); assertEquals("1234", e.account?.last4)
    }
    @Test fun premium() {
        val e = ev("VM-LICIND-S", "प्रिय ग्राहक, आपकी पॉलिसी XXXX3456 का प्रीमियम रु.12,500.00 दिनांक 15-01-2027 को देय है। -LIC") as MoneyEvent.PremiumDue
        assertEquals(1_250_000L, e.amount); assertEquals(LocalDate.of(2027, 1, 15), e.dueDate)
    }
    @Test fun offerLineDoesNotDropARealEvent() {
        val r = SmsParser.parse(RawSms(3, "VM-HDBFIN-S", Instant.EPOCH, "Your loan account XXXX7766 with HDB Financial Services is closed. You are pre-approved for a top-up loan. Apply now!"))
        assertEquals(MoneyEvent.LoanClosed::class, ((r as SmsParser.Result.Parsed).event)::class)
    }
    @Test fun hindiPromoIsDropped() {
        assertEquals(SmsParser.Result.Ignored, SmsParser.parse(RawSms(2, "VK-KOTAKB-S", Instant.EPOCH, "कोटक 811 के साथ पाएं रु.2,000 तक का कैशबैक ऑफर! अभी खाता खोलें: kotak.com/811 शर्तें लागू")))
    }
}
