package com.drmusic.player.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import com.drmusic.player.R
import com.drmusic.player.domain.Song
import com.drmusic.player.ui.common.ArtworkImage
import com.drmusic.player.ui.common.LocalAppActions
import com.drmusic.player.ui.common.LocalBottomInset
import com.drmusic.player.ui.common.LocalCurrentMediaId
import com.drmusic.player.ui.common.SongRow
import com.drmusic.player.ui.common.formatDuration

/**
 * Detalle de una colección de canciones (álbum, artista, carpeta, género, playlist).
 * [headerActions] permite agregar botones extra (p. ej. editar playlist).
 */
@Composable
fun CollectionScreen(
    title: String,
    songs: List<Song>,
    icon: ImageVector? = null,
    showArtwork: Boolean = true,
    subtitle: String? = null,
    showTrackNumbers: Boolean = false,
    headerActions: @Composable () -> Unit = {},
    songTrailing: (@Composable (index: Int, song: Song) -> Unit)? = null,
    emptyContent: @Composable () -> Unit = { NoSongs() },
) {
    val actions = LocalAppActions.current
    val currentId = LocalCurrentMediaId.current
    val total = songs.sumOf { it.durationMs }
    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalBottomInset.current + 24.dp),
    ) {
        item(key = "header") {
            Box(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(primary.copy(alpha = 0.22f), bg))),
            ) {
                Column(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.fillMaxWidth()) {
                        IconButton(onClick = actions.back) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
                        }
                        Spacer(Modifier.weight(1f))
                        headerActions()
                    }
                    if (showArtwork && songs.isNotEmpty()) {
                        ArtworkImage(songs.first(), size = 200.dp, shape = MaterialTheme.shapes.large)
                    } else if (icon != null) {
                        IconTile(icon, size = 120.dp)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Text(
                        listOfNotNull(
                            subtitle,
                            pluralStringResource(R.plurals.songs_count, songs.size, songs.size),
                            formatDuration(total),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { actions.play(songs, 0) }, enabled = songs.isNotEmpty()) {
                            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.play), fontWeight = FontWeight.Bold)
                        }
                        FilledTonalButton(onClick = { actions.shuffle(songs) }, enabled = songs.isNotEmpty()) {
                            Icon(Icons.Rounded.Shuffle, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.shuffle), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        if (songs.isEmpty()) {
            item(key = "empty") { Box(Modifier.fillMaxWidth().height(320.dp)) { emptyContent() } }
        }
        itemsIndexed(songs, key = { i, s -> "$i-${s.id}" }) { i, song ->
            SongRow(
                song = song,
                isCurrent = song.mediaId == currentId,
                onClick = { actions.play(songs, i) },
                onMore = { actions.openSongMenu(song) },
                leading = if (showTrackNumbers) {
                    {
                        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                            Text(
                                if (song.track > 0) song.track.toString() else "–",
                                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else null,
                trailing = songTrailing?.let { t -> { t(i, song) } },
            )
        }
    }
}
