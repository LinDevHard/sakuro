package com.rinwave.sakuro.core.ui

import androidx.compose.runtime.Composable
import com.rinwave.sakuro.core.model.LocalHosts

/** Whether the app may reach devices on the local network. Android 17 and newer ask the user. */
interface LocalNetworkAccess {
    val granted: Boolean

    /** Shows the system's question when it still may, then reports the outcome. */
    fun ask(onResult: (granted: Boolean) -> Unit)

    /** For an explicit "allow" button: opens the app's settings once the system stops asking. */
    fun allow(onGranted: () -> Unit)
}

/**
 * Asks first when [host] looks local, then runs [action] whatever the answer: the attempt
 * itself explains what is wrong better than a silent refusal.
 */
fun LocalNetworkAccess.before(host: String?, action: () -> Unit) {
    if (granted || host == null || !LocalHosts.matches(host)) action() else ask { action() }
}

@Composable
expect fun rememberLocalNetworkAccess(): LocalNetworkAccess
