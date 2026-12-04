package com.alhikmah.smms.sync.provider.equran

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class EquranMonthRequest(
    val provinsi: String,
    val kabkota: String,
    val bulan: Int,
    val tahun: Int,
)

@Serializable
data class EquranCityRequest(
    val provinsi: String,
)

@Serializable
data class EquranProvincesResponse(
    val code: Int,
    val message: String? = null,
    val data: List<String>? = null,
)

@Serializable
data class EquranCitiesResponse(
    val code: Int,
    val message: String? = null,
    val data: List<String>? = null,
)

@Serializable
data class EquranMonthResponse(
    val code: Int,
    val message: String? = null,
    val data: EquranMonthDto? = null,
)

@Serializable
data class EquranErrorResponse(
    val code: Int,
    val message: String? = null,
    val data: JsonElement? = null,
)

@Serializable
data class EquranMonthDto(
    val provinsi: String,
    val kabkota: String,
    val bulan: Int,
    val tahun: Int,
    @SerialName("bulan_nama") val bulanNama: String? = null,
    val jadwal: List<EquranDayDto> = emptyList(),
)

@Serializable
data class EquranDayDto(
    val tanggal: Int,
    @SerialName("tanggal_lengkap") val tanggalLengkap: String,
    val hari: String? = null,
    val imsak: String? = null,
    val subuh: String? = null,
    val terbit: String? = null,
    val dhuha: String? = null,
    val dzuhur: String? = null,
    val ashar: String? = null,
    val maghrib: String? = null,
    val isya: String? = null,
)
