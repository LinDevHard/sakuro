package com.rinwave.sakuro.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * One main section of the app: a top bar over content that scrolls behind it. The host around
 * it draws the background and the navigation; [bottomInset] is the height that navigation covers.
 *
 * [content] is drawn behind the bars and gets their insets.
 */
@Composable
fun SakuroSectionScaffold(
    bottomInset: Dp,
    /** Whether content has moved under the top bar, which then needs a backing. */
    isScrolled: () -> Boolean,
    navigationIcon: @Composable () -> Unit = {},
    title: @Composable () -> Unit = { SakuroWordmark() },
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.union(WindowInsets(bottom = bottomInset)),
        containerColor = Color.Transparent,
        topBar = { SectionTopBar(isScrolled, navigationIcon, title, actions) },
        content = content,
    )
}

/** An icon button of the [SakuroSectionScaffold] top bar. */
@Composable
fun SakuroBarAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, label, tint = SakuroColors.TextPrimary, modifier = Modifier.size(22.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionTopBar(
    isScrolled: () -> Boolean,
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
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = container,
            titleContentColor = SakuroColors.TextPrimary,
        ),
    )
}
