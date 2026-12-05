package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.AudioEvent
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
)

/**
 * Resolves the active pre-prayer audio cue. It deliberately plays at most one event and never
 * returns a cue after the azan instant.
 */
object AudioEventScheduler {
    fun resolve(
        now: Instant,
        zone: ZoneId,
        date: LocalDate,
        prayerTimes: Map<PrayerName, LocalTime>,
        events: List<AudioEvent>,
        assets: Map<String, MediaAsset>,
    ): AudioCue? {
        val candidates = events.asSequence()
            .filter { it.enabled }
            .mapNotNull { event ->
                val time = prayerTimes[event.prayer] ?: return@mapNotNull null
                val asset = event.assetId?.let { assets[it] } ?: return@mapNotNull null
                val source = asset.filePath?.takeIf { File(it).isFile } ?: asset.url
                    ?.takeIf { it.startsWith("https://") }
                    ?: return@mapNotNull null
                val azan = date.atTime(time).atZone(zone).toInstant()
                val start = azan.minusSeconds(event.leadMinutes * 60L)
                if (now < start || now >= azan) return@mapNotNull null
                AudioCue(
                    key = "${date}:${event.prayer.id}:${asset.id}",
                    title = asset.title,
                    source = source,
                    loop = event.loop,
                    prayer = event.prayer,
                    startAt = start,
                    stopAt = azan,
                )
            }
            .toList()
        return candidates.maxByOrNull { it.startAt }
    }
}
