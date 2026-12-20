package com.againstdefault.bounceguard.engine

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Money Health Check (build spec section 10). Rules of thumb, not RBI or SEBI figures; all bands live here in one place. */
object HealthConfig {
    const val EMI_GREEN = 0.30; const val EMI_RED = 0.50
    const val RENT_GREEN = 0.30; const val RENT_RED = 0.40
    const val SAVE_GREEN = 0.20; const val SAVE_RED = 0.10

    /** Emergency-buffer target in months and whether term insurance is needed (spec 10.4). */
    fun targets(p: Profile): Pair<Int, Boolean> {
        val deps = p.dependants ?: 0
        val selfEmployed = p.job == "self_employed" || p.job == "gig"
        val months = when {
            p.bufferTargetMonthsOverride != null -> p.bufferTargetMonthsOverride
            deps > 0 || selfEmployed || (p.age ?: 0) >= 45 -> 6
            (p.age ?: 30) < 25 -> 3
            else -> 4
        }
        return months to (deps > 0 || (p.age ?: 0) >= 45)
    }
}

enum class Level(val score: Int?) { GREEN(100), AMBER(50), RED(0), UNKNOWN(null) }

enum class MeterId(val title: String) {
    EMI("EMIs / income"), RENT("Rent / income"), SAVINGS("Savings rate"), BUFFER("Emergency buffer"),
    BILLS("Bills on time"), INSURANCE("Insurance"), INVESTING("Investing monthly"),
}

/**
 * One meter. [position] is where the knob sits on the meter's scale (0..1); [zones] are the scale's
 * coloured parts in order, as (fraction, level). [value] and [why] are plain words with real numbers.
 */
data class Meter(val id: MeterId, val level: Level, val value: String, val why: String, val position: Float, val zones: List<Pair<Float, Level>>)

data class HealthReport(val meters: List<Meter>, val score: Int?, val band: String, val bufferMonthsTarget: Int, val needsTerm: Boolean, val actions: List<String>) {
    fun meter(id: MeterId) = meters.first { it.id == id }
}

class HealthEngine(private val ledger: Ledger, private val bills: BillEngine, private val profile: Profile, private val today: LocalDate, private val zone: ZoneId = IST) {
    private fun day(e: MoneyEvent) = e.at.atZone(zone).toLocalDate()
    private fun pct(x: Double) = "${Math.round(x * 100)}%"
    private fun rs(p: Paise) = Money.whole(p)

