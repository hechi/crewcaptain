package com.peoplemanager.adapters.auth

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class FailedAttemptLimiterTest {
    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant(): Instant = now
    }

    @Test
    fun `blocks a client after the allowed failures, per client, and resets after the window`() {
        val clock = MutableClock(Instant.parse("2026-01-01T00:00:00Z"))
        val limiter = FailedAttemptLimiter(3, 60_000, clock)

        limiter.isBlocked("1.1.1.1") shouldBe false
        repeat(2) { limiter.recordFailure("1.1.1.1") }
        limiter.isBlocked("1.1.1.1") shouldBe false
        limiter.recordFailure("1.1.1.1")
        limiter.isBlocked("1.1.1.1") shouldBe true
        limiter.isBlocked("2.2.2.2") shouldBe false

        clock.now = clock.now.plusSeconds(61)
        limiter.isBlocked("1.1.1.1") shouldBe false
    }

    @Test
    fun `checking does not consume attempts`() {
        val limiter = FailedAttemptLimiter(1, 60_000)
        repeat(10) { limiter.isBlocked("a") shouldBe false }
    }
}
