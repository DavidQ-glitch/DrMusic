package com.drmusic.player.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.width
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.R
import com.drmusic.player.domain.Song
import com.drmusic.player.ui.common.SongRow
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private data class QueueEntry(val key: String, val song: Song)

/** Claves estables aunque la misma canción esté repetida en la cola. */
private fun keyed(songs: List<Song>): List<QueueEntry> {
    val seen = HashMap<Long, Int>()
    return songs.map { s ->
        val n = seen.merge(s.id, 1, Int::plus)!!
        QueueEntry("${s.id}#$n", s)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(vm: PlayerViewModel, accent: Color, onDismiss: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var items by remember { mutableStateOf(keyed(state.queue)) }
    var dragging by remember { mutableStateOf(false) }
    var dragFrom by remember { mutableIntStateOf(-1) }

    // Sincroniza con la cola real, salvo en medio de un arrastre
    LaunchedEffect(state.queue) { if (!dragging) items = keyed(state.queue) }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (state.currentIndex - 1).coerceAtLeast(0))
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        items = items.toMutableList().apply { add(to.index, removeAt(from.index)) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(
            stringResource(R.string.queue_order), style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
        )
        val remaining = (items.size - state.currentIndex - 1).coerceAtLeast(0)
        Text(
            pluralStringResource(R.plurals.queue_remaining, remaining, remaining),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )
        LazyColumn(state = listState, modifier = Modifier.fillMaxHeight(0.85f)) {
            itemsIndexed(items, key = { _, e -> e.key }) { index, entry ->
                ReorderableItem(reorder, key = entry.key) { isDragging ->
                    val dismiss = rememberSwipeToDismissBoxState()
                    LaunchedEffect(dismiss.currentValue) {
                        if (dismiss.currentValue != SwipeToDismissBoxValue.Settled) {
                            val realIndex = items.indexOfFirst { it.key == entry.key }
                            if (realIndex >= 0) {
                                items = items.toMutableList().apply { removeAt(realIndex) }
                                vm.removeQueueItem(realIndex)
                            }
                        }
                    }
                    SwipeToDismissBox(
                        state = dismiss,
                        backgroundContent = {
                            Box(
                                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 24.dp),
                                contentAlignment = Alignment.CenterEnd,
                            ) { Icon(Icons.Rounded.Delete, stringResource(R.string.remove), tint = MaterialTheme.colorScheme.onErrorContainer) }
                        },
                    ) {
                        SongRow(
                            song = entry.song,
                            isCurrent = index == state.currentIndex,
                            onClick = { vm.skipTo(index) },
                            onMore = {},
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                // Las que ya sonaron quedan atenuadas; las que siguen, en orden de reproducción
                                .alpha(if (index < state.currentIndex) 0.45f else 1f)
                                .then(if (isDragging) Modifier.shadow(12.dp, ambientColor = accent) else Modifier),
                            leading = {
                                Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                                    val pos = index - state.currentIndex
                                    Text(
                                        when { pos == 0 -> "▶"; pos > 0 -> pos.toString(); else -> "·" },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (pos == 0) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                                com.drmusic.player.ui.common.ArtworkImage(entry.song, size = 44.dp)
                            },
                            trailing = {
                                IconButton(
                                    onClick = {},
                                    modifier = Modifier.draggableHandle(
                                        onDragStarted = {
                                            dragging = true
                                            dragFrom = items.indexOfFirst { it.key == entry.key }
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDragStopped = {
                                            val to = items.indexOfFirst { it.key == entry.key }
                                            if (dragFrom >= 0 && to >= 0 && dragFrom != to) vm.moveQueueItem(dragFrom, to)
                                            dragging = false
                                        },
                                    ),
                                ) { Icon(Icons.Rounded.DragHandle, stringResource(R.string.reorder)) }
                            },
                        )
                    }
                }
            }
        }
    }
}
