package com.rinwave.sakuro.core.network

import java.util.concurrent.ConcurrentHashMap

/** The desktop sandbox has no protected storage, so secrets last until it is closed. */
class InMemoryCredentialVault : CredentialVault {
    private val secrets = ConcurrentHashMap<String, String>()

    override fun read(id: String): String? = secrets[id]

    override fun write(id: String, secret: String) {
        secrets[id] = secret
    }

    override fun delete(id: String) {
        secrets.remove(id)
    }
}
