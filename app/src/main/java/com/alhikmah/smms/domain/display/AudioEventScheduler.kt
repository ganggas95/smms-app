package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AudioMarkerKind
import com.alhikmah.smms.domain.model.AudioMarkerSlot
import com.alhikmah.smms.domain.model.AudioPriorityEvent
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.MediaAsset
import com.alhikmah.smms.domain.model.PrayerName
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class AudioCueKind {
    PRE_PRAYER,
    PRIORITY,
    AZAN_MARKER,
    IQAMAH_MARKER,
    FRIDAY_AUDIO,
}

data class AudioCue(
    val key: String,
    val title: String,
    val source: String,
    val loop: Boolean,
    val prayer: PrayerName,
    val startAt: Instant,
    val stopAt: Instant,
    val priority: Boolean = false,
    val kind: AudioCueKind = AudioCueKind.PRE_PRAYER,
)

/**
 * Resolves exactly one audio cue. Pre-prayer cues stop at azan; azan and iqamah markers fire once
 * at their exact instant; Friday audio replaces the normal Zuhur pre-prayer audio and also stops at
 * azan. Markers always win over every other cue so the call to prayer is never buried under a
 * running Qur'an track.
 */
object AudioEventScheduler {
    private const val DEFAULT_MARKER_MILLIS = 30_000L
    private const val MAX_MARKER_MILLIS = 5 * 60_000L

    fun resolve(
        now: Instant,
        zone: ZoneId,
        date: LocalDate,
        prayerTimes: Map<PrayerName, LocalTime>,
        events: List<AudioEvent>,
        assets: Map<String, MediaAsset>,
        priorityEvents: List<AudioPriorityEvent> = emptyList(),
        markers: List<AudioMarker> = emptyList(),
        iqamahTimes: Map<PrayerName, Instant> = emptyMap(),
        fridayConfig: FridayConfig = FridayConfig(),
        isFriday: Boolean = false,
        existingFilePaths: Set<String>? = null,
    ): AudioCue? {
        val fridayMode = isFriday && fridayConfig.enabled
        // Only suppress the regular Zuhur audio when a Friday audio is actually configured;
        // otherwise existing Zuhur pre-prayer audio keeps working.
        val suppressZuhurAudio = fridayMode && fridayConfig.audioEnabled
        val markerCues = resolveMarkers(
            now = now,
            date = date,
            zone = zone,
            prayerTimes = prayerTimes,
            iqamahTimes = iqamahTimes,
            markers = markers,
            assets = assets,
            fridayMode = fridayMode,
            existingFilePaths = existingFilePaths,
        )
        val iqamahMarker = markerCues
            .filter { it.kind == AudioCueKind.IQAMAH_MARKER }
            .maxByOrNull { it.startAt }
        val azanMarker = markerCues
            .filter { it.kind == AudioCueKind.AZAN_MARKER }
            .maxByOrNull { it.startAt }
        // An iqamah marker wins if both markers overlap (for example an iqamah interval of 0).
        iqamahMarker?.let { return it }
        azanMarker?.let { return it }

        if (fridayMode) {
            resolveFridayAudio(
                now = now,
                date = date,
                zone = zone,
                prayerTimes = prayerTimes,
                config = fridayConfig,
                assets = assets,
                existingFilePaths = existingFilePaths,
            )?.let { return it }
        }

        val mainCues = events.mapNotNull { event ->
            if (suppressZuhurAudio && event.prayer == PrayerName.ZUHUR) return@mapNotNull null
            cue(
                slot = "MAIN",
                priority = false,
                kind = AudioCueKind.PRE_PRAYER,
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
                existingFilePaths = existingFilePaths,
            )
        }
        val priorityCues = priorityEvents.mapNotNull { event ->
            if (suppressZuhurAudio && event.prayer == PrayerName.ZUHUR) return@mapNotNull null
            cue(
                slot = "PRIORITY",
                priority = true,
                kind = AudioCueKind.PRIORITY,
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
                existingFilePaths = existingFilePaths,
            )
        }
        return priorityCues.maxWithOrNull(
            compareBy<AudioCue> { it.startAt }.thenBy { it.prayer.ordinal },
        ) ?: mainCues.maxWithOrNull(
            compareBy<AudioCue> { it.startAt }.thenBy { it.prayer.ordinal },
        )
    }

