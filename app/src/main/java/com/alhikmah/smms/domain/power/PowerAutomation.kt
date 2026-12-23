package com.alhikmah.smms.domain.power

import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.display.AudioStart
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.PrayerName
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Jendela shalat untuk satu hari; ujungnya dipakai sebagai waktu "shalat selesai". */
data class PrayerPowerWindow(
    val date: LocalDate,
    val prayer: PrayerName,
    val start: Instant,
    val end: Instant,
) {
    val key: String get() = "$date:${prayer.id}:${start.epochSecond}"
}

object PrayerPowerWindowPlanner {
    fun windows(
        date: LocalDate,
        zone: ZoneId,
        prayerTimes: Map<PrayerName, LocalTime>,
        iqamahTimes: Map<PrayerName, Instant>,
        fridayConfig: FridayConfig,
        thresholds: PowerPrayerThresholds = PowerPrayerThresholds(),
    ): List<PrayerPowerWindow> {
        val fridayMode = date.dayOfWeek == DayOfWeek.FRIDAY && fridayConfig.enabled
        return prayerTimes.mapNotNull { (prayer, time) ->
            val azan = date.atTime(time).atZone(zone).toInstant()
            val end = if (fridayMode && prayer == PrayerName.ZUHUR) {
                azan.plusSeconds(
                    (fridayConfig.azanMinutes + fridayConfig.khutbahMinutes +
                        fridayConfig.shalatMinutes) * 60L,
                )
            } else {
                val iqamah = iqamahTimes[prayer] ?: return@mapNotNull null
                iqamah.plusSeconds(
                    (thresholds.iqamahMinutes + thresholds.recoveryMinutes) * 60L,
                )
            }
            PrayerPowerWindow(date = date, prayer = prayer, start = azan, end = end)
        }.sortedBy { it.start }
    }
}

/** Nilai minimum yang dibutuhkan planner agar tidak bergantung pada paket display. */
data class PowerPrayerThresholds(
    val iqamahMinutes: Int = 5,
    val recoveryMinutes: Int = 5,
)

/**
 * Mengatur relay ESP32 dari jadwal audio dan jendela shalat.
 *
 * Aturan:
 * - Relay dinyalakan sekali per sesi (tanggal + shalat) saat audio pertama untuk shalat itu masuk
 *   ke lead time. Bila pengguna mematikan relay manual pada sesi yang sama, relay tidak dinyalakan
 *   ulang.
 * - Relay dimatikan setelah jendela shalat selesai. Perintah mati ditunda selama audio masih
 *   diputar, sehingga audio shalat tidak terpotong.
 * - Setiap perintah otomatis dicoba ulang terbatas; kegagalan jaringan tidak membanjiri ESP32.
 */
