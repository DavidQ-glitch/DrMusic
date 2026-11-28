package com.drmusic.player.visualizer

import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@OptIn(UnstableApi::class)
@HiltViewModel
class VisualizerViewModel @Inject constructor(
    val engine: VisualizerEngine,
    settings: SettingsRepository,
) : ViewModel() {
    val style: StateFlow<VisualizerStyle> = settings.settings.map { it.visualizerStyle }
        .stateIn(viewModelScope, SharingStarted.Eagerly, VisualizerStyle.BARS)
    val batterySaver: StateFlow<Boolean> = settings.settings.map { it.batterySaver }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val layout: StateFlow<com.drmusic.player.domain.VisualizerLayout> = settings.settings.map { it.visualizerLayout }
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.drmusic.player.domain.VisualizerLayout.FLOATING)
}

/**
 * Visualizador en vivo. Redibuja a la frecuencia de pantalla mientras está en composición.
 * [styleOverride] fuerza un estilo (pantalla bloqueada, vista previa en Ajustes).
 * [framed] dibuja el fondo redondeado con brillo; false = fondo transparente.
 * [artworkColors] colores de la carátula para los estilos que los usan.
 */
@OptIn(UnstableApi::class)
@Composable
fun Visualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    styleOverride: VisualizerStyle? = null,
    framed: Boolean = true,
    artworkColors: List<Color>? = null,
    /** Dibuja la versión en anillo del estilo, alrededor de un círculo central (carátula). */
    ring: Boolean = false,
) {
    val vm: VisualizerViewModel = hiltViewModel()
    val savedStyle by vm.style.collectAsStateWithLifecycle()
    val style = styleOverride ?: savedStyle
    val palette = LocalVisualizerPalette.current
    val frame = remember { mutableLongStateOf(0L) }
    val fx = remember { FxState() }
    val saver by vm.batterySaver.collectAsStateWithLifecycle()

    // Mientras se ve, pide al AudioTap que procese el audio; al salir de pantalla lo libera
    DisposableEffect(vm) {
        vm.engine.acquire()
        onDispose { vm.engine.release() }
    }

    // Ahorro de batería:
    // · sonando: dibuja cada cuadro (o uno de cada dos en modo ahorro = 30 fps)
    // · en pausa: deja caer las barras y se DETIENE por completo (0 cuadros por segundo)
    LaunchedEffect(vm, isPlaying, saver) {
        var skip = false
        while (true) {
            var settled = false
            withFrameNanos { t ->
                skip = saver && !skip
                if (!skip) {
                    vm.engine.update(isPlaying)
                    fx.step(vm.engine.bars, t)
                    frame.longValue = t
                    settled = !isPlaying && vm.engine.isSilent() && fx.particles.isEmpty()
                }
            }
            if (settled) break
        }
    }

    val shape = RoundedCornerShape(8.dp)
    Box(
        if (framed) modifier
            .shadow(20.dp, shape, ambientColor = palette.glow, spotColor = palette.glow)
            .clip(shape)
            .background(palette.background)
        else modifier,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            frame.longValue // lee el estado para invalidar el dibujo cada frame
            val bars = vm.engine.bars
            if (ring) when (style) {
                VisualizerStyle.WAVE -> drawWaveRing(vm.engine.wave, bars, fx, palette)
                VisualizerStyle.LED -> drawLedRing(bars, fx, palette)
                VisualizerStyle.PARTICLES -> drawParticlesRing(bars, fx, palette)
                VisualizerStyle.AURORA -> drawAuroraRing(bars, fx, palette)
                // Barras, Espejo, Neón, Radial, Circular y Espejo central → barras radiales
                else -> drawRadial(bars, fx, palette)
            } else when (style) {
                VisualizerStyle.BARS -> drawBars(bars, palette)
                VisualizerStyle.MIRROR -> drawMirror(bars, palette)
                VisualizerStyle.CIRCLE -> drawCircle(bars, palette)
                VisualizerStyle.WAVE -> drawWave(vm.engine.wave, bars, palette)
                VisualizerStyle.NEON_PEAKS -> drawNeonPeaks(bars, fx, palette)
                VisualizerStyle.RADIAL -> drawRadial(bars, fx, palette)
                VisualizerStyle.LED -> drawLed(bars, fx, palette)
                VisualizerStyle.AURORA -> drawAurora(bars, fx, palette)
                VisualizerStyle.PARTICLES -> drawParticles(bars, fx, palette)
                VisualizerStyle.CENTER_MIRROR -> drawCenterMirror(bars, palette, artworkColors)
            }
        }
    }
}

