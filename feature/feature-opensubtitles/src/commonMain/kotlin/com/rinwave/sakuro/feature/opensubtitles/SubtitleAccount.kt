package com.rinwave.sakuro.feature.opensubtitles

import androidx.compose.ui.text.intl.Locale
import com.rinwave.sakuro.core.network.OpenSubtitles
import com.rinwave.sakuro.core.network.OpenSubtitlesException
import com.rinwave.sakuro.core.network.OpenSubtitlesFailure
import com.rinwave.sakuro.core.network.OpenSubtitlesState
import com.rinwave.sakuro.core.network.SubtitleDownload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The OpenSubtitles settings: API key, sign-in, search language and downloaded files. Used from
 * the player and from the app settings; [scope] decides how long its requests may run.
 */
public class SubtitleAccount internal constructor(
    internal val service: OpenSubtitles,
    private val scope: CoroutineScope,
    private val preferredLanguage: () -> String?,
    private val deviceLanguage: () -> String = ::systemLanguage,
) {
    internal data class State(
        val open: Boolean = false,
        val keyFailed: Boolean = false,
        val signingIn: Boolean = false,
        val signInFailure: OpenSubtitlesFailure? = null,
        val downloads: List<SubtitleDownload> = emptyList(),
        val downloadsBusy: Boolean = false,
        val downloadsFailed: Boolean = false,
    )

    internal val state: StateFlow<State>
        field = MutableStateFlow(State())

    private var signIn: Job? = null

    internal fun open() {
        state.value = State(open = true)
        scope.launch {
            attempt { service.load() }
            refreshDownloads()
        }
    }

    internal fun close() {
        signIn?.cancel()
        state.value = State()
    }

    internal fun language(service: OpenSubtitlesState?): String =
        selectedLanguage(service?.language, preferredLanguage(), deviceLanguage())

    internal fun selectLanguage(tag: String) = service.selectLanguage(tag)

    internal fun saveKey(key: String) = changeKey { service.saveKey(key) }

    internal fun removeKey() = changeKey { service.removeKey() }

    private fun changeKey(change: suspend () -> Unit) {
        scope.launch {
            val failure = attempt(change)
            state.update { it.copy(keyFailed = failure != null) }
        }
    }

    internal fun signIn(user: String, password: String) {
        if (state.value.signingIn) return
        state.update { it.copy(signingIn = true, signInFailure = null) }
        signIn = scope.launch {
            val failure = attempt { service.signIn(user, password) }
            state.update { it.copy(signingIn = false, signInFailure = failure) }
        }
    }

    internal fun signOut() = service.signOut()

    internal fun delete(files: List<SubtitleDownload>) {
        if (state.value.downloadsBusy) return
        state.update { it.copy(downloadsBusy = true) }
        scope.launch {
            val failure = attempt { service.delete(files.map { it.id }) }
            refreshDownloads()
            if (failure != null) state.update { it.copy(downloadsFailed = true) }
        }
    }

    private suspend fun refreshDownloads() {
        state.update { it.copy(downloadsBusy = true) }
        val failure = attempt {
            val files = service.downloads()
            state.update { it.copy(downloads = files) }
        }
        state.update { it.copy(downloadsBusy = false, downloadsFailed = failure != null) }
    }
}

/** Read once per request outside composition, so it does not need to follow changes. */
@Suppress("DEPRECATION")
private fun systemLanguage(): String = Locale.current.toLanguageTag()

/** Runs [block] and returns why the service failed, or null. */
internal suspend fun attempt(block: suspend () -> Unit): OpenSubtitlesFailure? = try {
    block()
    null
} catch (error: OpenSubtitlesException) {
    error.failure
}
