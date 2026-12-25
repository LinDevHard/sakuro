package com.rinwave.sakuro.feature.player

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import com.rinwave.sakuro.core.designsystem.SakuroMotion
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.feature.player.hud.HudLock
import com.rinwave.sakuro.feature.player.hud.HudPill
import com.rinwave.sakuro.feature.player.hud.HudSlot
import com.rinwave.sakuro.feature.player.hud.hudSpring
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_locked
import com.rinwave.sakuro.feature.player.resources.player_unlock
import com.rinwave.sakuro.feature.player.resources.player_unlock_show
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

private const val UNLOCK_HINT_MS = 2_500L

/** The touch lock: swallows every touch and offers the way out. */
@Composable
internal fun BoxScope.PlayerLockLayer(component: PlayerComponent, ui: PlayerScreenState, mode: PlayerScreenMode) {
    val lock by component.screenLockState.collectAsState()
    val timeouts = rememberPlayerTimeouts()
    var unlockHintVisible by remember { mutableStateOf(false) }
    LaunchedEffect(lock, timeouts.touchExploration) {
        unlockHintVisible = lock.locked
        val timeout = timeouts.controls(UNLOCK_HINT_MS)
        if (lock.locked && timeout != null) {
            delay(timeout)
            unlockHintVisible = false
        }
    }

    // The shackle closes once the button is on screen; later hints show it already closed.
    val shackle = remember { Animatable(if (lock.locked) 0f else 1f) }
    LaunchedEffect(lock.locked) {
        if (lock.locked) delay(SakuroMotion.HudEnterMillis.toLong())
        shackle.animateTo(if (lock.locked) 0f else 1f, hudSpring())
    }

    // Above the gesture layer, a locked screen swallows every touch (siblings below get none).
    if (mode.locked && !mode.inPip) {
        val lockedLabel = stringResource(Res.string.player_locked)
        val showUnlockLabel = stringResource(Res.string.player_unlock_show)
        Box(
            Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = lockedLabel
                    onClick(showUnlockLabel) {
                        component.onLockedInput()
                        true
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { component.onLockedInput() })
                },
        )
    }
    // Outside the locked branch, so the button can play its exit after unlocking.
    HudSlot(
        state = Unit.takeIf { unlockHintVisible && !mode.inPip },
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .align(Alignment.CenterStart)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = SakuroSpacing.sm),
    ) {
        HudPill(
            onClick = {
                if (mode.locked) {
                    component.unlockScreen()
                    ui.controlsVisible = true
                }
            },
        ) {
            HudLock { shackle.value }
            Text(stringResource(Res.string.player_unlock))
        }
    }
}
