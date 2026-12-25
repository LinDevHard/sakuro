package com.rinwave.sakuro

import com.rinwave.sakuro.core.player.PlayerEngineFactory
import com.rinwave.sakuro.engine.fake.FakeEngineFactory

/** Debug builds offer the fake engine to work on the player UI without real playback. */
internal fun sandboxEngineFactories(): List<PlayerEngineFactory> = listOf(FakeEngineFactory())
