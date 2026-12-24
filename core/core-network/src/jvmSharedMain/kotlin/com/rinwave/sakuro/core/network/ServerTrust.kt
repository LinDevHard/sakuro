package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteCertificate
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import okhttp3.OkHttpClient
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * The system's certificate checks plus one exception: a leaf certificate whose SHA-256 the user
 * confirmed for this server ([pinned]). Home servers are usually self-signed, and pinning one
 * certificate is safe where switching verification off would not be.
 */
internal class ServerTrust(private val pinned: String?, private val systemVerifier: HostnameVerifier) {

    @Volatile
    private var lastSeen: RemoteCertificate? = null

    val trustManager: X509TrustManager = object : X509TrustManager {
        private val system = systemTrustManager()

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            val leaf = chain.firstOrNull() ?: throw CertificateException("Empty certificate chain")
            lastSeen = leaf.describe()
            if (isPinned(leaf)) return
            system.checkServerTrusted(chain, authType)
        }

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
            system.checkClientTrusted(chain, authType)

        override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
    }

    val sslContext: SSLContext =
        SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }

    /** A pinned certificate is accepted under any host name: a LAN server is often reached by address. */
    val hostnameVerifier = HostnameVerifier { host, session ->
        systemVerifier.verify(host, session) ||
            runCatching { session.peerCertificates.firstOrNull() as? X509Certificate }.getOrNull()
                ?.let(::isPinned) == true
    }

    private fun isPinned(certificate: X509Certificate): Boolean =
        pinned != null && certificate.sha256().equals(pinned, ignoreCase = true)

    /** Attaches the offending certificate, so the user can decide whether to trust it. */
    fun <T> explain(block: () -> T): T = try {
        block()
    } catch (error: RemoteMediaException) {
        if (error.failure != RemoteFailure.CERTIFICATE) throw error
        throw RemoteMediaException(RemoteFailure.CERTIFICATE, error, lastSeen)
    }

    private fun X509Certificate.describe() = RemoteCertificate(sha256(), subjectX500Principal.name)

    private fun X509Certificate.sha256(): String =
        MessageDigest.getInstance("SHA-256").digest(encoded).joinToString("") { "%02X".format(it) }

    private fun systemTrustManager(): X509TrustManager =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(null as KeyStore?) }
            .trustManagers.filterIsInstance<X509TrustManager>().first()
}

/** RFC 2818 matching; the JDK's own default verifier rejects every host. */
internal fun systemHostnameVerifier(): HostnameVerifier = OkHttpClient().hostnameVerifier
