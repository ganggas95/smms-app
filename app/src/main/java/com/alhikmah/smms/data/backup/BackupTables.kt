package com.alhikmah.smms.data.backup

object BackupTables {
    /**
     * Tables copied during restore. `admin_sessions` is deliberately excluded so a restore forces
     * all dashboard sessions to log in again.
     */
    val DATA_TABLES: List<String> = listOf(
        "mosques",
        "prayer_schedules",
        "auxiliary_times",
        "officers",
        "officer_assignments",
        "iqamah_rules",
        "iqamah_overrides",
        "friday_services",
        "friday_assignments",
        "friday_config",
        "announcements",
        "display_configs",
        "admins",
        "app_settings",
        "audit_logs",
        "sync_metadata",
        "sync_candidates",
        "sync_month_cache",
        "inspiration_items",
        "friday_inspiration_flags",
        "media_assets",
        "audio_events",
        "audio_priority_events",
        "audio_playlist_tracks",
        "audio_markers",
        "media_slides",
        "ramadhan_config",
        "ramadhan_officers",
        "ramadhan_inspiration_flags",
        "pengajian_events",
    )

    const val SCHEMA_VERSION = 9
    val CONTENT_TABLES: List<String> = listOf(
        "inspiration_items",
        "friday_inspiration_flags",
        "media_assets",
        "audio_events",
        "audio_priority_events",
        "audio_playlist_tracks",
        "audio_markers",
        "media_slides",
        "ramadhan_config",
        "ramadhan_officers",
        "ramadhan_inspiration_flags",
        "pengajian_events",
    )
}
