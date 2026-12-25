package com.rinwave.sakuro.core.network

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mserref.NtStatus
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.msfscc.fileinformation.FileStandardInformation
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File
import com.rapid7.client.dcerpc.mssrvs.ServerService
import com.rapid7.client.dcerpc.transport.SMBTransportFactories
import com.rapid7.helper.smbj.io.SMB2Exception
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.model.RemoteMediaStream
import java.util.EnumSet
import java.util.concurrent.TimeUnit

/**
 * SMB 2/3. The first path segment is the share, so `/` lists shares. One authenticated session
 * is kept and shared by the browser and the player; it is rebuilt once when the server or the
 * network dropped it.
 */
internal class SmbClient(private val server: NetworkServer, private val password: String) : ProtocolClient {

    private val client = SMBClient(
        SmbConfig.builder()
            .withTimeout(READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .withReadBufferSize(BUFFER_BYTES)
            .withDfsEnabled(true)
            .build(),
    )
    private var session: Session? = null

    override fun list(path: String): List<NetworkEntry> = withSession { session ->
        val (share, folder) = split(path)
        if (share.isEmpty()) return@withSession listShares(session)
        val disk = diskShare(session, share)
        disk.list(folder).filterNot { it.fileName == "." || it.fileName == ".." || it.isHidden() }.map { item ->
            NetworkEntry(
                name = item.fileName,
                path = childPath(path, item.fileName),
                isDirectory = item.fileAttributes.has(FileAttributes.FILE_ATTRIBUTE_DIRECTORY),
                sizeBytes = item.endOfFile,
                modifiedEpochMs = item.lastWriteTime.toEpochMillis(),
            )
        }
    }

    override fun open(path: String, position: Long): RemoteMediaStream = withSession { session ->
        val (share, file) = split(path)
        if (file.isEmpty()) throw RemoteMediaException(RemoteFailure.NOT_FOUND)
        val handle = diskShare(session, share).openFile(
            file,
            EnumSet.of(AccessMask.GENERIC_READ),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null,
        )
        try {
            val size = handle.getFileInformation(FileStandardInformation::class.java).endOfFile
            if (position > size) throw RemoteMediaException(RemoteFailure.OUT_OF_RANGE)
            SmbStream(handle, size, position)
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            handle.closeSilently()
            throw error
        }
    }

    override fun close() {
        synchronized(this) { session = null }
        client.close()
    }

    /** Administrative shares (`C$`, `IPC$`) and printers are not places to look for videos. */
    private fun listShares(session: Session): List<NetworkEntry> =
        ServerService(SMBTransportFactories.SRVSVC.getTransport(session)).shares1
            .filter { it.type == DISK_SHARE && !it.netName.endsWith("$") }
            .map { NetworkEntry(name = it.netName, path = "/" + it.netName, isDirectory = true) }

    private fun diskShare(session: Session, name: String): DiskShare =
        session.connectShare(name) as? DiskShare ?: throw RemoteMediaException(RemoteFailure.NOT_FOUND)

    private fun <T> withSession(block: (Session) -> T): T = remoteCall(::classify) {
        val existing = synchronized(this) { session }
        if (existing != null && existing.connection.isConnected) {
            try {
                return@remoteCall block(existing)
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                // An idle session may have been closed by the server without us noticing.
                if (!isStale(error)) throw error
                synchronized(this) { if (session === existing) session = null }
                runCatching { existing.connection.close(true) }
            }
        }
        block(connect())
    }

    private fun connect(): Session = synchronized(this) {
        session?.takeIf { it.connection.isConnected } ?: client.connect(server.host, server.effectivePort)
            .authenticate(credentials()).also { session = it }
    }

    private fun credentials(): AuthenticationContext {
        if (server.username.isEmpty()) return AuthenticationContext.guest()
        val domain = server.username.substringBefore('\\', "")
        return AuthenticationContext(server.username.substringAfter('\\'), password.toCharArray(), domain)
    }

    /** Transport failures and expired sessions deserve a new session; an answer about a file does not. */
    private fun isStale(error: Exception): Boolean {
        if (error is RemoteMediaException) return false
        val status = generateSequence<Throwable>(error) { it.cause }.take(MAX_CAUSE_DEPTH)
            .firstNotNullOfOrNull { it.ntStatus() } ?: return true
        return status in SESSION_GONE
    }

    private fun classify(error: Throwable): RemoteFailure? = when (error.ntStatus()) {
        null -> null
        NtStatus.STATUS_LOGON_FAILURE,
        NtStatus.STATUS_ACCOUNT_DISABLED,
        NtStatus.STATUS_PASSWORD_EXPIRED,
        NtStatus.STATUS_LOGON_TYPE_NOT_GRANTED,
        -> RemoteFailure.AUTHENTICATION
        NtStatus.STATUS_ACCESS_DENIED -> RemoteFailure.ACCESS_DENIED
        NtStatus.STATUS_OBJECT_NAME_NOT_FOUND,
        NtStatus.STATUS_OBJECT_PATH_NOT_FOUND,
        NtStatus.STATUS_NO_SUCH_FILE,
        NtStatus.STATUS_BAD_NETWORK_NAME,
        NtStatus.STATUS_FILE_IS_A_DIRECTORY,
        -> RemoteFailure.NOT_FOUND
        else -> RemoteFailure.PROTOCOL
    }

    /** The share-list library reports server answers with an exception of its own. */
    private fun Throwable.ntStatus(): NtStatus? = when (this) {
        is SMBApiException -> status
        is SMB2Exception -> status
        else -> null
    }

    /** `/share/dir/file` → `share` and `dir\file`. */
    private fun split(path: String): Pair<String, String> {
        val trimmed = path.trim('/')
        return trimmed.substringBefore('/') to trimmed.substringAfter('/', "").replace('/', '\\')
    }

    private fun Long.has(attribute: FileAttributes) = this and attribute.value != 0L

    private fun com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation.isHidden() =
        fileAttributes.has(FileAttributes.FILE_ATTRIBUTE_HIDDEN) ||
            fileAttributes.has(FileAttributes.FILE_ATTRIBUTE_SYSTEM)

    private companion object {
        const val DISK_SHARE = 0
        val SESSION_GONE = setOf(
            NtStatus.STATUS_USER_SESSION_DELETED,
            NtStatus.STATUS_NETWORK_NAME_DELETED,
            NtStatus.STATUS_NETWORK_SESSION_EXPIRED,
            NtStatus.STATUS_CONNECTION_DISCONNECTED,
            NtStatus.STATUS_CONNECTION_RESET,
        )
    }

    /** Extractors ask for a few bytes at a time; every request to the server fetches a full buffer. */
    private inner class SmbStream(
        private val file: File,
        override val totalBytes: Long,
        private var filePosition: Long,
    ) : RemoteMediaStream {
        private val chunk = ByteArray(BUFFER_BYTES)
        private var chunkStart = 0
        private var chunkEnd = 0

        // Seeks are often followed by a short read, so the first request is small and they grow.
        private var requestBytes = FIRST_REQUEST_BYTES

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (chunkStart == chunkEnd && !fill()) return -1
            val count = minOf(length, chunkEnd - chunkStart)
            chunk.copyInto(buffer, offset, chunkStart, chunkStart + count)
            chunkStart += count
            return count
        }

        private fun fill(): Boolean {
            if (filePosition >= totalBytes) return false
            val count = remoteCall(::classify) { file.read(chunk, filePosition, 0, requestBytes) }
            if (count <= 0) return false
            filePosition += count
            chunkStart = 0
            chunkEnd = count
            requestBytes = minOf(requestBytes * 2, BUFFER_BYTES)
            return true
        }

        override fun close() = file.closeSilently()
    }
}

private const val BUFFER_BYTES = 1024 * 1024
private const val FIRST_REQUEST_BYTES = 64 * 1024
