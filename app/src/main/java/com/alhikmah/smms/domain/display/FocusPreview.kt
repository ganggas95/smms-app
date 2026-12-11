package com.alhikmah.smms.domain.display

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Ephemeral TV-only sample of a focus slide. Never persisted. */
data class FocusPreview(
    val state: PriorityState,
    val copy: CountdownCopy,
    val opacityPercent: Int,
    val panelOpacityPercent: Int,
    val remainingSeconds: Int,
    val expiresAt: Long,
)

interface FocusPreviewController {
    val state: StateFlow<FocusPreview?>

    fun show(
        state: PriorityState,
        copy: CountdownCopy,
        opacityPercent: Int,
        panelOpacityPercent: Int,
    ): FocusPreview

    fun clear()
}

object NoopFocusPreviewController : FocusPreviewController {
    private val idle = MutableStateFlow<FocusPreview?>(null)
    override val state: StateFlow<FocusPreview?> = idle.asStateFlow()

    override fun show(
        state: PriorityState,
        copy: CountdownCopy,
        opacityPercent: Int,
        panelOpacityPercent: Int,
    ): FocusPreview = FocusPreview(
        state = state,
        copy = copy,
        opacityPercent = opacityPercent,
        panelOpacityPercent = panelOpacityPercent,
        remainingSeconds = 10,
        expiresAt = 0L,
    )

    override fun clear() = Unit
}
