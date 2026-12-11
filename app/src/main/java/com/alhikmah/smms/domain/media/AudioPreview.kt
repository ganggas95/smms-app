package com.alhikmah.smms.domain.media

import com.alhikmah.smms.domain.model.MediaAsset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** In-memory state of the manual "play on TV" audio preview. */
data class AudioPreviewState(
    val assetId: String? = null,
    val title: String? = null,
    val startedAt: Long? = null,
    val error: String? = null,
) {
    val isActive: Boolean get() = assetId != null && error == null
}

enum class AudioPreviewStartResult {
    STARTED,
    SCHEDULED_AUDIO_ACTIVE,
    UNAVAILABLE,
}

/**
 * Plays a one-off audio preview on the TV. Implementations must never interrupt a scheduled
 * prayer audio cue; callers receive [AudioPreviewStartResult.SCHEDULED_AUDIO_ACTIVE] instead.
 */
interface AudioPreviewPlayer {
    val state: StateFlow<AudioPreviewState>
    fun play(asset: MediaAsset): AudioPreviewStartResult
    fun stop()
}

object NoopAudioPreviewPlayer : AudioPreviewPlayer {
    private val idle = MutableStateFlow(AudioPreviewState())
    override val state: StateFlow<AudioPreviewState> = idle.asStateFlow()

    override fun play(asset: MediaAsset): AudioPreviewStartResult =
        AudioPreviewStartResult.UNAVAILABLE

    override fun stop() = Unit
}
