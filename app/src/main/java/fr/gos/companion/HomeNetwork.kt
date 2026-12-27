package fr.gos.companion

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper

/**
 * The Wi-Fi (or the cable) of the device. Android may send everything by the mobile network when the Wi-Fi has no internet:
 * the sockets of the link are tied to this one, which is where the computer is.
 */
class HomeNetwork(context: Context, private val changed: (there: Boolean) -> Unit) : ConnectivityManager.NetworkCallback() {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    /** Without it, the Wi-Fi sleeps between two messages and the pointer jumps. */
    @Suppress("DEPRECATION")
    private val awake = context.getSystemService(WifiManager::class.java).createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "g-os:link").apply { setReferenceCounted(false) }
    private val main = Handler(Looper.getMainLooper())
    private var watching = false

    fun watch() {
        if (watching) return
        watching = true
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET).build()
        runCatching { manager.registerNetworkCallback(request, this) }
        runCatching { awake.acquire() }
    }

    fun rest() {
        if (!watching) return
        watching = false
        runCatching { manager.unregisterNetworkCallback(this) }
        runCatching { awake.release() }
        current = null
    }

    override fun onAvailable(network: Network) = tell(network, true)
    override fun onLost(network: Network) = tell(network, false)

    private fun tell(network: Network, there: Boolean) {
        main.post {
            if (!watching || there == (network == current)) return@post
            if (!there && current != null && network != current) return@post
            current = if (there) network else null
            changed(there)
        }
    }

    companion object {
        /** Read by the threads that open the sockets. */
        @Volatile var current: Network? = null
            private set
    }
}
