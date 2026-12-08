package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.InspirationCategory
import com.alhikmah.smms.domain.model.InspirationItem
import kotlin.random.Random

object InspirationFormatter {
    private const val DAILY_LIMIT = 3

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
    ): String? {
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
        if (candidates.isEmpty()) return null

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

        val text = selected
            .take(DAILY_LIMIT)
            .mapNotNull { item ->
                val content = item.text.trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val arabic = item.arabicText?.trim()?.takeIf { it.isNotEmpty() }
                val body = if (arabic != null) "$arabic — $content" else content
                val prefix = when (item.category) {
                    InspirationCategory.QURAN -> "Qur'an"
                    InspirationCategory.HADITH -> "Hadis"
                    InspirationCategory.QUOTE -> "Mutiara"
                }
                val source = item.source?.trim()?.takeIf { it.isNotEmpty() }
                if (source != null) "$prefix · $source — $body" else "$prefix — $body"
            }
            .joinToString("   •   ")
            .take(maxCharacters)
        return text.takeIf { it.isNotBlank() }
    }
}
