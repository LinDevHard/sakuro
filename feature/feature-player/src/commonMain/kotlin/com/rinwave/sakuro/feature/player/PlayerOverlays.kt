package com.rinwave.sakuro.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.designsystem.EclipseLoader
import com.rinwave.sakuro.core.designsystem.SakuroScrimLabel
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.announced
import com.rinwave.sakuro.core.model.DisplaySize
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.player.SkipSegments
import com.rinwave.sakuro.core.upscale.DisplayUpscaleLimit
import com.rinwave.sakuro.feature.player.controls.AutoUpscaleCard
import com.rinwave.sakuro.feature.player.controls.DoubleTapSeekOverlay
import com.rinwave.sakuro.feature.player.controls.ScreenshotNotice
import com.rinwave.sakuro.feature.player.controls.SkipSegmentButton
import com.rinwave.sakuro.feature.player.controls.UpNextCard
import com.rinwave.sakuro.feature.player.gestures.ZoomController
import com.rinwave.sakuro.feature.player.hud.PlayerHudHost
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.session_reconnecting
import com.rinwave.sakuro.feature.player.resources.session_waiting_network
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Short answers to what the user has just done: a key, a swipe, a double tap. */
@Composable
internal fun BoxScope.PlayerFeedback(
    component: PlayerComponent,
    ui: PlayerScreenState,
    mode: PlayerScreenMode,
    state: PlayerState,
    zoom: ZoomController,
    showsOriginal: Boolean,
    noticeShown: Boolean,
) {
    val speedBoost by component.playback.speedBoost.collectAsState()
    val longPressSpeed by component.settings.longPressSpeed.collectAsState()
    PlayerShortcutFeedback(
        feedback = ui.shortcutFeedback?.feedback?.takeIf { mode.acceptsShortcuts },
        modifier = Modifier.align(Alignment.TopEnd)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(top = 60.dp, end = SakuroSpacing.md, start = SakuroSpacing.md),
    )

    // Compact feedback sits top-center; level swipes use side rails near the gesture.
    if (!mode.inPip) {
        PlayerHudHost(
            gesture = ui.gestureHud,
            original = showsOriginal,
            speed = longPressSpeed.takeIf { speedBoost },
            zoom = zoom,
            belowNotice = noticeShown,
            previewUri = component.media.uri.takeUnless { component.isStreamed || state.isLive },
            chapters = state.chapters,
        )
    }

    // Double-tap seek feedback: side lens with ripples.
    if (!mode.inPip) {
        ui.doubleTapSeek?.let { seek ->
            DoubleTapSeekOverlay(
                forward = seek.forward,
                seconds = ((seek.totalMs + 500) / 1000).toInt().coerceAtLeast(1),
                rippleKey = seek.key,
                verticalFraction = seek.verticalFraction,
                modifier = Modifier
                    .align(if (seek.forward) Alignment.CenterEnd else Alignment.CenterStart)
                    .fillMaxWidth(0.45f),
            )
        }
    }
}

/** What the video itself offers: skipping an opening, the next video, a taken screenshot, an upscale. */
@Composable
internal fun BoxScope.PlayerOffers(
    component: PlayerComponent,
    ui: PlayerScreenState,
    mode: PlayerScreenMode,
    state: PlayerState,
    screenshots: PlayerScreenshots,
) {
    val skipSegment = SkipSegments.at(state.chapters, state.positionMs, state.durationMs)
        ?.takeIf { !state.isLive }
    if (skipSegment != null && mode.showsActions) {
        SkipSegmentButton(
            kind = skipSegment.kind,
            onClick = { component.skipSegment(skipSegment) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(end = SakuroSpacing.md, bottom = 96.dp),
        )
    }

    screenshots.result?.takeIf { !mode.locked && !mode.inPip }?.let { result ->
        ScreenshotNotice(
            result = result,
            onShare = screenshots::share,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 64.dp, start = SakuroSpacing.sm, end = SakuroSpacing.sm),
        )
    }

    val upNext by component.queue.upNext.collectAsState()
    upNext?.takeIf { mode.showsActions }?.let { next ->
        UpNextCard(
            title = next.video.title,
            secondsLeft = next.secondsLeft,
            onPlay = component.queue::playNext,
            onCancel = component.queue::cancelUpNext,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(end = SakuroSpacing.md, bottom = 96.dp),
        )
    }

    val offersAuto by component.upscale.offersAuto.collectAsState()
    val placeIsFree = upNext == null && skipSegment == null && mode.acceptsShortcuts
    if (offersAuto && placeIsFree && state.canGrowOn(ui.viewport)) {
        AutoUpscaleOffer(
            component.upscale,
            Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(end = SakuroSpacing.md, bottom = 96.dp),
        )
    }
}

/** On a [viewport] no larger than the video an upscale would only cost battery. */
internal fun PlayerState.canGrowOn(viewport: IntSize): Boolean =
    status == PlaybackStatus.READY && videoWidth > 0 && videoHeight > 0 &&
        DisplayUpscaleLimit.fitScale(videoWidth, videoHeight, DisplaySize(viewport.width, viewport.height)) >=
        DisplayUpscaleLimit.MIN_USEFUL_FACTOR

@Composable
private fun AutoUpscaleOffer(upscale: UpscaleSession, modifier: Modifier) {
    val timeouts = rememberPlayerTimeouts()
    LaunchedEffect(upscale) {
        upscale.onAutoOfferShown()
        delay(timeouts.notice(AUTO_OFFER_MS))
        upscale.closeAutoOffer()
    }
    AutoUpscaleCard(
        onAccept = { upscale.applyPreset(UpscaleSession.AUTO_PRESET_ID) },
        onDecline = upscale::closeAutoOffer,
        modifier = modifier,
    )
}

private const val AUTO_OFFER_MS = 15_000L

/** Why the picture is not there yet or not processed as asked, and the debug readout. */
@Composable
internal fun BoxScope.PlayerStatus(
    component: PlayerComponent,
    ui: PlayerScreenState,
    mode: PlayerScreenMode,
    state: PlayerState,
    showLoader: Boolean,
    notice: ProcessingNotice?,
) {
    val debugEnabled by component.settings.debugOverlay.collectAsState()

    // Buffering without controls shows the brand loader in the center.
    if (showLoader && !ui.controlsVisible && !mode.panelOpen) {
        EclipseLoader(Modifier.align(Alignment.Center))
    }

    // Network streams: say why the picture is stalled instead of an endless spinner.
    if (showLoader && state.reconnectAttempt > 0) {
        val message = if (state.waitingForNetwork) {
            stringResource(Res.string.session_waiting_network)
        } else {
            stringResource(Res.string.session_reconnecting, state.reconnectAttempt, state.maxReconnectAttempts)
        }
        SakuroScrimLabel(
            text = message,
            modifier = Modifier.align(Alignment.Center).padding(top = 120.dp).announced(message),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
        )
    }

    AnimatedVisibility(
        visible = notice != null && !mode.inPip && !mode.panelOpen,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(top = 64.dp, start = SakuroSpacing.sm, end = SakuroSpacing.sm),
    ) {
        notice?.let { ProcessingStatusBanner(it) }
    }

    if (debugEnabled && !mode.inPip && !mode.panelOpen) {
        DebugOverlay(
            component = component,
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = SakuroSpacing.sm, top = 64.dp),
        )
    }
}
