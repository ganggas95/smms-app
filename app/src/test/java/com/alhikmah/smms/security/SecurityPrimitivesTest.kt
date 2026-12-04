package com.alhikmah.smms.security

import com.alhikmah.smms.server.TestClock
import com.alhikmah.smms.server.security.IpAllowlist
import com.alhikmah.smms.server.security.LoginRateLimiter
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PasswordHasherTest {
    private val hasher = PasswordHasher(cost = 4)

    @Test
    fun `hash verifies the original secret`() {
        val hash = hasher.hash("password123")

        assertTrue(hasher.verify("password123", hash))
        assertFalse(hasher.verify("password124", hash))
    }

    @Test
    fun `same secret produces different salted hashes`() {
        assertTrue(hasher.hash("password123") != hasher.hash("password123"))
    }

    @Test
    fun `malformed hash is rejected without throwing`() {
        assertFalse(hasher.verify("password123", "bukan-hash-bcrypt"))
    }
}

class TokenGeneratorTest {
    @Test
    fun `tokens are random and url safe`() {
        val first = TokenGenerator.newToken()
        val second = TokenGenerator.newToken()

        assertTrue(first != second)
        assertTrue(first.matches(Regex("^[A-Za-z0-9_-]+$")))
        assertTrue(first.length >= 40)
    }

    @Test
    fun `sha256 matches known vector`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            TokenGenerator.sha256Hex("abc"),
        )
    }

    @Test
    fun `constant time comparison checks equality`() {
        assertTrue(TokenGenerator.constantTimeEquals("abc", "abc"))
        assertFalse(TokenGenerator.constantTimeEquals("abc", "abd"))
    }

    @Test
    fun `pin is six digits`() {
        repeat(20) {
            assertTrue(TokenGenerator.newPin().matches(Regex("^[0-9]{6}$")))
        }
    }
}

class LoginRateLimiterTest {
    private val clock = TestClock(Instant.parse("2026-12-05T00:00:00Z"))
    private val limiter = LoginRateLimiter(clock, maxAttempts = 5, windowMillis = 60_000)

    @Test
    fun `five failures block the next attempt`() {
        repeat(5) { limiter.recordFailure("key") }

        assertTrue(limiter.isBlocked("key"))
        assertEquals(60, limiter.retryAfterSeconds("key"))
    }

    @Test
    fun `window expiry unblocks the key`() {
        repeat(5) { limiter.recordFailure("key") }
        clock.advanceMillis(61_000)

        assertFalse(limiter.isBlocked("key"))
        assertEquals(0, limiter.retryAfterSeconds("key"))
    }

    @Test
    fun `reset clears the bucket`() {
        repeat(5) { limiter.recordFailure("key") }
        limiter.reset("key")

        assertFalse(limiter.isBlocked("key"))
    }

    @Test
    fun `keys are independent`() {
        repeat(5) { limiter.recordFailure("a") }

        assertTrue(limiter.isBlocked("a"))
        assertFalse(limiter.isBlocked("b"))
    }
}

class IpAllowlistTest {
    private val policy = IpAllowlist()

    @Test
    fun `private and loopback addresses are allowed`() {
        assertTrue(policy.isAllowed("127.0.0.1"))
        assertTrue(policy.isAllowed("192.168.1.20"))
        assertTrue(policy.isAllowed("10.1.2.3"))
        assertTrue(policy.isAllowed("172.16.5.4"))
        assertTrue(policy.isAllowed("fe80::1"))
        assertTrue(policy.isAllowed("fc00::1"))
    }

    @Test
    fun `public and malformed addresses are rejected`() {
        assertFalse(policy.isAllowed("8.8.8.8"))
        assertFalse(policy.isAllowed("1.1.1.1"))
        assertFalse(policy.isAllowed("::ffff:8.8.8.8"))
        assertFalse(policy.isAllowed("bukan-ip"))
        assertFalse(policy.isAllowed(null))
    }
}
