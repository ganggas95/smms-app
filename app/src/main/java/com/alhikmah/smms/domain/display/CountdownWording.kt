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
const val DEFAULT_PRE_IQAMAH_TITLE = "Menjelang Iqamah"
const val DEFAULT_PRE_AZAN_BODY =
    "\"Salat berjamaah itu lebih utama daripada salat sendiri sebanyak 27 derajat.\""
const val DEFAULT_PRE_IQAMAH_BODY =
    "Para jamaah mohon untuk bersiap, dan alat komunikasi mohon dalam mode senyap, terima kasih"
const val DEFAULT_PRE_AZAN_SOURCE = "HR. Bukhari"

val DEFAULT_PRE_AZAN = CountdownCopy(
    title = DEFAULT_PRE_AZAN_TITLE,
    body = DEFAULT_PRE_AZAN_BODY,
    source = DEFAULT_PRE_AZAN_SOURCE,
    silentIcons = false,
)

val DEFAULT_PRE_IQAMAH = CountdownCopy(
    title = DEFAULT_PRE_IQAMAH_TITLE,
    body = DEFAULT_PRE_IQAMAH_BODY,
    source = "",
    silentIcons = true,
)

@Serializable
data class CountdownWordingConfig(
    val preAzan: CountdownCopy = DEFAULT_PRE_AZAN,
    val preIqamah: CountdownCopy = DEFAULT_PRE_IQAMAH,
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

fun CountdownWordingConfig.normalized(): CountdownWordingConfig = copy(
    preAzan = preAzan.normalized(),
    preIqamah = preIqamah.normalized(),
)
