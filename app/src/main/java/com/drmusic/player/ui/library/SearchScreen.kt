package com.drmusic.player.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.R
import com.drmusic.player.ui.common.ArtworkImage
import com.drmusic.player.ui.common.EmptyState
import com.drmusic.player.ui.common.LocalAppActions
import com.drmusic.player.ui.common.LocalBottomInset
import com.drmusic.player.ui.common.LocalCurrentMediaId
import com.drmusic.player.ui.common.SongRow

@Composable
fun SearchScreen(vm: LibraryViewModel) {
    val actions = LocalAppActions.current
    val currentId = LocalCurrentMediaId.current
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.search.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = actions.back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            TextField(
                value = query,
                onValueChange = { vm.query.value = it },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { vm.query.value = "" }) { Icon(Icons.Rounded.Close, null) }
                },
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
        }
        val empty = results.songs.isEmpty() && results.albums.isEmpty() && results.artists.isEmpty()
        if (query.isNotBlank() && empty) {
            EmptyState(Icons.Rounded.SearchOff, stringResource(R.string.search_no_results), query)
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomInset.current + 16.dp)) {
            if (results.artists.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.tab_artists)) }
                items(results.artists, key = { "ar-" + it.name }) { a ->
                    CollectionRow(a.name, pluralStringResource(R.plurals.songs_count, a.songs.size, a.songs.size), { actions.openArtist(a.name) }) {
                        ArtworkImage(a.songs.first(), size = 48.dp, shape = CircleShape)
                    }
                }
            }
            if (results.albums.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.tab_albums)) }
                items(results.albums, key = { "al-" + it.id }) { al ->
                    CollectionRow(al.title, al.artist, { actions.openAlbum(al.id) }) { ArtworkImage(al.coverSong, size = 48.dp) }
                }
            }
            if (results.songs.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.tab_songs)) }
                items(results.songs, key = { "s-" + it.id }) { s ->
                    SongRow(s, s.mediaId == currentId, { actions.play(results.songs, results.songs.indexOf(s)) }, { actions.openSongMenu(s) })
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}