/** Estado por visualizador: picos que caen, detección de golpes de bajo y partículas. */
class FxState {
    val peaks = FloatArray(VisualizerEngine.BARS)
    val particles = ArrayList<Particle>(128)
    var beat = 0f
        private set
    var timeSec = 0f
        private set
    private var bassAvg = 0f
    private var lastNanos = 0L
    private var beatFired = false

    class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float)

    fun step(bars: FloatArray, nanos: Long) {
        val dt = if (lastNanos == 0L) 1 / 60f else ((nanos - lastNanos) / 1e9f).coerceIn(0f, 0.1f)
        lastNanos = nanos
        timeSec += dt
        val f = dt * 60f // normaliza a "frames de 60 fps"
        for (i in peaks.indices) peaks[i] = max(bars[i] / 255f, peaks[i] - 0.008f * f)

        // golpe = energía de graves muy por encima de su promedio reciente
        val bass = (bars[0] + bars[1] + bars[2] + bars[3] + bars[4]) / (5 * 255f)
        bassAvg += (bass - bassAvg) * 0.05f * f
        val isBeat = bass > 0.4f && bass > bassAvg * 1.18f
        beatFired = isBeat && beat < 0.5f
        beat = if (isBeat) 1f else max(0f, beat - 0.06f * f)

        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.x += p.vx * f; p.y += p.vy * f; p.vy += 0.04f * f; p.life -= 0.02f * f
            if (p.life <= 0f) it.remove()
        }
    }

    /** true solo en el primer frame de cada golpe. */
    fun consumeBeat(): Boolean = beatFired.also { beatFired = false }
}

// ---------------------------------------------------------------- estilos originales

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

// ---------------------------------------------------------------- estilos nuevos

/** 1 · Neón: barras con halo, picos que caen y reflejo en el "piso". */
private fun DrawScope.drawNeonPeaks(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val count = 48
    val bw = size.width / count
    val floor = size.height * 0.74f
    val glow = 3.dp.toPx()
    for (i in 0 until count) {
        val v = sample(bars, i, count)
        val n = v / 255f
        val h = n * floor * 0.95f
        val x = i * bw + 1f
        val w = bw - 2f
        val c = palette.barColor(v.toInt())
        drawRoundRect(c.copy(alpha = 0.22f), Offset(x - glow, floor - h - glow), Size(w + glow * 2, h + glow), CornerRadius(glow, glow))
        drawRect(c, Offset(x, floor - h), Size(w, h))
        val peak = sample(fx.peaks, i, count) * floor * 0.95f
        drawRect(Color.White, Offset(x, floor - peak - 4f), Size(w, 2.dp.toPx()))
        if (h > 1f) drawRect(
            Brush.verticalGradient(listOf(c.copy(alpha = 0.3f), Color.Transparent), startY = floor + 2f, endY = floor + 2f + h * 0.4f),
            Offset(x, floor + 2f), Size(w, h * 0.4f),
        )
    }
}

/**
 * 2 · Radial: el espectro en espejo alrededor de un círculo central que late con los graves.
 * El centro queda libre para poner la carátula encima (ver pantalla bloqueada).
 */
