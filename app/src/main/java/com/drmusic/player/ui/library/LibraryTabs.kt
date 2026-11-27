package com.drmusic.player.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drmusic.player.R
import com.drmusic.player.domain.Album
import com.drmusic.player.domain.SongSort
import com.drmusic.player.ui.common.ArtworkImage
import com.drmusic.player.ui.common.EmptyState
import com.drmusic.player.ui.common.LocalAppActions
import com.drmusic.player.ui.common.LocalBottomInset
import com.drmusic.player.ui.common.LocalCurrentMediaId
import com.drmusic.player.ui.common.SongRow

@Composable
private fun listPadding() = PaddingValues(top = 4.dp, bottom = LocalBottomInset.current + 16.dp)

@Composable
fun NoSongs() = EmptyState(
    Icons.Rounded.MusicOff,
    stringResource(R.string.empty_library_title),
    stringResource(R.string.empty_library_body),
)

@Composable
fun SongsTab(state: LibraryState, onSort: (SongSort, Boolean) -> Unit) {
    val actions = LocalAppActions.current
    val currentId = LocalCurrentMediaId.current
    if (state.loaded && state.songs.isEmpty()) { NoSongs(); return }
    val listState = rememberLazyListState()
    // Barra A–Z: solo tiene sentido ordenando por título o artista, de la A a la Z
    val alphabetical = !state.descending && (state.sort == SongSort.TITLE || state.sort == SongSort.ARTIST)
    val keys = remember(state.songs, state.sort) {
        state.songs.map { indexLetter(if (state.sort == SongSort.ARTIST) it.artist else it.title) }
    }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = listPadding()) {
        item(key = "header") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = { actions.shuffle(state.songs) }, enabled = state.songs.isNotEmpty()) {
                    Icon(Icons.Rounded.Shuffle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.shuffle_all), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    pluralStringResource(R.plurals.songs_count, state.songs.size, state.songs.size),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SortMenu(state.sort, state.descending, onSort)
            }
        }
        items(state.songs, key = { it.id }) { song ->
            SongRow(
                song = song,
                isCurrent = song.mediaId == currentId,
                onClick = { actions.play(state.songs, state.songs.indexOf(song)) },
                onMore = { actions.openSongMenu(song) },
                modifier = Modifier.animateItem().padding(end = if (alphabetical) 20.dp else 0.dp),
            )
        }
    }
        if (alphabetical && state.songs.size > 30) {
            FastScroller(
                listState, keys, headerItems = 1,
                Modifier.align(Alignment.CenterEnd).padding(top = 56.dp, bottom = LocalBottomInset.current),
            )
        }
    }
}

@Composable
private fun SortMenu(sort: SongSort, desc: Boolean, onSort: (SongSort, Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.sort)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(
                SongSort.TITLE to R.string.sort_title,
                SongSort.ARTIST to R.string.sort_artist,
                SongSort.DATE_ADDED to R.string.sort_date,
                SongSort.DURATION to R.string.sort_duration,
            ).forEach { (s, label) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = { onSort(s, desc); open = false },
                    trailingIcon = { if (s == sort) Icon(Icons.Rounded.Check, null) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sort_descending)) },
                onClick = { onSort(sort, !desc); open = false },
                trailingIcon = { if (desc) Icon(Icons.Rounded.Check, null) },
            )
        }
    }
}

@Composable
fun AlbumsTab(albums: List<Album>) {
    val actions = LocalAppActions.current
    if (albums.isEmpty()) { NoSongs(); return }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(156.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LocalBottomInset.current + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(albums, key = { it.id }) { album ->
            Column(Modifier.clip(MaterialTheme.shapes.medium).clickable { actions.openAlbum(album.id) }) {
                ArtworkImage(album.coverSong, Modifier.fillMaxWidth().aspectRatio(1f), size = null, shape = MaterialTheme.shapes.medium)
                Spacer(Modifier.size(8.dp))
                Text(album.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    album.artist, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Fila genérica de colección (artista, carpeta, género). */
@Composable
fun CollectionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ArtistsTab(state: LibraryState) {
    val actions = LocalAppActions.current
    if (state.artists.isEmpty()) { NoSongs(); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding()) {
        items(state.artists, key = { it.name }) { artist ->
            CollectionRow(
                title = artist.name,
                subtitle = pluralStringResource(R.plurals.albums_count, artist.albumCount, artist.albumCount) + " · " +
                    pluralStringResource(R.plurals.songs_count, artist.songs.size, artist.songs.size),
                onClick = { actions.openArtist(artist.name) },
            ) { ArtworkImage(artist.songs.first(), size = 56.dp, shape = CircleShape) }
        }
    }
}

@Composable
fun FoldersTab(state: LibraryState) {
    val actions = LocalAppActions.current
    if (state.folders.isEmpty()) { NoSongs(); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding()) {
        items(state.folders, key = { it.path }) { folder ->
            CollectionRow(
                title = folder.name,
                subtitle = pluralStringResource(R.plurals.songs_count, folder.songs.size, folder.songs.size) + " · " + folder.path,
                onClick = { actions.openFolder(folder.path) },
            ) { IconTile(Icons.Rounded.Folder) }
        }
    }
}

@Composable
fun GenresTab(state: LibraryState) {
    val actions = LocalAppActions.current
    if (state.genres.isEmpty()) { NoSongs(); return }
    val palette = listOf(
        MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.tertiary,
    )
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LocalBottomInset.current + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(state.genres, key = { it.name }) { genre ->
            val c = palette[(genre.name.hashCode() and 0x7fffffff) % palette.size]
            Box(
                Modifier
                    .aspectRatio(1.7f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(Brush.linearGradient(listOf(c.copy(alpha = 0.85f), c.copy(alpha = 0.35f))))
                    .clickable { actions.openGenre(genre.name) }
                    .padding(14.dp),
            ) {
                Text(
                    genre.name, style = MaterialTheme.typography.titleMedium, color = Color.White,
                    fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    pluralStringResource(R.plurals.songs_count, genre.songs.size, genre.songs.size),
                    style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
    }
}

@Composable
fun IconTile(icon: androidx.compose.ui.graphics.vector.ImageVector, size: androidx.compose.ui.unit.Dp = 56.dp) {
    Box(
        Modifier.size(size).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) }
}
