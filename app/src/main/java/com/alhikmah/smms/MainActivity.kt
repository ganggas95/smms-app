package com.alhikmah.smms

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alhikmah.smms.feature.display.DisplayScreen
import com.alhikmah.smms.feature.display.SmmsTheme
import com.alhikmah.smms.server.WebServerService

class MainActivity : ComponentActivity() {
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

        val container = (application as SmmsApp).container
        setContent {
            SmmsTheme {
                val network by container.networkAddressProvider.state
                    .collectAsStateWithLifecycle()
                val setupPin by container.setupPinManager.pin.collectAsStateWithLifecycle()
                DisplayScreen(
                    network = network,
                    clock = container.clock,
                    setupPin = setupPin,
                )
            }
        }
    }
}
