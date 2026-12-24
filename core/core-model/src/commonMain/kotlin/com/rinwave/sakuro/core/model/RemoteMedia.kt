package com.rinwave.sakuro.core.model

/**
 * Random access to files on network servers. Playback engines read through this contract and
 * stay unaware of protocols and credentials.
 *
 * Calls block: use them from loader or IO threads only. Failures are [RemoteMediaException]s.
 */
interface RemoteMediaReader {
    fun canRead(uri: String): Boolean

    /** Opens [uri] so that the first byte read is at [position]. */
    fun open(uri: String, position: Long = 0): RemoteMediaStream
}

/** One sequential read, confined to a single thread. */
interface RemoteMediaStream {
    /** Size of the whole file, or [UNKNOWN_SIZE]. */
    val totalBytes: Long

    /** Reads up to [length] bytes; returns -1 at the end of the file. */
    fun read(buffer: ByteArray, offset: Int, length: Int): Int

    fun close()

    companion object {
        const val UNKNOWN_SIZE: Long = -1L
    }
}

enum class RemoteFailure {
    /** Host not found, connection refused or dropped, no network. */
    UNREACHABLE,
    TIMEOUT,

    /** Wrong or missing user name or password. */
    AUTHENTICATION,

    /** Signed in, but this item is off limits. */
    ACCESS_DENIED,
    NOT_FOUND,

    /** The TLS certificate is not trusted; see [RemoteMediaException.certificate]. */
    CERTIFICATE,

    /** The server answered, but not in the expected protocol. */
    PROTOCOL,

    /** A read was requested past the end of the file. */
    OUT_OF_RANGE,
    UNKNOWN,
}

/** What the user needs to recognise a certificate before trusting it. */
data class RemoteCertificate(
    /** Upper-case hex SHA-256 of the certificate. */
    val sha256: String,
    val subject: String,
)

class RemoteMediaException(
    val failure: RemoteFailure,
    cause: Throwable? = null,
    val certificate: RemoteCertificate? = null,
) : Exception(failure.name, cause)
