package com.alhikmah.smms.domain.display

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One customizable copy block for a priority countdown screen. Empty fields are allowed:
 * an empty title falls back to the built-in title, while an empty body/source hides that line.
 */
@Serializable
data class CountdownCopy(
    val title: String = "",
    val body: String = "",
    val source: String = "",
    val silentIcons: Boolean = false,
)

const val DEFAULT_PRE_AZAN_TITLE = "Menjelang {shalat} - {jam}"
const val DEFAULT_AZAN_TITLE = "Azan {shalat}"
const val DEFAULT_PRE_IQAMAH_TITLE = "Menjelang Iqamah"
const val DEFAULT_IQAMAH_TITLE = "Waktu Iqamah {shalat}"
const val DEFAULT_RECOVERY_TITLE = "Shalat {shalat} Berjamaah"
const val DEFAULT_FRIDAY_KHUTBAH_TITLE = "Khutbah Jumat"
const val DEFAULT_FRIDAY_SHALAT_TITLE = "Shalat Jumat"
const val DEFAULT_PRE_AZAN_BODY =
    "\"Salat berjamaah itu lebih utama daripada salat sendiri sebanyak 27 derajat.\""
const val DEFAULT_AZAN_BODY = "Seruan azan dikumandangkan"
const val DEFAULT_PRE_IQAMAH_BODY =
    "Para jamaah mohon untuk bersiap, dan alat komunikasi mohon dalam mode senyap, terima kasih"
const val DEFAULT_IQAMAH_BODY = "Iqamah dikumandangkan"
const val DEFAULT_RECOVERY_BODY = "Mohon tenang, shalat {shalat} sedang berlangsung"
const val DEFAULT_FRIDAY_KHUTBAH_BODY = "Mohon tenang, khutbah sedang berlangsung"
const val DEFAULT_FRIDAY_SHALAT_BODY = "Marilah menunaikan shalat Jumat"
const val DEFAULT_PRE_AZAN_SOURCE = "HR. Bukhari"

val DEFAULT_PRE_AZAN = CountdownCopy(
    title = DEFAULT_PRE_AZAN_TITLE,
    body = DEFAULT_PRE_AZAN_BODY,
    source = DEFAULT_PRE_AZAN_SOURCE,
    silentIcons = false,
)

val DEFAULT_AZAN = CountdownCopy(
    title = DEFAULT_AZAN_TITLE,
    body = DEFAULT_AZAN_BODY,
    source = "",
    silentIcons = false,
)

val DEFAULT_PRE_IQAMAH = CountdownCopy(
    title = DEFAULT_PRE_IQAMAH_TITLE,
    body = DEFAULT_PRE_IQAMAH_BODY,
    source = "",
    silentIcons = true,
)

val DEFAULT_IQAMAH = CountdownCopy(
    title = DEFAULT_IQAMAH_TITLE,
    body = DEFAULT_IQAMAH_BODY,
    source = "",
    silentIcons = true,
)

val DEFAULT_RECOVERY = CountdownCopy(
    title = DEFAULT_RECOVERY_TITLE,
    body = DEFAULT_RECOVERY_BODY,
    source = "",
    silentIcons = true,
)

val DEFAULT_FRIDAY_KHUTBAH = CountdownCopy(
    title = DEFAULT_FRIDAY_KHUTBAH_TITLE,
    body = DEFAULT_FRIDAY_KHUTBAH_BODY,
    source = "",
    silentIcons = true,
)

val DEFAULT_FRIDAY_SHALAT = CountdownCopy(
    title = DEFAULT_FRIDAY_SHALAT_TITLE,
    body = DEFAULT_FRIDAY_SHALAT_BODY,
    source = "",
    silentIcons = true,
)

@Serializable
data class CountdownWordingConfig(
    val preAzan: CountdownCopy = DEFAULT_PRE_AZAN,
    val azan: CountdownCopy = DEFAULT_AZAN,
    val preIqamah: CountdownCopy = DEFAULT_PRE_IQAMAH,
    val iqamah: CountdownCopy = DEFAULT_IQAMAH,
    val recovery: CountdownCopy = DEFAULT_RECOVERY,
    val fridayKhutbah: CountdownCopy = DEFAULT_FRIDAY_KHUTBAH,
    val fridayShalat: CountdownCopy = DEFAULT_FRIDAY_SHALAT,
) {
    companion object {
        val DEFAULT = CountdownWordingConfig()

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            isLenient = true
        }

        fun decode(raw: String?): CountdownWordingConfig {
            val value = raw?.trim().orEmpty()
            if (value.isEmpty()) return DEFAULT
            return runCatching {
                json.decodeFromString(CountdownWordingConfig.serializer(), value)
            }.getOrDefault(DEFAULT)
        }
    }

    fun encode(): String = json.encodeToString(CountdownWordingConfig.serializer(), this)
}

object CountdownWordingLimits {
    const val MAX_TITLE = 80
    const val MAX_BODY = 400
    const val MAX_SOURCE = 120
}

/** Normalizes line endings and trims accidental outer whitespace before saving. */
fun CountdownCopy.normalized(): CountdownCopy = copy(
    title = normalizeText(title),
    body = normalizeText(body),
    source = normalizeText(source),
)

private fun normalizeText(value: String): String =
    value.replace("\r\n", "\n").replace('\r', '\n').trim()

/** Builds a copy of this config with only the selected focus state replaced. */
fun CountdownWordingConfig.withCopy(
    state: PriorityState,
    copy: CountdownCopy,
): CountdownWordingConfig = when (state) {
    PriorityState.PRE_AZAN -> copy(preAzan = copy)
    PriorityState.AZAN_TIME -> copy(azan = copy)
    PriorityState.PRE_IQAMAH -> copy(preIqamah = copy)
    PriorityState.IQAMAH_TIME -> copy(iqamah = copy)
    PriorityState.RECOVERY -> copy(recovery = copy)
    PriorityState.FRIDAY_KHUTBAH -> copy(fridayKhutbah = copy)
    PriorityState.FRIDAY_SHALAT -> copy(fridayShalat = copy)
    PriorityState.NORMAL_ROTATION -> this
}

fun CountdownWordingConfig.normalized(): CountdownWordingConfig = copy(
    preAzan = preAzan.normalized(),
    azan = azan.normalized(),
    preIqamah = preIqamah.normalized(),
    iqamah = iqamah.normalized(),
    recovery = recovery.normalized(),
    fridayKhutbah = fridayKhutbah.normalized(),
    fridayShalat = fridayShalat.normalized(),
)
