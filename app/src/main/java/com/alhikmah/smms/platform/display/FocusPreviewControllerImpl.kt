package com.alhikmah.smms.platform.display

import com.alhikmah.smms.domain.display.CountdownCopy
import com.alhikmah.smms.domain.display.FocusPreview
import com.alhikmah.smms.domain.display.FocusPreviewController
import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.platform.AppClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** In-memory 10-second focus sample shown on the TV by the dashboard test button. */
class FocusPreviewControllerImpl(
    private val clock: AppClock,
    private val scope: CoroutineScope,
) : FocusPreviewController {
    private val _state = MutableStateFlow<FocusPreview?>(null)
    override val state: StateFlow<FocusPreview?> = _state.asStateFlow()
    private var timer: Job? = null

    override fun show(
        state: PriorityState,
        copy: CountdownCopy,
        opacityPercent: Int,
        panelOpacityPercent: Int,
    ): FocusPreview {
        timer?.cancel()
        val preview = FocusPreview(
            state = state,
            copy = copy,
            opacityPercent = opacityPercent,
            panelOpacityPercent = panelOpacityPercent,
            remainingSeconds = DURATION_SECONDS,
            expiresAt = clock.nowMillis() + DURATION_SECONDS * 1000L,
        )
        _state.value = preview
        timer = scope.launch {
            repeat(DURATION_SECONDS) {
                delay(1000)
                val current = _state.value ?: return@launch
                val remaining = (current.remainingSeconds - 1).coerceAtLeast(0)
                if (remaining <= 0) {
                    _state.value = null
                    return@launch
                }
                _state.value = current.copy(remainingSeconds = remaining)
            }
            _state.value = null
        }
        return preview
    }

    override fun clear() {
        timer?.cancel()
        timer = null
        _state.value = null
    }

    companion object {
        const val DURATION_SECONDS = 10
    }
}
