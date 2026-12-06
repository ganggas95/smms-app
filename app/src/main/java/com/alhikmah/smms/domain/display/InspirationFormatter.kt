package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.InspirationCategory
import com.alhikmah.smms.domain.model.InspirationItem

object InspirationFormatter {
    fun ticker(
        items: List<InspirationItem>,
        isFriday: Boolean = false,
        maxCharacters: Int = 8000,
    ): String? {
        val text = items
            .filter { it.isActive && (!it.fridayOnly || isFriday) }
            .sortedBy { it.sortOrder }
            .take(20)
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
