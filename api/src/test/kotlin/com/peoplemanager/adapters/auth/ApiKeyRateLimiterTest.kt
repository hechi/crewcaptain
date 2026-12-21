package com.peoplemanager.adapters.auth

import com.peoplemanager.domain.ApiKeyId
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ApiKeyRateLimiterTest {
    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant(): Instant = now
    }

    @Test
    fun `blocks after the limit per key and resets after the window`() {
        val clock = MutableClock(Instant.parse("2026-01-01T00:00:00Z"))
        val limiter = ApiKeyRateLimiter(2, 60_000, clock)
        val a = ApiKeyId.generate()
        val b = ApiKeyId.generate()

        limiter.tryAcquire(a) shouldBe true
        limiter.tryAcquire(a) shouldBe true
        limiter.tryAcquire(a) shouldBe false
        limiter.tryAcquire(b) shouldBe true // other keys are independent

        clock.now = clock.now.plusSeconds(61)
        limiter.tryAcquire(a) shouldBe true
    }
}
