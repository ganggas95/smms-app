package com.alhikmah.smms.platform.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.alhikmah.smms.domain.display.AudioCue
import com.alhikmah.smms.domain.media.MediaDisplay
import java.io.File

/**
 * Owns the two ExoPlayer instances used by the TV: one for pre-prayer audio, one for video.
 * YouTube is handled by WebView, not this controller.
 */
class TvMediaController(context: Context) {
    private val appContext = context.applicationContext

    private val audioAttributes = AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .build()

    private var audioPlayerInstance: ExoPlayer? = null
    private var videoPlayerInstance: ExoPlayer? = null

    private var audioKey: String? = null
    private var videoSource: String? = null

    private fun getOrCreateAudioPlayer(): ExoPlayer =
        audioPlayerInstance ?: ExoPlayer.Builder(appContext).build().apply {
            setAudioAttributes(audioAttributes, true)
            repeatMode = Player.REPEAT_MODE_OFF
        }.also { audioPlayerInstance = it }

    fun getOrCreateVideoPlayer(): ExoPlayer =
        videoPlayerInstance ?: ExoPlayer.Builder(appContext).build().apply {
            setAudioAttributes(audioAttributes, true)
        }.also { videoPlayerInstance = it }

    fun playAudio(cue: AudioCue) {
        val player = getOrCreateAudioPlayer()
        if (audioKey == cue.key && player.isPlaying) return
        // Hard cut: a priority cue must replace the current cue immediately, not overlap it.
        player.stop()
        player.clearMediaItems()
        audioKey = cue.key
        player.repeatMode = if (cue.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.setMediaItem(MediaItem.fromUri(toUri(cue.source)))
        player.prepare()
        player.play()
    }

    fun stopAudio() {
        val player = audioPlayerInstance
        if (audioKey == null && player == null) return
        audioKey = null
        player?.stop()
        player?.clearMediaItems()
    }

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
