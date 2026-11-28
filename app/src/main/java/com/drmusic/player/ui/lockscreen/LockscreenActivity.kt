package com.drmusic.player.ui.lockscreen

import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drmusic.player.R
import com.drmusic.player.data.prefs.SettingsRepository
import com.drmusic.player.ui.common.ArtworkImage
import com.drmusic.player.ui.player.PlayerViewModel
import com.drmusic.player.ui.player.SeekBar
import com.drmusic.player.ui.player.CurrentLyricLine
import com.drmusic.player.ui.player.rememberArtworkColors
import com.drmusic.player.ui.theme.AppTheme
import com.drmusic.player.ui.theme.VisualizerColors
import com.drmusic.player.ui.theme.DrMusicTheme
import com.drmusic.player.visualizer.Visualizer
import com.drmusic.player.visualizer.RADIAL_INNER
import com.drmusic.player.domain.VisualizerStyle
import com.drmusic.player.domain.VisualizerLayout
import com.drmusic.player.visualizer.VisualizerStage
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

/** Reproductor que se muestra sobre la pantalla bloqueada (opción en Ajustes). */
@AndroidEntryPoint
class LockscreenActivity : ComponentActivity() {

    @Inject lateinit var settings: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        enableEdgeToEdge()
        setContent {
            val s by settings.settings.collectAsStateWithLifecycle(initialValue = null)
            DrMusicTheme(s?.theme ?: AppTheme.NEON, s?.visualizerColors ?: VisualizerColors.THEME) {
                LockscreenPlayer(
                    style = s?.lockscreenVisualizerStyle ?: VisualizerStyle.NEON_PEAKS,
                    layout = s?.lockscreenVisualizerLayout ?: VisualizerLayout.AROUND_ART,
                    saver = s?.batterySaver == true,
                    onClose = ::closeUntilUnlock,
                    onUnlock = ::unlock,
                )
            }
        }
    }

    /** Al desbloquear con huella/rostro/PIN, el visualizador se cierra solo para no tapar el teléfono. */
    private val unlockReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
            finishAndRemoveTask()
        }
    }

    override fun onStart() {
        super.onStart()
        LockscreenGate.isShowing = true
        androidx.core.content.ContextCompat.registerReceiver(
            this, unlockReceiver, android.content.IntentFilter(android.content.Intent.ACTION_USER_PRESENT),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    /**
     * onStop (no onDestroy): si el usuario desbloquea sin cerrar, la actividad queda detenida
     * en segundo plano; marcarla como "en pantalla" impedía que volviera a aparecer.
     */
    override fun onStop() {
        LockscreenGate.isShowing = false
        runCatching { unregisterReceiver(unlockReceiver) }
        super.onStop()
    }

    /** X: queda solo el reproductor minimizado del sistema hasta que se apague la pantalla. */
    private fun closeUntilUnlock() {
        LockscreenGate.onClosedByUser()
        finishAndRemoveTask()
    }

    private fun unlock() {
        val km = getSystemService(KeyguardManager::class.java)
        if (km.isKeyguardLocked) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { openApp() }
            })
        } else openApp()
    }

    private fun openApp() {
        packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
        finish()
    }
}

@Composable
private fun LockscreenPlayer(
    style: VisualizerStyle,
    layout: VisualizerLayout,
    saver: Boolean = false,
    onClose: () -> Unit,
    onUnlock: () -> Unit,
) {
    val vm: PlayerViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val song = state.current
    val colors = rememberArtworkColors(song)
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(10_000) } }

    // Sin nada sonando no tiene sentido quedarse sobre el bloqueo
    LaunchedEffect(song) { if (song == null) { delay(1500); if (vm.state.value.current == null) onClose() } }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(colors.dark, Color.Black, Color.Black)),
        ),
    ) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close), tint = Color.White) }
            }
            Text(
                DateFormat.getTimeInstance(DateFormat.SHORT).format(now),
                color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.Thin,
            )
            Text(
                DateFormat.getDateInstance(DateFormat.FULL).format(now),
                color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyLarge,
            )
            if (song != null) {
                // Modo ahorro de batería: solo la carátula, sin visualizador animado
                if (saver) androidx.compose.foundation.layout.BoxWithConstraints(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center,
                ) { ArtworkImage(song, size = minOf(maxWidth, maxHeight) * 0.8f, shape = MaterialTheme.shapes.large, crossfade = true) }
                // Carátula + visualizador con el diseño elegido para la pantalla bloqueada
                else VisualizerStage(
                    isPlaying = state.isPlaying,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp),
                    artwork = { m, shape -> ArtworkImage(song, m, size = null, shape = shape, crossfade = true) },
                    layoutOverride = layout,
                    styleOverride = style,
                    artworkColors = listOf(colors.accent, colors.muted),
                )
                Text(song.title, color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(song.artist, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // Línea actual de la letra (si la canción tiene letra sincronizada)
                CurrentLyricLine(vm, song, colors.accent, Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(8.dp))
                // Barra para adelantar o retroceder la canción sin desbloquear
                SeekBar(vm, state.durationMs, colors.accent, timeColor = Color.White.copy(alpha = 0.7f))
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    IconButton(onClick = vm::previous) { Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.previous), tint = Color.White, modifier = Modifier.size(36.dp)) }
                    val onAccent = if (colors.accent.luminance() > 0.5f) Color.Black else Color.White
                    Box(
                        Modifier.size(72.dp).clip(CircleShape).background(colors.accent).clickable { vm.playPause() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            stringResource(if (state.isPlaying) R.string.pause else R.string.play),
                            tint = onAccent, modifier = Modifier.size(40.dp),
                        )
                    }
                    IconButton(onClick = vm::next) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.next), tint = Color.White, modifier = Modifier.size(36.dp)) }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onUnlock) {
                Icon(Icons.Rounded.LockOpen, null, tint = Color.White)
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.lock_open_app), color = Color.White)
            }
        }
    }
}
