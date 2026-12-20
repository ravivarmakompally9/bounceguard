package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.engine.Money
import com.againstdefault.bounceguard.engine.Paise
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Small text helpers so every screen writes dates and money the same way. */
object Fmt {
    fun rs(p: Paise) = Money.format(p)
    fun rsWhole(p: Paise) = Money.whole(p)
    fun dayShort(d: LocalDate) = d.dayOfWeek.getDisplayName(TextStyle.SHORT, com.againstdefault.bounceguard.ui.i18n.I18n.locale)          // Fri
    fun dayLong(d: LocalDate) = d.dayOfWeek.getDisplayName(TextStyle.FULL, com.againstdefault.bounceguard.ui.i18n.I18n.locale)            // Friday
    fun dm(d: LocalDate) = "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, com.againstdefault.bounceguard.ui.i18n.I18n.locale)}" // 5 Feb
    fun wdm(d: LocalDate) = "${dayShort(d)} ${dm(d)}"                                                // Fri 5 Feb
    fun hour(t: LocalDateTime): String {
        val h = t.hour % 12 == 0
        val hh = if (h) 12 else t.hour % 12
        val mm = if (t.minute == 0) "" else ":%02d".format(t.minute)
        return when (com.againstdefault.bounceguard.ui.i18n.I18n.lang) {
            "te" -> "${if (t.hour < 12) "ఉ." else "సా."} $hh$mm"
            "hi" -> "${if (t.hour < 12) "सुबह" else "शाम"} $hh$mm"
            else -> "$hh$mm ${if (t.hour < 12) "am" else "pm"}"
        }
    }
    fun deadline(t: LocalDateTime) = "${dayShort(t.toLocalDate())} ${hour(t)}"                    // Thu 6 pm

    fun timeLeft(now: LocalDateTime, until: LocalDateTime): String {
        val d = Duration.between(now, until)
        if (d.isNegative) return com.againstdefault.bounceguard.ui.i18n.tr("passed")
        val days = d.toDays(); val hours = d.minusDays(days).toHours()
        return if (days > 0) com.againstdefault.bounceguard.ui.i18n.tr(if (days > 1) "{0} days {1} h" else "{0} day {1} h", days, hours) else com.againstdefault.bounceguard.ui.i18n.tr("{0} h {1} min", hours, d.toMinutesPart())
    }

    fun seen(at: Instant, now: LocalDateTime, zone: ZoneId): String {
        val t = LocalDateTime.ofInstant(at, zone)
        val days = java.time.temporal.ChronoUnit.DAYS.between(t.toLocalDate(), now.toLocalDate())
        return when {
            days == 0L -> com.againstdefault.bounceguard.ui.i18n.tr("Seen today {0}", hour(t))
            days == 1L -> com.againstdefault.bounceguard.ui.i18n.tr("Seen yesterday {0}", hour(t))
            days > 3 -> com.againstdefault.bounceguard.ui.i18n.tr("Balance last seen {0} days ago", days)
            else -> com.againstdefault.bounceguard.ui.i18n.tr("Seen {0}", dm(t.toLocalDate()))
        }
    }

    val headerDate: DateTimeFormatter get() = DateTimeFormatter.ofPattern("EEE d MMM", com.againstdefault.bounceguard.ui.i18n.I18n.locale)
}
