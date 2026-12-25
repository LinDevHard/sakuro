package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.Composable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Composable
internal expect fun OnlineSubtitles(component: PlayerComponent)

@Composable
public expect fun rememberOpenSubtitlesSettings(): (() -> Unit)?

internal fun subtitleQuery(title: String): String {
    if ("://" in title) return ""
    return playbackTitle(title.substringAfterLast('/')).replace(Regex("(?i)\\.(mp4|mkv|avi|webm|m4v)$"), "")
        .replace(Regex("[._· ]+"), " ").trim()
}

@Serializable
private data class SearchResponse(val data: List<SearchEntry>)

@Serializable
private data class SearchEntry(val attributes: SubtitleAttributes)

@Serializable
private data class SubtitleAttributes(
    val files: List<OnlineFile> = emptyList(),
    @SerialName("hearing_impaired") val sdh: Boolean? = null,
    @SerialName("machine_translated") val machine: Boolean? = null,
)

@Serializable
internal data class OnlineFile(
    @SerialName("file_id") val id: Long,
    @SerialName("file_name") val name: String? = null,
    val sdh: Boolean? = null,
    val machine: Boolean? = null,
)

private val searchJson = Json { ignoreUnknownKeys = true }

internal fun subtitleResults(body: String): List<OnlineFile> =
    searchJson.decodeFromString<SearchResponse>(body).data
        .flatMap { (attributes) ->
            attributes.files.map { it.copy(sdh = attributes.sdh, machine = attributes.machine) }
        }.filter { it.id > 0 }.distinctBy { it.id }
