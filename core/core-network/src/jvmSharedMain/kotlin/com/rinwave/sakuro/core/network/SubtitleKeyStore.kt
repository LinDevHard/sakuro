package com.rinwave.sakuro.core.network

import java.io.File
import java.io.IOException

/**
 * The OpenSubtitles API key in the [vault]. Up to 0.5.0 it was a plain-text [legacyFile], which
 * moves into the vault on the first read and is deleted only once the vault can return the key.
 */
internal class SubtitleKeyStore(private val vault: CredentialVault, private val legacyFile: File?) {

    fun read(): String {
        val legacy = legacyFile?.takeIf { it.isFile }?.let { runCatching { it.readText().trim() }.getOrNull() }
        if (legacy.isNullOrEmpty()) return vault.read(VAULT_ID).orEmpty()
        val moved = runCatching {
            vault.write(VAULT_ID, legacy)
            vault.read(VAULT_ID) == legacy
        }.getOrDefault(false)
        // A keystore that does not work must not cost the user the key: try again next time.
        if (moved) legacyFile.delete()
        return legacy
    }

    fun write(key: String) {
        vault.write(VAULT_ID, key)
        deleteLegacy()
    }

    fun delete() {
        vault.delete(VAULT_ID)
        deleteLegacy()
    }

    /** A file left behind would replace the current key on the next start. */
    private fun deleteLegacy() {
        if (legacyFile != null && legacyFile.exists() && !legacyFile.delete()) {
            throw IOException("Cannot delete the old key file")
        }
    }

    private companion object {
        /** Never a server id: those are random UUIDs. */
        const val VAULT_ID = "opensubtitles"
    }
}
