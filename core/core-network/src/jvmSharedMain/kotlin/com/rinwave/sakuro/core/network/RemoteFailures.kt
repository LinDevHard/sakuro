package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import java.io.InterruptedIOException
import java.net.SocketException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.util.concurrent.TimeoutException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * Runs [block], turning whatever a protocol library throws into a [RemoteMediaException].
 * [classify] recognises the library's own errors; transport errors are handled here.
 */
@Suppress("TooGenericExceptionCaught") // libraries wrap I/O errors in unchecked exceptions of their own
internal inline fun <T> remoteCall(classify: (Throwable) -> RemoteFailure? = { null }, block: () -> T): T = try {
    block()
} catch (error: RemoteMediaException) {
    throw error
} catch (error: Exception) {
    val causes = generateSequence<Throwable>(error) { it.cause }.take(MAX_CAUSE_DEPTH).toList()
    throw causes.filterIsInstance<RemoteMediaException>().firstOrNull()
        ?: RemoteMediaException(causes.firstNotNullOfOrNull(classify) ?: transportFailure(causes), error)
} catch (error: LinkageError) {
    // smbj-rpc reports a malformed answer with java.rmi.UnmarshalException, which Android lacks.
    throw RemoteMediaException(RemoteFailure.PROTOCOL, error)
}

internal fun transportFailure(causes: List<Throwable>): RemoteFailure = when {
    causes.any { it is CertificateException || it is SSLPeerUnverifiedException } -> RemoteFailure.CERTIFICATE
    // Typically TLS spoken to a plain-text port.
    causes.any { it is SSLException } -> RemoteFailure.PROTOCOL
    causes.any { it is InterruptedIOException || it is TimeoutException } -> RemoteFailure.TIMEOUT
    causes.any { it is UnknownHostException || it is SocketException } -> RemoteFailure.UNREACHABLE
    else -> RemoteFailure.UNKNOWN
}

internal const val MAX_CAUSE_DEPTH = 8
