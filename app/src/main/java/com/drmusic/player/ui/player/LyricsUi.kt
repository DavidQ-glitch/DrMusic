package com.drmusic.player.ui.player

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.R
import com.drmusic.player.data.lyrics.Lyrics
import com.drmusic.player.domain.Song
import kotlinx.coroutines.launch

/** Carga la letra de la canción (null mientras carga o si no tiene). */
@Composable
fun rememberLyrics(song: Song?, vm: PlayerViewModel): Lyrics? {
    var lyrics by remember(song?.id) { mutableStateOf<Lyrics?>(null) }
    LaunchedEffect(song?.id) { lyrics = song?.let { vm.lyricsFor(it) } }
    return lyrics
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSheet(vm: PlayerViewModel, song: Song, accent: Color, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lyrics by remember(song.id) { mutableStateOf<Lyrics?>(null) }
    var loaded by remember(song.id) { mutableStateOf(false) }
    LaunchedEffect(song.id) { lyrics = vm.lyricsFor(song); loaded = true }
    val position by vm.position.collectAsStateWithLifecycle(0L)
    val listState = rememberLazyListState()
    val current = lyrics?.indexAt(position) ?: -1
    val notValid = stringResource(R.string.lyrics_invalid)

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val l = vm.importLyrics(song, uri)
            if (l == null) Toast.makeText(context, notValid, Toast.LENGTH_SHORT).show() else lyrics = l
        }
    }

    // Mantiene la línea actual cerca del centro
    LaunchedEffect(current) { if (current > 1) listState.animateScrollToItem((current - 2).coerceAtLeast(0)) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.lyrics), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (lyrics != null) TextButton(onClick = { importer.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.lyrics_replace)) }
        }
        val l = lyrics
        if (l == null) {
            Column(
                Modifier.fillMaxWidth().fillMaxHeight(0.6f).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Lyrics, null, tint = accent)
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(if (loaded) R.string.lyrics_none else R.string.lyrics_loading),
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                )
                if (loaded) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.lyrics_none_body), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    FilledTonalButton(onClick = { importer.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Rounded.FileOpen, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.lyrics_import))
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxHeight(0.85f),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(l.lines) { i, line ->
                    val active = i == current
                    val color by animateColorAsState(
                        when {
                            !l.synced -> MaterialTheme.colorScheme.onSurface
                            active -> accent
                            i < current -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        },
                        label = "lyric",
                    )
                    Box(
                        Modifier.fillMaxWidth()
                            .then(if (l.synced) Modifier.clickable { line.timeMs?.let(vm::seekTo) } else Modifier),
                    ) {
                        Text(
                            line.text.ifEmpty { "♪" },
                            style = if (l.synced) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = color,
                        )
                    }
                }
            }
        }
    }
}

/** Línea actual de la letra en una sola fila (pantalla bloqueada). */
@Composable
fun CurrentLyricLine(vm: PlayerViewModel, song: Song, color: Color, modifier: Modifier = Modifier) {
    val lyrics = rememberLyrics(song, vm) ?: return
    if (!lyrics.synced) return
    val position by vm.position.collectAsStateWithLifecycle(0L)
    val i = lyrics.indexAt(position)
    if (i < 0) return
    Text(
        lyrics.lines[i].text, color = color, style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, modifier = modifier,
    )
}
