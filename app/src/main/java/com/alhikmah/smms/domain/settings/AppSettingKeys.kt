package com.alhikmah.smms.domain.settings

object AppSettingKeys {
    const val SETUP_COMPLETED = "setup.completed"
    const val SCHEMA_SEEDED = "schema.seeded"
    const val SETUP_PIN_HASH = "setup.pin_hash"
    const val SERVER_PORT = "server.port"
    const val PRIORITY_PRE_AZAN_MINUTES = "display.priority.pre_azan_minutes"
    const val PRIORITY_AZAN_MINUTES = "display.priority.azan_minutes"
    const val PRIORITY_IQAMAH_MINUTES = "display.priority.iqamah_minutes"
    const val PRIORITY_RECOVERY_MINUTES = "display.priority.recovery_minutes"
    const val FRIDAY_SHOW_FROM_WEEKDAY = "display.friday.from_weekday"
    const val SCREEN_BLANKING_MODE = "display.blanking.mode"
    const val CLOCK_WARN_SECONDS = "display.clock.warn_seconds"
    const val SESSION_ABSOLUTE_MINUTES = "security.session.absolute_minutes"
    const val SESSION_IDLE_MINUTES = "security.session.idle_minutes"
    const val ALLOWED_SUBNETS = "security.allowed_subnets"
    const val BACKUP_ENCRYPTION = "backup.encryption"
    const val SYNC_PROVIDER = "sync.provider"
    const val HIJRI_OFFSET_DAYS = "hijri.offset_days"
}
