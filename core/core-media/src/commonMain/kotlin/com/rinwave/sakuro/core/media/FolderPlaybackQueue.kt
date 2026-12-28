package com.rinwave.sakuro.core.media

/** The videos before and after one in its folder; null at either end. */
data class FolderNeighbours(val previous: VideoItem? = null, val next: VideoItem? = null)

/** Natural title order within a known folder; navigation stops at either end. */
fun List<VideoItem>.neighboursOf(uri: String): FolderNeighbours {
    val current = firstOrNull { it.uri == uri } ?: return FolderNeighbours()
    // Looks for the closest title on each side; sorting a large folder costs far more.
    val (before, after) = folderOf(uri).filter { it.uri != uri }.partition { queueOrder.compare(it, current) < 0 }
    return FolderNeighbours(previous = before.maxWithOrNull(queueOrder), next = after.minWithOrNull(queueOrder))
}

/** The videos that share a known folder with the one at [uri], including it. */
internal fun List<VideoItem>.folderOf(uri: String): List<VideoItem> {
    val current = firstOrNull { it.uri == uri } ?: return emptyList()
    if (current.folderId.isBlank() && current.folderName.isBlank()) return emptyList()
    return filter { it.sharesFolderWith(current) }
}

private fun VideoItem.sharesFolderWith(other: VideoItem): Boolean =
    if (folderId.isNotBlank() || other.folderId.isNotBlank()) {
        folderId.isNotBlank() && folderId == other.folderId
    } else {
        folderName == other.folderName
    }

/** "Episode 2" before "Episode 10", ignoring case. */
val naturalTitleOrder: Comparator<String> =
    Comparator { a, b -> NaturalTitle(a).compareTo(NaturalTitle(b)) }

internal val queueOrder: Comparator<VideoItem> =
    compareBy<VideoItem, String>(naturalTitleOrder) { it.title }
        .thenBy { it.title }.thenBy { it.uri }.thenBy { it.id }

/** A title split once into text and digit runs, so that sorting many does not split them again and again. */
internal class NaturalTitle(title: String) : Comparable<NaturalTitle> {
    private val parts = TITLE_PARTS.findAll(title.lowercase()).map { it.value }.toList()

    /** Compare digit runs by significant length, avoiding overflow even for very long episode numbers. */
    override fun compareTo(other: NaturalTitle): Int {
        for (index in 0 until minOf(parts.size, other.parts.size)) {
            val a = parts[index]
            val b = other.parts[index]
            val result = if (a.first() in '0'..'9' && b.first() in '0'..'9') {
                compareDigitRuns(a, b)
            } else {
                a.compareTo(b)
            }
            if (result != 0) return result
        }
        return parts.size.compareTo(other.parts.size)
    }
}

private fun compareDigitRuns(left: String, right: String): Int {
    val a = left.trimStart('0')
    val b = right.trimStart('0')
    return a.length.compareTo(b.length).takeIf { it != 0 } ?: a.compareTo(b)
}

private val TITLE_PARTS = Regex("[0-9]+|[^0-9]+")
