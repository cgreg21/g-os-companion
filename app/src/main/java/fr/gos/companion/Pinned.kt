package fr.gos.companion

import android.annotation.SuppressLint
import java.net.InetAddress
import java.net.Proxy
import java.net.Socket
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.TlsVersion

/** Trusts one certificate only: the one whose fingerprint was in the QR code. No authority knows a computer at home. */
@SuppressLint("CustomX509TrustManager")
private class PinnedTrust(private val fingerprint: String) : X509TrustManager {
    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = throw CertificateException()
    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        val found = MessageDigest.getInstance("SHA-256").digest(chain.first().encoded).joinToString("") { "%02x".format(it) }
        if (!MessageDigest.isEqual(found.toByteArray(), fingerprint.toByteArray())) throw CertificateException("Ce n’est pas le PC associé")
    }
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/** Sends the moves of the touchpad at once, instead of waiting to fill a packet. */
private object Prompt : SocketFactory() {
    private fun Socket.prompt() = apply { tcpNoDelay = true }
    /** By the Wi-Fi, even when Android prefers the mobile network. */
    override fun createSocket(): Socket = Socket().prompt().also { socket -> runCatching { HomeNetwork.current?.bindSocket(socket) } }
    override fun createSocket(host: String, port: Int): Socket = Socket(host, port).prompt()
    override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int): Socket = Socket(host, port, local, localPort).prompt()
    override fun createSocket(host: InetAddress, port: Int): Socket = Socket(host, port).prompt()
    override fun createSocket(host: InetAddress, port: Int, local: InetAddress, localPort: Int): Socket = Socket(host, port, local, localPort).prompt()
}

fun pinnedClient(fingerprint: String): OkHttpClient {
    val trust = PinnedTrust(fingerprint)
    val tls = SSLContext.getInstance("TLSv1.3").apply { init(null, arrayOf(trust), null) }
    return OkHttpClient.Builder()
        .socketFactory(Prompt)
        // Nothing between the device and the computer, and nothing older than TLS 1.3.
        .proxy(Proxy.NO_PROXY)
        .connectionSpecs(listOf(ConnectionSpec.Builder(ConnectionSpec.RESTRICTED_TLS).tlsVersions(TlsVersion.TLS_1_3).build()))
        .sslSocketFactory(tls.socketFactory, trust)
        // The certificate is checked by its fingerprint, whatever the address of the computer today.
        .hostnameVerifier { _, _ -> true }
        .connectTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
}
