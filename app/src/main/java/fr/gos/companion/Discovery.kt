@file:Suppress("DEPRECATION")

package fr.gos.companion

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import java.net.Inet4Address

/** Finds the paired computer on the local network when its address has changed. */
class Discovery(context: Context) {
    private val manager = context.getSystemService(NsdManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var search: Search? = null

    fun find(fingerprint: String, found: (String, Int) -> Unit) {
        if (search != null) return
        search = Search(fingerprint, found).also { manager.discoverServices("_g-os._tcp", NsdManager.PROTOCOL_DNS_SD, it) }
    }

    fun stop() {
        search?.let { runCatching { manager.stopServiceDiscovery(it) } }
        search = null
    }

    private inner class Search(private val fingerprint: String, private val found: (String, Int) -> Unit) : NsdManager.DiscoveryListener {
        override fun onServiceFound(service: NsdServiceInfo) {
            runCatching { manager.resolveService(service, Resolved()) }.onFailure { again() }
        }
        override fun onStartDiscoveryFailed(type: String, error: Int) { main.post { if (search === this) search = null } }
        /** Android answers one question at a time: the search is closed, and starts again at the next try of the link. */
        private fun again() { main.post { if (search === this) stop() } }
        override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
        override fun onDiscoveryStarted(type: String) = Unit
        override fun onDiscoveryStopped(type: String) = Unit
        override fun onServiceLost(service: NsdServiceInfo) = Unit

        private inner class Resolved : NsdManager.ResolveListener {
            override fun onServiceResolved(service: NsdServiceInfo) {
                // Only says where to look: the certificate is what proves it is the right computer.
                val id = service.attributes["id"]?.decodeToString()
                val host = service.host as? Inet4Address ?: return
                if (id == fingerprint) found(host.hostAddress ?: return, service.port)
            }
            override fun onResolveFailed(service: NsdServiceInfo, error: Int) = again()
        }
    }
}
