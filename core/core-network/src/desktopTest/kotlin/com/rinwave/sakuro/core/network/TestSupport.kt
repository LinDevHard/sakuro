package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.model.RemoteMediaStream
import java.io.ByteArrayOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal val CONTENT = ByteArray(300_000) { (it * 31 % 251).toByte() }

internal fun RemoteMediaStream.readAllAndClose(): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(7_919)
    while (true) {
        val count = read(buffer, 3, buffer.size - 3)
        if (count < 0) break
        out.write(buffer, 3, count)
    }
    close()
    return out.toByteArray()
}

internal fun assertFailure(expected: RemoteFailure, block: () -> Unit): RemoteMediaException {
    val error = assertFailsWith<RemoteMediaException> { block() }
    assertEquals(expected, error.failure, error.stackTraceToString())
    return error
}
