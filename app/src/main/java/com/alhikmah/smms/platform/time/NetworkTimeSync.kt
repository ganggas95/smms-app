package com.alhikmah.smms.platform.time

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.repository.AuditRepository
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.domain.time.TimeInfo
import com.alhikmah.smms.domain.time.TimeSourceKind
import com.alhikmah.smms.domain.time.TimeSync
import com.alhikmah.smms.domain.time.TimeTrust
import com.alhikmah.smms.domain.time.TimeTrustPolicy
import com.alhikmah.smms.platform.SystemAppClock
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates the trusted clock: startup bootstrap, automatic NTP/HTTP retries, and the manual
 * dashboard fallback. Kept free of Android imports so the whole flow can be unit tested.
 */
class NetworkTimeSync(
    private val clock: SystemAppClock,
    private val settings: SettingsRepository,
    private val audit: AuditRepository,
    private val scope: CoroutineScope,
    private val sources: List<TimeSource>,
    private val timeWriter: TrustedTimeWriter? = null,
    private val log: (String) -> Unit = {},
) : TimeSync {
    private val mutex = Mutex()
    private val periodicStarted = AtomicBoolean(false)

    private var lastTrusted: Instant? = null
    private var lastAttemptElapsed: Long? = null

    /**
     * Restores the persisted last sync and decides whether the current system clock is provably
     * wrong before the first network attempt. Must run once after the database is ready.
     */
    suspend fun initialize() {
        val persistedAt = runCatching {
            settings.get(AppSettingKeys.TIME_SYNC_LAST_SUCCESS_AT)
        }.getOrNull()?.toLongOrNull()
        val persistedSource = runCatching {
            settings.get(AppSettingKeys.TIME_SYNC_LAST_SOURCE)
        }.getOrNull()

        lastTrusted = persistedAt?.let(Instant::ofEpochMilli)
        clock.seedLastSync(persistedAt, persistedSource)

        val evaluation = TimeTrustPolicy.evaluate(clock.systemNow(), lastTrusted)
        if (evaluation == TimeTrust.INVALID) {
            clock.markTrust(
                TimeTrust.INVALID,
                "Jam perangkat tidak wajar atau lebih awal dari sinkronisasi terakhir",
            )
            log("Waktu perangkat terbukti salah; mode aman diaktifkan")
        } else {
            clock.markTrust(TimeTrust.SYNCING)
        }
    }

    /** Starts the periodic retry loop. Safe to call multiple times. */
    fun startPeriodic() {
        if (!periodicStarted.compareAndSet(false, true)) return
        scope.launch {
            while (isActive) {
                when (val result = runCatching { syncNow(force = true) }.getOrNull()) {
                    is Outcome.Failure -> log("Sinkronisasi waktu gagal: ${result.error.message}")
                    else -> Unit
                }
                delay(nextDelayMillis())
            }
        }
    }

    override suspend fun syncNow(force: Boolean): Outcome<TimeInfo> = mutex.withLock {
        val nowElapsed = clock.elapsedRealtimeMillis()
        val previous = lastAttemptElapsed
        if (!force && previous != null && nowElapsed - previous < MIN_INTERVAL_MILLIS) {
            return@withLock Outcome.Success(clock.timeInfo)
        }
        lastAttemptElapsed = nowElapsed

        for (source in sources) {
            val sample = runCatching { source.fetch() }.getOrNull() ?: continue
            if (!TimeTrustPolicy.isSane(sample.instant)) continue
            applySample(sample)
            if (sample.source != TimeSourceKind.ESP32_RTC) {
                publishTime(sample.instant)
            }
            return@withLock Outcome.Success(clock.timeInfo)
        }

        val evaluation = TimeTrustPolicy.evaluate(clock.systemNow(), lastTrusted)
        val message = if (evaluation == TimeTrust.INVALID) {
            "Waktu perangkat tidak valid dan sinkronisasi gagal"
        } else {
            "Waktu belum dapat disinkronkan"
        }
        clock.markTrust(evaluation, message)
        log(message)
        Outcome.Failure(
            DomainError.ProviderUnavailable(
                "$message. Periksa koneksi internet, RTC ESP32, atau gunakan sinkronisasi manual dari dashboard.",
            ),
        )
    }

    override suspend fun applyManualTime(
        epochMillis: Long,
        adminId: String?,
        ip: String?,
    ): Outcome<TimeInfo> = mutex.withLock {
        val instant = Instant.ofEpochMilli(epochMillis)
        if (!TimeTrustPolicy.isSane(instant)) {
            return@withLock Outcome.Failure(
                DomainError.Validation(
                    "epochMillis",
                    "Waktu dari perangkat dashboard tidak valid",
                ),
            )
        }

        val offset = epochMillis - clock.systemNow().toEpochMilli()
        clock.applyTrustedTime(
            epochMillis = epochMillis,
            monotonicMillis = clock.elapsedRealtimeMillis(),
            source = TimeSourceKind.MANUAL,
            sourceDetail = "Dashboard",
            offsetMillis = offset,
        )
        lastTrusted = instant
        persistSync(epochMillis, "Dashboard", offset)
        runCatching {
            audit.record(
                adminId = adminId,
                action = "TIME_SYNC_MANUAL",
                entityType = "system",
                entityId = "clock",
                summary = mapOf(
                    "source" to "DASHBOARD",
                    "epochMillis" to epochMillis.toString(),
                ),
                ip = ip,
            )
        }.onFailure { log("Gagal mencatat audit sinkronisasi waktu: ${it.message}") }
        log("Waktu disinkronkan dari dashboard")
        publishTime(instant)
        Outcome.Success(clock.timeInfo)
    }

    private suspend fun applySample(sample: TimeSample) {
        clock.applyTrustedTime(
            epochMillis = sample.instant.toEpochMilli(),
            monotonicMillis = sample.monotonicMillis,
            source = sample.source,
            sourceDetail = sample.sourceDetail,
            offsetMillis = sample.offsetMillis,
        )
        lastTrusted = sample.instant
        persistSync(sample.instant.toEpochMilli(), sample.sourceDetail, sample.offsetMillis)
        log("Waktu tersinkron dari ${sample.sourceDetail}")
    }

    /**
     * Menulis waktu yang baru dipercaya ke perangkat lain (RTC ESP32) tanpa menahan
     * sinkronisasi atau mengubah hasilnya bila perangkat sedang offline.
     */
    private fun publishTime(instant: Instant) {
        val writer = timeWriter ?: return
        scope.launch {
            runCatching { writer.write(instant.epochSecond) }
                .onFailure { log("Gagal menulis waktu ke perangkat: ${it.message}") }
        }
    }

    private suspend fun persistSync(epochMillis: Long, source: String, offsetMillis: Long) {
        runCatching {
            settings.put(AppSettingKeys.TIME_SYNC_LAST_SUCCESS_AT, epochMillis.toString())
            settings.put(AppSettingKeys.TIME_SYNC_LAST_SOURCE, source)
            settings.put(AppSettingKeys.TIME_SYNC_LAST_OFFSET_MS, offsetMillis.toString())
        }.onFailure { log("Gagal menyimpan metadata waktu: ${it.message}") }
    }

    private fun nextDelayMillis(): Long = when (clock.timeInfo.trust) {
        TimeTrust.INVALID -> INVALID_RETRY_MILLIS
        TimeTrust.UNVERIFIED -> UNVERIFIED_RETRY_MILLIS
        else -> TRUSTED_REFRESH_MILLIS
    }

    private companion object {
        const val MIN_INTERVAL_MILLIS = 30_000L
        const val INVALID_RETRY_MILLIS = 60_000L
        const val UNVERIFIED_RETRY_MILLIS = 2L * 60 * 1_000
        const val TRUSTED_REFRESH_MILLIS = 6L * 60 * 60 * 1_000
    }
}
