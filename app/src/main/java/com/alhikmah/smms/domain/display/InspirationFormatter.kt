package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.InspirationCategory
import com.alhikmah.smms.domain.model.InspirationItem
import kotlin.random.Random

/**
 * Text for the TV ticker plus the ranges that should be rendered with a bold weight. Ranges are
 * stored instead of Compose spans so the domain stays independent of the UI toolkit.
 */
data class TickerContent(
    val text: String,
    val boldRanges: List<IntRange> = emptyList(),
)

object InspirationFormatter {
    private const val DAILY_LIMIT = 3
    private const val ITEM_SEPARATOR = "   •   "

    /**
     * Builds the daily ticker. Selection is deterministic for [seed] (normally the epoch day), so
     * rebuilding the TV frame does not reshuffle the text during the day.
     */
    fun ticker(
        items: List<InspirationItem>,
        isFriday: Boolean = false,
        isRamadhan: Boolean = false,
        seed: Long = 0L,
        maxCharacters: Int = 8000,
    ): String? = tickerContent(items, isFriday, isRamadhan, seed, maxCharacters)?.text

    /**
     * Builds the ticker together with bold ranges for the Arabic original and its source. The
     * category prefix, translation, and separators remain normal weight.
     */
    fun tickerContent(
        items: List<InspirationItem>,
        isFriday: Boolean = false,
        isRamadhan: Boolean = false,
        seed: Long = 0L,
        maxCharacters: Int = 8000,
    ): TickerContent? {
        val selected = selectItems(items, isFriday, isRamadhan, seed)
        if (selected.isEmpty()) return null

        val builder = StringBuilder()
        val boldRanges = mutableListOf<IntRange>()
        var appended = false
        for (item in selected.take(DAILY_LIMIT)) {
            val content = item.text.trim().takeIf { it.isNotEmpty() } ?: continue
            val arabic = item.arabicText?.trim()?.takeIf { it.isNotEmpty() }
            val prefix = when (item.category) {
                InspirationCategory.QURAN -> "Qur'an"
                InspirationCategory.HADITH -> "Hadis"
                InspirationCategory.QUOTE -> "Mutiara"
            }
            val source = item.source?.trim()?.takeIf { it.isNotEmpty() }

            if (appended) builder.append(ITEM_SEPARATOR)
            appended = true
            builder.append(prefix)
            if (source != null) {
                builder.append(" · ")
                val start = builder.length
                builder.append(source)
                boldRanges += start until builder.length
            }
            builder.append(" — ")
            if (arabic != null) {
                val start = builder.length
                builder.append(arabic)
                boldRanges += start until builder.length
                builder.append(" — ")
            }
            builder.append(content)
        }

        val text = builder.toString().take(maxCharacters)
        if (text.isBlank()) return null
        val clampedRanges = boldRanges.mapNotNull { range ->
            val start = range.first.coerceIn(0, text.length)
            val end = (range.last + 1).coerceIn(start, text.length)
            if (end > start) start until end else null
        }
        return TickerContent(text = text, boldRanges = clampedRanges)
    }

    private fun selectItems(
        items: List<InspirationItem>,
        isFriday: Boolean,
        isRamadhan: Boolean,
        seed: Long,
    ): List<InspirationItem> {
        val candidates = items
            .filter {
                it.isActive &&
                    (!it.fridayOnly || isFriday) &&
                    (!it.ramadhanOnly || isRamadhan) &&
                    it.text.isNotBlank()
            }
            .distinctBy { it.id }
            .sortedWith(
                compareBy<InspirationItem> { it.category.ordinal }
                    .thenBy { it.sortOrder }
                    .thenBy { it.id },
            )
        if (candidates.isEmpty()) return emptyList()

        val random = Random(seed)
        val selected = mutableListOf<InspirationItem>()

        // Prefer one item from each category so Mutiara, Hadis, and Qur'an all appear when
        // available. Remaining slots are filled randomly from the rest of the active pool.
        InspirationCategory.entries.forEach { category ->
            val pool = candidates.filter { it.category == category }
            if (pool.isNotEmpty()) selected += pool[random.nextInt(pool.size)]
        }
        if (selected.size < DAILY_LIMIT) {
            val remaining = candidates
                .filterNot { candidate -> selected.any { it.id == candidate.id } }
                .toMutableList()
            while (selected.size < DAILY_LIMIT && remaining.isNotEmpty()) {
                selected += remaining.removeAt(random.nextInt(remaining.size))
            }
        }
        return selected
    }
}
