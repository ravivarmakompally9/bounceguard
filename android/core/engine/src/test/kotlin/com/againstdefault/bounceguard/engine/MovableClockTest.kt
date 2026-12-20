package com.againstdefault.bounceguard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant

class MovableClockTest {
    private class Ticking(var now: Instant) : Clock() {
        override fun getZone() = IST
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant() = now
    }

    @Test fun realModeIsPhoneTimeAndDemoKeepsTicking() {
        val phone = Ticking(Instant.parse("2026-12-19T10:00:00Z"))
        val clock = MovableClock(phone)
        assertEquals(phone.now, clock.instant())
        assertFalse(clock.isShifted)

        clock.moveTo(DemoTime.TODAY.toInstant())
        assertEquals(DemoTime.TODAY.toInstant(), clock.instant())
        phone.now = phone.now.plus(Duration.ofMinutes(5))
        assertEquals(DemoTime.TODAY.toInstant().plus(Duration.ofMinutes(5)), clock.instant())

        clock.moveTo(DemoTime.FAST_FORWARD.toInstant())
        assertEquals(DemoTime.FAST_FORWARD.toInstant(), clock.instant())
        assertTrue(clock.isShifted)
        clock.reset()
        assertEquals(phone.now, clock.instant())
    }
}
