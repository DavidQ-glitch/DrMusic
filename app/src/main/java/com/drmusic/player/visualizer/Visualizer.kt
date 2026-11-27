package com.drmusic.player.visualizer

import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.drmusic.player.data.prefs.SettingsRepository
import com.drmusic.player.domain.VisualizerStyle
import com.drmusic.player.ui.theme.LocalVisualizerPalette
import com.drmusic.player.ui.theme.VisualizerPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@OptIn(UnstableApi::class)
@HiltViewModel
class VisualizerViewModel @Inject constructor(
    val engine: VisualizerEngine,
    settings: SettingsRepository,
) : ViewModel() {
    val style: StateFlow<VisualizerStyle> = settings.settings.map { it.visualizerStyle }
        .stateIn(viewModelScope, SharingStarted.Eagerly, VisualizerStyle.BARS)
}

/**
 * Visualizador en vivo. Redibuja a la frecuencia de pantalla mientras está en composición.
 * [styleOverride] permite previsualizar un estilo (pantalla de ajustes).
 */
@OptIn(UnstableApi::class)
@Composable
fun Visualizer(isPlaying: Boolean, modifier: Modifier = Modifier, styleOverride: VisualizerStyle? = null) {
    val vm: VisualizerViewModel = hiltViewModel()
    val savedStyle by vm.style.collectAsStateWithLifecycle()
    val style = styleOverride ?: savedStyle
    val palette = LocalVisualizerPalette.current
    val playing by rememberUpdatedState(isPlaying)
    val frame = remember { mutableLongStateOf(0L) }

    LaunchedEffect(vm) {
        while (true) withFrameNanos { t -> vm.engine.update(playing); frame.longValue = t }
    }

    Box(
        modifier
            .shadow(20.dp, androidx.compose.foundation.shape.RoundedCornerShape(8.dp), ambientColor = palette.glow, spotColor = palette.glow)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            .background(palette.background),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            frame.longValue // lee el estado para invalidar el dibujo cada frame
            when (style) {
                VisualizerStyle.BARS -> drawBars(vm.engine.bars, palette)
                VisualizerStyle.MIRROR -> drawMirror(vm.engine.bars, palette)
                VisualizerStyle.CIRCLE -> drawCircle(vm.engine.bars, palette)
                VisualizerStyle.WAVE -> drawWave(vm.engine.wave, vm.engine.bars, palette)
            }
        }
    }
}

/**
 * Fiel al visualizador web original: ancho = (ancho/64)*1.5, 2 px de separación,
 * altura = v/255 * alto y color rgb(v+50, 255-v/2, 150) en el tema Neón.
 * Como con ese ancho solo caben ~43 barras, se re-muestrean las 64 para cubrir todo el espectro.
 */
private fun DrawScope.drawBars(bars: FloatArray, palette: VisualizerPalette) {
    val barWidth = (size.width / bars.size) * 1.5f
    val visible = ceil(size.width / barWidth).toInt().coerceAtLeast(1)
    var x = 0f
    for (i in 0 until visible) {
        val v = sample(bars, i, visible)
        val h = (v / 255f) * size.height
        drawRect(palette.barColor(v.toInt()), topLeft = Offset(x, size.height - h), size = Size(barWidth - 2f, h))
        x += barWidth
    }
}

private fun DrawScope.drawMirror(bars: FloatArray, palette: VisualizerPalette) {
    val n = bars.size / 2
    val w = size.width / n
    val mid = size.height / 2
    for (i in 0 until n) {
        val v = sample(bars, i, n)
        val h = (v / 255f) * mid
        drawRoundRect(
            palette.barColor(v.toInt()),
            topLeft = Offset(i * w + 1f, mid - h),
            size = Size(w - 2f, h * 2 + 2f),
            cornerRadius = CornerRadius(w / 2, w / 2),
        )
    }
}

private fun DrawScope.drawCircle(bars: FloatArray, palette: VisualizerPalette) {
    val c = Offset(size.width / 2, size.height / 2)
    val maxR = min(size.width, size.height) / 2
    val bass = (bars[1] + bars[2] + bars[3]) / (3 * 255f)
    val baseR = maxR * (0.32f + 0.08f * bass)
    val n = bars.size
    for (i in 0 until n) {
        val v = bars[i]
        val angle = (i.toFloat() / n) * 2 * PI.toFloat() - PI.toFloat() / 2
        val len = (v / 255f) * (maxR - baseR)
        val dx = cos(angle); val dy = sin(angle)
        drawLine(
            palette.barColor(v.toInt()),
            start = Offset(c.x + dx * baseR, c.y + dy * baseR),
            end = Offset(c.x + dx * (baseR + len + 2f), c.y + dy * (baseR + len + 2f)),
            strokeWidth = (2 * PI.toFloat() * baseR / n) * 0.6f,
            cap = StrokeCap.Round,
        )
    }
    drawCircle(palette.barColor((bass * 255).toInt()).copy(alpha = 0.25f), radius = baseR * 0.9f, center = c)
}

private fun DrawScope.drawWave(wave: FloatArray, bars: FloatArray, palette: VisualizerPalette) {
    val mid = size.height / 2
    val path = Path()
    val step = size.width / (wave.size - 1)
    for (i in wave.indices) {
        val y = mid - (wave[i].coerceIn(-1f, 1f) * mid * 0.9f)
        if (i == 0) path.moveTo(0f, y) else path.lineTo(i * step, y)
    }
    val energy = bars.average().toFloat()
    drawPath(
        path,
        brush = Brush.horizontalGradient(listOf(palette.barColor(40), palette.barColor(energy.toInt().coerceAtLeast(120)), palette.barColor(230))),
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
    )
}

/** Re-muestreo lineal de [src] a [count] puntos. */
private fun sample(src: FloatArray, i: Int, count: Int): Float {
    if (count == src.size) return src[i]
    val pos = i.toFloat() * (src.size - 1) / (count - 1).coerceAtLeast(1)
    val a = pos.toInt().coerceIn(0, src.lastIndex)
    val b = (a + 1).coerceAtMost(src.lastIndex)
    val t = pos - a
    return src[a] * (1 - t) + src[b] * t
}
