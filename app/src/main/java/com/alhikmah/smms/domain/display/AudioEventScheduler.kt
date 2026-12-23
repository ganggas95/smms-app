package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AudioMarkerKind
import com.alhikmah.smms.domain.model.AudioMarkerSlot
import com.alhikmah.smms.domain.model.AudioPlaylistSlot
import com.alhikmah.smms.domain.model.AudioPriorityEvent
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.MediaAsset
import com.alhikmah.smms.domain.model.MediaKind
import com.alhikmah.smms.domain.model.PrayerName
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

enum class AudioCueKind {
    PRE_PRAYER,
    PRIORITY,
    AZAN_MARKER,
    IQAMAH_MARKER,
    FRIDAY_AUDIO,
    IMSAK_COUNTDOWN,
}

data class AudioTrack(
    val assetId: String,
    val title: String,
    val source: String,
    val durationMs: Long? = null,
)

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
    val eventLabel: String? = null,
    val tracks: List<AudioTrack> = emptyList(),
)

/** Rencana mulai audio untuk satu shalat; dipakai otomatisasi daya sebelum audio berbunyi. */
data class AudioStart(
    val prayer: PrayerName,
    val startAt: Instant,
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
        imsakSchedule: ImsakSchedule? = null,
    ): AudioCue? {
        val fridayMode = isFriday && fridayConfig.enabled
        // Only suppress the regular Zuhur audio when a Friday audio is actually configured;
        // otherwise existing Zuhur pre-prayer audio keeps working.
        val suppressZuhurAudio = fridayMode &&
            (fridayConfig.audioEnabled || fridayConfig.mainAudioEnabled)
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

        // Imsak countdown beats pre-prayer/Friday/global audio but never the azan/iqamah markers.
        imsakSchedule?.let { schedule ->
            resolveImsakCue(now, schedule, assets, existingFilePaths)?.let { return it }
        }

        if (fridayMode) {
            val azan = prayerTimes[PrayerName.ZUHUR]
                ?.let { date.atTime(it).atZone(zone).toInstant() }
            if (azan != null) {
                val priorityWindow = fridayPriorityWindow(
                    config = fridayConfig,
                    azan = azan,
                    assets = assets,
                    existingFilePaths = existingFilePaths,
                )
                val mainWindow = fridayMainWindow(
                    config = fridayConfig,
                    azan = azan,
                    priorityStart = priorityWindow?.start,
                    assets = assets,
                    existingFilePaths = existingFilePaths,
                )
                val priorityCue = priorityWindow?.activeCue(now, date)
                if (priorityCue != null) return priorityCue
                val mainCue = mainWindow?.activeCue(now, date)
                if (mainCue != null) return mainCue
            }
        }

        val mainCues = events.mapNotNull { event ->
            if (suppressZuhurAudio && event.prayer == PrayerName.ZUHUR) return@mapNotNull null
            cue(
                slot = "MAIN",
                priority = false,
                kind = AudioCueKind.PRE_PRAYER,
                prayer = event.prayer,
                assetIds = event.assetIds.ifEmpty { listOfNotNull(event.assetId) },
                leadMinutes = event.leadMinutes,
                loop = event.loop,
                enabled = event.enabled,
                holdUntilAzan = false,
                layer = AudioLayer.MAIN,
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
                assetIds = event.assetIds.ifEmpty { listOfNotNull(event.assetId) },
                leadMinutes = event.leadMinutes,
                loop = event.loop,
                enabled = event.enabled,
                holdUntilAzan = true,
                layer = AudioLayer.PRIORITY,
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

    /**
     * Semua titik mulai audio yang aktif untuk [date], tanpa melihat jam sekarang. Penjadwal daya
     * memakai ini untuk menyalakan amplifier sebelum cue pertama; logika kelayakan file, marker,
     * Jumat, dan Imsak sengaja sama dengan [resolve].
     */
    fun audioStarts(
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
        imsakSchedule: ImsakSchedule? = null,
    ): List<AudioStart> {
        val fridayMode = isFriday && fridayConfig.enabled
        val suppressZuhurAudio = fridayMode &&
            (fridayConfig.audioEnabled || fridayConfig.mainAudioEnabled)
        val starts = mutableListOf<AudioStart>()

        markers.forEach { marker ->
            if (!marker.enabled) return@forEach
            val asset = marker.assetId?.let { assets[it] } ?: return@forEach
            sourceOf(asset, existingFilePaths) ?: return@forEach
            when (marker.slot.kind) {
                AudioMarkerKind.AZAN -> {
                    val prayer = marker.slot.prayer ?: return@forEach
                    val time = prayerTimes[prayer] ?: return@forEach
                    starts += AudioStart(
                        prayer = prayer,
                        startAt = date.atTime(time).atZone(zone).toInstant(),
                    )
                }

                AudioMarkerKind.IQAMAH -> iqamahTimes
                    .filterKeys { prayer -> !(fridayMode && prayer == PrayerName.ZUHUR) }
                    .forEach { (prayer, start) ->
                        starts += AudioStart(prayer = prayer, startAt = start)
                    }
            }
        }

        imsakSchedule?.let { schedule ->
            listOf(
                20 to schedule.audio20AssetId,
                10 to schedule.audio10AssetId,
                5 to schedule.audio5AssetId,
                0 to schedule.audioNowAssetId,
            ).forEach { (leadMinutes, assetId) ->
                val asset = assetId?.takeIf { it.isNotBlank() }?.let { assets[it] }
                    ?: return@forEach
                sourceOf(asset, existingFilePaths) ?: return@forEach
                starts += AudioStart(
                    prayer = PrayerName.SUBUH,
                    startAt = schedule.imsakAt.minusSeconds(leadMinutes * 60L),
                )
            }
        }

        if (fridayMode) {
            val azan = prayerTimes[PrayerName.ZUHUR]
                ?.let { date.atTime(it).atZone(zone).toInstant() }
            if (azan != null) {
                val priorityWindow = fridayPriorityWindow(
                    config = fridayConfig,
                    azan = azan,
                    assets = assets,
                    existingFilePaths = existingFilePaths,
                )
                val mainWindow = fridayMainWindow(
                    config = fridayConfig,
                    azan = azan,
                    priorityStart = priorityWindow?.start,
                    assets = assets,
                    existingFilePaths = existingFilePaths,
                )
                priorityWindow?.let { starts += AudioStart(PrayerName.ZUHUR, it.start) }
                mainWindow?.let { starts += AudioStart(PrayerName.ZUHUR, it.start) }
            }
        }

        events.forEach { event ->
            if (suppressZuhurAudio && event.prayer == PrayerName.ZUHUR) return@forEach
            val start = editableCueStart(
                prayer = event.prayer,
                assetIds = event.assetIds.ifEmpty { listOfNotNull(event.assetId) },
                leadMinutes = event.leadMinutes,
                enabled = event.enabled,
                date = date,
                zone = zone,
                prayerTimes = prayerTimes,
                assets = assets,
                existingFilePaths = existingFilePaths,
                layer = AudioLayer.MAIN,
            ) ?: return@forEach
            starts += AudioStart(prayer = event.prayer, startAt = start)
        }
        priorityEvents.forEach { event ->
            if (suppressZuhurAudio && event.prayer == PrayerName.ZUHUR) return@forEach
            val start = editableCueStart(
                prayer = event.prayer,
                assetIds = event.assetIds.ifEmpty { listOfNotNull(event.assetId) },
                leadMinutes = event.leadMinutes,
                enabled = event.enabled,
                date = date,
                zone = zone,
                prayerTimes = prayerTimes,
                assets = assets,
                existingFilePaths = existingFilePaths,
                layer = AudioLayer.PRIORITY,
            ) ?: return@forEach
            starts += AudioStart(prayer = event.prayer, startAt = start)
        }
        return starts
            .distinctBy { it.prayer to it.startAt }
            .sortedBy { it.startAt }
    }

    private fun editableCueStart(
        prayer: PrayerName,
        assetIds: List<String>,
        leadMinutes: Int,
        enabled: Boolean,
        date: LocalDate,
        zone: ZoneId,
        prayerTimes: Map<PrayerName, LocalTime>,
        assets: Map<String, MediaAsset>,
        existingFilePaths: Set<String>?,
        layer: AudioLayer,
    ): Instant? {
        if (!enabled) return null
        if (leadMinutes !in 1..60) return null
        val time = prayerTimes[prayer] ?: return null
        val azan = date.atTime(time).atZone(zone).toInstant()
        val start = azan.minusSeconds(leadMinutes * 60L)
        val playlist = playlistFor(
            assetIds = assetIds,
            assets = assets,
            existingFilePaths = existingFilePaths,
            seed = playlistSeed(start, prayer, layer),
        )
        if (playlist.tracks.isEmpty()) return null
        return start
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

    private enum class AudioLayer {
        MAIN,
        PRIORITY,
        FRIDAY_MAIN,
        FRIDAY_TARHIM,
    }

    private data class Playlist(
        val tracks: List<AudioTrack>,
        val totalDurationMillis: Long?,
    )

    private data class FridayAudioWindow(
        val tracks: List<AudioTrack>,
        val start: Instant,
        val stop: Instant,
        val loop: Boolean,
        val priority: Boolean,
    ) {
        fun activeCue(now: Instant, date: LocalDate): AudioCue? {
            if (tracks.isEmpty() || now.isBefore(start) || !now.isBefore(stop)) return null
            val tag = if (priority) "PRIORITY" else "MAIN"
            val ids = tracks.map { it.assetId }.sorted().joinToString(",")
            return AudioCue(
                key = "${date}:FRIDAY:$tag:${start.epochSecond}:$loop:$ids",
                title = playlistTitle(tracks),
                source = tracks.first().source,
                loop = loop,
                prayer = PrayerName.ZUHUR,
                startAt = start,
                stopAt = stop,
                priority = priority,
                kind = AudioCueKind.FRIDAY_AUDIO,
                tracks = tracks,
            )
        }
    }

    private fun fridayPriorityWindow(
        config: FridayConfig,
        azan: Instant,
        assets: Map<String, MediaAsset>,
        existingFilePaths: Set<String>?,
    ): FridayAudioWindow? {
        if (!config.audioEnabled) return null
        if (config.audioLeadMinutes !in 1..60) return null
        val start = azan.minusSeconds(config.audioLeadMinutes * 60L)
        val playlist = playlistFor(
            assetIds = config.audioAssetIds.ifEmpty { listOfNotNull(config.audioAssetId) },
            assets = assets,
            existingFilePaths = existingFilePaths,
            seed = playlistSeed(start, PrayerName.ZUHUR, AudioLayer.FRIDAY_TARHIM),
        )
        if (playlist.tracks.isEmpty()) return null
        return FridayAudioWindow(
            tracks = playlist.tracks,
            start = start,
            stop = azan,
            loop = config.audioLoop,
            priority = true,
        )
    }

    private fun fridayMainWindow(
        config: FridayConfig,
        azan: Instant,
        priorityStart: Instant?,
        assets: Map<String, MediaAsset>,
        existingFilePaths: Set<String>?,
    ): FridayAudioWindow? {
        if (!config.mainAudioEnabled) return null
        if (config.mainAudioLeadMinutes !in 1..60) return null
        val start = azan.minusSeconds(config.mainAudioLeadMinutes * 60L)
        // Keep the two Friday layers sequential; invalid legacy ordering must not overlap.
        if (priorityStart != null && !start.isBefore(priorityStart)) return null
        val stopLimit = priorityStart ?: azan
        val playlist = playlistFor(
            assetIds = config.mainAudioAssetIds.ifEmpty {
                listOfNotNull(config.mainAudioAssetId)
            },
            assets = assets,
            existingFilePaths = existingFilePaths,
            seed = playlistSeed(start, PrayerName.ZUHUR, AudioLayer.FRIDAY_MAIN),
        )
        if (playlist.tracks.isEmpty()) return null
        val stop = if (config.mainAudioLoop) {
            stopLimit
        } else {
            playlist.totalDurationMillis?.let { minInstant(start.plusMillis(it), stopLimit) }
                ?: stopLimit
        }
        if (!start.isBefore(stop)) return null
        return FridayAudioWindow(
            tracks = playlist.tracks,
            start = start,
            stop = stop,
            loop = config.mainAudioLoop,
            priority = false,
        )
    }

    private fun cue(
        slot: String,
        priority: Boolean,
        kind: AudioCueKind,
        prayer: PrayerName,
        assetIds: List<String>,
        leadMinutes: Int,
        loop: Boolean,
        enabled: Boolean,
        holdUntilAzan: Boolean,
        layer: AudioLayer,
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
        val azan = date.atTime(time).atZone(zone).toInstant()
        val start = azan.minusSeconds(leadMinutes * 60L)
        val playlist = playlistFor(
            assetIds = assetIds,
            assets = assets,
            existingFilePaths = existingFilePaths,
            seed = playlistSeed(start, prayer, layer),
        )
        if (playlist.tracks.isEmpty()) return null
        val stop = if (loop || holdUntilAzan) {
            azan
        } else {
            playlist.totalDurationMillis?.let { minInstant(start.plusMillis(it), azan) }
                ?: azan
        }
        if (now.isBefore(start) || !now.isBefore(stop)) return null
        val ids = playlist.tracks.map { it.assetId }.sorted().joinToString(",")
        return AudioCue(
            key = "${date}:${slot}:${prayer.id}:${start.epochSecond}:$loop:$ids",
            title = playlistTitle(playlist.tracks),
            source = playlist.tracks.first().source,
            loop = loop,
            prayer = prayer,
            startAt = start,
            stopAt = stop,
            priority = priority,
            kind = kind,
            tracks = playlist.tracks,
        )
    }

    private fun playlistFor(
        assetIds: List<String>,
        assets: Map<String, MediaAsset>,
        existingFilePaths: Set<String>?,
        seed: Long,
    ): Playlist {
        val tracks = assetIds
            .mapNotNull { assets[it] }
            .filter { it.kind == MediaKind.AUDIO }
            .distinctBy { it.id }
            .mapNotNull { asset ->
                val source = sourceOf(asset, existingFilePaths) ?: return@mapNotNull null
                AudioTrack(
                    assetId = asset.id,
                    title = asset.title,
                    source = source,
                    durationMs = asset.durationMs?.takeIf { it > 0L },
                )
            }
            .sortedBy { it.assetId }
            .take(AudioPlaylistSlot.MAX_TRACKS)
            .shuffled(Random(seed))
        val total = if (tracks.isNotEmpty() && tracks.all { it.durationMs != null }) {
            tracks.sumOf { it.durationMs!! }
        } else {
            null
        }
        return Playlist(tracks = tracks, totalDurationMillis = total)
    }

    private fun playlistSeed(
        start: Instant,
        prayer: PrayerName,
        layer: AudioLayer,
    ): Long = start.epochSecond * 1_000_003L +
        prayer.ordinal * 1_009L +
        layer.ordinal * 101L

    private fun playlistTitle(tracks: List<AudioTrack>): String =
        if (tracks.size == 1) tracks.first().title else "${tracks.size} audio"

    private fun minInstant(first: Instant, second: Instant): Instant =
        if (first.isBefore(second)) first else second

    private fun resolveImsakCue(
        now: Instant,
        schedule: ImsakSchedule,
        assets: Map<String, MediaAsset>,
        existingFilePaths: Set<String>?,
    ): AudioCue? {
        val slots = listOf(
            20 to schedule.audio20AssetId,
            10 to schedule.audio10AssetId,
            5 to schedule.audio5AssetId,
            0 to schedule.audioNowAssetId,
        )
        return slots.mapNotNull { (leadMinutes, assetId) ->
            val asset = assetId?.takeIf { it.isNotBlank() }?.let { assets[it] }
                ?: return@mapNotNull null
            val source = sourceOf(asset, existingFilePaths) ?: return@mapNotNull null
            val start = schedule.imsakAt.minusSeconds(leadMinutes * 60L)
            val stop = start.plusMillis(markerDuration(asset))
            if (now.isBefore(start) || !now.isBefore(stop)) return@mapNotNull null
            AudioCue(
                key = "${schedule.imsakAt.epochSecond}:IMSAK:${leadMinutes}:${asset.id}",
                title = asset.title,
                source = source,
                loop = false,
                prayer = PrayerName.SUBUH,
                startAt = start,
                stopAt = stop,
                priority = false,
                kind = AudioCueKind.IMSAK_COUNTDOWN,
                eventLabel = if (leadMinutes == 0) {
                    "Waktu Imsak"
                } else {
                    "Imsak $leadMinutes menit lagi"
                },
            )
        }.maxByOrNull { it.startAt }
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
