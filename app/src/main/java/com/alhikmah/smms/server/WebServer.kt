package com.alhikmah.smms.server

import android.content.Context
import android.util.Log
import com.alhikmah.smms.BuildConfig
import com.alhikmah.smms.platform.NetworkAddressProvider
import com.alhikmah.smms.platform.QrCodeGenerator
import io.ktor.server.cio.CIO
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.embeddedServer
import java.net.InetSocketAddress
import java.net.ServerSocket

class WebServer(
    context: Context,
    private val networkAddressProvider: NetworkAddressProvider,
) {
    private val assetManager = context.applicationContext.assets

    @Volatile
    private var engine: ApplicationEngine? = null

    var boundPort: Int? = null
        private set

    @Synchronized
    fun start() {
        if (engine != null) return

        val port = ServerPorts.firstFreePort(PORT_RANGE, ::isPortFree)
            ?: throw IllegalStateException("Tidak ada port server yang tersedia")

        try {
            // Ktor's CIO engine reports bind failures from an internal coroutine, which can crash
            // the process even when the caller catches the exception. Probe the port first.
            val started = embeddedServer(
                factory = CIO,
                port = port,
                host = "0.0.0.0",
            ) {
                smmsApiModule(
                    version = BuildConfig.VERSION_NAME,
                    networkUrl = { networkAddressProvider.state.value.url },
                    qrPng = { url -> QrCodeGenerator.png(url) },
                )
                dashboardRoutes { assetPath -> readDashboardAsset(assetPath) }
            }
            started.start(wait = false)
            engine = started.engine
            boundPort = port
            networkAddressProvider.updatePort(port)
            Log.i(TAG, "SMMS server listening on port $port")
        } catch (error: Throwable) {
            Log.e(TAG, "Unable to start server on port $port", error)
            throw IllegalStateException("Gagal menjalankan server pada port $port", error)
        }
    }

    @Synchronized
    fun stop() {
        runCatching { engine?.stop(0L, 1_000L) }
        engine = null
        boundPort = null
    }

    private fun isPortFree(port: Int): Boolean =
        runCatching {
            ServerSocket().use { socket ->
                socket.reuseAddress = true
                socket.bind(InetSocketAddress("0.0.0.0", port))
            }
        }.isSuccess

    private fun readDashboardAsset(path: String): ByteArray? =
        runCatching {
            assetManager.open("dashboard/$path").use { it.readBytes() }
        }.getOrNull()

    private companion object {
        const val TAG = "WebServer"
        val PORT_RANGE = 8080..8090
    }
}
