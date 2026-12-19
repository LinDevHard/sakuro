package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.player.Chapter
import com.rinwave.sakuro.core.player.Chapters
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_chapter_untitled
import com.rinwave.sakuro.feature.player.resources.player_chapters
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ChaptersSheet(
    chapters: List<Chapter>,
    positionMs: Long,
    onChapterSelected: (Chapter) -> Unit,
) {
    val current = Chapters.indexAt(chapters, positionMs)
    Surface(
        color = SakuroColors.SurfaceElevated,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .heightIn(max = 420.dp),
    ) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                stringResource(Res.string.player_chapters),
                style = MaterialTheme.typography.titleMedium,
                color = SakuroColors.TextPrimary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            chapters.forEachIndexed { index, chapter ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onChapterSelected(chapter) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        formatTime(chapter.startMs),
                        color = SakuroColors.TextMuted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        chapter.displayTitle(index),
                        color = if (index == current) SakuroColors.AccentSakura else SakuroColors.TextPrimary,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (index == current) {
                        Icon(Lucide.Check, null, tint = SakuroColors.AccentSakura, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun Chapter.displayTitle(index: Int): String =
    title.ifEmpty { stringResource(Res.string.player_chapter_untitled, index + 1) }
