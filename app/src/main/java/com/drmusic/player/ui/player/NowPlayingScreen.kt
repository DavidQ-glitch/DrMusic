package com.drmusic.player.ui.player

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.R
import com.drmusic.player.domain.Song
import com.drmusic.player.playback.RepeatMode
import com.drmusic.player.playback.SleepTimerState
import com.drmusic.player.ui.common.ArtworkImage
import com.drmusic.player.ui.common.formatDuration
import com.drmusic.player.ui.theme.LocalIsDarkTheme

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NowPlayingScreen(
    vm: PlayerViewModel,
    onCollapse: () -> Unit,
    onOpenEqualizer: () -> Unit,
    shared: SharedTransitionScope,
    animated: AnimatedVisibilityScope,
    visualizer: @Composable (Modifier, @Composable (Modifier, androidx.compose.ui.graphics.Shape) -> Unit) -> Unit,
    favoriteButton: @Composable (Song) -> Unit,
    onSongMenu: (Song) -> Unit,
    onToggleFavorite: (Song) -> Unit = {},
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val sleep by vm.sleep.collectAsStateWithLifecycle()
    val song = state.current
    if (song == null) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onCollapse() }
        return
    }
    val colors = rememberArtworkColors(song)
    val accent by animateColorAsState(colors.accent, label = "accent")
    val dark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current

    var showQueue by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showVolume by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    val drag = remember { mutableFloatStateOf(0f) }

    BackHandler(onBack = onCollapse)

    with(shared) {
        Box(
            Modifier
                .fillMaxSize()
                .sharedBounds(rememberSharedContentState("player_container"), animated)
                .background(MaterialTheme.colorScheme.background)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { drag.floatValue += it },
                    onDragStopped = { if (drag.floatValue > 160f) onCollapse(); drag.floatValue = 0f },
                ),
        ) {
            // Fondo: carátula difuminada (Android 12+) o degradado con los colores de la carátula
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ArtworkImage(song, Modifier.fillMaxSize().blur(80.dp).scale(1.3f), size = null, shape = MaterialTheme.shapes.extraSmall, crossfade = true)
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        if (dark) listOf(colors.dark.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.75f), Color.Black.copy(alpha = 0.92f))
                        else listOf(colors.muted.copy(alpha = 0.35f), Color.White.copy(alpha = 0.8f), Color.White.copy(alpha = 0.95f)),
                    ),
                ),
            )

            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCollapse) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.collapse)) }
                    Text(
                        stringResource(R.string.now_playing), style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    IconButton(onClick = { onSongMenu(song) }) {
                        Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_options))
                    }
                }

                // Carátula + visualizador según el diseño elegido en Ajustes (sin la caja negra)
                val artScale by animateFloatAsState(
                    if (state.isPlaying) 1f else 0.88f, spring(dampingRatio = 0.6f, stiffness = 300f), label = "artScale",
                )
                // Gestos: deslizar a los lados = cambiar de canción · doble toque = favorito
                val swipe = remember { mutableFloatStateOf(0f) }
                var heartTick by remember { mutableIntStateOf(0) }
                Box(
                    Modifier.weight(1f).fillMaxWidth()
                        .pointerInput(song.id) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    when {
                                        swipe.floatValue < -SWIPE_PX -> { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.next() }
                                        swipe.floatValue > SWIPE_PX -> { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.previous() }
                                    }
                                    swipe.floatValue = 0f
                                },
                                onDragCancel = { swipe.floatValue = 0f },
                            ) { _, dx -> swipe.floatValue += dx }
                        }
                        .pointerInput(song.id) {
                            detectTapGestures(onDoubleTap = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleFavorite(song)
                                heartTick++
                            })
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    visualizer(Modifier.fillMaxSize().padding(vertical = 8.dp)) { m, shape ->
                        ArtworkImage(
                            song,
                            m
                                .scale(artScale)
                                .shadow(32.dp, shape, ambientColor = accent, spotColor = accent)
                                .sharedElement(rememberSharedContentState("artwork"), animated),
                            size = null,
                            shape = shape,
                            crossfade = true,
                        )
                    }
                    HeartBurst(heartTick)
                }

                // Título / artista / favorito
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedContent(song, Modifier.weight(1f), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "title") { s ->
                        Column {
                            Text(s.title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, modifier = Modifier.basicMarquee())
                            Text(
                                s.artist, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    favoriteButton(song)
                }
                // A continuación: qué canción sigue (tocar abre la cola completa)
                val upNext = nextInQueue(state)
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp).clip(MaterialTheme.shapes.small)
                        .clickable { showQueue = true }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (upNext != null) stringResource(R.string.up_next, upNext.title, upNext.artist)
                        else stringResource(R.string.up_next_none),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                SeekBar(vm, state.durationMs, accent)

                // Controles
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ModeToggle(
                        icon = Icons.Rounded.Shuffle, label = stringResource(R.string.shuffle),
                        active = state.shuffle, accent = accent,
                    ) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.toggleShuffle() }
                    IconButton(onClick = vm::previous, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.previous), Modifier.size(36.dp))
                    }
                    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White
                    Box(
                        Modifier
                            .size(76.dp)
                            .shadow(18.dp, CircleShape, ambientColor = accent, spotColor = accent)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.playPause() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Crossfade(state.isPlaying, label = "playPause") { playing ->
                            Icon(
                                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                stringResource(if (playing) R.string.pause else R.string.play),
                                tint = onAccent, modifier = Modifier.size(40.dp),
                            )
                        }
                    }
                    IconButton(onClick = vm::next, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipNext, stringResource(R.string.next), Modifier.size(36.dp))
                    }
                    ModeToggle(
                        icon = if (state.repeat == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        label = stringResource(R.string.repeat),
                        active = state.repeat != RepeatMode.OFF, accent = accent,
                    ) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.cycleRepeat() }
                }

                // Acciones secundarias
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    IconButton(onClick = onOpenEqualizer) { Icon(Icons.Rounded.Equalizer, stringResource(R.string.equalizer)) }
                    IconButton(onClick = { showSleep = true }) {
                        Icon(
                            Icons.Rounded.Bedtime, stringResource(R.string.sleep_timer),
                            tint = if (sleep != SleepTimerState.Off) accent else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { showSpeed = true }) { Icon(Icons.Rounded.Speed, stringResource(R.string.speed)) }
                    IconButton(onClick = { showVolume = true }) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.volume_boost_title))
                    }
                    IconButton(onClick = { showLyrics = true }) { Icon(Icons.Rounded.Lyrics, stringResource(R.string.lyrics)) }
                    IconButton(onClick = { showQueue = true }) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.queue)) }
                }
            }
        }
    }

    if (showQueue) QueueSheet(vm, accent) { showQueue = false }
    if (showSleep) SleepTimerDialog(vm) { showSleep = false }
    if (showSpeed) SpeedDialog(vm) { showSpeed = false }
    if (showVolume) com.drmusic.player.ui.equalizer.VolumeBoostDialog(onDismiss = { showVolume = false })
    if (showLyrics) LyricsSheet(vm, song, accent) { showLyrics = false }
}