    private fun resolveMarkers(
        now: Instant,
        date: LocalDate,
        zone: ZoneId,
        prayerTimes: Map<PrayerName, LocalTime>,
        iqamahTimes: Map<PrayerName, Instant>,
        markers: List<AudioMarker>,
        assets: Map<String, MediaAsset>,
        fridayMode: Boolean,
        existingFilePaths: Set<String>?,
    ): List<AudioCue> = markers.mapNotNull { marker ->
        if (!marker.enabled) return@mapNotNull null
        val asset = marker.assetId?.let { assets[it] } ?: return@mapNotNull null
        val source = sourceOf(asset, existingFilePaths) ?: return@mapNotNull null
        val duration = markerDuration(asset)
        when (marker.slot.kind) {
            AudioMarkerKind.AZAN -> {
                val prayer = marker.slot.prayer ?: return@mapNotNull null
                val time = prayerTimes[prayer] ?: return@mapNotNull null
                val start = date.atTime(time).atZone(zone).toInstant()
                markerCue(marker.slot, asset, source, start, duration, prayer, now, date)
            }

            AudioMarkerKind.IQAMAH -> iqamahTimes.entries
                .filter { !(fridayMode && it.key == PrayerName.ZUHUR) }
                .firstNotNullOfOrNull { (prayer, start) ->
                    markerCue(marker.slot, asset, source, start, duration, prayer, now, date)
                }
        }
    }

    private fun markerCue(
        slot: AudioMarkerSlot,
        asset: MediaAsset,
        source: String,
        start: Instant,
        durationMillis: Long,
        prayer: PrayerName,
        now: Instant,
        date: LocalDate,
    ): AudioCue? {
        val end = start.plusMillis(durationMillis)
        if (now.isBefore(start) || !now.isBefore(end)) return null
        val kind = when (slot.kind) {
            AudioMarkerKind.AZAN -> AudioCueKind.AZAN_MARKER
            AudioMarkerKind.IQAMAH -> AudioCueKind.IQAMAH_MARKER
        }
        return AudioCue(
            key = "${date}:${slot.id}:${asset.id}:${start.epochSecond}",
            title = asset.title,
            source = source,
            loop = false,
            prayer = prayer,
            startAt = start,
            stopAt = end,
            priority = false,
            kind = kind,
        )
    }

    private fun resolveFridayAudio(
        now: Instant,
        date: LocalDate,
        zone: ZoneId,
        prayerTimes: Map<PrayerName, LocalTime>,
        config: FridayConfig,
        assets: Map<String, MediaAsset>,
        existingFilePaths: Set<String>?,
    ): AudioCue? {
        if (!config.audioEnabled) return null
        if (config.audioLeadMinutes !in 1..60) return null
        val time = prayerTimes[PrayerName.ZUHUR] ?: return null
        val asset = config.audioAssetId?.let { assets[it] } ?: return null
        val source = sourceOf(asset, existingFilePaths) ?: return null
        val azan = date.atTime(time).atZone(zone).toInstant()
        val start = azan.minusSeconds(config.audioLeadMinutes * 60L)
        if (now.isBefore(start) || !now.isBefore(azan)) return null
        return AudioCue(
            key = "${date}:FRIDAY:${asset.id}:${start.epochSecond}",
            title = asset.title,
            source = source,
            loop = config.audioLoop,
            prayer = PrayerName.ZUHUR,
            startAt = start,
            stopAt = azan,
            priority = false,
            kind = AudioCueKind.FRIDAY_AUDIO,
        )
    }

    private fun cue(
        slot: String,
        priority: Boolean,
        kind: AudioCueKind,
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
        existingFilePaths: Set<String>?,
    ): AudioCue? {
        if (!enabled) return null
        if (leadMinutes !in 1..60) return null
        val time = prayerTimes[prayer] ?: return null
        val asset = assetId?.let { assets[it] } ?: return null
        val source = sourceOf(asset, existingFilePaths) ?: return null
        val azan = date.atTime(time).atZone(zone).toInstant()
        val start = azan.minusSeconds(leadMinutes * 60L)
        val durationEnd = if (!loop && (asset.durationMs ?: 0L) > 0L) {
            start.plusMillis(asset.durationMs!!)
        } else {
            azan
        }
        val stop = if (durationEnd.isBefore(azan)) durationEnd else azan
        if (now.isBefore(start) || !now.isBefore(stop)) return null
        return AudioCue(
            key = "${date}:${slot}:${prayer.id}:${asset.id}:${start.epochSecond}",
            title = asset.title,
            source = source,
            loop = loop,
            prayer = prayer,
            startAt = start,
            stopAt = stop,
            priority = priority,
            kind = kind,
        )
    }

    private fun markerDuration(asset: MediaAsset): Long {
        val raw = asset.durationMs?.takeIf { it > 0L } ?: DEFAULT_MARKER_MILLIS
        return raw.coerceAtMost(MAX_MARKER_MILLIS)
    }

    private fun sourceOf(asset: MediaAsset, existingFilePaths: Set<String>?): String? {
        val path = asset.filePath
        if (path != null) {
            val exists = existingFilePaths?.contains(path) ?: File(path).isFile
            if (exists) return path
        }
        return asset.url?.takeIf { it.startsWith("https://") }
    }
}
