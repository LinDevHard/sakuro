package com.rinwave.sakuro.core.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntRect
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Player → [com.rinwave.sakuro.MainActivity] bridge: the activity subscribes
 * to [request] (updates PictureInPictureParams / enters PiP from
 * onUserLeaveHint), enters PiP on [enterRequests] (the swipe-down gesture) and
 * writes to [isInPip] from onPictureInPictureModeChanged.
 */
object PipBridge {

    const val ACTION_PLAY_PAUSE = "com.rinwave.sakuro.action.PIP_PLAY_PAUSE"

    /** Player state for PiP; null — the player screen is not active and PiP is disallowed. */
    data class Request(
        val playing: Boolean,
        val videoWidth: Int,
        val videoHeight: Int,
        /** Where the picture is in the window; null — unknown, the whole window shrinks. */
        val videoBounds: IntRect? = null,
    )

    private val ownership = ScreenOwnership()

    val request: StateFlow<Request?>
        field = MutableStateFlow<Request?>(null)

    val isInPip: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val actions: SharedFlow<String>
        field = MutableSharedFlow<String>(extraBufferCapacity = 1)

    val enterRequests: SharedFlow<Unit>
        field = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** The player screen that entered last decides about PiP; see [ScreenOwnership]. */
    fun claim(screen: Any) = ownership.claim(screen)

    fun update(screen: Any, request: Request) {
        if (ownership.isHeldBy(screen)) this.request.value = request
    }

    fun release(screen: Any) {
        if (ownership.release(screen)) request.value = null
    }

    fun onPipModeChanged(inPip: Boolean) {
        isInPip.value = inPip
    }

    fun requestEnter() {
        enterRequests.tryEmit(Unit)
    }

    fun sendAction(action: String) {
        actions.tryEmit(action)
    }
}

@Composable
actual fun PipEffect(
    isPlaying: Boolean,
    videoWidth: Int,
    videoHeight: Int,
    videoBounds: IntRect?,
    onPlay: () -> Unit,
    onPause: () -> Unit,
) {
    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentOnPlay by rememberUpdatedState(onPlay)
    val currentOnPause by rememberUpdatedState(onPause)
    val screen = remember { Any() }
    DisposableEffect(screen) {
        PipBridge.claim(screen)
        onDispose { PipBridge.release(screen) }
    }
    LaunchedEffect(isPlaying, videoWidth, videoHeight, videoBounds) {
        PipBridge.update(screen, PipBridge.Request(isPlaying, videoWidth, videoHeight, videoBounds))
    }
    LaunchedEffect(Unit) {
        PipBridge.actions.collect { action ->
            if (action == PipBridge.ACTION_PLAY_PAUSE) {
                if (currentIsPlaying) currentOnPause() else currentOnPlay()
            }
        }
    }
}

@Composable
actual fun rememberIsInPip(): Boolean {
    val inPip by PipBridge.isInPip.collectAsState()
    return inPip
}

actual fun isInPipNow(): Boolean = PipBridge.isInPip.value

@Composable
actual fun rememberPipEntry(): (() -> Unit)? {
    val context = LocalContext.current
    return remember(context) {
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        if (supported) PipBridge::requestEnter else null
    }
}

class PipActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        PipBridge.sendAction(intent.action ?: return)
    }
}
