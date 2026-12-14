package com.alhikmah.smms.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.entity.MediaAssetEntity
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AudioMarkerSlot
import com.alhikmah.smms.domain.model.AuxiliaryTime
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.InspirationCategory
import com.alhikmah.smms.domain.model.InspirationItem
import com.alhikmah.smms.domain.model.MediaKind
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.platform.AppClock
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScheduleExtrasRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var clock: AppClock
    private lateinit var media: RoomMediaRepository
    private lateinit var friday: RoomFridayRepository
    private lateinit var prayers: RoomPrayerRepository
    private lateinit var inspirations: RoomInspirationRepository
    private lateinit var mediaDir: File
    private val date = LocalDate.of(2026, 12, 4)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        clock = object : AppClock {
            override fun now(): Instant = Instant.ofEpochMilli(1_800_000_000_000L)
            override fun zone(): ZoneId = ZoneId.of("Asia/Makassar")
        }
        val audit = AuditWriter(database.auditLogDao(), clock)
        mediaDir = File(context.cacheDir, "extras-${UUID.randomUUID()}")
        media = RoomMediaRepository(database, MediaFileStore(mediaDir), clock, audit)
        friday = RoomFridayRepository(database, clock, audit)
        prayers = RoomPrayerRepository(database, clock, audit)
        inspirations = RoomInspirationRepository(database, clock, audit)
    }

    @After
    fun tearDown() {
        database.close()
        mediaDir.deleteRecursively()
    }

    @Test
    fun auxiliaryTimesUpsertAndRejectDuplicate() = runBlocking {
        val first = AuxiliaryTime(
            id = "",
            date = date,
            name = AuxiliaryTimeName.IMSAK,
            time = LocalTime.parse("04:08"),
        )
        val saved = assertIs<Outcome.Success<AuxiliaryTime>>(prayers.upsertAuxiliary(first)).value
        assertEquals(date, saved.date)
        assertEquals("04:08", saved.time.toString())

        val duplicate = first.copy(time = LocalTime.parse("04:10"))
        val failure = assertIs<Outcome.Failure>(prayers.upsertAuxiliary(duplicate))
        assertEquals("DUPLICATE", failure.error.code)

        assertEquals(1, prayers.getAuxiliaryRange(date, date).size)
    }

    @Test
    fun audioMarkersRequireEverySlotAndPersist() = runBlocking {
        database.mediaAssetDao().upsert(
            MediaAssetEntity(
                id = "audio-1",
                kind = MediaKind.AUDIO.id,
                title = "Azan",
                sourceType = "URL",
                url = "https://example.com/azan.mp3",
            ),
        )
        val markers = AudioMarkerSlot.entries.map { slot ->
            AudioMarker(slot = slot, assetId = "audio-1", enabled = slot.kind.id == "AZAN")
        }
        assertIs<Outcome.Success<List<AudioMarker>>>(media.replaceAudioMarkers(markers))
        val loaded = media.getAudioMarkers()
        assertEquals(6, loaded.size)
        assertTrue(loaded.first { it.slot == AudioMarkerSlot.AZAN_SUBUH }.enabled)
        assertFalse(loaded.first { it.slot == AudioMarkerSlot.IQAMAH }.enabled)

        val missing = assertIs<Outcome.Failure>(media.replaceAudioMarkers(markers.drop(1)))
        assertEquals("VALIDATION_ERROR", missing.error.code)
    }


    @Test
    fun audioPlaylistsPersistAndProtectReferencedAssets() = runBlocking<Unit> {
        listOf("a", "b", "c").forEach { id ->
            database.mediaAssetDao().upsert(
                MediaAssetEntity(
                    id = id,
                    kind = MediaKind.AUDIO.id,
                    title = "Audio $id",
                    sourceType = "URL",
                    url = "https://example.com/$id.mp3",
                    durationMs = 60_000,
                ),
            )
        }
        val events = PrayerName.entries.map { prayer ->
            AudioEvent(
                prayer = prayer,
                leadMinutes = 15,
                loop = false,
                enabled = prayer == PrayerName.SUBUH,
                assetIds = if (prayer == PrayerName.SUBUH) listOf("a", "b") else emptyList(),
            )
        }

        val saved = assertIs<Outcome.Success<List<AudioEvent>>>(media.replaceAudioEvents(events)).value
        val subuh = saved.first { it.prayer == PrayerName.SUBUH }
        assertEquals(listOf("a", "b"), subuh.assetIds)
        assertEquals("a", subuh.assetId)

        val missing = events.map { event ->
            if (event.prayer == PrayerName.ZUHUR) {
                event.copy(enabled = true, assetIds = emptyList(), assetId = null)
            } else {
                event
            }
        }
        assertIs<Outcome.Failure>(media.replaceAudioEvents(missing))

        val config = FridayConfig(
            enabled = true,
            audioEnabled = true,
            audioLeadMinutes = 15,
            audioLoop = true,
            audioAssetIds = listOf("a", "c"),
        )
        assertIs<Outcome.Success<FridayConfig>>(friday.updateConfig(config))
        assertEquals(listOf("a", "c"), friday.getConfig().audioAssetIds)

        assertIs<Outcome.Failure>(media.deleteAsset("a"))
    }

    @Test
    fun fridayConfigPersistsAndValidates() = runBlocking {
        val config = FridayConfig(
            enabled = true,
            audioEnabled = false,
            audioLeadMinutes = 20,
            audioLoop = true,
            mainAudioLeadMinutes = 40,
            mainAudioLoop = false,
            preAzanSeconds = 45,
            azanMinutes = 10,
            khutbahMinutes = 18,
            shalatMinutes = 8,
        )
        assertIs<Outcome.Success<FridayConfig>>(friday.updateConfig(config))
        assertEquals(45, friday.getConfig().preAzanSeconds)
        assertEquals(10, friday.getConfig().azanMinutes)
        assertEquals(18, friday.getConfig().khutbahMinutes)
        assertEquals(8, friday.getConfig().shalatMinutes)
        assertEquals(20, friday.getConfig().audioLeadMinutes)
        assertEquals(40, friday.getConfig().mainAudioLeadMinutes)
        assertEquals(false, friday.getConfig().mainAudioLoop)

        val invalidMainOrder = config.copy(
            audioEnabled = true,
            audioAssetId = "missing",
            audioLeadMinutes = 15,
            mainAudioEnabled = true,
            mainAudioAssetId = "missing",
            mainAudioLeadMinutes = 15,
        )
        val orderFailure = assertIs<Outcome.Failure>(friday.updateConfig(invalidMainOrder))
        assertEquals("VALIDATION_ERROR", orderFailure.error.code)

        val invalid = config.copy(khutbahMinutes = 0)
        val failure = assertIs<Outcome.Failure>(friday.updateConfig(invalid))
        assertEquals("VALIDATION_ERROR", failure.error.code)
    }

    @Test
    fun fridayOnlyInspirationFlagRoundTrips() = runBlocking {
        val saved = assertIs<Outcome.Success<InspirationItem>>(
            inspirations.create(
                InspirationItem(
                    id = "",
                    category = InspirationCategory.QUOTE,
                    text = "Jumat penuh berkah",
                    fridayOnly = true,
                ),
            ),
        ).value
        assertTrue(inspirations.getAll().first { it.id == saved.id }.fridayOnly)

        assertIs<Outcome.Success<InspirationItem>>(
            inspirations.update(saved.copy(fridayOnly = false)),
        )
        assertFalse(inspirations.getAll().first { it.id == saved.id }.fridayOnly)
        assertNull(database.fridayInspirationFlagDao().getById(saved.id))
    }
}
