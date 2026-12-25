package com.rinwave.sakuro.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Dp
import com.arkivanov.decompose.extensions.compose.stack.Children
import com.arkivanov.decompose.extensions.compose.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimation
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Network
import com.rinwave.sakuro.core.designsystem.SakuroBreakpoints
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroDestination
import com.rinwave.sakuro.core.designsystem.SakuroDock
import com.rinwave.sakuro.core.designsystem.SakuroMotion
import com.rinwave.sakuro.core.designsystem.SakuroRail
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.sakuroTwilight
import com.rinwave.sakuro.feature.library.LibraryScreen
import com.rinwave.sakuro.feature.network.NetworkScreen
import com.rinwave.sakuro.feature.settings.SupportInvitation
import com.rinwave.sakuro.shared.resources.Res
import com.rinwave.sakuro.shared.resources.home_folders
import com.rinwave.sakuro.shared.resources.home_network
import com.rinwave.sakuro.shared.resources.home_videos
import org.jetbrains.compose.resources.stringResource

/**
 * The frame around the main sections: the twilight glow and the dock, which turns into a side
 * rail in wide or short windows. It stays in place while the sections change inside it.
 */
@Composable
internal fun HomeScreen(component: HomeComponent) {
    val state by component.state.collectAsState()
    val destinations = HomeSection.entries.map { entry ->
        SakuroDestination(entry.label(), entry.icon, entry == state.section) { component.openSection(entry) }
    }
    val useRail = usesRail()
    val showRail = useRail && state.isDockVisible
    val showDock = !useRail && state.isDockVisible
    // The rail already keeps clear of its edge; the sections must not do it again.
    val railInsets = if (showRail) WindowInsets.safeDrawing.only(WindowInsetsSides.Start) else WindowInsets()

    Row(Modifier.fillMaxSize().sakuroTwilight().semantics { isTraversalGroup = true }) {
        AnimatedVisibility(
            showRail,
            enter = expandHorizontally(tween(SakuroMotion.PanelMillis)) + fadeIn(tween(SakuroMotion.PanelMillis)),
            exit = shrinkHorizontally(tween(SakuroMotion.PanelMillis)) + fadeOut(tween(SakuroMotion.PanelMillis)),
        ) { SideRail(destinations) }
        Scaffold(
            modifier = Modifier.weight(1f).consumeWindowInsets(railInsets),
            contentWindowInsets = WindowInsets(),
            containerColor = Color.Transparent,
            bottomBar = {
                AnimatedVisibility(
                    showDock,
                    enter = fadeIn(tween(SakuroMotion.PanelMillis)),
                    exit = fadeOut(tween(SakuroMotion.PanelMillis)),
                ) { BottomDock(destinations) }
            },
        ) { padding ->
            Box(Modifier.semantics { isTraversalGroup = true }) {
                Sections(component, padding.calculateBottomPadding())
            }
        }
    }
}

@Composable
private fun Sections(component: HomeComponent, bottomInset: Dp) {
    val stack by component.stack.subscribeAsState()
    if (stack.active.instance is HomeComponent.Child.Library) {
        SupportInvitation(component.reminders, component::openSupport)
    }
    Children(
        stack = component.stack,
        animation = stackAnimation(fade(tween(SakuroMotion.SelectionMillis))),
    ) { child ->
        when (val instance = child.instance) {
            is HomeComponent.Child.Library -> LibraryScreen(instance.component, bottomInset)
            is HomeComponent.Child.Network -> NetworkScreen(instance.component, bottomInset)
        }
    }
}

@Composable
private fun HomeSection.label(): String = stringResource(
    when (this) {
        HomeSection.Videos -> Res.string.home_videos
        HomeSection.Folders -> Res.string.home_folders
        HomeSection.Network -> Res.string.home_network
    },
)

private val HomeSection.icon: ImageVector
    get() = when (this) {
        HomeSection.Videos -> Lucide.Film
        HomeSection.Folders -> Lucide.Folder
        HomeSection.Network -> Lucide.Network
    }

/** Wide windows have room at the side, and short ones have none to spare at the bottom. */
@Composable
private fun usesRail(): Boolean {
    val window = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) {
        window.width.toDp() >= SakuroBreakpoints.mediumWidth || window.height.toDp() < SakuroBreakpoints.compactHeight
    }
}

/** A screen reader would otherwise reach the navigation only after the whole catalog. */
private fun Modifier.readBeforeContent(): Modifier = semantics {
    isTraversalGroup = true
    traversalIndex = -1f
}

@Composable
private fun SideRail(destinations: List<SakuroDestination>) {
    Box(
        Modifier.fillMaxHeight()
            .readBeforeContent()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
            )
            .padding(start = SakuroSpacing.sm),
        contentAlignment = Alignment.Center,
    ) { SakuroRail(destinations) }
}

@Composable
private fun BottomDock(destinations: List<SakuroDestination>) {
    Box(
        Modifier.fillMaxWidth()
            .readBeforeContent()
            .background(Brush.verticalGradient(listOf(Color.Transparent, SakuroColors.Background.copy(alpha = 0.9f))))
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            )
            .padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.sm),
        contentAlignment = Alignment.Center,
    ) { SakuroDock(destinations) }
}
