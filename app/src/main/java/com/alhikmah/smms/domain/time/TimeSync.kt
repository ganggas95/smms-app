package com.alhikmah.smms.domain.time

import com.alhikmah.smms.domain.Outcome

/**
 * Network/administrator driven clock correction. The implementation lives in the platform layer so
 * the HTTP layer can trigger it without depending on Android classes.
 */
interface TimeSync {
    /** Attempt an automatic sync. When [force] is false, callers may be throttled. */
    suspend fun syncNow(force: Boolean = false): Outcome<TimeInfo>

    /** Apply a time supplied by a trusted administrator from the LAN dashboard. */
    suspend fun applyManualTime(
        epochMillis: Long,
        adminId: String?,
        ip: String?,
    ): Outcome<TimeInfo>
}
