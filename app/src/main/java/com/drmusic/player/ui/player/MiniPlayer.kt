package com.drmusic.player.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.R
import com.drmusic.player.playback.PlayerUiState
import com.drmusic.player.ui.common.ArtworkImage

val MiniPlayerHeight = 72.dp

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    vm: PlayerViewModel,
    onExpand: () -> Unit,
    shared: SharedTransitionScope,
    animated: AnimatedVisibilityScope,
    modifier: Modifier = Modifier,
    /** Barra integrada: a todo el ancho, sin bordes ni sombra (la base la pinta AppRoot). */
    integrated: Boolean = false,
) {
    val song = state.current ?: return
    val position by vm.position.collectAsStateWithLifecycle(0L)
    val colors = rememberArtworkColors(song)
    val haptic = LocalHapticFeedback.current
    val dragged = remember { mutableFloatStateOf(0f) }
    val swiped = remember { mutableFloatStateOf(0f) }

    with(shared) {
        Column(
            modifier
                .navigationBarsPadding()
                .then(
                    if (integrated) Modifier.padding(vertical = 4.dp).fillMaxWidth()
                    else Modifier
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .fillMaxWidth()
                        .shadow(16.dp, MaterialTheme.shapes.large, ambientColor = colors.accent, spotColor = colors.accent)
                        .clip(MaterialTheme.shapes.large),
                )
                .sharedBounds(rememberSharedContentState("player_container"), animated)
                .background(if (integrated) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClick = onExpand)
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { dragged.floatValue += it },
                    onDragStopped = { if (dragged.floatValue < -40f) onExpand(); dragged.floatValue = 0f },
                )
                // Deslizar a los lados = siguiente / anterior
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { swiped.floatValue += it },
                    onDragStopped = {
                        when {
                            swiped.floatValue < -100f -> { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.next() }
                            swiped.floatValue > 100f -> { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.previous() }
                        }
                        swiped.floatValue = 0f
                    },
                ),
        ) {
            Row(Modifier.height(MiniPlayerHeight - 4.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtworkImage(
                    song, size = 48.dp, crossfade = true,
                    modifier = Modifier.sharedElement(rememberSharedContentState("artwork"), animated),
                )
                Spacer(Modifier.width(12.dp))
                AnimatedContent(song, Modifier.weight(1f), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "mini") { s ->
                    Column {
                        Text(s.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            s.artist, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.playPause() }) {
                    Icon(
                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        stringResource(if (state.isPlaying) R.string.pause else R.string.play),
                    )
                }
                IconButton(onClick = vm::next) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.next)) }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                LinearProgressIndicator(
                    progress = { if (state.durationMs > 0) (position.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(MaterialTheme.shapes.small),
                    color = colors.accent,
                    trackColor = Color.White.copy(alpha = 0.08f),
                    drawStopIndicator = {},
                    gapSize = 0.dp,
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
