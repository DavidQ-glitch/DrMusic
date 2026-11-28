package com.drmusic.player.ui.common

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import coil3.request.ImageRequest
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.AsyncImagePainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Image
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.drmusic.player.R
import com.drmusic.player.data.media.artwork
import com.drmusic.player.domain.Song

fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Carátula con marcador de posición degradado si la canción no tiene imagen. */
/** Duración del fundido entre carátulas al cambiar de canción. */
private const val ARTWORK_FADE_MS = 1100

@Composable
fun ArtworkImage(
    song: Song?,
    modifier: Modifier = Modifier,
    size: Dp? = 48.dp,
    shape: Shape = MaterialTheme.shapes.small,
    /** En el reproductor: al cambiar de canción la carátula nueva aparece con fundido y leve zoom. */
    crossfade: Boolean = false,
) {
    val iconSize = size?.let { (it * 0.42f).coerceAtLeast(16.dp) } ?: 48.dp
    val placeholder: @Composable () -> Unit = {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.MusicNote, null,
                tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                modifier = Modifier.size(iconSize),
            )
        }
    }
    val image: @Composable (Song?) -> Unit = { s ->
        if (s == null) placeholder() else SubcomposeAsyncImage(
            model = s.artwork(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = { placeholder() },
            error = { placeholder() },
        )
    }
    Box(modifier.then(if (size != null) Modifier.size(size) else Modifier).clip(shape)) {
        if (!crossfade) image(song)
        else CrossfadeArtwork(song, placeholder)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onMore() },
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) leading() else ArtworkImage(song, size = 52.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCurrent) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    song.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                "${song.artist} · ${formatDuration(song.durationMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) trailing() else IconButton(onClick = onMore) {
            Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_options), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(88.dp).clip(MaterialTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp)) }
        Spacer(Modifier.size(20.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.size(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.size(20.dp))
            Button(onClick = onAction) { Text(actionLabel, fontWeight = FontWeight.Bold) }
        }
    }
}


/** Una capa del fundido de carátulas (n distingue capas aunque se repita la canción). */
private data class ArtLayer(val n: Int, val song: Song?)

/**
 * Fundido entre carátulas: la anterior queda visible hasta que la nueva TERMINA de cargar,
 * y recién ahí la nueva aparece despacio (con un leve zoom) encima de la otra.
 */
@Composable
private fun CrossfadeArtwork(song: Song?, placeholder: @Composable () -> Unit) {
    var counter by remember { mutableIntStateOf(0) }
    val layers = remember { mutableStateListOf(ArtLayer(0, song)) }
    val firstLayer = remember { layers.first().n }
    LaunchedEffect(song?.id) {
        if (layers.last().song?.id != song?.id) {
            counter++
            layers.add(ArtLayer(counter, song))
            while (layers.size > 3) layers.removeAt(0) // cambios muy seguidos
        }
    }
    val context = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val px = with(LocalDensity.current) { maxOf(maxWidth, maxHeight).roundToPx() }.coerceIn(64, 1200)
        layers.forEach { layer ->
            key(layer.n) {
                val alpha = remember { Animatable(if (layer.n == firstLayer) 1f else 0f) }
                val s = layer.song
                val request = remember(s?.id, px) {
                    s?.let { ImageRequest.Builder(context).data(it.artwork()).size(px).build() }
                }
                val painter = rememberAsyncImagePainter(request)
                val state by painter.state.collectAsState()
                val ready = s == null || state is AsyncImagePainter.State.Success || state is AsyncImagePainter.State.Error
                LaunchedEffect(ready) {
                    if (!ready) return@LaunchedEffect
                    alpha.animateTo(1f, tween(ARTWORK_FADE_MS, easing = FastOutSlowInEasing))
                    // La nueva ya tapa todo: se quitan las de abajo
                    val i = layers.indexOf(layer)
                    if (i > 0) repeat(i) { layers.removeAt(0) }
                }
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        this.alpha = alpha.value
                        val z = 1.06f - 0.06f * alpha.value
                        scaleX = z; scaleY = z
                    },
                ) {
                    if (s == null || state !is AsyncImagePainter.State.Success) placeholder()
                    else Image(painter, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }
    }
}
