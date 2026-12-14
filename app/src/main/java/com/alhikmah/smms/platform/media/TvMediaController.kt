package com.alhikmah.smms.platform.media

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.alhikmah.smms.domain.display.AudioCue
import com.alhikmah.smms.domain.display.AudioTrack
import com.alhikmah.smms.domain.media.AudioPreviewPlayer
import com.alhikmah.smms.domain.media.AudioPreviewStartResult
import com.alhikmah.smms.domain.media.AudioPreviewState
import com.alhikmah.smms.domain.media.MediaDisplay
import com.alhikmah.smms.domain.model.MediaAsset
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns the two ExoPlayer instances used by the TV: one for audio, one for video.
 * YouTube is handled by WebView, not this controller.
 *
 * The audio player is shared by scheduled cues and manual dashboard previews. Scheduled cues
 * always win: previews are rejected while a scheduled cue is active and are stopped when one
 * starts.
 */
class TvMediaController(context: Context) : AudioPreviewPlayer {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val audioAttributes = AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .build()

    private var audioPlayerInstance: ExoPlayer? = null
    private var videoPlayerInstance: ExoPlayer? = null

    private var audioKey: String? = null
    private var videoSource: String? = null
    private var scheduledErrorCount = 0

    @Volatile
    private var activeAudioSource: AudioSource? = null

    private val _previewState = MutableStateFlow(AudioPreviewState())
    override val state: StateFlow<AudioPreviewState> = _previewState.asStateFlow()

    private enum class AudioSource { SCHEDULED, PREVIEW }

    private fun getOrCreateAudioPlayer(): ExoPlayer =
        audioPlayerInstance ?: ExoPlayer.Builder(appContext).build().apply {
            setAudioAttributes(audioAttributes, true)
            repeatMode = Player.REPEAT_MODE_OFF
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        scheduledErrorCount = 0
                    }
                    if (playbackState != Player.STATE_ENDED) return
                    when (activeAudioSource) {
                        AudioSource.PREVIEW -> {
                            activeAudioSource = null
                            audioKey = null
                            _previewState.value = AudioPreviewState()
                        }

                        AudioSource.SCHEDULED -> {
                            activeAudioSource = null
                            audioKey = null
                        }

                        null -> Unit
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    when (activeAudioSource) {
                        AudioSource.PREVIEW -> {
                            activeAudioSource = null
                            audioKey = null
                            _previewState.value = AudioPreviewState(
                                error = error.message ?: "Gagal memutar audio",
                            )
                        }

                        AudioSource.SCHEDULED -> {
                            scheduledErrorCount += 1
                            val current = audioPlayerInstance
                            if (current == null || scheduledErrorCount >= current.mediaItemCount) {
                                activeAudioSource = null
                                audioKey = null
                            } else {
                                val nextIndex =
                                    if (current.currentMediaItemIndex < current.mediaItemCount - 1) {
                                        current.currentMediaItemIndex + 1
                                    } else {
                                        0
                                    }
                                current.seekTo(nextIndex, 0L)
                                current.prepare()
                                current.play()
                            }
                        }

                        null -> Unit
                    }
                }
            })
        }.also { audioPlayerInstance = it }

    fun getOrCreateVideoPlayer(): ExoPlayer =
        videoPlayerInstance ?: ExoPlayer.Builder(appContext).build().apply {
            setAudioAttributes(audioAttributes, true)
        }.also { videoPlayerInstance = it }

    fun playAudio(cue: AudioCue) {
        val player = getOrCreateAudioPlayer()
        if (activeAudioSource == AudioSource.SCHEDULED &&
            audioKey == cue.key &&
            player.isPlaying
        ) {
            return
        }
        // A scheduled cue preempts any manual dashboard preview.
        if (activeAudioSource == AudioSource.PREVIEW) {
            _previewState.value = AudioPreviewState()
        }
        // Hard cut: a priority cue must replace the current cue immediately, not overlap it.
        player.stop()
        player.clearMediaItems()
        activeAudioSource = AudioSource.SCHEDULED
        audioKey = cue.key
        scheduledErrorCount = 0
        player.repeatMode = if (cue.loop) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        val tracks = cue.tracks.ifEmpty {
            listOf(AudioTrack(cue.key, cue.title, cue.source))
        }
        player.setMediaItems(tracks.map { MediaItem.fromUri(toUri(it.source)) })
        player.prepare()
        player.play()
    }

    fun stopAudio() {
        if (activeAudioSource != AudioSource.SCHEDULED) return
        val player = audioPlayerInstance
        activeAudioSource = null
        audioKey = null
        player?.stop()
        player?.clearMediaItems()
    }

    override fun play(asset: MediaAsset): AudioPreviewStartResult {
        if (activeAudioSource == AudioSource.SCHEDULED) {
            return AudioPreviewStartResult.SCHEDULED_AUDIO_ACTIVE
        }
        val source = asset.filePath?.takeIf { it.isNotBlank() }
            ?: asset.url?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?: return AudioPreviewStartResult.UNAVAILABLE
        _previewState.value = AudioPreviewState(
            assetId = asset.id,
            title = asset.title,
            startedAt = System.currentTimeMillis(),
        )
        mainHandler.post { startPreview(asset, source) }
        return AudioPreviewStartResult.STARTED
    }

    private fun startPreview(asset: MediaAsset, source: String) {
        if (activeAudioSource == AudioSource.SCHEDULED) {
            _previewState.value = AudioPreviewState()
            return
        }
        val player = getOrCreateAudioPlayer()
        runCatching {
            player.stop()
            player.clearMediaItems()
            activeAudioSource = AudioSource.PREVIEW
            audioKey = "preview:${asset.id}"
            player.repeatMode = Player.REPEAT_MODE_OFF
            player.setMediaItem(MediaItem.fromUri(toUri(source)))
            player.prepare()
            player.play()
        }.onFailure { error ->
            activeAudioSource = null
            audioKey = null
            _previewState.value = AudioPreviewState(
                error = error.message ?: "Gagal memutar audio",
            )
        }
    }

    override fun stop() {
        if (activeAudioSource != AudioSource.PREVIEW) {
            _previewState.value = AudioPreviewState()
            return
        }
        mainHandler.post {
            if (activeAudioSource != AudioSource.PREVIEW) return@post
            activeAudioSource = null
            audioKey = null
            audioPlayerInstance?.stop()
            audioPlayerInstance?.clearMediaItems()
            _previewState.value = AudioPreviewState()
        }
    }

    fun isScheduledAudioActive(): Boolean = activeAudioSource == AudioSource.SCHEDULED

    fun playVideo(media: MediaDisplay) {
        val player = getOrCreateVideoPlayer()
        if (videoSource == media.source && player.isPlaying) return
        videoSource = media.source
        player.setMediaItem(MediaItem.fromUri(toUri(media.source)))
        player.prepare()
        player.play()
    }

    fun stopVideo() {
        val player = videoPlayerInstance
        if (videoSource == null && player == null) return
        videoSource = null
        player?.stop()
        player?.clearMediaItems()
    }

    fun pauseForBackground() {
        audioPlayerInstance?.pause()
        videoPlayerInstance?.pause()
    }

    fun close() {
        activeAudioSource = null
        audioKey = null
        _previewState.value = AudioPreviewState()
        audioPlayerInstance?.release()
        audioPlayerInstance = null
        videoPlayerInstance?.release()
        videoPlayerInstance = null
    }

    private fun toUri(source: String): Uri =
        if (source.startsWith("http://") || source.startsWith("https://")) {
            Uri.parse(source)
        } else {
            Uri.fromFile(File(source))
        }
}
