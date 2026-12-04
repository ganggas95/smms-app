package com.alhikmah.smms.server.security

import com.alhikmah.smms.platform.AppClock

data class SessionConfig(
    val absoluteMinutes: Int = 720,
    val idleMinutes: Int = 240,
) {
    val absoluteMillis: Long get() = absoluteMinutes * 60_000L
    val idleMillis: Long get() = idleMinutes * 60_000L
}

/**
 * In-memory login/setup throttle. Keyed by IP + username (or IP + scope). A successful login
 * clears the bucket. State is intentionally not persisted: a restart should not lock the mosque
 * out of its own dashboard.
 */
class LoginRateLimiter(
    private val clock: AppClock,
    private val maxAttempts: Int = 5,
    private val windowMillis: Long = 15 * 60_000L,
) {
    private val attempts = mutableMapOf<String, ArrayDeque<Long>>()

    @Synchronized
    fun isBlocked(key: String): Boolean {
        prune(key)
        return (attempts[key]?.size ?: 0) >= maxAttempts
    }

    @Synchronized
    fun retryAfterSeconds(key: String): Long {
        prune(key)
        val oldest = attempts[key]?.firstOrNull() ?: return 0
        val remaining = (oldest + windowMillis) - clock.nowMillis()
        return if (remaining <= 0) 0 else (remaining + 999) / 1000
    }

    @Synchronized
    fun recordFailure(key: String) {
        prune(key)
        attempts.getOrPut(key) { ArrayDeque() }.addLast(clock.nowMillis())
    }

    @Synchronized
    fun reset(key: String) {
        attempts.remove(key)
    }

    private fun prune(key: String) {
        val bucket = attempts[key] ?: return
        val cutoff = clock.nowMillis() - windowMillis
        while (bucket.isNotEmpty() && bucket.first() <= cutoff) {
            bucket.removeFirst()
        }
        if (bucket.isEmpty()) attempts.remove(key)
    }
}
