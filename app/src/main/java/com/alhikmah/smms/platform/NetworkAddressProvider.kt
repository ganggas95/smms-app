package com.alhikmah.smms.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NetworkState(
    val ipAddress: String?,
    val port: Int,
    val url: String?,
    val connected: Boolean,
)

data class Ipv4Candidate(
    val interfaceName: String,
    val address: String,
    val isUp: Boolean,
    val isLoopback: Boolean,
)

/**
 * Picks the address most likely to be reachable from an administrator's phone on the LAN.
 * Kept pure so it can be unit tested without Android.
 */
fun selectPrimaryIpv4(candidates: List<Ipv4Candidate>): String? {
    val usable = candidates.filter { it.isUp && !it.isLoopback && it.address.isNotBlank() }
    if (usable.isEmpty()) return null
    val preferred = usable.firstOrNull {
        it.interfaceName.startsWith("wlan", ignoreCase = true) ||
            it.interfaceName.startsWith("eth", ignoreCase = true)
    }
    return preferred?.address ?: usable.first().address
}

class NetworkAddressProvider(
    context: Context,
    initialPort: Int,
) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(ConnectivityManager::class.java)

    @Volatile
    private var port: Int = initialPort

    private val _state = MutableStateFlow(
        NetworkState(ipAddress = null, port = initialPort, url = null, connected = false),
    )
    val state: StateFlow<NetworkState> = _state.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()

        override fun onLost(network: Network) = refresh()

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities,
        ) = refresh()
    }

    init {
        runCatching { connectivityManager?.registerDefaultNetworkCallback(callback) }
            .onFailure { Log.w(TAG, "Network callback registration failed", it) }
        refresh()
    }

    fun updatePort(newPort: Int) {
        port = newPort
        refresh()
    }

    fun refresh() {
        val ip = runCatching { selectPrimaryIpv4(readCandidates()) }.getOrNull()
        val connected = runCatching { connectivityManager?.activeNetwork != null }
            .getOrDefault(false)
        _state.value = NetworkState(
            ipAddress = ip,
            port = port,
            url = ip?.let { "http://$it:$port" },
            connected = connected,
        )
    }

    fun close() {
        runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
    }

    private fun readCandidates(): List<Ipv4Candidate> = buildList {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@buildList
        while (interfaces.hasMoreElements()) {
            val networkInterface = interfaces.nextElement()
            val isUp = runCatching { networkInterface.isUp }.getOrDefault(false)
            val isLoopback = runCatching { networkInterface.isLoopback }.getOrDefault(false)
            val addresses = runCatching { networkInterface.inetAddresses }.getOrNull()
                ?: continue
            for (address in addresses) {
                if (address is Inet4Address) {
                    val hostAddress = address.hostAddress ?: continue
                    add(
                        Ipv4Candidate(
                            interfaceName = networkInterface.name,
                            address = hostAddress,
                            isUp = isUp,
                            isLoopback = isLoopback,
                        ),
                    )
                }
            }
        }
    }

    private companion object {
        const val TAG = "NetworkAddress"
    }
}