    fun report(): HealthReport {
        val income = bills.salary?.amount
        val (targetMonths, needsTerm) = HealthConfig.targets(profile)
        val from = today.minusDays(90)
        val window = ledger.txns.filter { !day(it).isBefore(from) && day(it).isBefore(today.plusDays(1)) && !ledger.isOwnTransfer(it) }
        val daysOfData = ledger.events.firstOrNull()?.let { ChronoUnit.DAYS.between(day(it), today) } ?: 0
        val months = (minOf(90L, daysOfData) / 30.0).coerceAtLeast(1.0)
        val spent = window.filter { it.direction == Direction.OUT }.sumOf { it.amount }
        val earned = window.filter { it.direction == Direction.IN }.sumOf { it.amount }
        val avgSpend = (spent / months).toLong()
        val meters = mutableListOf<Meter>()

        // 1. EMIs / income
        val emi = bills.bills.filter { it.kind == BillKind.EMI }
        val emiSum = emi.sumOf { it.amount }
        meters += if (income == null) unknown(MeterId.EMI, "Salary not found yet") else {
            val r = emiSum.toDouble() / income
            val lv = when { r < HealthConfig.EMI_GREEN -> Level.GREEN; r <= HealthConfig.EMI_RED -> Level.AMBER; else -> Level.RED }
            Meter(MeterId.EMI, lv, "${rs(emiSum)} of ${rs(income)} = ${pct(r)} · under 30% is green",
                "${emi.joinToString(" + ") { "${it.name.substringBefore(" EMI").lowercase()} ${rs(it.amount)}" }} = ${pct(r)} of your income. Under 30% is healthy, over 50% is risky.",
                (r / 0.70).toFloat(), listOf(0.43f to Level.GREEN, 0.29f to Level.AMBER, 0.28f to Level.RED))
        }
        // 2. Rent / income (hidden when there's no rent)
        val rent = profile.rent ?: bills.bills.firstOrNull { it.kind == BillKind.RENT }?.amount
        if (rent != null && income != null) {
            val r = rent.toDouble() / income
            val lv = when { r < HealthConfig.RENT_GREEN -> Level.GREEN; r <= HealthConfig.RENT_RED -> Level.AMBER; else -> Level.RED }
            meters += Meter(MeterId.RENT, lv, "${rs(rent)} of ${rs(income)} = ${pct(r)}${if (lv == Level.GREEN && r > 0.25) " · just under 30%" else ""}",
                "Rent is ${pct(r)} of income. Under 30% is healthy, over 40% is risky.", (r / 0.60).toFloat(),
                listOf(0.50f to Level.GREEN, 0.17f to Level.AMBER, 0.33f to Level.RED))
        }
        // 3. Savings rate, 3-month average, own transfers excluded
        meters += if (daysOfData < 30 || earned == 0L) unknown(MeterId.SAVINGS, "Need a few more weeks of data") else {
            val r = (earned - spent).toDouble() / earned
            val lv = when { r >= HealthConfig.SAVE_GREEN -> Level.GREEN; r >= HealthConfig.SAVE_RED -> Level.AMBER; else -> Level.RED }
            val kept = ((earned - spent) / months).toLong()
            Meter(MeterId.SAVINGS, lv, "${pct(r)} a month (3-month average) · 20% is green",
                if (kept >= 0) "You kept about ${rs(kept)} a month out of ${rs((earned / months).toLong())} over the last 3 months. 20% or more is healthy; under 10% is red."
                else "You spent about ${rs(-kept)} a month more than came in over the last 3 months. 20% or more saved is healthy; under 10% is red.",
                (r / 0.40).toFloat().coerceIn(0f, 1f), listOf(0.25f to Level.RED, 0.25f to Level.AMBER, 0.50f to Level.GREEN))
        }
        // 4. Emergency buffer vs the target for this profile
        val balances = ledger.latestBalance.filterKeys { it !in profile.notMineToPlan }.values.sumOf { it.amount }
        // the target depends on age and dependants; if they were skipped, say "unknown" instead of guessing
        val targetKnown = profile.bufferTargetMonthsOverride != null || profile.job == "self_employed" || profile.job == "gig" ||
            (profile.dependants ?: 0) > 0 || (profile.age ?: 0) >= 45 || (profile.age != null && profile.dependants != null)
        meters += if (!targetKnown) unknown(MeterId.BUFFER, "Tell us your age and who depends on you")
        else if (avgSpend <= 0) unknown(MeterId.BUFFER, "Need a few more weeks of data") else {
            val m = balances.toDouble() / avgSpend
            val lv = when { m >= targetMonths -> Level.GREEN; m >= targetMonths / 2.0 -> Level.AMBER; else -> Level.RED }
            Meter(MeterId.BUFFER, lv, "${"%.1f".format(m)} months · target $targetMonths months",
                "Your balances (${rs(balances)}) cover about ${"%.1f".format(m)} months of your usual spending (about ${rs(avgSpend)}). Under half your target is red.",
                (m / (targetMonths * 1.5)).toFloat().coerceIn(0f, 1f), listOf(0.33f to Level.RED, 0.34f to Level.AMBER, 0.33f to Level.GREEN))
        }
        // 5. Bills on time: bounces, returns and late fees in 3 months
        val bounces = ledger.bounces.filter { !day(it).isBefore(from) }
        val lateFees = window.count { t -> listOf("LATE FEE", "LATE CHG", "PENAL").any { it in t.counterparty.uppercase() } }
        val billsLv = when { bounces.isNotEmpty() || lateFees >= 2 -> Level.RED; lateFees == 1 -> Level.AMBER; else -> Level.GREEN }
        val bounceWhat = bounces.firstOrNull()?.let { b -> "${bills.bills.firstOrNull { Merchants.key(b.counterparty) == it.merchantKey }?.name?.replaceFirstChar { c -> c.lowercase() } ?: b.counterparty}, ${Fmt0.dm(day(b))}" }
        meters += Meter(MeterId.BILLS, billsLv,
            when { bounces.isNotEmpty() -> "${bounces.size} bounce in 3 months ($bounceWhat)"; lateFees > 0 -> "$lateFees late fee in 3 months"; else -> "No bounces or late fees in 3 months" },
            "Any bounce or 2+ late bills in 3 months turns this red. It turns green after 3 clean months.",
            when (billsLv) { Level.GREEN -> 0.17f; Level.AMBER -> 0.5f; else -> 0.84f }, listOf(0.34f to Level.GREEN, 0.33f to Level.AMBER, 0.33f to Level.RED))
        // 6. Insurance: what the profile needs vs answers + premiums seen in SMS
        val premiumSeen = bills.bills.any { it.kind == BillKind.INSURANCE } || ledger.events.any { it is MoneyEvent.PremiumDue }
        val hasHealth = profile.hasHealthCover ?: if (premiumSeen) true else null
        val hasTerm = profile.hasTermCover
        val missing = listOfNotNull("health".takeIf { hasHealth == false }, "term".takeIf { needsTerm && hasTerm == false })
        val insLv = when {
            hasHealth == null || (needsTerm && hasTerm == null) -> Level.UNKNOWN
            missing.isEmpty() -> Level.GREEN; missing.size == 1 && (hasHealth == true || hasTerm == true) -> Level.AMBER; else -> Level.RED
        }
        meters += Meter(MeterId.INSURANCE, insLv,
            when (insLv) { Level.GREEN -> "Health cover ✓${if (premiumSeen) " · premium seen in SMS" else ""}${if (needsTerm) " · term ✓" else ""}"
                Level.UNKNOWN -> "Tell us about your cover"; else -> "${if (hasHealth == true) "Health ✓" else "Health cover missing"} · ${if (needsTerm && hasTerm != true) "term cover missing" else "term ✓"}" },
            if (needsTerm) "${profile.dependants ?: 0} people depend on you, so you need health and term cover." else "With no one depending on you, health cover is enough for now.",
            when (insLv) { Level.GREEN -> 0.16f; Level.AMBER -> 0.5f; Level.RED -> 0.84f; else -> 0.5f }, listOf(0.34f to Level.GREEN, 0.33f to Level.AMBER, 0.33f to Level.RED))
        // 7. Investing monthly: answer + SIP debits seen
        val sip = bills.bills.firstOrNull { it.kind == BillKind.SIP }
        val sipMonths = ledger.txns.filter { it.direction == Direction.OUT && sip != null && Merchants.key(it.counterparty) == sip.merchantKey && !day(it).isBefore(from) }
            .map { day(it).withDayOfMonth(1) }.distinct().size
        val invLv = when { sipMonths >= 3 -> Level.GREEN; sipMonths > 0 || profile.investsMonthly == true -> Level.AMBER; profile.investsMonthly == false || daysOfData >= 60 -> Level.RED; else -> Level.UNKNOWN }
        meters += Meter(MeterId.INVESTING, invLv,
            if (sip != null) "SIP ${rs(sip.amount)} for ${if (sipMonths >= 3) "3+" else "$sipMonths"} months" else "No monthly investing seen",
            "Investing something every month, even ₹500, builds the habit. Green after 3 months in a row.",
            when (invLv) { Level.GREEN -> 0.16f; Level.AMBER -> 0.5f; else -> 0.84f }, listOf(0.34f to Level.GREEN, 0.33f to Level.AMBER, 0.33f to Level.RED))

        val known = meters.mapNotNull { it.level.score }
        val score = if (known.isEmpty()) null else Math.round(known.average()).toInt()
        val band = when { score == null -> "Unknown"; score >= 80 -> "Healthy"; score >= 40 -> "Coping"; else -> "Vulnerable" }
        return HealthReport(meters, score, band, targetMonths, needsTerm, actions(meters, income))
    }

