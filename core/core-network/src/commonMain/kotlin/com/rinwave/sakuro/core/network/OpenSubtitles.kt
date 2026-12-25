package com.rinwave.sakuro.core.network

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The OpenSubtitles account and downloads. One instance serves the whole app, so the player and
 * the settings share the session. Suspending calls fail with [OpenSubtitlesException].
 */
interface OpenSubtitles {
    /** Null until [load] has read the saved API key. */
    val state: StateFlow<OpenSubtitlesState?>

    suspend fun load()

    /** Replaces the API key and ends the session. */
    suspend fun saveKey(key: String)

    suspend fun removeKey()

    fun selectLanguage(tag: String)

    suspend fun signIn(user: String, password: String)

    fun signOut()

    suspend fun search(query: String, language: String): List<OnlineSubtitle>

    /** Fetches the file unless it is already on the device, and remembers it for [mediaUri]. */
    suspend fun download(subtitle: OnlineSubtitle, mediaUri: String): SubtitleFile

    /** What was downloaded for [mediaUri] before; works without an API key. */
    suspend fun cached(mediaUri: String): List<OnlineSubtitle>

    /** Every downloaded file, the newest first. */
    suspend fun downloads(): List<SubtitleDownload>

    suspend fun delete(ids: Collection<Long>)
}

data class OpenSubtitlesState(
    /** An API key is saved. */
    val configured: Boolean = false,
    val signedIn: Boolean = false,
    /** Downloads left today, once the service has told. */
    val remaining: Int? = null,
    /** The chosen search language, if any. */
    val language: String? = null,
    /** Grows whenever the downloaded files change. */
    val downloadsRevision: Int = 0,
)

@Serializable
data class OnlineSubtitle(
    @SerialName("file_id") val id: Long,
    @SerialName("file_name") val name: String? = null,
    val sdh: Boolean? = null,
    val machine: Boolean? = null,
)

data class SubtitleFile(val uri: String, val title: String)

data class SubtitleDownload(val id: Long, val title: String, val bytes: Long)

enum class OpenSubtitlesFailure {
    /** The key or the session is not accepted. */
    DENIED,

    /** Too many requests or no downloads left today. */
    LIMIT,

    /** Anything else: no network, a broken answer, no space. */
    FAILED,
}

class OpenSubtitlesException(
    val failure: OpenSubtitlesFailure,
    cause: Throwable? = null,
) : Exception(failure.name, cause)

@Serializable
private data class SearchResponse(val data: List<SearchEntry>)

@Serializable
private data class SearchEntry(val attributes: SubtitleAttributes)

@Serializable
private data class SubtitleAttributes(
    val files: List<OnlineSubtitle> = emptyList(),
    @SerialName("hearing_impaired") val sdh: Boolean? = null,
    @SerialName("machine_translated") val machine: Boolean? = null,
)

internal val openSubtitlesJson = Json { ignoreUnknownKeys = true }

internal fun parseSearchResults(body: String): List<OnlineSubtitle> =
    openSubtitlesJson.decodeFromString<SearchResponse>(body).data
        .flatMap { (attributes) ->
            attributes.files.map { it.copy(sdh = attributes.sdh, machine = attributes.machine) }
        }.filter { it.id > 0 }.distinctBy { it.id }
