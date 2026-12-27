package com.rinwave.sakuro

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toAndroidRect
import androidx.lifecycle.lifecycleScope
import com.arkivanov.decompose.retainedComponent
import com.rinwave.sakuro.core.ui.PipActionReceiver
import com.rinwave.sakuro.core.ui.PipBridge
import com.rinwave.sakuro.core.ui.VideoSurfaceRenderer
import com.rinwave.sakuro.di.VideoSurfaceRenderers
import com.rinwave.sakuro.navigation.RootComponent
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

class MainActivity : ComponentActivity() {

    private lateinit var root: RootComponent
    private var incomingVideoJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Sakuro uses a dark palette even when Android is in light mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        val koin = GlobalContext.get()
        // The component tree, and with it the running player, outlives a recreated activity (language,
        // font size): playback goes on and only the views are built again. Never pass `this` in here.
        root = retainedComponent { RootComponent(it, koin.get()) }
        val renderers = koin.get<List<VideoSurfaceRenderer>>(VideoSurfaceRenderers)

        setContent {
            App(root, renderers)
        }

        if (savedInstanceState == null) {
            incomingVideoJob = handleIncomingVideo(intent) { uri, title, format ->
                root.openVideo(uri, title, streamFormat = format)
            }
        }

        // PiP when minimized during playback (docs/product/features.md §3.1):
        // on 12+ the system enters it itself (autoEnter), earlier — onUserLeaveHint.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            lifecycleScope.launch {
                PipBridge.request.collect { setPictureInPictureParams(buildPipParams(it)) }
            }
            // Swipe down in the player (docs/product/features.md §3): enter even when paused —
            // the user asked for it; outside the player screen the request is null and ignored.
            lifecycleScope.launch {
                PipBridge.enterRequests.collect {
                    val request = PipBridge.request.value ?: return@collect
                    // Throws when the user turned PiP off for the app in system settings.
                    if (!isInPictureInPictureMode) runCatching { enterPictureInPictureMode(buildPipParams(request)) }
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            val request = PipBridge.request.value
            if (request?.playing == true) {
                enterPictureInPictureMode(buildPipParams(request))
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PipBridge.onPipModeChanged(isInPictureInPictureMode)
    }

    private fun buildPipParams(request: PipBridge.Request?): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(pipAspectRatio(request))
            .setActions(buildPipActions(request))
            .setSourceRectHint(request?.videoBounds?.toAndroidRect())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(request?.playing == true)
        }
        return builder.build()
    }

    private fun buildPipActions(request: PipBridge.Request?): List<RemoteAction> {
        request ?: return emptyList()
        val iconRes = if (request.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val title = getString(if (request.playing) R.string.pip_pause else R.string.pip_play)
        val intent = Intent(this, PipActionReceiver::class.java).setAction(PipBridge.ACTION_PLAY_PAUSE)
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            PIP_ACTION_PLAY_PAUSE_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return listOf(
            RemoteAction(
                Icon.createWithResource(this, iconRes),
                title,
                title,
                pendingIntent,
            ),
        )
    }

    private fun pipAspectRatio(request: PipBridge.Request?): Rational {
        val width = request?.videoWidth ?: 0
        val height = request?.videoHeight ?: 0
        if (width <= 0 || height <= 0) return Rational(16, 9)
        // The system only accepts an aspect within 1:2.39..2.39:1.
        val ratio = width.toFloat() / height
        return when {
            ratio > MAX_PIP_RATIO -> Rational(239, 100)
            ratio < 1f / MAX_PIP_RATIO -> Rational(100, 239)
            else -> Rational(width, height)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingVideoJob?.cancel()
        incomingVideoJob = handleIncomingVideo(intent) { uri, title, format ->
            root.openVideo(uri, title, streamFormat = format)
        }
    }

    private companion object {
        const val MAX_PIP_RATIO = 2.39f
        const val PIP_ACTION_PLAY_PAUSE_REQUEST_CODE = 4001
    }
}
