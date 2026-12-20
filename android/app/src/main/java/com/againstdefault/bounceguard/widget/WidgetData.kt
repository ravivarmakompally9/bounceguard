package com.againstdefault.bounceguard.widget

import com.againstdefault.bounceguard.ui.i18n.tr

import com.againstdefault.bounceguard.engine.FreeToSpend
import com.againstdefault.bounceguard.engine.Money
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.ui.Fmt
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * What the home-screen widget shows, as ready-made text. Every number is read from the engine's
 * [Snapshot]; nothing here adds or subtracts money. A plain data class, so an unchanged widget is
 * not redrawn every minute.
 */
data class WidgetData(
    val ready: Boolean,
    val title: String = "",          // Free to spend till salary
    val smallTitle: String = "",     // Free till salary
    val amount: String = "",         // ₹6,300
    val perDay: String = "",         // ₹242/day
    val smallSub: String = "",       // ₹242 a day · 26 days
    val colour: FreeToSpend.Colour = FreeToSpend.Colour.GREEN,
    val runwayOn: Int = 0,           // filled segments of 10 (usual pace lasts N of M days)
    val billLine: String? = null,    // Bike EMI Fri · ₹2,350 short
    val billShort: Boolean = false,
    val fixLine: String? = null,     // Move ₹2,350 SBI → ICICI by Thu 6 pm
    val chip: String = "",           // Bike EMI short
    val spent: String = "",          // ₹15,518 (spent this month, from Analytics)
    val spentNote: String = "",      // 123% of usual
) {
    companion object {
        const val SEGMENTS = 10
        val EMPTY = WidgetData(ready = false)

        fun from(s: Snapshot?): WidgetData {
            if (s == null || s.isEmpty) return EMPTY
            val f = s.forecast.freeToSpend
            val tillSalary = f.nextSalary != null   // spec 12.6: no salary day → "this month"
            val sf = s.forecast.shortfalls.firstOrNull()
            val fix = s.forecast.fix
            val a = com.againstdefault.bounceguard.engine.Analytics(s)
            val runway = if (f.daysToSalary <= 0) 0 else (f.runwayDays * SEGMENTS + f.daysToSalary / 2) / f.daysToSalary

            val (billLine, fixLine, chip) = if (sf != null) {
                Triple(
                    tr("{0} {1} · {2} short", tr(sf.bill.name), day(s.today, sf.due), Fmt.rs(sf.amount)),
                    fix?.let { tr("Move {0} {1} → {2} by {3}", Fmt.rs(it.amount), it.from.bank, it.to.bank, Fmt.deadline(it.deadline)) }
                        ?: tr("Open the app to see what to do"),
                    tr("{0} short", tr(sf.bill.name)),
                )
            } else {
                val next = s.bills.flatMap { b -> b.occurrences(s.today, s.today.plusDays(35)).map { b to it } }.minByOrNull { it.second }
                Triple(
                    next?.let { (b, d) -> tr("Next: {0} {1} · {2}", tr(b.name), Fmt.rs(b.amount), day(s.today, d)) },
                    if (next != null) tr("No bill is short") else null,
                    tr("Bills covered"),
                )
            }
            return WidgetData(
                ready = true,
                title = if (tillSalary) tr("Free to spend till salary") else tr("Free to spend this month"),
                smallTitle = if (tillSalary) tr("Free till salary") else tr("Free this month"),
                amount = Money.whole(f.value.coerceAtLeast(0)),
                perDay = tr("{0}/day", Money.whole(f.perDay)),
                smallSub = tr("{0} a day · {1} day{2}", Money.whole(f.perDay), f.daysToSalary, if (f.daysToSalary == 1) "" else "s"),
                colour = f.colour,
                runwayOn = runway.coerceIn(0, SEGMENTS),
                billLine = billLine,
                billShort = sf != null,
                fixLine = fixLine,
                chip = chip,
                spent = Money.whole(a.spentThisMonth),
                spentNote = a.vsUsualPercent?.let { tr("{0}% of usual", it) } ?: tr("this month"),
            )
        }

        /** "Fri" within the week, "20 Feb" further out. */
        private fun day(today: LocalDate, d: LocalDate) =
            if (ChronoUnit.DAYS.between(today, d) in 0..6) Fmt.dayShort(d) else Fmt.dm(d)
    }
}
