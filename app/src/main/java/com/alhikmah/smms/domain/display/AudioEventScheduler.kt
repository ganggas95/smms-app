package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioPriorityEvent
import com.alhikmah.smms.domain.model.MediaAsset
import com.alhikmah.smms.domain.model.PrayerName
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class AudioCue(
    val key: String,
    val title: String,
    val source: String,
    val loop: Boolean,
    val prayer: PrayerName,
    val startAt: Instant,
    val stopAt: Instant,
    val priority: Boolean = false,
)

/**
 * Resolves one pre-prayer audio cue. An active priority cue always wins over a main cue, even when
 * the main cue started later. This is what lets Tarhim cut over a Qur'an track that is already
 * playing. All cue windows end at azan.
 */
object AudioEventScheduler {
    fun resolve(
        now: Instant,
        zone: ZoneId,
        date: LocalDate,
        prayerTimes: Map<PrayerName, LocalTime>,
        events: List<AudioEvent>,
        assets: Map<String, MediaAsset>,
        priorityEvents: List<AudioPriorityEvent> = emptyList(),
    ): AudioCue? {
        val mainCues = events.mapNotNull { event ->
            cue(
                slot = "MAIN",
                priority = false,
                prayer = event.prayer,
                assetId = event.assetId,
                leadMinutes = event.leadMinutes,
                loop = event.loop,
                enabled = event.enabled,
                now = now,
                zone = zone,
                date = date,
                prayerTimes = prayerTimes,
                assets = assets,
            )
        }
        val priorityCues = priorityEvents.mapNotNull { event ->
            cue(
                slot = "PRIORITY",
                priority = true,
                prayer = event.prayer,
                assetId = event.assetId,
                leadMinutes = event.leadMinutes,
                loop = event.loop,
                enabled = event.enabled,
                now = now,
                zone = zone,
                date = date,
                prayerTimes = prayerTimes,
                assets = assets,
            )
        }
        return priorityCues.maxWithOrNull(
            compareBy<AudioCue> { it.startAt }.thenBy { it.prayer.ordinal },
        ) ?: mainCues.maxWithOrNull(
            compareBy<AudioCue> { it.startAt }.thenBy { it.prayer.ordinal },
        )
    }

    private fun cue(
        slot: String,
        priority: Boolean,
        prayer: PrayerName,
        assetId: String?,
        leadMinutes: Int,
        loop: Boolean,
        enabled: Boolean,
        now: Instant,
        zone: ZoneId,
        date: LocalDate,
        prayerTimes: Map<PrayerName, LocalTime>,
        assets: Map<String, MediaAsset>,
    ): AudioCue? {
        if (!enabled) return null
        if (leadMinutes !in 1..60) return null
        val time = prayerTimes[prayer] ?: return null
        val asset = assetId?.let { assets[it] } ?: return null
        val source = asset.filePath?.takeIf { File(it).isFile } ?: asset.url
            ?.takeIf { it.startsWith("https://") }
            ?: return null
        val azan = date.atTime(time).atZone(zone).toInstant()
        val start = azan.minusSeconds(leadMinutes * 60L)
        val durationEnd = if (!loop && (asset.durationMs ?: 0L) > 0L) {
            start.plusMillis(asset.durationMs!!)
        } else {
            azan
        }
        val stop = if (durationEnd.isBefore(azan)) durationEnd else azan
        if (now < start || now >= stop) return null
        return AudioCue(
            key = "${date}:${slot}:${prayer.id}:${asset.id}:${start.epochSecond}",
            title = asset.title,
            source = source,
            loop = loop,
            prayer = prayer,
            startAt = start,
            stopAt = stop,
            priority = priority,
        )
    }
}
