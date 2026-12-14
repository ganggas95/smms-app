package com.alhikmah.smms.platform

import com.alhikmah.smms.domain.time.TimeInfo
import com.alhikmah.smms.domain.time.TimeSourceKind
import com.alhikmah.smms.domain.time.TimeTrust
import java.time.Instant
import java.time.ZoneId

/**
 * Abstraction over wall clock and timezone so domain logic can be tested with a fixed clock.
 */
interface AppClock {
    fun now(): Instant

    fun zone(): ZoneId

    fun nowMillis(): Long = now().toEpochMilli()

    /**
     * Current trust information. The default keeps test clocks and embedded fakes trustworthy.
     */
    val timeInfo: TimeInfo get() = TimeInfo()
}

/**
 * Clock used by the running application. Before a network/manual sync it follows the Android wall
 * clock. Once a trusted sample is applied, it advances from a monotonic anchor, so a later system
 * clock jump cannot move SMMS prayer times.
 *
 * The class is deliberately free of Android imports; [AppContainer] injects
 * `SystemClock.elapsedRealtime` as the monotonic source.
 */
class SystemAppClock(
    private val zoneId: ZoneId,
    private val wallMillis: () -> Long = { System.currentTimeMillis() },
    private val monotonicMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) : AppClock {
    private data class Anchor(
        val epochMillis: Long,
        val monotonicMillis: Long,
    )

    @Volatile
    private var anchor: Anchor? = null

    @Volatile
    private var info: TimeInfo = TimeInfo(trust = TimeTrust.SYNCING)

    override val timeInfo: TimeInfo get() = info

    override fun now(): Instant {
        val current = anchor
        if (current == null) return Instant.ofEpochMilli(wallMillis())
        val elapsed = (monotonicMillis() - current.monotonicMillis).coerceAtLeast(0L)
        return Instant.ofEpochMilli(current.epochMillis + elapsed)
    }

    override fun zone(): ZoneId = zoneId

    /** Monotonic milliseconds since boot, shared with time sources for accurate anchoring. */
    fun elapsedRealtimeMillis(): Long = monotonicMillis()

    /** Raw Android wall clock, before any app-level correction. */
    fun systemNow(): Instant = Instant.ofEpochMilli(wallMillis())

    /** Restores the last persisted sync metadata for diagnostics without trusting it yet. */
    fun seedLastSync(lastSyncEpochMillis: Long?, sourceDetail: String?) {
        if (lastSyncEpochMillis == null && sourceDetail == null) return
        info = info.copy(
            lastSyncEpochMillis = lastSyncEpochMillis ?: info.lastSyncEpochMillis,
            sourceDetail = sourceDetail ?: info.sourceDetail,
        )
    }

    fun applyTrustedTime(
        epochMillis: Long,
        monotonicMillis: Long,
        source: TimeSourceKind,
        sourceDetail: String?,
        offsetMillis: Long?,
    ) {
        anchor = Anchor(epochMillis, monotonicMillis)
        info = TimeInfo(
            trust = TimeTrust.TRUSTED,
            source = source,
            sourceDetail = sourceDetail,
            lastSyncEpochMillis = epochMillis,
            offsetMillis = offsetMillis,
            lastError = null,
        )
    }

    /**
     * Updates trust state. When an anchor exists it stays authoritative: a background re-sync
     * failure must not make a previously verified clock unsafe.
     */
    fun markTrust(trust: TimeTrust, error: String? = null) {
        if (anchor != null) {
            info = info.copy(lastError = error)
            return
        }
        info = info.copy(trust = trust, lastError = error)
    }
}
