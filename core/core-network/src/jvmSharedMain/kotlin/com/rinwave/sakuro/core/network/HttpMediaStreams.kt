package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.model.RemoteMediaStream
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.discardExact
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Turns answers to ranged GET requests into [RemoteMediaStream]s. */
internal class HttpMediaStreams {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * [request] sends a GET for the bytes from [position] on and passes the response to its argument.
     * Ktor ends a response with the block that received it, so a coroutine stays in that block until
     * the stream is closed.
     */
    suspend fun open(
        position: Long,
        request: suspend (serve: suspend (HttpResponse) -> Unit) -> Unit,
    ): RemoteMediaStream {
        val opened = CompletableDeferred<HttpStream>()
        val job = scope.launch {
            try {
                request { response -> serve(response, position, opened) }
            } catch (@Suppress("TooGenericExceptionCaught") error: Throwable) {
                opened.completeExceptionally(error)
            }
        }
        // After close() the coroutine never starts, so nothing in it can report the failure.
        job.invokeOnCompletion { cause ->
            opened.completeExceptionally(RemoteMediaException(RemoteFailure.UNREACHABLE, cause))
        }
        return try {
            opened.await().also { it.job = job }
        } catch (@Suppress("TooGenericExceptionCaught") error: Throwable) {
            job.cancel()
            throw error
        }
    }

    fun close() = scope.cancel()

    private suspend fun serve(response: HttpResponse, position: Long, opened: CompletableDeferred<HttpStream>) {
        val body: ByteReadChannel
        val total: Long
        when (response.status) {
            HttpStatusCode.PartialContent -> {
                body = response.bodyAsChannel()
                total = response.headers[HttpHeaders.ContentRange]?.substringAfterLast('/')?.toLongOrNull()
                    ?: response.contentLength()?.plus(position) ?: RemoteMediaStream.UNKNOWN_SIZE
            }
            // The server ignores ranges: read up to the position. Slow far into a file, but it plays.
            HttpStatusCode.OK -> {
                total = response.contentLength() ?: RemoteMediaStream.UNKNOWN_SIZE
                if (total in 0 until position) throw RemoteMediaException(RemoteFailure.OUT_OF_RANGE)
                body = response.bodyAsChannel().apply { discardExact(position) }
            }
            else -> throw response.status.toFailure()
        }
        opened.complete(HttpStream(body, total))
        awaitCancellation()
    }

    private class HttpStream(
        private val channel: ByteReadChannel,
        override val totalBytes: Long,
    ) : RemoteMediaStream {
        lateinit var job: Job

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = remoteCall {
            if (length == 0) 0 else runBlocking { channel.readAvailable(buffer, offset, length) }
        }

        override fun close() = job.cancel()
    }
}

internal fun HttpStatusCode.toFailure() = RemoteMediaException(
    when (this) {
        HttpStatusCode.Unauthorized -> RemoteFailure.AUTHENTICATION
        HttpStatusCode.Forbidden -> RemoteFailure.ACCESS_DENIED
        HttpStatusCode.NotFound, HttpStatusCode.Gone -> RemoteFailure.NOT_FOUND
        HttpStatusCode.RequestedRangeNotSatisfiable -> RemoteFailure.OUT_OF_RANGE
        else -> if (value >= SERVER_ERROR) RemoteFailure.UNREACHABLE else RemoteFailure.PROTOCOL
    },
)

private const val SERVER_ERROR = 500
