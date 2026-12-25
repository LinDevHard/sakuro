package com.rinwave.sakuro.core.ui

import kotlinx.coroutines.CompletableDeferred

/**
 * One system permission dialog at a time: callers that arrive while it is open share its answer.
 * Main thread only.
 */
internal class PermissionRequest(private val launchDialog: () -> Unit) {
    private var pending: CompletableDeferred<Boolean>? = null

    suspend fun await(): Boolean = (pending ?: open()).await()

    fun onResult(granted: Boolean) {
        val answered = pending
        pending = null
        answered?.complete(granted)
    }

    private fun open(): CompletableDeferred<Boolean> {
        val request = CompletableDeferred<Boolean>()
        pending = request
        runCatching(launchDialog).onFailure {
            pending = null
            throw it
        }
        return request
    }
}
