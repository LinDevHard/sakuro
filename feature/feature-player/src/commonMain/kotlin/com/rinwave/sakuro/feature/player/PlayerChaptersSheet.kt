package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.Composable
import com.rinwave.sakuro.core.designsystem.SakuroChoice
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.player.Chapter
import com.rinwave.sakuro.core.player.Chapters
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_chapter_untitled
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ChapterOptions(
    chapters: List<Chapter>,
    positionMs: Long,
    onChapterSelected: (Chapter) -> Unit,
) {
    val current = Chapters.indexAt(chapters, positionMs)
    chapters.forEachIndexed { index, chapter ->
        SakuroChoice(chapter.displayTitle(index), index == current, formatTime(chapter.startMs)) {
            onChapterSelected(chapter)
        }
    }
}

@Composable
internal fun Chapter.displayTitle(index: Int): String =
    title.ifEmpty { stringResource(Res.string.player_chapter_untitled, index + 1) }
