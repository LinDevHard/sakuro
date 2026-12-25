package com.rinwave.sakuro.engine.media3

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.model.RemoteMediaReader
import com.rinwave.sakuro.core.model.RemoteMediaStream
import java.io.IOException
import java.io.InputStream

/** Plays files from saved network servers through [RemoteMediaReader]; protocols stay out of the engine. */
@OptIn(UnstableApi::class)
internal class RemoteMediaDataSource(private val reader: RemoteMediaReader) : BaseDataSource(true) {

    private var stream: RemoteMediaStream? = null
    private var uri: Uri? = null
    private var bytesRemaining = C.LENGTH_UNSET.toLong()
    private var transferring = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val opened = mapErrors { reader.open(dataSpec.uri.toString(), dataSpec.position) }
        stream = opened
        val available = if (opened.totalBytes == RemoteMediaStream.UNKNOWN_SIZE) {
            C.LENGTH_UNSET.toLong()
        } else {
            opened.totalBytes - dataSpec.position
        }
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else available
        transferring = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val bounded = bytesRemaining != C.LENGTH_UNSET.toLong()
        val wanted = if (bounded) minOf(length.toLong(), bytesRemaining).toInt() else length
        val count = mapErrors { checkNotNull(stream) { "read() before open()" }.read(buffer, offset, wanted) }
        if (count < 0) return C.RESULT_END_OF_INPUT
        if (bounded) bytesRemaining -= count
        bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        try {
            stream?.close()
        } finally {
            stream = null
            if (transferring) {
                transferring = false
                transferEnded()
            }
        }
    }

    private inline fun <T> mapErrors(block: () -> T): T = try {
        block()
    } catch (error: RemoteMediaException) {
        throw DataSourceException(error, error.failure.errorCode())
    }

    private fun RemoteFailure.errorCode(): Int = when (this) {
        RemoteFailure.NOT_FOUND -> PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND
        RemoteFailure.AUTHENTICATION, RemoteFailure.ACCESS_DENIED -> PlaybackException.ERROR_CODE_IO_NO_PERMISSION
        RemoteFailure.OUT_OF_RANGE -> PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
        RemoteFailure.TIMEOUT -> PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        RemoteFailure.CERTIFICATE, RemoteFailure.PROTOCOL -> PlaybackException.ERROR_CODE_IO_UNSPECIFIED
        RemoteFailure.UNREACHABLE, RemoteFailure.UNKNOWN -> PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
    }
}

/** Sends each request to [remote] when it is a server file and to [other] otherwise. */
@OptIn(UnstableApi::class)
internal class RemoteAwareDataSource(
    private val reader: RemoteMediaReader,
    private val other: DataSource,
) : DataSource {
    private val remote = RemoteMediaDataSource(reader)
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        remote.addTransferListener(transferListener)
        other.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val source = if (reader.canRead(dataSpec.uri.toString())) remote else other
        active = source
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        checkNotNull(active) { "read() before open()" }.read(buffer, offset, length)

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
        }
    }
}

/** A blocking [InputStream] view for small whole-file reads such as subtitles. */
internal fun RemoteMediaStream.asInputStream(): InputStream = object : InputStream() {
    private val single = ByteArray(1)

    override fun read(): Int = if (read(single, 0, 1) < 0) -1 else single[0].toInt() and 0xFF

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = try {
        this@asInputStream.read(buffer, offset, length)
    } catch (error: RemoteMediaException) {
        throw IOException(error)
    }

    override fun close() = this@asInputStream.close()
}