private fun DrawScope.drawRadial(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val c = Offset(size.width / 2, size.height / 2)
    val half = min(size.width, size.height) / 2
    val r = half * RADIAL_INNER * (1f + fx.beat * 0.05f)
    val maxLen = half - r - 4.dp.toPx()
    val n = bars.size
    val stroke = (PI.toFloat() * r / n) * 0.9f
    drawCircle(palette.barColor(200).copy(alpha = 0.6f), radius = r + 2f, center = c, style = Stroke(2.dp.toPx()))
    for (side in 0..1) for (i in 0 until n) {
        val v = bars[i]
        val a = (i.toFloat() / n) * PI.toFloat() * (if (side == 0) 1f else -1f) - PI.toFloat() / 2
        val len = (v / 255f) * maxLen
        val dx = cos(a); val dy = sin(a)
        val start = Offset(c.x + dx * (r + 6f), c.y + dy * (r + 6f))
        val end = Offset(c.x + dx * (r + 8f + len), c.y + dy * (r + 8f + len))
        val col = palette.barColor(v.toInt())
        drawLine(col.copy(alpha = 0.25f), start, end, strokeWidth = stroke * 2.2f, cap = StrokeCap.Round)
        drawLine(col, start, end, strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/** Fracción del radio que ocupa el círculo interior del estilo radial. */
const val RADIAL_INNER = 0.52f

// ---------------------------------------------------------------- versiones en anillo
// Alrededor de la carátula: el círculo central (radio RADIAL_INNER) queda libre para ella.

private class Ring(val c: Offset, val r: Float, val maxLen: Float)

private fun DrawScope.ring(fx: FxState): Ring {
    val half = min(size.width, size.height) / 2
    val r = half * RADIAL_INNER * (1f + fx.beat * 0.04f)
    return Ring(Offset(size.width / 2, size.height / 2), r, half - r - 6.dp.toPx())
}

/** Onda: la forma de onda dibujada como un anillo vivo alrededor de la carátula. */
private fun DrawScope.drawWaveRing(wave: FloatArray, bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val energy = bars.average().toFloat() / 255f
    val base = g.r + 8.dp.toPx() + g.maxLen * 0.25f
    val amp = g.maxLen * (0.35f + 0.4f * energy)
    for (layer in 0..1) {
        val path = Path()
        val n = wave.size
        for (i in 0..n) {
            val k = i % n
            val a = (k.toFloat() / n) * 2 * PI.toFloat() - PI.toFloat() / 2
            val rr = base + wave[k].coerceIn(-1f, 1f) * amp * (if (layer == 0) 1f else 0.6f)
            val p = Offset(g.c.x + cos(a) * rr, g.c.y + sin(a) * rr)
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        path.close()
        val col = palette.barColor(if (layer == 0) 230 else 90)
        drawPath(path, col.copy(alpha = 0.25f), style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path, col, style = Stroke(if (layer == 0) 3.dp.toPx() else 2.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** LED retro: cada rayo es una columna de bloques que se encienden del centro hacia afuera. */
private fun DrawScope.drawLedRing(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val rays = 48
    val seg = 10
    val segLen = g.maxLen / seg
    val width = (PI.toFloat() * 2 * g.r / rays) * 0.55f
    val off = Color.White.copy(alpha = 0.06f)
    for (i in 0 until rays) {
        val a = (i.toFloat() / rays) * 2 * PI.toFloat() - PI.toFloat() / 2
        // espejo: la mitad derecha y la izquierda muestran el mismo espectro
        val v = sample(bars, if (i < rays / 2) i else rays - 1 - i, rays / 2) / 255f
        val lit = (v * seg).roundToInt()
        val dx = cos(a); val dy = sin(a)
        for (j in 0 until seg) {
            val f = j.toFloat() / seg
            val col = when {
                j >= lit -> off
                palette.isCustom -> palette.positionColor(f)
                f < 0.6f -> LED_GREEN
                f < 0.85f -> LED_AMBER
                else -> LED_RED
            }
            val r0 = g.r + 6f + j * segLen + 1.5f
            val r1 = r0 + segLen - 3f
            drawLine(col, Offset(g.c.x + dx * r0, g.c.y + dy * r0), Offset(g.c.x + dx * r1, g.c.y + dy * r1), strokeWidth = width)
        }
    }
}

/** Partículas: rayos de puntos y chispas que salen disparadas hacia afuera en cada golpe. */
private fun DrawScope.drawParticlesRing(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val rays = 40
    val gap = 6.dp.toPx()
    val dot = 1.8.dp.toPx()
    val spawn = fx.consumeBeat()
    for (i in 0 until rays) {
        val a = (i.toFloat() / rays) * 2 * PI.toFloat() - PI.toFloat() / 2
        val v = sample(bars, if (i < rays / 2) i else rays - 1 - i, rays / 2) / 255f
        val n = (v * g.maxLen / gap).toInt()
        val dx = cos(a); val dy = sin(a)
        for (j in 0 until n) {
            val rr = g.r + 8f + j * gap
            drawCircle(palette.barColor((j * 255 / max(1, n)).coerceIn(0, 255)), dot, Offset(g.c.x + dx * rr, g.c.y + dy * rr))
        }
        if (spawn && n > 1 && Random.nextFloat() < 0.5f && fx.particles.size < 160) {
            val rr = g.r + 8f + n * gap
            val speed = 1.5f + Random.nextFloat() * 2f
            fx.particles += FxState.Particle(g.c.x + dx * rr, g.c.y + dy * rr, dx * speed, dy * speed, 1f)
        }
    }
    val spark = palette.barColor(255)
    for (p in fx.particles) {
        drawCircle(spark.copy(alpha = 0.3f * p.life), dot * 2.2f, Offset(p.x, p.y))
        drawCircle(Color.White.copy(alpha = p.life), dot * 0.9f, Offset(p.x, p.y))
    }
}

/** Aurora: tres anillos rellenos que respiran con el espectro. */
private fun DrawScope.drawAuroraRing(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val layers = listOf(Triple(palette.barColor(60), 0.35f, 1f), Triple(palette.barColor(160), 0.45f, 0.75f), Triple(palette.barColor(245), 0.6f, 0.5f))
    layers.forEachIndexed { k, (color, alpha, scale) ->
        val path = Path()
        val n = 96
        for (i in 0..n) {
            val t = (i % n).toFloat() / n
            val a = t * 2 * PI.toFloat() - PI.toFloat() / 2
            val idx = if (t < 0.5f) t * 2 else (1 - t) * 2
            val v = sample(bars, (idx * (bars.size - 1)).toInt().coerceIn(0, bars.size - 1), bars.size) / 255f
            val rr = g.r + 4f + (v * 0.8f + 0.1f) * g.maxLen * scale + sin(a * 3 + fx.timeSec * (1 + k)) * 4.dp.toPx()
            val p = Offset(g.c.x + cos(a) * rr, g.c.y + sin(a) * rr)
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        path.close()
        drawPath(path, color.copy(alpha = alpha))
    }
}

/** 3 · LED retro estilo vúmetro: verde, ámbar y rojo, con pico blanco. */
private fun DrawScope.drawLed(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val cols = 24
    val seg = 14
    val w = size.width / cols
    val pad = 4f
    val sh = (size.height - pad * 2) / seg
    val off = Color.White.copy(alpha = 0.05f)
    for (i in 0 until cols) {
        val lit = (sample(bars, i, cols) / 255f * seg).roundToInt()
        for (j in 0 until seg) {
            val f = j.toFloat() / seg
            val col = when {
                j >= lit -> off
                palette.isCustom -> palette.positionColor(f) // LED con la paleta épica elegida
                f < 0.6f -> LED_GREEN
                f < 0.85f -> LED_AMBER
                else -> LED_RED
            }
            drawRect(col, Offset(i * w + 2f, size.height - pad - (j + 1) * sh + 1f), Size(w - 4f, sh - 2f))
        }
        val pk = (sample(fx.peaks, i, cols) * seg).roundToInt()
        drawRect(Color.White, Offset(i * w + 2f, size.height - pad - pk * sh), Size(w - 4f, 2.dp.toPx()))
    }
}

private val LED_GREEN = Color(0xFF22E06A)
private val LED_AMBER = Color(0xFFFFB020)
private val LED_RED = Color(0xFFFF3B3B)

/** 4 · Aurora: tres ondas rellenas que se mueven con el espectro. */
private fun DrawScope.drawAurora(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val layers = listOf(Triple(palette.barColor(60), 0.35f, 0.55f), Triple(palette.barColor(160), 0.45f, 0.75f), Triple(palette.barColor(245), 0.6f, 0.95f))
    val step = 6.dp.toPx()
    val wobble = 8.dp.toPx()
    layers.forEachIndexed { k, (color, alpha, scale) ->
        val path = Path().apply {
            moveTo(0f, size.height)
            var x = 0f
            while (x <= size.width + step) {
                val v = sample(bars, ((x / size.width) * (bars.size - 1)).toInt().coerceIn(0, bars.size - 1), bars.size) / 255f
                val y = size.height - (v * 0.6f + 0.15f) * size.height * scale - sin(x * 0.02f + fx.timeSec * (1 + k) + k) * wobble
                lineTo(x, y)
                x += step
            }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path, Brush.verticalGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * 0.25f))))
    }
}

/** 5 · Partículas: columnas de puntos que disparan chispas en cada golpe de bajo. */
private fun DrawScope.drawParticles(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val cols = 32
    val gap = 6.dp.toPx()
    val dot = 1.8.dp.toPx()
    val w = size.width / cols
    val spawn = fx.consumeBeat()
    for (i in 0 until cols) {
        val x = i * w + w / 2
        val n = ((sample(bars, i, cols) / 255f) * (size.height - gap) / gap).toInt()
        for (j in 0 until n) {
            val col = palette.barColor((j * 255 / max(1, n)).coerceIn(0, 255))
            drawCircle(col.copy(alpha = 0.45f + 0.55f * j / max(1, n)), dot, Offset(x, size.height - gap / 2 - j * gap))
        }
        if (spawn && n > 2 && Random.nextFloat() < 0.6f && fx.particles.size < 160) {
            fx.particles += FxState.Particle(x, size.height - n * gap, Random.nextFloat() - 0.5f, -1.5f - Random.nextFloat() * 2.5f, 1f)
        }
    }
    val spark = palette.barColor(255)
    for (p in fx.particles) {
        drawCircle(spark.copy(alpha = 0.3f * p.life), dot * 2.2f, Offset(p.x, p.y))
        drawCircle(Color.White.copy(alpha = p.life), dot * 0.9f, Offset(p.x, p.y))
    }
}

/** 6 · Espejo desde el centro hacia los lados, con los colores de la carátula si los hay. */
private fun DrawScope.drawCenterMirror(bars: FloatArray, palette: VisualizerPalette, artwork: List<Color>?) {
    val n = 32
    val mid = size.width / 2
    val cy = size.height / 2
    val w = mid / n
    val radius = min(w / 2 - 1f, 4.dp.toPx())
    for (i in 0 until n) {
        val v = sample(bars, i, n)
        val h = (v / 255f) * size.height * 0.45f
        val col = when {
            // Paleta épica: degradado por posición, con el último color en el centro (como el ejemplo "Cyber")
            palette.isCustom -> palette.positionColor(1f - i / (n - 1f))
            artwork != null && artwork.size >= 2 -> lerp(artwork[0], artwork[1], i / (n - 1f))
            else -> palette.barColor(v.toInt())
        }
        for (x in floatArrayOf(mid + i * w + 1f, mid - (i + 1) * w + 1f)) {
            drawRoundRect(col.copy(alpha = 0.25f), Offset(x - 2f, cy - h - 2f), Size(w + 2f, h * 2 + 5f), CornerRadius(radius, radius))
            drawRoundRect(col, Offset(x, cy - h), Size(w - 2f, h * 2 + 1f), CornerRadius(radius, radius))
        }
    }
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
