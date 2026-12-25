package com.rinwave.sakuro.core.ui

import com.rinwave.sakuro.core.ui.resources.Res
import com.rinwave.sakuro.core.ui.resources.shared_local_network_allow
import com.rinwave.sakuro.core.ui.resources.shared_local_network_hint
import com.rinwave.sakuro.core.ui.resources.shared_local_network_title
import com.rinwave.sakuro.core.ui.resources.shared_minutes_left
import com.rinwave.sakuro.core.ui.resources.shared_subtitle_background
import com.rinwave.sakuro.core.ui.resources.shared_subtitle_font_size
import com.rinwave.sakuro.core.ui.resources.shared_subtitle_position
import com.rinwave.sakuro.core.ui.resources.shared_watched
import org.jetbrains.compose.resources.StringResource

/** App-specific texts that more than one feature shows. */
object SharedStrings {
    val localNetworkTitle: StringResource get() = Res.string.shared_local_network_title
    val localNetworkHint: StringResource get() = Res.string.shared_local_network_hint
    val localNetworkAllow: StringResource get() = Res.string.shared_local_network_allow
    val minutesLeft: StringResource get() = Res.string.shared_minutes_left
    val watched: StringResource get() = Res.string.shared_watched
    val subtitleFontSize: StringResource get() = Res.string.shared_subtitle_font_size
    val subtitleBackground: StringResource get() = Res.string.shared_subtitle_background
    val subtitlePosition: StringResource get() = Res.string.shared_subtitle_position
}
