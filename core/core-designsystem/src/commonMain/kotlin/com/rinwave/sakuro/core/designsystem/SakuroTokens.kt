package com.rinwave.sakuro.core.designsystem

import androidx.compose.ui.unit.dp

/** Layout rhythm. Sizes of glyphs, hit targets and windows are independent. */
object SakuroSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

object SakuroSize {
    val icon = 20.dp
    val toolbarIcon = 24.dp
    val touchTarget = 48.dp
    val hairline = 1.dp
}

object SakuroMotion {
    const val SelectionMillis = 180
    const val PanelMillis = 210
    const val PulseMillis = 750
    const val HudEnterMillis = 170
    const val HudExitMillis = 130
}
