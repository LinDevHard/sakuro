package com.rinwave.sakuro.core.network

import java.util.concurrent.ConcurrentHashMap

/** The desktop sandbox has no protected storage, so passwords last until it is closed. */
class InMemoryCredentialVault : CredentialVault {
    private val passwords = ConcurrentHashMap<String, String>()

    override fun read(serverId: String): String? = passwords[serverId]

    override fun write(serverId: String, password: String) {
        passwords[serverId] = password
    }

    override fun delete(serverId: String) {
        passwords.remove(serverId)
    }
}
