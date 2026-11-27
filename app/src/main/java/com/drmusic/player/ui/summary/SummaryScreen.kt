package com.drmusic.player.ui.summary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.drmusic.player.R
import com.drmusic.player.data.db.StatsDao
import com.drmusic.player.data.media.LibraryRepository
import com.drmusic.player.data.stats.ListeningStats
import com.drmusic.player.data.stats.ListeningStatsRepository
import com.drmusic.player.domain.RankedArtist
import com.drmusic.player.domain.RankedSong
import com.drmusic.player.domain.SummaryOps
import com.drmusic.player.ui.common.ArtworkImage
import com.drmusic.player.ui.common.LocalAppActions
import com.drmusic.player.ui.common.LocalBottomInset
import com.drmusic.player.ui.theme.LocalVisualizerPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.text.DateFormatSymbols
import javax.inject.Inject

data class SummaryState(
    val stats: ListeningStats = ListeningStats(0, 0, LongArray(ListeningStats.BUCKETS)),
    val totalPlays: Int = 0,
    val topSongs: List<RankedSong> = emptyList(),
    val topArtists: List<RankedArtist> = emptyList(),
)

@HiltViewModel
class SummaryViewModel @Inject constructor(
    stats: StatsDao,
    listening: ListeningStatsRepository,
    library: LibraryRepository,
) : ViewModel() {
    val state: StateFlow<SummaryState> = combine(stats.observeCounts(), listening.stats, library.songs) { counts, ls, songs ->
        val pairs = counts.map { it.mediaId to it.playCount }
        SummaryState(
            stats = ls,
            totalPlays = pairs.sumOf { it.second },
            topSongs = SummaryOps.topSongs(pairs, songs),
            topArtists = SummaryOps.topArtists(pairs, songs),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SummaryState())
}

@Composable
fun SummaryScreen(vm: SummaryViewModel = hiltViewModel()) {
    val actions = LocalAppActions.current
    val s by vm.state.collectAsStateWithLifecycle()
    val (h, m) = SummaryOps.formatHours(s.stats.totalMs)
    val dayNames = DateFormatSymbols.getInstance().weekdays // índice 1 = domingo

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(bottom = LocalBottomInset.current + 24.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = actions.back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                Text(stringResource(R.string.summary_title), style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(stringResource(R.string.summary_time), stringResource(R.string.summary_hours, h, m), Modifier.weight(1f))
                StatCard(stringResource(R.string.summary_plays), s.totalPlays.toString(), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(
                    stringResource(R.string.summary_fav_day),
                    s.stats.favoriteDay?.let { dayNames[it + 1].replaceFirstChar(Char::uppercase) } ?: "—",
                    Modifier.weight(1f),
                )
                StatCard(
                    stringResource(R.string.summary_fav_hour),
                    s.stats.favoriteHour?.let { "%02d:00–%02d:00".format(it, (it + 1) % 24) } ?: "—",
                    Modifier.weight(1f),
                )
            }
        }
        item {
            Text(
                stringResource(R.string.summary_by_hour), style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 8.dp),
            )
            HourChart(s.stats.byHour, Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 16.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                listOf("0h", "6h", "12h", "18h", "23h").forEachIndexed { i, label ->
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (i < 4) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (s.topSongs.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.summary_empty), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp),
                )
            }
        } else {
            item { Section(R.string.summary_top_songs) }
            itemsIndexed(s.topSongs, key = { _, r -> "s" + r.song.id }) { i, r ->
                RankRow(i + 1, r.song.title, r.song.artist, r.plays) { ArtworkImage(r.song, size = 48.dp) }
            }
            item { Section(R.string.summary_top_artists) }
            itemsIndexed(s.topArtists, key = { _, r -> "a" + r.name }) { i, r ->
                RankRow(i + 1, r.name, null, r.plays) { ArtworkImage(r.cover, size = 48.dp, shape = CircleShape) }
            }
        }
    }
}

@Composable
private fun Section(title: Int) = Text(
    stringResource(title), style = MaterialTheme.typography.titleMedium,
    modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 4.dp),
)

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier) {
    val brush = Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f), MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f)))
    Column(modifier.clip(MaterialTheme.shapes.medium).background(brush).padding(16.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RankRow(rank: Int, title: String, subtitle: String?, plays: Int, leading: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            rank.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(32.dp),
        )
        leading()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(
                subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            pluralStringResource(R.plurals.plays_count, plays, plays), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 24 barras con la paleta del visualizador. */
@Composable
private fun HourChart(byHour: LongArray, modifier: Modifier) {
    val palette = LocalVisualizerPalette.current
    val max = (byHour.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Canvas(modifier) {
        val w = size.width / 24
        for (i in 0 until 24) {
            val f = byHour[i].toFloat() / max
            val h = (f * size.height).coerceAtLeast(3f)
            drawRoundRect(
                palette.barColor((f * 255).toInt()),
                topLeft = Offset(i * w + 2f, size.height - h),
                size = Size(w - 4f, h),
                cornerRadius = CornerRadius(4f, 4f),
            )
        }
    }
}
