package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.model.RemoteMediaStream
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPConnectionClosedException
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import java.io.InputStream
import java.time.Duration

/**
 * FTP, optionally over TLS. An FTP control connection carries one transfer at a time and cannot
 * reliably resume after an aborted one, so each listing and each stream gets its own.
 */
internal class FtpClient(private val server: NetworkServer, private val password: String) : ProtocolClient {

    private val trust by lazy { ServerTrust(server.trustedCertificate, systemHostnameVerifier()) }

    override fun list(path: String): List<NetworkEntry> = connected { ftp ->
        // Changing into the folder first: servers disagree on how LIST treats spaces in a path.
        if (!ftp.changeWorkingDirectory(path)) throw failure(ftp.replyCode)
        val files = if (ftp.hasFeature("MLST")) ftp.mlistDir() else ftp.listFiles()
        if (!FTPReply.isPositiveCompletion(ftp.replyCode)) throw failure(ftp.replyCode)
        val entries = files.filterNotNull().mapNotNull { it.toEntry(path) }
        ftp.disconnectSilently()
        entries
    }

    override fun open(path: String, position: Long): RemoteMediaStream = connected { ftp ->
        val size = ftp.getSize(path)?.trim()?.toLongOrNull() ?: RemoteMediaStream.UNKNOWN_SIZE
        if (size != RemoteMediaStream.UNKNOWN_SIZE && position > size) {
            throw RemoteMediaException(RemoteFailure.OUT_OF_RANGE)
        }
        ftp.restartOffset = position
        val input = ftp.retrieveFileStream(path) ?: throw failure(ftp.replyCode)
        FtpStream(ftp, input, size, remaining = size - position)
    }

    override fun close() = Unit

    private fun <T> connected(block: (FTPClient) -> T): T {
        val ftp = if (server.secure) secureClient() else FTPClient()
        return try {
            val run = { remoteCall { connectAndRun(ftp, block) } }
            if (server.secure) trust.explain(run) else run()
        } catch (error: RemoteMediaException) {
            ftp.disconnectSilently()
            throw error
        }
    }

    private fun <T> connectAndRun(ftp: FTPClient, block: (FTPClient) -> T): T {
        ftp.controlEncoding = "UTF-8"
        ftp.autodetectUTF8 = true
        ftp.connectTimeout = CONNECT_TIMEOUT_MS
        ftp.defaultTimeout = READ_TIMEOUT_MS
        ftp.dataTimeout = Duration.ofMillis(READ_TIMEOUT_MS.toLong())
        ftp.bufferSize = BUFFER_BYTES
        ftp.connect(server.host, server.effectivePort)
        if (!FTPReply.isPositiveCompletion(ftp.replyCode)) throw RemoteMediaException(RemoteFailure.PROTOCOL)
        val signedIn = if (server.username.isEmpty()) {
            ftp.login("anonymous", "anonymous@")
        } else {
            ftp.login(server.username, password)
        }
        if (!signedIn) throw RemoteMediaException(RemoteFailure.AUTHENTICATION)
        if (ftp is FTPSClient) {
            ftp.execPBSZ(0)
            ftp.execPROT("P")
        }
        ftp.enterLocalPassiveMode()
        ftp.setFileType(FTP.BINARY_FILE_TYPE)
        return block(ftp)
    }

    private fun secureClient() = FTPSClient(server.effectivePort == IMPLICIT_TLS_PORT, trust.sslContext).apply {
        trustManager = trust.trustManager
        hostnameVerifier = trust.hostnameVerifier
    }

    private fun failure(replyCode: Int): RemoteMediaException = RemoteMediaException(
        when (replyCode) {
            FTPReply.NOT_LOGGED_IN, FTPReply.NEED_ACCOUNT_FOR_STORING_FILES -> RemoteFailure.ACCESS_DENIED
            // 550 covers both "no such file" and "permission denied"; the former is far more common.
            FTPReply.FILE_UNAVAILABLE -> RemoteFailure.NOT_FOUND
            FTPReply.SERVICE_NOT_AVAILABLE, FTPReply.CANNOT_OPEN_DATA_CONNECTION, FTPReply.TRANSFER_ABORTED,
            -> RemoteFailure.UNREACHABLE
            else -> RemoteFailure.PROTOCOL
        },
    )

    private fun FTPFile.toEntry(folder: String): NetworkEntry? {
        val label = name?.substringAfterLast('/')?.takeIf { it.isNotEmpty() && it != "." && it != ".." } ?: return null
        if (label.startsWith(".")) return null
        val entry = NetworkEntry(
            name = label,
            path = childPath(folder, label),
            isDirectory = isDirectory,
            sizeBytes = size.coerceAtLeast(0),
            modifiedEpochMs = timestampInstant?.toEpochMilli() ?: 0,
        )
        // A link does not say what it points at; without a video name it is most likely a folder.
        return if (isSymbolicLink) {
            entry.copy(isDirectory = !entry.isVideo && !entry.isSubtitle, sizeBytes = 0)
        } else {
            entry
        }
    }

    private class FtpStream(
        private val ftp: FTPClient,
        private val input: InputStream,
        override val totalBytes: Long,
        private var remaining: Long,
    ) : RemoteMediaStream {

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = remoteCall {
            val count = input.read(buffer, offset, length)
            // The data connection ends the same way on success and on failure; the size tells them apart.
            if (count < 0 && totalBytes >= 0 && remaining > 0) throw FTPConnectionClosedException("Transfer cut short")
            if (count > 0) remaining -= count
            count
        }

        override fun close() {
            // Closing the control connection first aborts the transfer without draining it.
            ftp.disconnectSilently()
            runCatching { input.close() }
        }
    }

    private companion object {
        const val IMPLICIT_TLS_PORT = 990
        const val BUFFER_BYTES = 256 * 1024
    }
}

private fun FTPClient.disconnectSilently() {
    runCatching { if (isConnected) disconnect() }
}
