package com.example.webrtccall.security

import android.net.http.X509TrustManagerExtensions
import android.util.Base64
import okhttp3.CertificatePinner
import okhttp3.OkHttpClient
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Hardened TLS 1.2/1.3 & SPKI SHA-256 Certificate Pinning Helper for Wasl.
 * Uses OkHttp's native CertificatePinner (full verified chain including trust anchor) for Socket.IO,
 * and Android's X509TrustManagerExtensions for HttpURLConnection REST calls.
 */
object TlsPinningHelper {

    /**
     * Multi-CA Root & Intermediate SPKI SHA-256 pins for Render.com (Cloudflare / Google Trust Services / GlobalSign / Let's Encrypt / DigiCert).
     */
    private val renderRootCaPins: Set<String> = setOf(
        // Google Trust Services - WE1 Intermediate + GTS Root R1, R2, R3, R4
        "sha256/kIdp6NNEd8wsugYyyIYFsi1ylMCED3hZbSR8ZFsa/A4=",
        "sha256/hxqRlPTu1bMS/0DITB1SSu0vd4u/8l8TjPgfaAp63Gc=",
        "sha256/Vfd95BwDeSQo+NUYxVEEIlvkOlwy2SalKK1lPhzOx78=",
        "sha256/QXnt2YHvdHR3tJYmQIr0Paosp6t/nggsEGD4QJZ3Q0g=",
        "sha256/mEflZT5enoR1FuXLgYYGqnVEoZvmf9c2bVBpiOjYQ0c=",
        // GlobalSign ECC Root CA - R4 & R46 (cross-signs Google Trust Services WE1 on Android)
        "sha256/CLOmM1/OXvSPjw5UOYbAf9GKOxImEp9hhku9W90fHMk=",
        "sha256/rn+WLLnmp9v3uDP7GPqbcaiRdd+UnCMrap73yz3yu/w=",
        // Let's Encrypt - ISRG Root X1 & X2
        "sha256/C5+lpZ7tcVwmwQIMcRtPbsQtWLABXhQzejna0wHFr8M=",
        "sha256/diGVwiVYbubAI3RW4hB9xU8e/CH2GnkuvVFZE8zmgzI=",
        // DigiCert Global Root CA & G2 & Baltimore CyberTrust
        "sha256/r/mIkG3eEpVdm+u/ko/cwxzOMo1bk4TyHIlByibiA5E=",
        "sha256/i7WTqTvh0OioIruIfFR4kMPnBqrS2rdiVPl/s2uC/CY=",
        "sha256/Y9mvm0exBk1JoQ57f9Vm28jKo5lFm/woKcVxrYxu80o="
    )

    private val hostSpkiPins: Map<String, Set<String>> = mapOf(
        "webrtc-signaling-server-s16f.onrender.com" to renderRootCaPins
    )

    // Optional SOCKS5 (e.g. Tor / Orbot 127.0.0.1:9050) or HTTP proxy to hide real IP even from the server
    @Volatile var proxyEnabled: Boolean = false
    @Volatile var proxyHost: String = "127.0.0.1"
    @Volatile var proxyPort: Int = 9050
    @Volatile var proxyType: String = "SOCKS5" // "SOCKS5" | "HTTP"

    fun configureProxy(enabled: Boolean, host: String, port: Int, type: String = "SOCKS5") {
        proxyEnabled = enabled && host.isNotBlank() && port in 1..65535
        proxyHost = host.trim().ifBlank { "127.0.0.1" }
        proxyPort = port.coerceIn(1, 65535)
        proxyType = if (type.equals("HTTP", ignoreCase = true)) "HTTP" else "SOCKS5"
    }

    private fun buildActiveProxy(): Proxy? {
        if (!proxyEnabled || proxyHost.isBlank()) return null
        val type = if (proxyType == "HTTP") Proxy.Type.HTTP else Proxy.Type.SOCKS
        return Proxy(type, InetSocketAddress(proxyHost, proxyPort))
    }

    fun computeSpkiSha256Pin(cert: X509Certificate): String {
        val spki = cert.publicKey.encoded
        val digest = MessageDigest.getInstance("SHA-256").digest(spki)
        return "sha256/" + Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    fun openSecureConnection(urlString: String, connectTimeoutMs: Int = 15_000, readTimeoutMs: Int = 30_000): HttpURLConnection {
        val url = URL(urlString)
        val activeProxy = buildActiveProxy()
        val conn = (if (activeProxy != null) url.openConnection(activeProxy) else url.openConnection()) as HttpURLConnection
        conn.connectTimeout = connectTimeoutMs
        conn.readTimeout = readTimeoutMs
        if (conn is HttpsURLConnection) {
            val pins = resolvePinsForHost(url.host)
            if (!pins.isNullOrEmpty()) {
                val (ctx, _) = createPinnedSslContext(url.host, pins)
                conn.sslSocketFactory = ctx.socketFactory
            }
        }
        return conn
    }

    /**
     * Creates a hardened OkHttpClient using OkHttp's native CertificatePinner (checks full verified chain).
     */
    fun createPinnedOkHttpClient(serverUrl: String): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS) // Required for persistent WebSocket
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
        buildActiveProxy()?.let { builder.proxy(it) }

        runCatching {
            val host = URL(serverUrl).host
            val pins = resolvePinsForHost(host)
            if (!pins.isNullOrEmpty()) {
                val pinner = CertificatePinner.Builder()
                    .add(host, *pins.toTypedArray())
                    .build()
                builder.certificatePinner(pinner)
            }
        }
        return builder.build()
    }

    private fun resolvePinsForHost(host: String?): Set<String>? {
        val h = host?.lowercase()?.trim() ?: return null
        hostSpkiPins[h]?.let { return it }
        if (h.endsWith(".onrender.com")) return renderRootCaPins
        return null
    }

    private fun createPinnedSslContext(host: String, allowedPins: Set<String>): Pair<SSLContext, X509TrustManager> {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        tmf.init(null as KeyStore?)
        val defaultTm = tmf.trustManagers.filterIsInstance<X509TrustManager>().first()
        val tmExt = X509TrustManagerExtensions(defaultTm)

        val pinningTm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                defaultTm.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val rawChain = chain ?: throw CertificateException("Empty server certificate chain")
                val verifiedChain = tmExt.checkServerTrusted(rawChain, authType ?: "RSA", host)
                val matched = verifiedChain.any { cert -> computeSpkiSha256Pin(cert) in allowedPins }
                if (!matched) {
                    throw CertificateException("TLS Certificate Pinning mismatch — possible MITM proxy detected")
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = defaultTm.acceptedIssuers
        }

        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(pinningTm), null)
        }
        return sslContext to pinningTm
    }
}
