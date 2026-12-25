package com.rinwave.sakuro.core.network

import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Downloaded files in [folder]: `<id>.srt` holds a subtitle, `<sha256 of the media uri>-<id>` holds
 * its title and tells which video it was downloaded for.
 */
internal class SubtitleCache(private val folder: File) {

    fun has(id: Long): Boolean = subtitle(id).isFile

    fun save(id: Long, content: ByteArray) {
        folder.mkdirs()
        val temp = File.createTempFile("pending", ".tmp", folder)
        try {
            temp.writeBytes(content)
            if (!temp.renameTo(subtitle(id))) throw IOException("Cache write failed")
        } finally {
            temp.delete()
        }
    }

    fun link(id: Long, mediaUri: String, title: String): SubtitleFile {
        File(folder, "${mediaKey(mediaUri)}-$id").writeText(title)
        return SubtitleFile(uri = "file://" + subtitle(id).toURI().rawPath, title = title)
    }

    fun linkedTo(mediaUri: String): List<OnlineSubtitle> {
        val prefix = mediaKey(mediaUri) + "-"
        return folder.listFiles().orEmpty().mapNotNull { link ->
            if (!link.name.startsWith(prefix)) return@mapNotNull null
            val id = link.name.removePrefix(prefix).toLongOrNull()?.takeIf(::has) ?: return@mapNotNull null
            runCatching { OnlineSubtitle(id, link.readText()) }.getOrNull()
        }
    }

    fun all(): List<SubtitleDownload> {
        if (!folder.exists()) return emptyList()
        val entries = folder.listFiles() ?: throw IOException("Cannot read the cache")
        val links = entries.filter { it.isFile && LINK.matches(it.name) }.groupBy { it.name.substringAfterLast('-') }
        return entries
            .filter { it.isFile && it.extension == "srt" }
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file ->
                val id = file.nameWithoutExtension.toLongOrNull() ?: return@mapNotNull null
                val title = links["$id"]?.firstOrNull()?.readText() ?: file.name
                SubtitleDownload(id, title, file.length())
            }
    }

    /** Deletes what it can and fails if anything is left. */
    fun delete(ids: Collection<Long>) {
        val names = ids.map { "$it" }.toSet()
        val left = folder.listFiles().orEmpty()
            .filter { file ->
                (file.extension == "srt" && file.nameWithoutExtension in names) ||
                    (LINK.matches(file.name) && file.name.substringAfterLast('-') in names)
            }
            .filterNot { it.delete() }
        if (left.isNotEmpty()) throw IOException("Cannot delete ${left.size} files")
    }

    private fun subtitle(id: Long) = File(folder, "$id.srt")

    private fun mediaKey(uri: String) = MessageDigest.getInstance("SHA-256").digest(uri.encodeToByteArray())
        .joinToString("") { "%02x".format(it) }

    private companion object {
        val LINK = Regex("[a-f0-9]{64}-[0-9]+")
    }
}
