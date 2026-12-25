package com.rinwave.sakuro

import com.rinwave.sakuro.core.player.PlayerEngineFactory

/** Release builds ship only engines that play video. */
internal fun sandboxEngineFactories(): List<PlayerEngineFactory> = emptyList()
