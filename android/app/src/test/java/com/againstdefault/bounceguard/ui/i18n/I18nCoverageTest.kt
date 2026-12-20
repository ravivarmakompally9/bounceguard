package com.againstdefault.bounceguard.ui.i18n

import com.againstdefault.bounceguard.engine.DemoTime
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.sms.DemoInbox
import com.againstdefault.bounceguard.sms.DemoInbox.toRawSms
import com.againstdefault.bounceguard.sms.DemoProfile
import com.againstdefault.bounceguard.sms.SmsPipeline
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One language for the whole app: every health meter sentence and "3 things to do" must come out in Telugu and Hindi. */
class I18nCoverageTest {
    private val events = SmsPipeline.run(DemoInbox.load().toRawSms()).events
    private val profiles = listOf(
        DemoProfile.profile,
        DemoProfile.profile.copy(dependants = 0, hasHealthCover = false, hasTermCover = false, investsMonthly = false),
        DemoProfile.profile.copy(dependants = 2, hasHealthCover = true, hasTermCover = null),
    )
    /** Latin words allowed inside Telugu/Hindi: product and bank short names. */
    private val allowed = setOf("EMI", "EMIs", "SIP", "SMS", "BounceGuard", "UPI", "PIN", "SBI", "HDFC", "ICICI", "Axis", "Kotak", "XX")

    @After fun reset() { I18n.lang = "en" }

    private fun english(s: String) = Regex("[A-Za-z]{3,}").findAll(s).map { it.value }.filter { it !in allowed }.toList()

    @Test fun healthTextsAreTranslated() {
        val texts = profiles.flatMap { p ->
            val h = Snapshot(events, p, DemoTime.clockAt(DemoTime.TODAY)).health
            h.meters.flatMap { listOf(it.value, it.why, it.id.title) } + h.actions + h.band
        }.distinct()
        for (lang in listOf("te", "hi")) {
            I18n.lang = lang
            val bad = texts.map { it to tr(it) }.filter { english(it.second).isNotEmpty() }
            bad.forEach { println("[$lang] ${it.first}  →  ${it.second}") }
            assertTrue("untranslated in $lang: ${bad.size}", bad.isEmpty())
        }
        I18n.lang = "te"; texts.forEach { println("${it}  →  ${tr(it)}") }
    }
    @Test fun teluguDatesAreNotGlued() {
        I18n.lang = "te"
        val te = java.util.Locale.forLanguageTag("te-IN")
        for (m in 1..12) {
            val d = java.time.LocalDate.of(2026, m, 5)
            val date = "5 ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, te)}"
            val out = tr("The lender tried again on {0} and it went through.", date)
            assertTrue(out, out.startsWith("లెండర్ $date న"))
        }
        assertEquals("ప్రతి నెల 1వ తేదీన SBI లోకి".replace(" లోకి", "లోకి"), tr("{0} of every month into {1}", "1వ", "SBI"))
    }
    @Test fun teluguWeekdaysAreNotGlued() {
        I18n.lang = "te"
        val te = java.util.Locale.forLanguageTag("te-IN")
        val fri = java.time.DayOfWeek.FRIDAY.getDisplayName(java.time.format.TextStyle.FULL, te)
        val out = tr("{0} is {1} short for your {2} on {3}.", "ICICI", "₹2,350", tr("Bike EMI"), fri)
        assertTrue(out, out.startsWith("$fri న ") && "బైక్ EMI" in out)
    }
}
