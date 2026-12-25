package com.rinwave.sakuro.engine.media3

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.RemoteMediaReader
import com.rinwave.sakuro.core.player.EngineFeature
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.PlayerEngineFactory

@OptIn(UnstableApi::class)
class Media3EngineFactory(
    private val context: Context,
    private val remoteMedia: RemoteMediaReader? = null,
    private val preferSoftwareAudio: () -> Boolean = { false },
    private val assSubtitles: () -> Boolean = { false },
) : PlayerEngineFactory {
    override val type = EngineType.MEDIA3
    override val features = EngineFeature.entries.toSet()
    override fun create(): PlayerEngine = Media3PlayerEngine(
        context.applicationContext, assSubtitles(), remoteMedia, preferSoftwareAudio(),
    )
}
