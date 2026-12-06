package com.alhikmah.smms.sync.provider.equran

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.sync.model.ProviderDay
import com.alhikmah.smms.sync.model.ProviderMonth
import com.alhikmah.smms.sync.provider.PrayerScheduleProvider
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Client for https://equran.id/api/v2/shalat. It never trusts the response blindly: HTTP status,
 * internal `code`, echoed region/month, day count, dates, and all five prayer times are validated.
 */
class EquranScheduleProvider(
    private val client: HttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val retryDelaysMillis: List<Long> = listOf(1_000L, 3_000L),
) : PrayerScheduleProvider {
    override val id: String = PROVIDER_ID
    override val displayName: String = "EQuran.id"
    override val attribution: String = "Sumber data: EQuran.id — Bimas Islam Kemenag"

    override suspend fun provinces(): Outcome<List<String>> {
        val payload = execute("provinsi") {
            client.get("$BASE_URL/provinsi") {
                header(HttpHeaders.Accept, ContentType.Application.Json.toString())
                header(HttpHeaders.UserAgent, USER_AGENT)
            }
        }
        return when (payload) {
            is Outcome.Failure -> payload
            is Outcome.Success -> parseProvinces(payload.value)
        }
    }

    override suspend fun cities(province: String): Outcome<List<String>> {
        if (province.isBlank()) {
            return Outcome.Failure(DomainError.ProviderProtocol("Provinsi tidak boleh kosong"))
        }
        val body = json.encodeToString(EquranCityRequest(province))
        val payload = execute("kabkota") {
            client.post("$BASE_URL/kabkota") {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Accept, ContentType.Application.Json.toString())
                header(HttpHeaders.UserAgent, USER_AGENT)
                setBody(body)
            }
        }
        return when (payload) {
            is Outcome.Failure -> payload
            is Outcome.Success -> parseCities(payload.value)
        }
    }

    override suspend fun month(
        province: String,
        kabkota: String,
        yearMonth: YearMonth,
    ): Outcome<ProviderMonth> {
        if (province.isBlank() || kabkota.isBlank()) {
            return Outcome.Failure(DomainError.ProviderProtocol("Provinsi dan kota wajib diisi"))
        }
        if (yearMonth.monthValue !in 1..12) {
            return Outcome.Failure(DomainError.ProviderProtocol("Bulan harus 1–12"))
        }
        val body = json.encodeToString(
            EquranMonthRequest(
                provinsi = province,
                kabkota = kabkota,
                bulan = yearMonth.monthValue,
                tahun = yearMonth.year,
            ),
        )
        val payload = execute("bulan") {
            client.post(BASE_URL) {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Accept, ContentType.Application.Json.toString())
                header(HttpHeaders.UserAgent, USER_AGENT)
                setBody(body)
            }
        }
        return when (payload) {
            is Outcome.Failure -> payload
            is Outcome.Success -> parseMonth(payload.value.text, province, kabkota, yearMonth)
        }
    }

    override fun parseMonth(
        payload: String,
        province: String,
        kabkota: String,
        yearMonth: YearMonth,
    ): Outcome<ProviderMonth> {
        val response = try {
            json.decodeFromString<EquranMonthResponse>(payload)
        } catch (_: SerializationException) {
            return Outcome.Failure(DomainError.ProviderProtocol("Format respons EQuran.id tidak dikenal"))
        } catch (_: IllegalArgumentException) {
            return Outcome.Failure(DomainError.ProviderProtocol("Format respons EQuran.id tidak valid"))
        }

        if (response.code != 200) {
            return Outcome.Failure(errorFromCode(response.code, response.message))
        }
        val data = response.data
            ?: return Outcome.Failure(DomainError.ProviderDataUnavailable("Jadwal tidak tersedia"))
        return validateMonth(data, province, kabkota, yearMonth, payload)
    }

    private fun parseProvinces(payload: HttpPayload): Outcome<List<String>> {
        if (payload.status != HttpStatusCode.OK) return Outcome.Failure(errorFromStatus(payload))
        val response = try {
            json.decodeFromString<EquranProvincesResponse>(payload.text)
        } catch (_: Exception) {
            return Outcome.Failure(DomainError.ProviderProtocol("Daftar provinsi tidak valid"))
        }
        if (response.code != 200) {
            return Outcome.Failure(errorFromCode(response.code, response.message))
        }
        val provinces = response.data?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct()
        if (provinces.isNullOrEmpty()) {
            return Outcome.Failure(DomainError.ProviderProtocol("Daftar provinsi kosong"))
        }
        return Outcome.Success(provinces)
    }

    private fun parseCities(payload: HttpPayload): Outcome<List<String>> {
        if (payload.status != HttpStatusCode.OK) return Outcome.Failure(errorFromStatus(payload))
        val response = try {
            json.decodeFromString<EquranCitiesResponse>(payload.text)
        } catch (_: Exception) {
            return Outcome.Failure(DomainError.ProviderProtocol("Daftar kabupaten/kota tidak valid"))
        }
        if (response.code != 200) {
            return Outcome.Failure(errorFromCode(response.code, response.message))
        }
        val cities = response.data?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct()
        if (cities.isNullOrEmpty()) {
            return Outcome.Failure(DomainError.ProviderProtocol("Daftar kabupaten/kota kosong"))
        }
        return Outcome.Success(cities)
    }

    private fun validateMonth(
        data: EquranMonthDto,
        province: String,
        kabkota: String,
        yearMonth: YearMonth,
        rawJson: String,
    ): Outcome<ProviderMonth> {
        if (!data.provinsi.trim().equals(province.trim(), ignoreCase = true) ||
            !data.kabkota.trim().equals(kabkota.trim(), ignoreCase = true)
        ) {
            return Outcome.Failure(
                DomainError.ProviderProtocol("Provider mengembalikan wilayah yang berbeda"),
            )
        }
        if (data.bulan != yearMonth.monthValue || data.tahun != yearMonth.year) {
            return Outcome.Failure(
                DomainError.ProviderProtocol(
                    "Provider menormalkan bulan/tahun: diminta ${yearMonth.monthValue}/${yearMonth.year}, " +
                        "diterima ${data.bulan}/${data.tahun}",
                ),
            )
        }
        if (data.jadwal.size != yearMonth.lengthOfMonth()) {
            return Outcome.Failure(
                DomainError.InvalidSyncData(
                    "Jumlah hari tidak lengkap: ${data.jadwal.size}/${yearMonth.lengthOfMonth()}",
                ),
            )
        }

        val days = mutableListOf<ProviderDay>()
        val seenDates = mutableSetOf<LocalDate>()
        for (day in data.jadwal) {
            val date = try {
                LocalDate.parse(day.tanggalLengkap)
            } catch (_: Exception) {
                return Outcome.Failure(DomainError.InvalidSyncData("Tanggal ${day.tanggalLengkap} tidak valid"))
            }
            if (YearMonth.from(date) != yearMonth || date.dayOfMonth != day.tanggal) {
                return Outcome.Failure(DomainError.InvalidSyncData("Tanggal $date tidak sesuai bulan"))
            }
            if (!seenDates.add(date)) {
                return Outcome.Failure(DomainError.InvalidSyncData("Tanggal $date duplikat"))
            }

            val times = mutableMapOf<PrayerName, LocalTime>()
            val rawTimes = mapOf(
                PrayerName.SUBUH to day.subuh,
                PrayerName.ZUHUR to day.dzuhur,
                PrayerName.ASAR to day.ashar,
                PrayerName.MAGRIB to day.maghrib,
                PrayerName.ISYA to day.isya,
            )
            for ((prayer, raw) in rawTimes) {
                val time = parseTime(raw)
                    ?: return Outcome.Failure(
                        DomainError.InvalidSyncData(
                            "Waktu ${prayer.label} tanggal $date tidak valid: ${raw ?: "kosong"}",
                        ),
                    )
                times[prayer] = time
            }
            val auxiliaryTimes = mutableMapOf<AuxiliaryTimeName, LocalTime>()
            val rawAuxiliary = mapOf(
                AuxiliaryTimeName.IMSAK to day.imsak,
                AuxiliaryTimeName.TERBIT to day.terbit,
                AuxiliaryTimeName.DHUHA to day.dhuha,
            )
            for ((name, raw) in rawAuxiliary) {
                if (raw.isNullOrBlank()) continue
                val time = parseTime(raw)
                    ?: return Outcome.Failure(
                        DomainError.InvalidSyncData(
                            "Waktu ${name.label} tanggal $date tidak valid: $raw",
                        ),
                    )
                auxiliaryTimes[name] = time
            }
            days += ProviderDay(date = date, times = times, auxiliaryTimes = auxiliaryTimes)
        }

        return Outcome.Success(
            ProviderMonth(
                province = province.trim(),
                kabkota = kabkota.trim(),
                yearMonth = yearMonth,
                days = days.sortedBy { it.date },
                rawJson = rawJson,
            ),
        )
    }

    private fun parseTime(value: String?): LocalTime? {
        val trimmed = value?.trim().orEmpty()
        if (!TIME_REGEX.matches(trimmed)) return null
        return try {
            LocalTime.parse(trimmed)
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun execute(
        label: String,
        block: suspend () -> HttpResponse,
    ): Outcome<HttpPayload> {
        var lastFailure: Throwable? = null
        for (attempt in 0..retryDelaysMillis.size) {
            try {
                val response = block()
                val text = response.bodyAsText()
                if (text.length > MAX_PAYLOAD_CHARS) {
                    return Outcome.Failure(
                        DomainError.ProviderProtocol("Respons EQuran.id terlalu besar"),
                    )
                }
                if (response.status == HttpStatusCode.TooManyRequests ||
                    response.status.value >= 500
                ) {
                    if (attempt < retryDelaysMillis.size) {
                        delay(retryDelaysMillis[attempt])
                        continue
                    }
                    return Outcome.Failure(
                        DomainError.ProviderUnavailable(
                            "EQuran.id sedang tidak tersedia (${response.status.value})",
                        ),
                    )
                }
                return Outcome.Success(HttpPayload(response.status, text))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                lastFailure = error
                if (attempt < retryDelaysMillis.size) {
                    delay(retryDelaysMillis[attempt])
                }
            }
        }
        return Outcome.Failure(
            DomainError.ProviderUnavailable(
                "Tidak dapat menghubungi EQuran.id ($label)",
                lastFailure,
            ),
        )
    }

    private fun errorFromStatus(payload: HttpPayload): DomainError {
        val message = runCatching {
            json.decodeFromString<EquranErrorResponse>(payload.text).message
        }.getOrNull()
        return when (payload.status.value) {
            400 -> DomainError.ProviderProtocol(message ?: "Permintaan ditolak provider")
            404 -> DomainError.ProviderDataUnavailable(
                message ?: "Jadwal tidak tersedia untuk wilayah/bulan tersebut",
            )
            429 -> DomainError.ProviderUnavailable("Batas permintaan provider tercapai")
            in 500..599 -> DomainError.ProviderUnavailable("Provider sedang gangguan")
            else -> DomainError.ProviderProtocol(
                message ?: "Respons provider tidak dikenal (${payload.status.value})",
            )
        }
    }

    private fun errorFromCode(code: Int, message: String?): DomainError = when (code) {
        400 -> DomainError.ProviderProtocol(message ?: "Permintaan ditolak provider")
        404 -> DomainError.ProviderDataUnavailable(
            message ?: "Jadwal tidak tersedia untuk wilayah/bulan tersebut",
        )
        else -> DomainError.ProviderProtocol(message ?: "Kode respons provider tidak dikenal")
    }

    private data class HttpPayload(
        val status: HttpStatusCode,
        val text: String,
    )

    private companion object {
        const val PROVIDER_ID = "equran"
        const val BASE_URL = "https://equran.id/api/v2/shalat"
        const val USER_AGENT = "SMMS/1.0 (Android TV mosque dashboard)"
        const val MAX_PAYLOAD_CHARS = 128 * 1024
        val TIME_REGEX = Regex("^[0-9]{2}:[0-9]{2}$")
    }
}
