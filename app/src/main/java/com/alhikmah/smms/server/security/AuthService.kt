package com.alhikmah.smms.server.security

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AdminAccount
import com.alhikmah.smms.domain.model.AdminSession
import com.alhikmah.smms.domain.repository.AdminRepository
import com.alhikmah.smms.domain.repository.AuditRepository
import com.alhikmah.smms.domain.repository.SessionRepository
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.domain.validation.Validators
import com.alhikmah.smms.platform.AppClock
import com.alhikmah.smms.security.PasswordHasher
import com.alhikmah.smms.security.TokenGenerator

data class AuthSessionToken(
    val admin: AdminAccount,
    val session: AdminSession,
    val rawToken: String,
    val csrfToken: String,
)

data class AuthPrincipal(
    val admin: AdminAccount,
    val session: AdminSession,
    val rawToken: String,
)

class AuthService(
    private val admins: AdminRepository,
    private val sessions: SessionRepository,
    private val settings: SettingsRepository,
    private val setupPin: SetupPinManager,
    private val hasher: PasswordHasher,
    private val audit: AuditRepository,
    private val clock: AppClock,
    private val rateLimiter: LoginRateLimiter = LoginRateLimiter(clock),
    private val sessionConfig: SessionConfig = SessionConfig(),
) {
    suspend fun login(
        username: String,
        password: String,
        ip: String?,
        userAgent: String?,
    ): Outcome<AuthSessionToken> {
        val normalized = username.trim()
        val key = loginKey(ip, normalized)
        if (rateLimiter.isBlocked(key)) {
            return Outcome.Failure(DomainError.RateLimited(rateLimiter.retryAfterSeconds(key)))
        }

        val admin = admins.findByUsername(normalized)
        if (admin == null || !admin.isActive || !hasher.verify(password, admin.passwordHash)) {
            rateLimiter.recordFailure(key)
            audit.record(
                adminId = null,
                action = "LOGIN_FAILED",
                entityType = "admin",
                entityId = admin?.id,
                summary = mapOf("username" to normalized),
                ip = ip,
            )
            return Outcome.Failure(DomainError.Unauthorized("Username atau password salah"))
        }

        rateLimiter.reset(key)
        val now = clock.nowMillis()
        admins.updateLastLogin(admin.id, now)
        audit.record(
            adminId = admin.id,
            action = "LOGIN_SUCCESS",
            entityType = "admin",
            entityId = admin.id,
            ip = ip,
        )
        return createSession(admin, ip, userAgent)
    }

    suspend fun setup(
        pin: String,
        username: String,
        password: String,
        ip: String?,
        userAgent: String?,
    ): Outcome<AuthSessionToken> {
        if (admins.count() > 0 || settings.isSetupCompleted()) {
            return Outcome.Failure(DomainError.Conflict("Setup administrator sudah selesai"))
        }
        val key = "setup|${ip.orEmpty()}"
        if (rateLimiter.isBlocked(key)) {
            return Outcome.Failure(DomainError.RateLimited(rateLimiter.retryAfterSeconds(key)))
        }
        if (!setupPin.verify(pin)) {
            rateLimiter.recordFailure(key)
            audit.record(
                adminId = null,
                action = "SETUP_FAILED",
                entityType = "admin",
                entityId = null,
                ip = ip,
            )
            return Outcome.Failure(DomainError.Unauthorized("PIN setup salah"))
        }
        Validators.username(username)?.let { return Outcome.Failure(it) }
        Validators.password(password)?.let { return Outcome.Failure(it) }
        rateLimiter.reset(key)

        val adminOutcome = admins.create(
            AdminAccount(
                id = "",
                username = username.trim(),
                passwordHash = hasher.hash(password),
                isActive = true,
                createdAt = clock.nowMillis(),
                updatedAt = clock.nowMillis(),
                lastLoginAt = null,
            ),
            adminId = null,
            ip = ip,
        )
        val admin = when (adminOutcome) {
            is Outcome.Failure -> return adminOutcome
            is Outcome.Success -> adminOutcome.value
        }

        settings.put(AppSettingKeys.SETUP_COMPLETED, "true")
        setupPin.complete()
        audit.record(
            adminId = admin.id,
            action = "SETUP_COMPLETE",
            entityType = "admin",
            entityId = admin.id,
            ip = ip,
        )
        return createSession(admin, ip, userAgent)
    }

    suspend fun authenticate(rawToken: String?): AuthPrincipal? {
        if (rawToken.isNullOrBlank()) return null
        val tokenHash = TokenGenerator.sha256Hex(rawToken)
        val session = sessions.findByHash(tokenHash) ?: return null
        val now = clock.nowMillis()
        if (session.expiresAt <= now || now - session.lastSeenAt > sessionConfig.idleMillis) {
            sessions.delete(tokenHash)
            return null
        }
        val admin = admins.findById(session.adminId) ?: run {
            sessions.delete(tokenHash)
            return null
        }
        if (!admin.isActive) {
            sessions.delete(tokenHash)
            return null
        }
        if (now - session.lastSeenAt > TOUCH_INTERVAL_MILLIS) {
            sessions.touch(tokenHash, now)
        }
        return AuthPrincipal(
            admin = admin,
            session = session.copy(lastSeenAt = now),
            rawToken = rawToken,
        )
    }

    suspend fun logout(principal: AuthPrincipal) {
        sessions.delete(principal.session.tokenHash)
        audit.record(
            adminId = principal.admin.id,
            action = "LOGOUT",
            entityType = "admin",
            entityId = principal.admin.id,
            ip = null,
        )
    }

    suspend fun changePassword(
        adminId: String,
        currentPassword: String,
        newPassword: String,
        ip: String?,
    ): Outcome<Unit> {
        val admin = admins.findById(adminId)
            ?: return Outcome.Failure(DomainError.NotFound("Administrator tidak ditemukan"))
        if (!hasher.verify(currentPassword, admin.passwordHash)) {
            return Outcome.Failure(DomainError.Unauthorized("Password saat ini salah"))
        }
        Validators.password(newPassword)?.let { return Outcome.Failure(it) }
        val now = clock.nowMillis()
        admins.updatePassword(adminId, hasher.hash(newPassword), now)
        sessions.deleteForAdmin(adminId)
        audit.record(
            adminId = adminId,
            action = "PASSWORD_CHANGE",
            entityType = "admin",
            entityId = adminId,
            ip = ip,
        )
        return Outcome.Success(Unit)
    }

    private suspend fun createSession(
        admin: AdminAccount,
        ip: String?,
        userAgent: String?,
    ): Outcome<AuthSessionToken> {
        val rawToken = TokenGenerator.newToken()
        val now = clock.nowMillis()
        val session = AdminSession(
            tokenHash = TokenGenerator.sha256Hex(rawToken),
            adminId = admin.id,
            createdAt = now,
            expiresAt = now + sessionConfig.absoluteMillis,
            lastSeenAt = now,
            ip = ip,
            userAgent = userAgent,
        )
        return when (val inserted = sessions.insert(session)) {
            is Outcome.Failure -> inserted
            is Outcome.Success -> Outcome.Success(
                AuthSessionToken(
                    admin = admin,
                    session = inserted.value,
                    rawToken = rawToken,
                    csrfToken = TokenGenerator.newToken(24),
                ),
            )
        }
    }

    private fun loginKey(ip: String?, username: String): String =
        "login|${ip.orEmpty()}|${username.lowercase()}"

    private companion object {
        const val TOUCH_INTERVAL_MILLIS = 60_000L
    }
}
