package com.alhikmah.smms

import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alhikmah.smms.feature.display.DisplayScreen
import com.alhikmah.smms.feature.display.DisplayViewModel
import com.alhikmah.smms.feature.display.DisplayViewModelFactory
import com.alhikmah.smms.domain.display.FocusPreview
import com.alhikmah.smms.domain.model.FocusBackground
import com.alhikmah.smms.feature.display.SmmsTheme
import com.alhikmah.smms.server.WebServerService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var overlayVisible by mutableStateOf(false)

    private val displayViewModel: DisplayViewModel by viewModels {
        DisplayViewModelFactory((application as SmmsApp).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        WebServerService.start(this)
        reportTvResolution()

        val container = (application as SmmsApp).container
        setContent {
            SmmsTheme {
                val network by container.networkAddressProvider.state
                    .collectAsStateWithLifecycle()
                val setupPin by container.setupPinManager.pin.collectAsStateWithLifecycle()
                val frame by displayViewModel.frame.collectAsStateWithLifecycle()
                val background by displayViewModel.background.collectAsStateWithLifecycle()
                val focusBackground by container.focusBackgroundRepository.observe()
                    .collectAsStateWithLifecycle(initialValue = FocusBackground())
                val focusPreview by container.focusPreviewController.state
                    .collectAsStateWithLifecycle()
                val themeId by displayViewModel.themeId.collectAsStateWithLifecycle()
                val mediaController = container.mediaController
                val audioCue = frame.audioCue
                val media = frame.media
                val showVideo = !frame.lowPower.active &&
                    frame.currentSlide == com.alhikmah.smms.domain.model.SlideType.MEDIA &&
                    media != null && !media.youtube && audioCue == null
                LaunchedEffect(audioCue?.key) {
                    if (audioCue == null) mediaController.stopAudio() else mediaController.playAudio(audioCue)
                }
                LaunchedEffect(showVideo, media?.source) {
                    if (showVideo && media != null) mediaController.playVideo(media) else mediaController.stopVideo()
                }
                DisplayScreen(
                    frame = frame,
                    network = network,
                    clockStateFlow = displayViewModel.clockState,
                    background = background,
                    focusBackground = focusBackground,
                    focusPreview = focusPreview,
                    themeId = themeId,
                    setupPin = setupPin,
                    overlayVisible = overlayVisible,
                    videoPlayer = if (showVideo) mediaController.getOrCreateVideoPlayer() else null,
                    audioActive = audioCue != null,
                )
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // A TV can change its display mode (1080p vs 4K) at runtime; refresh the reported
        // resolution so pengajian banner validation keeps matching the actual screen.
        reportTvResolution()
    }

    override fun onStop() {
        runCatching { (application as SmmsApp).container.mediaController.pauseForBackground() }
        super.onStop()
    }

    /**
     * Publishes the current screen resolution so the dashboard can validate that a pengajian
     * banner matches the TV exactly. Landscape is enforced by the manifest, so width is always the
     * longer edge.
     */
    private fun reportTvResolution() {
        val metrics = resources.displayMetrics
        val width = maxOf(metrics.widthPixels, metrics.heightPixels)
        val height = minOf(metrics.widthPixels, metrics.heightPixels)
        if (width <= 0 || height <= 0) return
        val container = (application as SmmsApp).container
        container.appScope.launch { container.tvDisplayResolution.record(width, height) }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount == 0) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_INFO,
                KeyEvent.KEYCODE_MENU,
                -> {
                    overlayVisible = !overlayVisible
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
