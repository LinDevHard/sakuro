package com.rinwave.sakuro.feature.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.rinwave.sakuro.core.ui.ScreenOwnership

private val systemBarsOwnership = ScreenOwnership()

@Composable
internal actual fun ImmersiveMode(enabled: Boolean) {
    val view = LocalView.current
    val screen = remember { Any() }
    DisposableEffect(view) {
        systemBarsOwnership.claim(screen)
        onDispose {
            if (systemBarsOwnership.release(screen)) {
                view.systemBarsController()?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    // Declared after the claim: effects run in order.
    DisposableEffect(view, enabled) {
        if (systemBarsOwnership.isHeldBy(screen)) {
            view.systemBarsController()?.apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (enabled) {
                    hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        onDispose {}
    }
}

private fun View.systemBarsController(): WindowInsetsControllerCompat? =
    context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, this) }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal actual val supportsImmersiveMode: Boolean = true
