package com.rinwave.sakuro.core.ui

import androidx.compose.runtime.Composable

@Composable
actual fun rememberLocalNetworkAccess(): LocalNetworkAccess = AlwaysGranted

private object AlwaysGranted : LocalNetworkAccess {
    override val granted = true
    override fun ask(onResult: (granted: Boolean) -> Unit) = onResult(true)
    override fun allow(onGranted: () -> Unit) = onGranted()
}
