package com.rinwave.sakuro.feature.network

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroMotion
import com.rinwave.sakuro.core.ui.rememberLocalNetworkAccess

@Composable
public fun NetworkScreen(component: NetworkComponent) {
    val browser by component.browser.collectAsState()
    val editor by component.editor.collectAsState()
    val localNetwork = rememberLocalNetworkAccess()
    LaunchedEffect(localNetwork.granted) { component.setLocalNetworkGranted(localNetwork.granted) }
    Box(
        Modifier.fillMaxSize().background(SakuroColors.Background)
            .background(
                Brush.verticalGradient(
                    0f to SakuroColors.Twilight.copy(alpha = 0.35f),
                    0.45f to Color.Transparent,
                ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        AnimatedContent(
            targetState = browser,
            transitionSpec = {
                fadeIn(tween(SakuroMotion.PanelMillis)) togetherWith fadeOut(tween(SakuroMotion.SelectionMillis))
            },
        ) { open ->
            Column(Modifier.fillMaxSize()) {
                if (open == null) {
                    NetworkHub(component, localNetwork)
                } else {
                    FolderBrowserPane(component, open, localNetwork)
                }
            }
        }
    }
    editor?.let { ServerEditorDialog(it, localNetwork, component::closeEditor) }
}
