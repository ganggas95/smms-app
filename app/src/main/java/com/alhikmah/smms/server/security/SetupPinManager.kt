package com.alhikmah.smms.server.security

import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.security.PasswordHasher
import com.alhikmah.smms.security.TokenGenerator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One-time setup PIN. The PIN itself is shown only on the TV (in memory); the database stores its
 * bcrypt hash. A process restart before setup generates a fresh PIN.
 */
class SetupPinManager(
    private val settings: SettingsRepository,
    private val hasher: PasswordHasher,
) {
    private val _pin = MutableStateFlow<String?>(null)
    val pin: StateFlow<String?> = _pin.asStateFlow()

    suspend fun initialize() {
        if (settings.isSetupCompleted()) {
            _pin.value = null
            return
        }
        val newPin = TokenGenerator.newPin()
        settings.put(AppSettingKeys.SETUP_PIN_HASH, hasher.hash(newPin))
        _pin.value = newPin
    }

    suspend fun verify(candidate: String): Boolean {
        val stored = settings.get(AppSettingKeys.SETUP_PIN_HASH)
        if (stored.isNullOrBlank()) return false
        return hasher.verify(candidate.trim(), stored)
    }

    suspend fun complete() {
        settings.put(AppSettingKeys.SETUP_PIN_HASH, "")
        _pin.value = null
    }
}
