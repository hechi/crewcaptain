package com.peoplemanager.adapters.auth

import com.peoplemanager.domain.ApiKeyId
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory fixed-window limiter, one bucket per API key. Per instance only (nothing is persisted).
 */
class ApiKeyRateLimiter(
    private val maxRequestsPerWindow: Int,
    private val windowMillis: Long = 60_000,
    private val clock: Clock = Clock.systemUTC()
) {
    private class Bucket(var windowStart: Long, var count: Int)

    private val buckets = ConcurrentHashMap<ApiKeyId, Bucket>()

    fun tryAcquire(key: ApiKeyId): Boolean {
        val now = clock.millis()
        if (buckets.size > MAX_BUCKETS) {
            buckets.entries.removeIf { now - it.value.windowStart >= windowMillis }
        }
        val bucket = buckets.computeIfAbsent(key) { Bucket(now, 0) }
        synchronized(bucket) {
            if (now - bucket.windowStart >= windowMillis) {
                bucket.windowStart = now
                bucket.count = 0
            }
            if (bucket.count >= maxRequestsPerWindow) return false
            bucket.count++
            return true
        }
    }

    private companion object {
        const val MAX_BUCKETS = 10_000
    }
}

/**
 * In-memory fixed-window counter of failed API-key attempts per client address, so an address cannot
 * try keys without limit. Only failures are recorded; [isBlocked] does not consume anything.
 */
class FailedAttemptLimiter(
    private val maxFailuresPerWindow: Int,
    private val windowMillis: Long = 60_000,
    private val clock: Clock = Clock.systemUTC()
) {
    private class Bucket(var windowStart: Long, var count: Int)

    private val buckets = ConcurrentHashMap<String, Bucket>()

    fun isBlocked(client: String): Boolean {
        val bucket = buckets[client] ?: return false
        synchronized(bucket) {
            if (clock.millis() - bucket.windowStart >= windowMillis) return false
            return bucket.count >= maxFailuresPerWindow
        }
    }

    fun recordFailure(client: String) {
        val now = clock.millis()
        if (buckets.size > MAX_BUCKETS) {
            buckets.entries.removeIf { now - it.value.windowStart >= windowMillis }
        }
        val bucket = buckets.computeIfAbsent(client) { Bucket(now, 0) }
        synchronized(bucket) {
            if (now - bucket.windowStart >= windowMillis) {
                bucket.windowStart = now
                bucket.count = 0
            }
            bucket.count++
        }
    }

    private companion object {
        const val MAX_BUCKETS = 10_000
    }
}
