package com.drmusic.player.ui.playlists

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.R
import com.drmusic.player.data.playlist.PlaylistInfo
import com.drmusic.player.data.playlist.SmartList
import com.drmusic.player.domain.Song
import com.drmusic.player.ui.common.ArtworkImage
import com.drmusic.player.ui.common.LocalAppActions
import com.drmusic.player.ui.common.LocalBottomInset
import com.drmusic.player.ui.common.SongRow
import com.drmusic.player.ui.library.CollectionScreen
import com.drmusic.player.ui.library.IconTile
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
private fun PlaylistToasts(vm: PlaylistsViewModel) {
    val context = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val actions = LocalAppActions.current
    LaunchedEffect(vm, res) {
        vm.events.collect { e ->
            val msg = when (e) {
                is PlaylistEvent.Added -> res.getQuantityString(R.plurals.added_to_playlist, e.count, e.count, e.name)
                PlaylistEvent.Exported -> res.getString(R.string.playlist_exported)
                PlaylistEvent.Failed -> res.getString(R.string.error_generic)
                is PlaylistEvent.Imported -> {
                    actions.openPlaylist(e.id)
                    res.getString(R.string.playlist_imported, e.found, e.total)
                }
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }
}

private data class SmartCard(val list: SmartList, val label: Int, val icon: ImageVector)

private val smartCards = listOf(
    SmartCard(SmartList.FAVORITES, R.string.smart_favorites, Icons.Rounded.Favorite),
    SmartCard(SmartList.MOST_PLAYED, R.string.smart_most_played, Icons.AutoMirrored.Rounded.TrendingUp),
    SmartCard(SmartList.RECENTLY_ADDED, R.string.smart_recent, Icons.Rounded.NewReleases),
    SmartCard(SmartList.HISTORY, R.string.smart_history, Icons.Rounded.History),
)

@Composable
fun PlaylistsTab(vm: PlaylistsViewModel = hiltViewModel()) {
    val actions = LocalAppActions.current
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.import(it, "Playlist") }
    }
    val defaultName = stringResource(R.string.new_playlist)
    PlaylistToasts(vm)

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LocalBottomInset.current + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(smartCards, key = { "smart" + it.list.id }) { card ->
            val c1 = MaterialTheme.colorScheme.primary
            val c2 = MaterialTheme.colorScheme.tertiary
            Row(
                Modifier.clip(MaterialTheme.shapes.medium)
                    .background(Brush.linearGradient(listOf(c1.copy(alpha = 0.3f), c2.copy(alpha = 0.15f))))
                    .clickable { actions.openPlaylist(card.list.id) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(card.icon, null, tint = c1)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(card.label), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        item(key = "actions", span = { GridItemSpan(maxLineSpan) }) { Column {
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(onClick = { creating = true }) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.new_playlist), fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/vnd.apple.mpegurl", "*/*")) }) {
                    Icon(Icons.Rounded.FileDownload, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.import_m3u))
                }
            }
            FilledTonalButton(onClick = actions.openSummary, modifier = Modifier.padding(bottom = 8.dp)) {
                Icon(Icons.AutoMirrored.Rounded.TrendingUp, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.summary_title), fontWeight = FontWeight.Bold)
            }
        } }
        items(playlists, key = { "p" + it.id }) { p ->
            Column(Modifier.clip(MaterialTheme.shapes.medium).clickable { actions.openPlaylist(p.id) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                    if (p.cover != null) ArtworkImage(p.cover, Modifier.fillMaxSize(), size = null, shape = MaterialTheme.shapes.medium)
                    else Box(Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    pluralStringResource(R.plurals.songs_count, p.songCount, p.songCount),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (creating) NameDialog(R.string.new_playlist, defaultName, onDismiss = { creating = false }) { vm.create(it); creating = false }
}

@Composable
fun NameDialog(title: Int, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.name)) }) },
        confirmButton = { TextButton(onClick = { onConfirm(name.trim()) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun PlaylistScreen(id: Long, vm: PlaylistsViewModel = hiltViewModel()) {
    val actions = LocalAppActions.current
    val smart = SmartList.of(id)
    val songs by remember(id) { vm.songs(id) }.collectAsState(initial = emptyList())
    val storedName by remember(id) { vm.name(id) }.collectAsState(initial = null)
    val title = when (smart) {
        SmartList.FAVORITES -> stringResource(R.string.smart_favorites)
        SmartList.MOST_PLAYED -> stringResource(R.string.smart_most_played)
        SmartList.RECENTLY_ADDED -> stringResource(R.string.smart_recent)
        SmartList.HISTORY -> stringResource(R.string.smart_history)
        null -> storedName.orEmpty()
    }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        uri?.let { vm.export(id, it) }
    }
    PlaylistToasts(vm)
    val context = LocalContext.current
    val removedText = stringResource(R.string.removed_from_playlist)

    CollectionScreen(
        title = title,
        songs = songs,
        icon = smartCards.firstOrNull { it.list == smart }?.icon ?: Icons.AutoMirrored.Rounded.QueueMusic,
        showArtwork = smart == null || smart == SmartList.RECENTLY_ADDED,
        // En playlists propias: botón para quitar cada canción (no borra el archivo)
        songTrailing = if (smart == null) { i, s ->
            Row {
                IconButton(onClick = {
                    vm.removeAt(id, i)
                    Toast.makeText(context, removedText, Toast.LENGTH_SHORT).show()
                }) { Icon(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.remove_from_playlist), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton(onClick = { actions.openSongMenu(s) }) {
                    Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_options), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else null,
        headerActions = {
            // Editar playlist a la vista: reordenar y quitar canciones
            if (smart == null) IconButton(onClick = { editing = true }) { Icon(Icons.Rounded.Edit, stringResource(R.string.edit_playlist)) }
            if (smart == null || smart == SmartList.HISTORY) Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_options)) }
                DropdownMenu(menu, { menu = false }) {
                    if (smart == null) {
                        DropdownMenuItem({ Text(stringResource(R.string.edit_songs)) }, { menu = false; editing = true }, leadingIcon = { Icon(Icons.Rounded.DragHandle, null) })
                        DropdownMenuItem({ Text(stringResource(R.string.rename)) }, { menu = false; renaming = true }, leadingIcon = { Icon(Icons.Rounded.Edit, null) })
                        DropdownMenuItem({ Text(stringResource(R.string.export_m3u)) }, { menu = false; exportLauncher.launch("$title.m3u") }, leadingIcon = { Icon(Icons.Rounded.FileUpload, null) })
                        DropdownMenuItem({ Text(stringResource(R.string.delete)) }, { menu = false; deleting = true }, leadingIcon = { Icon(Icons.Rounded.Delete, null) })
                    } else {
                        DropdownMenuItem({ Text(stringResource(R.string.clear_history)) }, { menu = false; vm.clearHistory() }, leadingIcon = { Icon(Icons.Rounded.Delete, null) })
                    }
                }
            }
        },
    )

    if (renaming) NameDialog(R.string.rename, title, { renaming = false }) { vm.rename(id, it); renaming = false }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.delete_playlist_title, title)) },
        text = { Text(stringResource(R.string.delete_playlist_body)) },
        confirmButton = { TextButton(onClick = { deleting = false; vm.delete(id); actions.back() }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
    )
    if (editing) EditPlaylistSheet(songs, onMove = { f, t -> vm.move(id, f, t) }, onRemove = { vm.removeAt(id, it) }) { editing = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditPlaylistSheet(songs: List<Song>, onMove: (Int, Int) -> Unit, onRemove: (Int) -> Unit, onDismiss: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    // claves estables aunque se repita una canción
    var items by remember { mutableStateOf(songs.mapIndexed { i, s -> "${s.id}#$i" to s }) }
    var dragFrom by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        items = items.toMutableList().apply { add(to.index, removeAt(from.index)) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(stringResource(R.string.edit_songs), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        LazyColumn(state = listState, modifier = Modifier.fillMaxHeight(0.85f).navigationBarsPadding()) {
            itemsIndexed(items, key = { _, e -> e.first }) { _, (key, song) ->
                ReorderableItem(reorder, key = key) {
                    SongRow(
                        song = song, isCurrent = false, onClick = {}, onMore = {},
                        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow),
                        trailing = {
                            Row {
                                IconButton(onClick = {
                                    val idx = items.indexOfFirst { it.first == key }
                                    if (idx >= 0) { items = items.toMutableList().apply { removeAt(idx) }; onRemove(idx) }
                                }) { Icon(Icons.Rounded.Delete, stringResource(R.string.remove)) }
                                IconButton(
                                    onClick = {},
                                    modifier = Modifier.draggableHandle(
                                        onDragStarted = { dragFrom = items.indexOfFirst { it.first == key } },
                                        onDragStopped = {
                                            val to = items.indexOfFirst { it.first == key }
                                            if (dragFrom >= 0 && to >= 0 && dragFrom != to) onMove(dragFrom, to)
                                        },
                                    ),
                                ) { Icon(Icons.Rounded.DragHandle, stringResource(R.string.reorder)) }
                            }
                        },
                    )
                }
            }
        }
    }
}

/** Hoja "Agregar a playlist". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(songs: List<Song>, onDismiss: () -> Unit, vm: PlaylistsViewModel = hiltViewModel()) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var duplicatePrompt by remember { mutableStateOf<Pair<PlaylistInfo, List<Song>>?>(null) }
    val scope = rememberCoroutineScope()
    PlaylistToasts(vm)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.add_to_playlist), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        LazyColumn(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().clickable { creating = true }.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconTile(Icons.AutoMirrored.Rounded.PlaylistAdd, 48.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(stringResource(R.string.new_playlist), style = MaterialTheme.typography.titleMedium)
                }
            }
            items(playlists, key = { it.id }) { p: PlaylistInfo ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        // Si alguna canción ya está en la playlist, avisa antes de agregarla
                        scope.launch {
                            val dups = vm.duplicatesIn(p, songs)
                            if (dups.isEmpty()) { vm.addTo(p, songs); onDismiss() } else duplicatePrompt = p to dups
                        }
                    }.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArtworkImage(p.cover, size = 48.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(pluralStringResource(R.plurals.songs_count, p.songCount, p.songCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    val defaultName = stringResource(R.string.new_playlist)
    if (creating) NameDialog(R.string.new_playlist, defaultName, { creating = false }) { vm.create(it, songs); creating = false; onDismiss() }

    duplicatePrompt?.let { (p, dups) ->
        val newOnes = songs.filter { s -> dups.none { it.id == s.id } }
        AlertDialog(
            onDismissRequest = { duplicatePrompt = null },
            title = { Text(stringResource(R.string.dup_title)) },
            text = {
                Text(
                    if (dups.size == 1) stringResource(R.string.dup_one, dups.first().title, p.name)
                    else stringResource(R.string.dup_many, dups.size, p.name),
                )
            },
            confirmButton = {
                Row {
                    if (newOnes.isNotEmpty()) TextButton(onClick = { duplicatePrompt = null; vm.addTo(p, newOnes); onDismiss() }) {
                        Text(stringResource(R.string.dup_only_new))
                    }
                    TextButton(onClick = { duplicatePrompt = null; vm.addTo(p, songs); onDismiss() }) { Text(stringResource(R.string.dup_add_anyway)) }
                }
            },
            dismissButton = { TextButton(onClick = { duplicatePrompt = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Corazón animado de favorito. */
@Composable
fun FavoriteButton(song: Song, vm: PlaylistsViewModel = hiltViewModel()) {
    val fav by remember(song.mediaId) { vm.isFavorite(song.mediaId) }.collectAsState(initial = false)
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(if (fav) 1.15f else 1f, label = "fav")
    val tint by animateColorAsState(if (fav) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant, label = "favTint")
    IconButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.toggleFavorite(song.mediaId) }) {
        Icon(
            if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            stringResource(if (fav) R.string.remove_favorite else R.string.add_favorite),
            tint = tint, modifier = Modifier.scale(scale),
        )
    }
}
