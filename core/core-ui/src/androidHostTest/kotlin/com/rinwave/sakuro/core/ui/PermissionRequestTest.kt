package com.rinwave.sakuro.core.ui

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PermissionRequestTest {

    @Test
    fun callersDuringOneDialogShareItsAnswer() = runBlocking {
        var dialogs = 0
        val request = PermissionRequest { dialogs++ }
        val first = async(start = CoroutineStart.UNDISPATCHED) { request.await() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { request.await() }

        request.onResult(true)

        withTimeout(5_000) { assertEquals(listOf(true, true), listOf(first.await(), second.await())) }
        assertEquals(1, dialogs)
    }

    @Test
    fun asksAgainAfterAnAnswer() = runBlocking {
        val answers = ArrayDeque(listOf(false, true))
        lateinit var request: PermissionRequest
        request = PermissionRequest { request.onResult(answers.removeFirst()) }

        assertEquals(listOf(false, true), listOf(request.await(), request.await()))
    }

    @Test
    fun aDialogThatCannotOpenDoesNotBlockTheNextOne() = runBlocking {
        var broken = true
        lateinit var request: PermissionRequest
        request = PermissionRequest { if (broken) error("no activity") else request.onResult(true) }
        assertFailsWith<IllegalStateException> { request.await() }
        broken = false

        assertTrue(withTimeout(5_000) { request.await() })
    }
}
