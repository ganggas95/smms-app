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
    private val audioAttributes = AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .build()

    private val audioPlayer: ExoPlayer = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(audioAttributes, true)
        repeatMode = Player.REPEAT_MODE_OFF
    }

    val videoPlayer: ExoPlayer = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(audioAttributes, true)
    }

    private var audioKey: String? = null
    private var videoSource: String? = null

    fun playAudio(cue: AudioCue) {
        if (audioKey == cue.key && audioPlayer.isPlaying) return
        // Hard cut: a priority cue must replace the current cue immediately, not overlap it.
        audioPlayer.stop()
        audioPlayer.clearMediaItems()
        audioKey = cue.key
        audioPlayer.repeatMode = if (cue.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        audioPlayer.setMediaItem(MediaItem.fromUri(toUri(cue.source)))
        audioPlayer.prepare()
        audioPlayer.play()
    }

    fun stopAudio() {
        audioKey = null
        audioPlayer.stop()
        audioPlayer.clearMediaItems()
    }

    fun playVideo(media: MediaDisplay) {
        if (videoSource == media.source && videoPlayer.isPlaying) return
        videoSource = media.source
        videoPlayer.setMediaItem(MediaItem.fromUri(toUri(media.source)))
        videoPlayer.prepare()
        videoPlayer.play()
    }

    fun stopVideo() {
        videoSource = null
        videoPlayer.stop()
        videoPlayer.clearMediaItems()
    }

    fun pauseForBackground() {
        audioPlayer.pause()
        videoPlayer.pause()
    }

    fun close() {
        audioPlayer.release()
        videoPlayer.release()
    }

    private fun toUri(source: String): Uri =
        if (source.startsWith("http://") || source.startsWith("https://")) {
            Uri.parse(source)
        } else {
            Uri.fromFile(File(source))
        }
}
