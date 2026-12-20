package com.againstdefault.bounceguard.engine

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** India time. Every engine takes a [Clock] so demo mode and tests can move time. */
val IST: ZoneId = ZoneId.of("Asia/Kolkata")

object DemoTime {
    /** Demo "today": Wed 3 Feb 2027, 09:14 IST (matches the sample inbox and the design). */
    val TODAY: ZonedDateTime = ZonedDateTime.of(2027, 2, 3, 9, 14, 0, 0, IST)
    /** Fast-forward target: 2 days before the bike EMI, 7 pm, so the local call rings on stage. */
    val FAST_FORWARD: ZonedDateTime = ZonedDateTime.of(2027, 2, 3, 19, 0, 0, 0, IST)

    fun clockAt(t: ZonedDateTime): Clock = Clock.fixed(t.toInstant(), IST)
}

/**
 * The app's one clock. In real mode it is phone time. Demo mode and fast-forward shift it
 * ([moveTo]); it keeps ticking from there, so timers and the alert call still fire.
 */
class MovableClock(private val base: Clock = Clock.system(IST)) : Clock() {
    @Volatile private var offset: Duration = Duration.ZERO
    fun moveTo(t: Instant) { offset = Duration.between(base.instant(), t) }
    fun reset() { offset = Duration.ZERO }
    val isShifted: Boolean get() = !offset.isZero
    /** The real phone time at which this clock will show [t] (for alarms). */
    fun toSystem(t: Instant): Instant = t.minus(offset)
    override fun getZone(): ZoneId = base.zone
    override fun withZone(zone: ZoneId): Clock = Clock.offset(base.withZone(zone), offset)
    override fun instant(): Instant = base.instant().plus(offset)
}
