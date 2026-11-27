package com.drmusic.player.ui.carmode

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.R
import com.drmusic.player.ui.common.LocalAppActions
import com.drmusic.player.ui.common.formatDuration
import com.drmusic.player.ui.player.PlayerViewModel
import com.drmusic.player.ui.player.rememberArtworkColors

/**
 * Modo auto: alto contraste, textos y botones gigantes y pantalla siempre encendida.
 * Pensado para tocar sin mirar mucho mientras se maneja.
 */
@Composable
fun CarModeScreen(vm: PlayerViewModel) {
    val actions = LocalAppActions.current
    val state by vm.state.collectAsStateWithLifecycle()
    val position by vm.position.collectAsStateWithLifecycle(0L)
    val accent = rememberArtworkColors(state.current).accent
    val haptic = LocalHapticFeedback.current

    // Pantalla encendida mientras esté abierto el modo auto
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = actions.back, modifier = Modifier.size(64.dp)) {
                Icon(Icons.Rounded.Close, stringResource(R.string.close), tint = Color.White, modifier = Modifier.size(36.dp))
            }
            Text(stringResource(R.string.car_mode), color = Color.White.copy(alpha = 0.6f), fontSize = 20.sp)
        }
        Spacer(Modifier.weight(1f))
        Text(
            state.current?.title ?: stringResource(R.string.car_nothing), color = Color.White, fontSize = 34.sp,
            fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Text(
            state.current?.artist.orEmpty(), color = Color.White.copy(alpha = 0.75f), fontSize = 24.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        LinearProgressIndicator(
            progress = { if (state.durationMs > 0) (position.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)),
            color = accent, trackColor = Color.White.copy(alpha = 0.15f), drawStopIndicator = {}, gapSize = 0.dp,
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(formatDuration(position), color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(state.durationMs), color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton(Icons.Rounded.SkipPrevious, R.string.previous, Color.White.copy(alpha = 0.12f), Color.White, Modifier.weight(1f)) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.previous()
            }
            BigButton(
                if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (state.isPlaying) R.string.pause else R.string.play,
                accent, if (accent.luminance() > 0.5f) Color.Black else Color.White, Modifier.weight(1.3f),
            ) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.playPause() }
            BigButton(Icons.Rounded.SkipNext, R.string.next, Color.White.copy(alpha = 0.12f), Color.White, Modifier.weight(1f)) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.next()
            }
        }
    }
}

@Composable
private fun BigButton(icon: ImageVector, label: Int, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxHeight().clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, stringResource(label), tint = fg, modifier = Modifier.size(72.dp)) }
}
