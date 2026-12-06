package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.MediaAsset
import com.alhikmah.smms.domain.model.MediaPresentation
import com.alhikmah.smms.domain.model.MediaSlide
import com.alhikmah.smms.domain.model.MediaSourceType
import java.io.File
import java.time.Instant

data class ActiveMedia(
    val slide: MediaSlide,
    val source: String,
    val youtube: Boolean,
    val file: Boolean,
)

object MediaSlideSelector {
    fun active(
        slides: List<MediaSlide>,
        assets: Map<String, MediaAsset>,
        now: Instant,
        existingFilePaths: Set<String>? = null,
    ): ActiveMedia? {
        val millis = now.toEpochMilli()
        val selected = slides
            .filter { it.enabled }
            .filter { it.activeFrom == null || it.activeFrom <= millis }
            .filter { it.activeUntil == null || it.activeUntil > millis }
            .mapNotNull { slide ->
                when (slide.sourceType) {
                    MediaSourceType.URL -> slide.url
                        ?.takeIf { it.startsWith("https://") }
                        ?.let { ActiveMedia(slide, it, youtube = false, file = false) }
                    MediaSourceType.YOUTUBE -> slide.url
                        ?.takeIf { it.startsWith("https://") }
                        ?.let { ActiveMedia(slide, it, youtube = true, file = false) }
                    MediaSourceType.FILE -> {
                        val asset = slide.assetId?.let { assets[it] } ?: return@mapNotNull null
                        val path = asset.filePath ?: return@mapNotNull null
                        val exists = existingFilePaths?.contains(path) ?: File(path).isFile
                        if (!exists) null
                        else ActiveMedia(slide, path, youtube = false, file = true)
                    }
                }
            }
            .sortedWith(
                compareByDescending<ActiveMedia> { it.slide.priority }
                    .thenByDescending { it.slide.activeFrom ?: Long.MIN_VALUE }
                    .thenByDescending { it.slide.createdAt },
            )
        return selected.firstOrNull()
    }

    fun isTakeover(media: ActiveMedia?): Boolean =
        media?.slide?.presentation == MediaPresentation.TAKEOVER
}
