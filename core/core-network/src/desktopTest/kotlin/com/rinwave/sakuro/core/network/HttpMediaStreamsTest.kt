package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HttpMediaStreamsTest {

    /** The server may be edited (its client closed) right before a loader thread opens a file. */
    @Test
    fun openingAfterCloseFailsInsteadOfWaitingForever() = runBlocking {
        val streams = HttpMediaStreams()
        streams.close()

        val error = assertFailsWith<RemoteMediaException> {
            withTimeout(5_000) { streams.open(position = 0) { error("must not send a request") } }
        }

        assertEquals(RemoteFailure.UNREACHABLE, error.failure)
    }
}
