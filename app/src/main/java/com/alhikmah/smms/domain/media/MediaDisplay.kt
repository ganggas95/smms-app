package com.alhikmah.smms.domain.media

import com.alhikmah.smms.domain.model.MediaPresentation

data class MediaDisplay(
    val title: String,
    val source: String,
    val youtube: Boolean,
    val file: Boolean,
    val presentation: MediaPresentation,
    val durationSeconds: Int,
)
