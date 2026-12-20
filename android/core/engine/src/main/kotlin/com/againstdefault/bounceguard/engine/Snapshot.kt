package com.againstdefault.bounceguard.engine

import java.time.Clock
import java.time.LocalDateTime

/** Everything the screens show, computed in one pass from the ledger. Plain maths only. */
class Snapshot(events: List<MoneyEvent>, val profile: Profile, clock: Clock) {
    val now: LocalDateTime = LocalDateTime.now(clock)
    val today = now.toLocalDate()
    val ledger = Ledger(events)
    val billEngine = BillEngine(ledger, profile, clock.zone)
    val forecast = ForecastEngine(ledger, billEngine, profile, today)
    val bills get() = billEngine.bills
    val salary get() = billEngine.salary
    val health: HealthReport by lazy { HealthEngine(ledger, billEngine, profile, today, clock.zone).report() }
    val alerts: List<Alert> by lazy { AlertRules.detect(ledger, billEngine, today, clock.zone) }
    val isEmpty: Boolean get() = ledger.accounts.isEmpty()

    /** The shortfall that matters now and how loud it should be. */
    fun shortfallLevel(callsOn: Boolean = true, calledToday: Boolean = false): Pair<Shortfall, AlertLevel>? =
        forecast.shortfalls.firstOrNull()?.let { it to AlertRules.level(it, now, callsOn, calledToday) }
}

/** ₹ in Indian grouping: 2350_00 -> "₹2,350", 1770 -> "₹17.70", 12345600 -> "₹1,23,456". */
object Money {
    fun format(p: Paise, showPaise: Boolean = p % 100 != 0L): String {
        val neg = p < 0
        val abs = kotlin.math.abs(p)
        val r = abs / 100
        val s = r.toString()
        val grouped = if (s.length <= 3) s else {
            val last3 = s.takeLast(3)
            val rest = s.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
            "$rest,$last3"
        }
        val frac = if (showPaise) "." + (abs % 100).toString().padStart(2, '0') else ""
        return (if (neg) "−₹" else "₹") + grouped + frac
    }
    /** Whole rupees, rounded down (per-day numbers). */
    fun whole(p: Paise) = format(p / 100 * 100, showPaise = false)
}
