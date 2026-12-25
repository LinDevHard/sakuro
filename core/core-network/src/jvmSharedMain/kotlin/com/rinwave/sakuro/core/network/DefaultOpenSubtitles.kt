package com.rinwave.sakuro.core.network

import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URLEncoder

/**
 * The [OpenSubtitles] of every JVM target. [settings] keep the search language, [folder] the
 * downloads; [legacyKeyFile] is where versions up to 0.5.0 kept the key in plain text.
 */
fun openSubtitles(
    vault: CredentialVault,
    settings: Settings,
    folder: File,
    userAgent: String,
    legacyKeyFile: File? = null,
): OpenSubtitles = DefaultOpenSubtitles(
    SubtitleKeyStore(vault, legacyKeyFile), settings, SubtitleCache(folder), userAgent, HttpsSubtitleHttp,
)

internal class DefaultOpenSubtitles(
    private val keys: SubtitleKeyStore,
    private val settings: Settings,
    private val cache: SubtitleCache,
    private val userAgent: String,
    private val http: SubtitleHttp,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : OpenSubtitles {

    /** Lives in memory only: signing in again is needed after a restart. */
    private data class Session(val token: String? = null, val host: String = DEFAULT_HOST)

    @Serializable
    private data class LoginResponse(val token: String, @SerialName("base_url") val baseUrl: String? = null)

    @Serializable
    private data class DownloadResponse(val link: String, val remaining: Int? = null)

    private val keyLock = Mutex()

    @Volatile
    private var key = ""

    @Volatile
    private var session = Session()

    override val state: StateFlow<OpenSubtitlesState?>
        field = MutableStateFlow<OpenSubtitlesState?>(null)

    override suspend fun load() = keyLock.withLock {
        if (state.value != null) return@withLock
        key = call { keys.read() }
        state.value = OpenSubtitlesState(
            configured = key.isNotEmpty(),
            language = settings.getStringOrNull(KEY_LANGUAGE),
        )
    }

    override suspend fun saveKey(key: String) = replaceKey(key) { keys.write(key) }

    override suspend fun removeKey() = replaceKey("") { keys.delete() }

    private suspend fun replaceKey(value: String, store: () -> Unit) {
        load()
        keyLock.withLock {
            call(store)
            key = value
            signOut()
            state.update { it?.copy(configured = value.isNotEmpty()) }
        }
    }

    override fun selectLanguage(tag: String) {
        settings.putString(KEY_LANGUAGE, tag)
        state.update { it?.copy(language = tag) }
    }

    override suspend fun signIn(user: String, password: String) {
        load()
        val body = buildJsonObject {
            put("username", user)
            put("password", password)
        }
        val response = call { decode<LoginResponse>(callApi("login", "$body")) }
        // VIP accounts get their own host; the key and the token must not leave the service.
        val host = response.baseUrl.orEmpty().removePrefix("https://").substringBefore('/')
        session = Session(response.token, host.takeIf(SERVICE_HOST::matches) ?: DEFAULT_HOST)
        state.update { it?.copy(signedIn = true, remaining = null) }
    }

    override fun signOut() {
        session = Session()
        state.update { it?.copy(signedIn = false, remaining = null) }
    }

    override suspend fun search(query: String, language: String): List<OnlineSubtitle> {
        load()
        return call {
            parseSearchResults(callApi("subtitles?languages=$language&query=${encodeQuery(query)}").decodeToString())
        }
    }

    override suspend fun download(subtitle: OnlineSubtitle, mediaUri: String): SubtitleFile {
        load()
        val file = call {
            if (!cache.has(subtitle.id)) cache.save(subtitle.id, retrieve(subtitle.id))
            val name = subtitle.name?.substringAfterLast('/')?.substringBeforeLast('.')
            cache.link(subtitle.id, mediaUri, "${name ?: "OpenSubtitles #${subtitle.id}"}.srt")
        }
        downloadsChanged()
        return file
    }

    private fun retrieve(id: Long): ByteArray {
        if (key.isEmpty()) throw IOException("The cached file is gone and there is no key")
        val body = buildJsonObject {
            put("file_id", id)
            put("sub_format", "srt")
        }
        val response = decode<DownloadResponse>(callApi("download", "$body"))
        state.update { it?.copy(remaining = response.remaining?.takeIf { count -> count >= 0 }) }
        // The link points to another host, which must not see the key.
        val bytes = execute(
            SubtitleHttpRequest(response.link, mapOf("User-Agent" to userAgent), followRedirects = true),
        )
        if ("-->" !in bytes.decodeToString()) throw IOException("Invalid subtitle")
        return bytes
    }

    override suspend fun cached(mediaUri: String): List<OnlineSubtitle> = call { cache.linkedTo(mediaUri) }

    override suspend fun downloads(): List<SubtitleDownload> = call { cache.all() }

    override suspend fun delete(ids: Collection<Long>) = try {
        call { cache.delete(ids) }
    } finally {
        downloadsChanged()
    }

    private fun downloadsChanged() = state.update { it?.copy(downloadsRevision = it.downloadsRevision + 1) }

    private fun callApi(path: String, body: String? = null): ByteArray {
        val current = session
        val headers = buildMap {
            put("User-Agent", userAgent)
            put("Accept", "application/json")
            put("Api-Key", key)
            current.token?.let { put("Authorization", "Bearer $it") }
        }
        return execute(SubtitleHttpRequest("https://${current.host}/api/v1/$path", headers, body)) { status ->
            if (status == HTTP_UNAUTHORIZED) signOut()
            if (status == HTTP_NOT_ACCEPTABLE) state.update { it?.copy(remaining = 0) }
        }
    }

    private fun execute(request: SubtitleHttpRequest, onStatus: (Int) -> Unit = {}): ByteArray {
        require(URI(request.url).scheme == "https")
        val response = http.execute(request)
        onStatus(response.status)
        val failure = when (response.status) {
            in HTTP_SUCCESS -> return response.body
            HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> OpenSubtitlesFailure.DENIED
            HTTP_NOT_ACCEPTABLE, HTTP_TOO_MANY_REQUESTS -> OpenSubtitlesFailure.LIMIT
            else -> OpenSubtitlesFailure.FAILED
        }
        throw OpenSubtitlesException(failure)
    }

    private inline fun <reified T> decode(body: ByteArray): T =
        openSubtitlesJson.decodeFromString<T>(body.decodeToString())

    /** Network, disk, keystore and parsing errors all mean the same to the user. */
    private suspend fun <T> call(block: () -> T): T = withContext(io) {
        runCatching(block).getOrElse { error ->
            throw error as? OpenSubtitlesException ?: OpenSubtitlesException(OpenSubtitlesFailure.FAILED, error)
        }
    }

    /** The service redirects queries that are not in its own form: lower case, `+` for spaces. */
    private fun encodeQuery(query: String): String = UNRESERVED.entries.fold(
        URLEncoder.encode(query.lowercase(), "UTF-8"),
    ) { encoded, (code, char) -> encoded.replace(code, char) }

    private companion object {
        const val KEY_LANGUAGE = "language"
        const val DEFAULT_HOST = "api.opensubtitles.com"
        val SERVICE_HOST = Regex("[a-z0-9-]+[.]opensubtitles[.]com")
        val HTTP_SUCCESS = 200..299
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_FORBIDDEN = 403
        const val HTTP_NOT_ACCEPTABLE = 406
        const val HTTP_TOO_MANY_REQUESTS = 429

        /** Form encoding escapes these, a URI does not. */
        val UNRESERVED = mapOf("%21" to "!", "%27" to "'", "%28" to "(", "%29" to ")", "%7E" to "~")
    }
}
