package com.againstdefault.bounceguard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrainCallTest {
    @Test fun readsNumbersAndStrings() {
        val c = BrainCall.parse("<start_function_call>call:check_spend{amount:15000,when:<escape>after_salary<escape>}<end_function_call>")!!
        assertEquals("check_spend", c.name)
        assertEquals(1500000L, c.paise("amount"))
        assertEquals("after_salary", c.string("when"))
    }

    @Test fun readsDecimalsListsAndBooleans() {
        val t = "call:record_transaction{account:<escape>x1234<escape>,amount:17.7,balance:1600,type:<escape>debit<escape>}"
        assertEquals(1770L, BrainCall.parse(t)!!.paise("amount"))
        assertEquals(listOf("free_to_spend", "check_bill"), BrainCall.parse("call:clarify{options:[<escape>free_to_spend<escape>,<escape>check_bill<escape>]}")!!.list("options"))
        assertEquals(true, BrainCall.parse("call:set_profile{health_ins:true,age:27}")!!.bool("health_ins"))
    }

    @Test fun ignoresUnknownOrBrokenOutput() {
        assertNull(BrainCall.parse("I cannot assist with this request."))
        assertNull(BrainCall.parse("call:transfer_money{amount:500}"))
        assertEquals("free_to_spend", BrainCall.parse("call:free_to_spend{}")!!.name)
    }
}

class RuleRouterTest {
    @org.junit.Test fun readsWrittenAmounts() {
        val cases = mapOf("Can I spend 2k today?" to 2000L, "ఈ ₹15,000 ఫోన్ కొనొచ్చా?" to 15000L, "15 thousand ka phone" to 15000L,
            "1.5 lakh bike" to 150000L, "पंद्रह हज़ार का फ़ोन" to 15000L, "పదిహేను వేలు ఫోన్" to 15000L, "spent 200 cash on auto" to 200L)
        cases.forEach { (q, want) -> org.junit.Assert.assertEquals(q, want, RuleRouter.amount(q)) }
        org.junit.Assert.assertNull(RuleRouter.amount("bike EMI ki balance saripotunda?"))
    }
}
