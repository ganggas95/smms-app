package com.alhikmah.smms.sync.provider.equran

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.PrayerName
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.time.LocalTime
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class EquranProviderTest {
    private val province = "Sulawesi Selatan"
    private val city = "Kota Makassar"
    private val month = YearMonth.of(2026, 12)

    private fun clientReturning(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): HttpClient {
        val engine = MockEngine {
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        return HttpClient(engine)
    }

    private fun provider(client: HttpClient, retries: List<Long> = emptyList()): EquranScheduleProvider =
        EquranScheduleProvider(client, retryDelaysMillis = retries)

    @Test
    fun `parses provinces`() = runBlocking {
        val client = clientReturning("""{"code":200,"message":"ok","data":["Aceh","Bali"]}""")

        val result = provider(client).provinces()

        assertEquals(listOf("Aceh", "Bali"), assertIs<Outcome.Success<List<String>>>(result).value)
    }

    @Test
    fun `parses cities`() = runBlocking {
        val client = clientReturning(
            """{"code":200,"message":"ok","data":["Kab. Gowa","Kota Makassar"]}""",
        )

        val result = provider(client).cities(province)

        assertEquals(
            listOf("Kab. Gowa", "Kota Makassar"),
            assertIs<Outcome.Success<List<String>>>(result).value,
        )
    }

    @Test
    fun `parses a full month and normalizes the five prayers`() = runBlocking {
        val result = provider(clientReturning(monthJson())).month(province, city, month)

        val parsed = assertIs<Outcome.Success<com.alhikmah.smms.sync.model.ProviderMonth>>(result).value
        assertEquals(31, parsed.days.size)
        assertEquals(LocalTime.parse("04:18"), parsed.days.first().times[PrayerName.SUBUH])
        assertEquals(LocalTime.parse("11:55"), parsed.days.first().times[PrayerName.ZUHUR])
        assertEquals(LocalTime.parse("15:19"), parsed.days.first().times[PrayerName.ASAR])
        assertEquals(LocalTime.parse("18:06"), parsed.days.first().times[PrayerName.MAGRIB])
        assertEquals(LocalTime.parse("19:21"), parsed.days.first().times[PrayerName.ISYA])
        assertEquals(
            LocalTime.parse("04:08"),
            parsed.days.first().auxiliaryTimes[AuxiliaryTimeName.IMSAK],
        )
        assertEquals(
            LocalTime.parse("05:36"),
            parsed.days.first().auxiliaryTimes[AuxiliaryTimeName.TERBIT],
        )
        assertEquals(
            LocalTime.parse("06:05"),
            parsed.days.first().auxiliaryTimes[AuxiliaryTimeName.DHUHA],
        )
    }

    @Test
    fun `404 becomes data unavailable with provider message`() = runBlocking {
        val client = clientReturning(
            """{"code":404,"message":"Jadwal tidak ditemukan","data":null}""",
            HttpStatusCode.NotFound,
        )

        val result = provider(client).month(province, city, month)

        val failure = assertIs<Outcome.Failure>(result)
        assertEquals("PROVIDER_DATA_UNAVAILABLE", failure.error.code)
        assertTrue(failure.error.message.contains("tidak ditemukan"))
    }

    @Test
    fun `http 200 with internal error is rejected`() = runBlocking {
        val client = clientReturning("""{"code":500,"message":"boom","data":null}""")

        val failure = assertIs<Outcome.Failure>(provider(client).month(province, city, month))

        assertEquals("PROVIDER_PROTOCOL_ERROR", failure.error.code)
    }

    @Test
    fun `provider month fallback is rejected`() = runBlocking {
        val client = clientReturning(monthJson(month = 11))

        val failure = assertIs<Outcome.Failure>(provider(client).month(province, city, month))

        assertEquals("PROVIDER_PROTOCOL_ERROR", failure.error.code)
        assertTrue(failure.error.message.contains("menormalkan"))
    }

    @Test
    fun `incomplete month is rejected`() = runBlocking {
        val client = clientReturning(monthJson(days = 30))

        val failure = assertIs<Outcome.Failure>(provider(client).month(province, city, month))

        assertEquals("INVALID_SYNC_DATA", failure.error.code)
    }

    @Test
    fun `invalid prayer time is rejected`() = runBlocking {
        val client = clientReturning(monthJson(subuh = "25:00"))

        val failure = assertIs<Outcome.Failure>(provider(client).month(province, city, month))

        assertEquals("INVALID_SYNC_DATA", failure.error.code)
    }

    @Test
    fun `cached payload can be parsed again`() {
        val raw = monthJson()
        val parsed = provider(clientReturning("{}")).parseMonth(raw, province, city, month)

        assertEquals(31, assertIs<Outcome.Success<com.alhikmah.smms.sync.model.ProviderMonth>>(parsed).value.days.size)
    }

    @Test
    fun `malformed json is rejected`() = runBlocking {
        val failure = assertIs<Outcome.Failure>(
            provider(clientReturning("bukan json")).month(province, city, month),
        )

        assertEquals("PROVIDER_PROTOCOL_ERROR", failure.error.code)
    }

    @Test
    fun `transient 500 is retried`() = runBlocking {
        var calls = 0
        val engine = MockEngine {
            calls++
            if (calls == 1) {
                respondError(HttpStatusCode.InternalServerError)
            } else {
                respond(
                    content = monthJson(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        }
        val client = HttpClient(engine)

        val result = provider(client, retries = listOf(0L)).month(province, city, month)

        assertTrue(result is Outcome.Success)
        assertEquals(2, calls)
    }

    @Test
    fun `unknown province has no timezone`() {
        assertNull(EquranTimezones.forProvince("Tidak Ada"))
        assertEquals(EquranTimezones.WIB, EquranTimezones.forProvince("DKI Jakarta"))
        assertEquals(EquranTimezones.WITA, EquranTimezones.forProvince("Sulawesi Selatan"))
        assertEquals(EquranTimezones.WIT, EquranTimezones.forProvince("Papua"))
    }

    @Test
    fun `timezone map covers all 34 returned provinces`() {
        assertEquals(34, EquranTimezones.supportedProvinces().size)
        assertTrue(
            EquranTimezones.supportedProvinces().all {
                EquranTimezones.forProvince(it) in setOf(
                    EquranTimezones.WIB,
                    EquranTimezones.WITA,
                    EquranTimezones.WIT,
                )
            },
        )
    }

    private fun monthJson(
        province: String = "Sulawesi Selatan",
        city: String = "Kota Makassar",
        month: Int = 12,
        year: Int = 2026,
        days: Int = 31,
        subuh: String = "04:18",
    ): String {
        val jadwal = (1..days).joinToString(",") { day ->
            val date = "%04d-%02d-%02d".format(year, month, day)
            """{"tanggal":$day,"tanggal_lengkap":"$date","hari":"Senin","imsak":"04:08","subuh":"$subuh","terbit":"05:36","dhuha":"06:05","dzuhur":"11:55","ashar":"15:19","maghrib":"18:06","isya":"19:21"}"""
        }
        return """{"code":200,"message":"ok","data":{"provinsi":"$province","kabkota":"$city","bulan":$month,"tahun":$year,"bulan_nama":"Desember","jadwal":[$jadwal]}}"""
    }

    @Suppress("unused")
    private fun DomainError.describe(): String = "$code: $message"
}