    /** "3 things to do this month": the three worst meters, one fixed action each. Never names a product. */
    private fun actions(meters: List<Meter>, income: Paise?): List<String> {
        val order = listOf(MeterId.BILLS, MeterId.BUFFER, MeterId.SAVINGS, MeterId.INSURANCE, MeterId.EMI, MeterId.INVESTING, MeterId.RENT)
        val worst = meters.filter { it.level == Level.RED || it.level == Level.AMBER }
            .sortedWith(compareBy({ if (it.level == Level.RED) 0 else 1 }, { order.indexOf(it.id) })).take(3)
        val account = bills.salary?.account?.bank ?: "your main account"
        return worst.map { m ->
            when (m.id) {
                MeterId.BILLS -> "Turn on EMI Guard alerts for all EMIs."
                MeterId.BUFFER -> "Keep ${rs(((income ?: 0) * 12 / 100 + 50_000) / 100_000 * 100_000)} more in $account this month."
                MeterId.SAVINGS -> "Put aside 10% of salary this month: ${rs((income ?: 0) / 10)}."
                MeterId.INSURANCE -> if ((profile.dependants ?: 0) > 0) "${profile.dependants} people depend on you. Look into term insurance." else "Look into a health cover."
                MeterId.EMI -> "Avoid any new EMI until EMIs are under 50% of income."
                MeterId.INVESTING -> "Start any monthly investing, even ₹500."
                MeterId.RENT -> "When you next move, aim for rent under 30% of income."
            }
        }
    }

    private fun unknown(id: MeterId, why: String) = Meter(id, Level.UNKNOWN, why, why, 0.5f, listOf(1f to Level.UNKNOWN))

    companion object {
        /** The score at the end of each month so far (the user's own trend, spec 10.5), oldest first. */
        fun history(events: List<MoneyEvent>, profile: Profile, today: LocalDate, zone: ZoneId = IST): List<Pair<LocalDate, Int?>> {
            val first = events.minOfOrNull { it.at.atZone(zone).toLocalDate() } ?: return emptyList()
            val ends = generateSequence(first.withDayOfMonth(first.lengthOfMonth())) { it.plusMonths(1).let { n -> n.withDayOfMonth(n.lengthOfMonth()) } }
                .takeWhile { it.isBefore(today.withDayOfMonth(1)) }.toList()
            return ends.map { end ->
                val ev = events.filter { !it.at.atZone(zone).toLocalDate().isAfter(end) }
                val l = Ledger(ev); val b = BillEngine(l, profile, zone)
                end to HealthEngine(l, b, profile, end, zone).report().score
            } + (today to HealthEngine(Ledger(events), BillEngine(Ledger(events), profile, zone), profile, today, zone).report().score)
        }
    }
}

/** Small date words for engine text. */
internal object Fmt0 {
    fun dm(d: LocalDate) = "${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)}"
}
