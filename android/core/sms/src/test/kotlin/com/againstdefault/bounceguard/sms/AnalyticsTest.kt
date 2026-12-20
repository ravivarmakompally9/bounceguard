package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.Analytics
import com.againstdefault.bounceguard.engine.DemoTime
import com.againstdefault.bounceguard.engine.Money
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.sms.DemoInbox.toRawSms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Health-tab money analytics on Ravi's sample inbox (demo today = Wed 3 Feb 2027). */
class AnalyticsTest {
    private val snap = Snapshot(SmsPipeline.run(DemoInbox.load().toRawSms()).events, DemoProfile.profile, DemoTime.clockAt(DemoTime.TODAY))
    private val a = Analytics(snap)

    @Test fun printAll() {
        println("spent ${Money.format(a.spentThisMonth)} bills ${Money.format(a.billsThisMonth)} everyday ${Money.format(a.everydayThisMonth)} in ${Money.format(a.moneyInThisMonth)} usual ${a.usualByNow?.let(Money::format)}")
        a.last30.forEach { println("  ${it.label} ${Money.format(it.amount)} bill=${it.isBill}") }
        a.months().forEach { println("  ${it.month} in ${Money.format(it.moneyIn)} out ${Money.format(it.moneyOut)} partial=${it.partial}") }
        a.emis.forEach { println("  EMI ${it.bill.name} ${Money.format(it.bill.amount)} ${it.due} short=${it.short}") }
        println("emi/month ${Money.format(a.emiPerMonth)} share ${a.emiShareOfSalary}%")
        a.billsBeforeSalary.forEach { println("  due ${it.first.name} ${Money.format(it.first.amount)} ${it.second}") }
    }

    @Test fun partsAddUp() {
        assertEquals(a.spentThisMonth, a.billsThisMonth + a.everydayThisMonth)
        assertTrue(a.last30.all { it.amount > 0 })
        // the dashboard's bills before salary are the same ones free-to-spend subtracts
        assertEquals(snap.forecast.freeToSpend.billsBeforeSalary, a.billsBeforeSalary.sumOf { it.first.amount })
    }

    @Test fun emiShareMatchesHealthMeter() {
        assertEquals(13, a.emiShareOfSalary)                       // Health: "EMIs 13% green"
        assertTrue(a.emis.any { it.bill.name == "Bike EMI" && it.short })
    }

    @Test fun emiBarBandMatchesHealthMeter() {
        val share = a.emiShareOfSalary!! / 100.0
        val band = when { share < com.againstdefault.bounceguard.engine.HealthConfig.EMI_GREEN -> "GREEN"; share <= com.againstdefault.bounceguard.engine.HealthConfig.EMI_RED -> "AMBER"; else -> "RED" }
        assertEquals(snap.health.meters.first { it.id == com.againstdefault.bounceguard.engine.MeterId.EMI }.level.name, band)
    }

    @Test fun detailFiguresAddUp() {
        val d = a.daily(30)
        assertEquals(30, d.size)
        assertEquals(a.last30Total + 2_00L, d.sumOf { it.second + it.third })            // + the ₹2 check the slices drop
        assertTrue(a.topPlaces().zipWithNext().all { (x, y) -> x.second >= y.second })
        a.months().forEach { assertEquals(it.moneyIn - it.moneyOut, it.net) }
    }

    @Test fun sampleStory() {
        assertEquals(1_200_000L, a.last30.first { it.label == "Rent" }.amount)        // rent ₹12,000 paid 1 Feb
        assertEquals(185_000L, a.last30.first { it.label == "Other auto-debits" }.amount) // the zombie FASTCREDIT mandate
        assertEquals(555_000L, a.emiPerMonth)                                          // Bike ₹3,450 + Phone ₹2,100
    }
}

