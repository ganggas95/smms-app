package com.alhikmah.smms.security

import at.favre.lib.crypto.bcrypt.BCrypt

/**
 * bcrypt hashing for admin passwords and the one-time setup PIN. Cost 12 is the default; tests
 * inject a lower cost for speed.
 */
class PasswordHasher(private val cost: Int = 12) {
    fun hash(secret: String): String =
        BCrypt.withDefaults().hashToString(cost, secret.toCharArray())

    fun verify(secret: String, hash: String): Boolean =
        runCatching { BCrypt.verifyer().verify(secret.toCharArray(), hash).verified }
            .getOrDefault(false)
}
