package com.rinwave.sakuro.core.network

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-GCM with a key that never leaves the Android Keystore. A backup restored on another device
 * carries only ciphertext it cannot read: [read] then returns null and the user signs in again.
 */
class KeystoreCredentialVault(context: Context) : CredentialVault {

    private val preferences = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun read(serverId: String): String? = runCatching {
        val stored = Base64.decode(preferences.getString(serverId, null) ?: return null, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, stored, 0, IV_BYTES))
        cipher.updateAAD(serverId.encodeToByteArray())
        cipher.doFinal(stored, IV_BYTES, stored.size - IV_BYTES).decodeToString()
    }.getOrNull()

    override fun write(serverId: String, password: String) {
        // The system may invalidate a key (a restored device, a broken keystore): start over with a new one.
        val stored = runCatching { encrypt(serverId, password) }.getOrElse {
            KeyStore.getInstance(PROVIDER).apply { load(null) }.deleteEntry(ALIAS)
            encrypt(serverId, password)
        }
        preferences.edit().putString(serverId, Base64.encodeToString(stored, Base64.NO_WRAP)).apply()
    }

    private fun encrypt(serverId: String, password: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(serverId.encodeToByteArray())
        return cipher.iv + cipher.doFinal(password.encodeToByteArray())
    }

    override fun delete(serverId: String) = preferences.edit().remove(serverId).apply()

    @Synchronized
    private fun key(): SecretKey {
        val keystore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (keystore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }

    private companion object {
        const val FILE = "network_credentials"
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "sakuro_network_credentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val IV_BYTES = 12
    }
}