class PowerAutomationController(
    private val power: PowerSwitchService,
    private val scope: CoroutineScope,
    private val retryCooldownMillis: Long = 30_000L,
    private val maxAttempts: Int = 5,
    private val log: (String) -> Unit = {},
) {
    private val lock = Any()
    private val handledOnSessions = mutableSetOf<String>()
    private var pendingOff: PrayerPowerWindow? = null
    private var inFlight = false
    private var lastActionKey: String? = null
    private var attempts = 0
    private var nextAttemptAt: Instant? = null

    fun onTick(
        now: Instant,
        date: LocalDate,
        config: PowerAutomationConfig,
        audioStarts: List<AudioStart>,
        prayerWindows: List<PrayerPowerWindow>,
        audioActive: Boolean,
    ) {
        val command = synchronized(lock) {
            if (!config.autoOnEnabled && !config.autoOffEnabled) {
                handledOnSessions.clear()
                pendingOff = null
                clearAttemptsIf(lastActionKey?.startsWith(KEY_ON) == true)
                clearAttemptsIf(lastActionKey?.startsWith(KEY_OFF) == true)
                return
            }
            if (!config.autoOnEnabled) {
                handledOnSessions.clear()
                clearAttemptsIf(lastActionKey?.startsWith(KEY_ON) == true)
            }
            if (!config.autoOffEnabled) {
                pendingOff = null
                clearAttemptsIf(lastActionKey?.startsWith(KEY_OFF) == true)
            }

            val windows = prayerWindows.filter { it.date == date }
            val windowsByPrayer = windows.associateBy { it.prayer }
            val onCandidate = if (config.autoOnEnabled) {
                findOnCandidate(now, date, config, audioStarts, windowsByPrayer)
            } else {
                null
            }
            if (config.autoOffEnabled) {
                val activeWindow = windows.firstOrNull {
                    !now.isBefore(it.start) && now.isBefore(it.end)
                }
                if (activeWindow != null) pendingOff = activeWindow
            }
            if (onCandidate != null) pendingOff = null

            val dueOff = pendingOff?.takeIf { !now.isBefore(it.end) }
            val offCandidate = if (config.autoOffEnabled && dueOff != null && !audioActive) {
                dueOff
            } else {
                null
            }

            val action = when {
                inFlight -> null
                onCandidate != null -> AutomationCommand(key = KEY_ON + onCandidate.first, on = true)
                offCandidate != null -> AutomationCommand(key = KEY_OFF + offCandidate.key, on = false)
                else -> null
            }
            if (action != null && beginAttemptIfAllowed(action.key, now)) {
                inFlight = true
                action
            } else {
                null
            }
        }
        if (command == null) return

        val attemptedAt = now
        scope.launch {
            val outcome = power.switch(command.on)
            synchronized(lock) {
                inFlight = false
                when (outcome) {
                    is Outcome.Success -> {
                        if (command.on) {
                            handledOnSessions += command.key.removePrefix(KEY_ON)
                        } else {
                            pendingOff?.let { window ->
                                if (KEY_OFF + window.key == command.key) pendingOff = null
                            }
                        }
                        attempts = 0
                        nextAttemptAt = null
                        log("power automation ${if (command.on) "ON" else "OFF"} ok")
                    }

                    is Outcome.Failure -> {
                        attempts += 1
                        nextAttemptAt = attemptedAt.plusMillis(retryCooldownMillis)
                        log(
                            "power automation ${if (command.on) "ON" else "OFF"} gagal " +
                                "(${attempts}/$maxAttempts): ${outcome.error.message}",
                        )
                    }
                }
            }
        }
    }

    private fun findOnCandidate(
        now: Instant,
        date: LocalDate,
        config: PowerAutomationConfig,
        audioStarts: List<AudioStart>,
        windowsByPrayer: Map<PrayerName, PrayerPowerWindow>,
    ): Pair<String, Instant>? {
        val leadSeconds = config.autoOnLeadSeconds
            .coerceIn(
                PowerAutomationConfig.MIN_AUTO_ON_LEAD_SECONDS,
                PowerAutomationConfig.MAX_AUTO_ON_LEAD_SECONDS,
            )
            .toLong()
        val earliestByPrayer = audioStarts.groupBy { it.prayer }
            .mapValues { (_, starts) -> starts.minOf { it.startAt } }
        for ((prayer, start) in earliestByPrayer) {
            val window = windowsByPrayer[prayer] ?: continue
            if (!now.isBefore(window.end)) continue
            if (now.isBefore(start.minusSeconds(leadSeconds))) continue
            val sessionKey = "$date:${prayer.id}"
            if (handledOnSessions.contains(sessionKey)) continue
            return sessionKey to start
        }
        return null
    }

    private fun beginAttemptIfAllowed(key: String, now: Instant): Boolean {
        if (key != lastActionKey) {
            lastActionKey = key
            attempts = 0
            nextAttemptAt = null
        }
        if (attempts >= maxAttempts) return false
        val retryAt = nextAttemptAt
        if (retryAt != null && now.isBefore(retryAt)) return false
        return true
    }

    private fun clearAttemptsIf(condition: Boolean) {
        if (!condition) return
        lastActionKey = null
        attempts = 0
        nextAttemptAt = null
    }

    private data class AutomationCommand(val key: String, val on: Boolean)

    private companion object {
        const val KEY_ON = "on:"
        const val KEY_OFF = "off:"
    }
}
