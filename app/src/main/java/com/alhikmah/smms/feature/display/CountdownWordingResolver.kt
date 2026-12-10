package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.display.CountdownCopy

internal data class CountdownWordingContext(
    val prayerLabel: String,
    val targetTime: String,
    val mosqueName: String,
    val hijriDate: String?,
)

internal data class ResolvedCountdownWording(
    val title: String,
    val body: String,
    val source: String,
    val silentIcons: Boolean,
)

/**
 * Pure placeholder resolver for the priority countdown copy. Unknown tokens are kept verbatim so
 * takmir can still write literal braces in their wording.
 */
internal object CountdownWordingResolver {
    private val TOKEN = Regex("\\{(shalat|jam|masjid|hijriah)\\}", RegexOption.IGNORE_CASE)

    fun resolve(
        copy: CountdownCopy,
        context: CountdownWordingContext,
        fallbackTitle: String,
    ): ResolvedCountdownWording {
        val title = copy.title.resolve(context).takeIf { it.isNotBlank() }
            ?: fallbackTitle.resolve(context)
        val body = copy.body.resolve(context).trim()
        val source = if (body.isEmpty()) "" else copy.source.resolve(context).trim()
        return ResolvedCountdownWording(
            title = title,
            body = body,
            source = source,
            silentIcons = copy.silentIcons && body.isNotEmpty(),
        )
    }

    private fun String.resolve(context: CountdownWordingContext): String =
        TOKEN.replace(this) { match ->
            when (match.groupValues[1].lowercase()) {
                "shalat" -> context.prayerLabel
                "jam" -> context.targetTime
                "masjid" -> context.mosqueName
                "hijriah" -> context.hijriDate.orEmpty()
                else -> match.value
            }
        }
}
