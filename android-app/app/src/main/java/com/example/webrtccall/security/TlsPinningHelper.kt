package com.example.webrtccall.security

import android.util.Base64
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Hardened TLS 1.2/1.3 & Optional SPKI SHA-256 Certificate Pinning Helper for Wasl.
 * Uses Android's built-in TrustManagerFactory + SPKI SHA-256 pin verification (zero extra deps).
 */
object TlsPinningHelper {

    /**
     * Map of hostname -> allowed SPKI SHA-256 Base64 pins ("sha256/...").
     * Populate with your production domain's leaf + backup CA SPKI pins when deploying to custom domain.
     */
    private val hostSpkiPins: Map<String, Set<String>> = emptyMap()

    fun computeSpkiSha256Pin(cert: X509Certificate): String {
        val spki = cert.publicKey.encoded
        val digest = MessageDigest.getInstance("SHA-256").digest(spki)
        return "sha256/" + Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    fun openSecureConnection(urlString: String, connectTimeoutMs: Int = 15_000, readTimeoutMs: Int = 30_000): HttpURLConnection {
        val url = URL(urlString)
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = connectTimeoutMs
        conn.readTimeout = readTimeoutMs
        if (conn is HttpsURLConnection) {
            val pins = hostSpkiPins[url.host]
            if (!pins.isNullOrEmpty()) {
                conn.sslSocketFactory = createPinnedSslContext(pins).socketFactory
            }
        }
        return conn
    }

    private fun createPinnedSslContext(allowedPins: Set<String>): SSLContext {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        tmf.init(null as KeyStore?)
        val defaultTm = tmf.trustManagers.filterIsInstance<X509TrustManager>().first()

        val pinningTm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                defaultTm.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                defaultTm.checkServerTrusted(chain, authType)
                val certs = chain ?: throw CertificateException("Empty server certificate chain")
                val matched = certs.any { cert -> computeSpkiSha256Pin(cert) in allowedPins }
                if (!matched) {
                    throw CertificateException("TLS Certificate Pinning mismatch — possible MITM proxy detected")
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = defaultTm.acceptedIssuers
        }

        return SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(pinningTm), null)
        }
    }
}