private const val SWIPE_PX = 120f

/**
 * Botón de modo (aleatorio / repetir) bien visible:
 * activado = círculo relleno con el color fuerte + ícono en contraste + puntito debajo;
 * apagado = ícono gris tenue, sin fondo.
 */
@Composable
private fun ModeToggle(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    val bg by animateColorAsState(if (active) accent else Color.Transparent, label = "modeBg")
    val fg by animateColorAsState(
        when {
            !active -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            accent.luminance() > 0.5f -> Color.Black
            else -> Color.White
        },
        label = "modeFg",
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(bg).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = fg, modifier = Modifier.size(24.dp)) }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.size(5.dp).clip(CircleShape).background(if (active) accent else Color.Transparent))
    }
}

/** La canción que suena después de la actual (respeta "repetir todo" al llegar al final). */
fun nextInQueue(state: com.drmusic.player.playback.PlayerUiState): Song? {
    val q = state.queue
    if (q.isEmpty() || state.currentIndex < 0) return null
    if (state.repeat == RepeatMode.ONE) return q.getOrNull(state.currentIndex)
    val next = state.currentIndex + 1
    return when {
        next < q.size -> q[next]
        state.repeat == RepeatMode.ALL -> q.first()
        else -> null
    }
}

/** Corazón que aparece y se desvanece sobre la carátula al hacer doble toque. */
@Composable
private fun HeartBurst(tick: Int) {
    if (tick == 0) return
    val anim = remember(tick) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(tick) { anim.snapTo(0f); anim.animateTo(1f, androidx.compose.animation.core.tween(700)) }
    val t = anim.value
    if (t >= 1f) return
    Icon(
        Icons.Rounded.Favorite, null,
        tint = Color(0xFFFF4D6D).copy(alpha = (1f - t).coerceIn(0f, 1f)),
        modifier = Modifier.size(120.dp).scale(0.6f + t * 0.8f),
    )
}

@Composable
internal fun SeekBar(
    vm: PlayerViewModel,
    durationMs: Long,
    accent: Color,
    timeColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val position by vm.position.collectAsStateWithLifecycle(0L)
    var dragging by remember { mutableStateOf<Float?>(null) }
    val max = durationMs.coerceAtLeast(1).toFloat()
    val value = dragging ?: position.toFloat().coerceIn(0f, max)
    Column {
        Slider(
            value = value,
            onValueChange = { dragging = it },
            onValueChangeFinished = { dragging?.let { vm.seekTo(it.toLong()) }; dragging = null },
            valueRange = 0f..max,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
        )
        Row(Modifier.fillMaxWidth()) {
            Text(formatDuration(value.toLong()), style = MaterialTheme.typography.labelMedium, color = timeColor)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(durationMs), style = MaterialTheme.typography.labelMedium, color = timeColor)
        }
    }
}
