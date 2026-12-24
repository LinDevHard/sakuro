package com.rinwave.sakuro.core.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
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
import com.rinwave.sakuro.core.designsystem.SakuroWordmark
import com.rinwave.sakuro.core.designsystem.sakuroTwilight
import com.rinwave.sakuro.core.ui.resources.Res
import com.rinwave.sakuro.core.ui.resources.home_folders
import com.rinwave.sakuro.core.ui.resources.home_network
import com.rinwave.sakuro.core.ui.resources.home_videos
import org.jetbrains.compose.resources.stringResource

/** The top-level sections of the app, in the order the dock shows them. */
enum class HomeSection { Videos, Folders, Network }

/**
 * The frame every [HomeSection] shares: the twilight glow, the top bar and the dock, which
 * turns into a side rail in wide or short windows. Sections live in different features and
 * replace one another without a transition, so only the [content] fades in and the frame
 * appears to stay in place.
 *
 * [content] is drawn behind the bars and gets their insets.
 */
@Composable
fun HomeScaffold(
    section: HomeSection,
    onSection: (HomeSection) -> Unit,
    /** Whether content has moved under the top bar, which then needs a backing. */
    isScrolled: () -> Boolean,
    navigationIcon: @Composable () -> Unit = {},
    title: @Composable () -> Unit = { SakuroWordmark() },
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val destinations = HomeSection.entries.map { entry ->
        SakuroDestination(entry.label(), entry.icon, entry == section) { onSection(entry) }
    }
    val useRail = usesRail()
    val sides = if (useRail) WindowInsetsSides.End else WindowInsetsSides.Horizontal
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entrance.animateTo(1f, tween(SakuroMotion.SelectionMillis)) }

    Row(Modifier.fillMaxSize().sakuroTwilight()) {
        if (useRail) SideRail(destinations)
        Scaffold(
            modifier = Modifier.weight(1f),
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + sides),
            containerColor = Color.Transparent,
            topBar = {
                HomeTopBar(
                    isScrolled,
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + sides),
                    navigationIcon,
                    title,
                    actions,
                )
            },
            bottomBar = { if (!useRail) BottomDock(destinations) },
        ) { padding ->
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = entrance.value }) { content(padding) }
        }
    }
}

/** An icon button of the [HomeScaffold] top bar. */
@Composable
fun HomeAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, label, tint = SakuroColors.TextPrimary, modifier = Modifier.size(22.dp))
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

@Composable
private fun SideRail(destinations: List<SakuroDestination>) {
    Box(
        Modifier.fillMaxHeight()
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
            .background(Brush.verticalGradient(listOf(Color.Transparent, SakuroColors.Background.copy(alpha = 0.9f))))
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            )
            .padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.sm),
        contentAlignment = Alignment.Center,
    ) { SakuroDock(destinations) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTopBar(
    isScrolled: () -> Boolean,
    insets: WindowInsets,
    navigationIcon: @Composable () -> Unit,
    title: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val currentIsScrolled by rememberUpdatedState(isScrolled)
    val scrolled by remember { derivedStateOf { currentIsScrolled() } }
    val container by animateColorAsState(
        SakuroColors.Background.copy(alpha = if (scrolled) 1f else 0f),
        tween(SakuroMotion.SelectionMillis),
    )
    TopAppBar(
        title = title,
        navigationIcon = navigationIcon,
        actions = actions,
        windowInsets = insets,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = container,
            titleContentColor = SakuroColors.TextPrimary,
        ),
    )
}
