package com.againstdefault.bounceguard.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec 9 accuracy check: the real parser on 50 labelled SMS must get at least 90% right. */
class LabelledSmsTest {
    private val items = LabelledSms.load()

    @Test fun setHasFiftyWithHindiAndPromos() {
        assertEquals(50, items.size)
        assertEquals(50, items.map { it.id }.toSet().size)
        assertEquals(5, items.count { it.type == "promo" })
        assertTrue(items.count { it.lang == "hi" } >= 7)
    }

    @Test fun parserGetsAtLeast90Percent() {
        val s = LabelledSms.score(items)
        println("SMS reading: ${s.right} of ${s.total} right (${s.percent}%)")
        s.misses.forEach { println("  MISS #${it.item.id} want ${it.item.type} ${it.item.amount} got ${it.got}: ${it.item.body.take(70)}") }
        assertTrue("only ${s.right} of ${s.total} right", s.right * 100 >= 90 * s.total)
    }
}
