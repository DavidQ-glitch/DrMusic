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
import androidx.compose.ui.graphics.drawscope.rotate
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
                VisualizerStyle.SPIRAL -> drawSpiral(bars, fx, palette)
                VisualizerStyle.RINGS -> drawRings(bars, fx, palette)
                VisualizerStyle.STARBURST -> drawStarburst(bars, fx, palette)
                VisualizerStyle.PETALS -> drawPetals(bars, fx, palette)
                VisualizerStyle.MOUNTAIN -> drawMountainRing(bars, fx, palette)
                VisualizerStyle.DOT_MATRIX -> drawDotMatrixRing(bars, fx, palette)
                VisualizerStyle.DOUBLE_WAVE -> drawDoubleWaveRing(vm.engine.wave, bars, fx, palette)
                VisualizerStyle.BLOCKS_3D -> drawBlocksRing(bars, fx, palette)
                VisualizerStyle.BATTERY -> drawBatteryRing(bars, fx, palette)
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
                VisualizerStyle.SPIRAL -> drawSpiral(bars, fx, palette)
                VisualizerStyle.RINGS -> drawRings(bars, fx, palette)
                VisualizerStyle.STARBURST -> drawStarburst(bars, fx, palette)
                VisualizerStyle.PETALS -> drawPetals(bars, fx, palette)
                VisualizerStyle.MOUNTAIN -> drawMountain(bars, fx, palette)
                VisualizerStyle.DOT_MATRIX -> drawDotMatrix(bars, palette)
                VisualizerStyle.DOUBLE_WAVE -> drawDoubleWave(vm.engine.wave, bars, fx, palette)
                VisualizerStyle.BLOCKS_3D -> drawBlocks3d(bars, palette)
                VisualizerStyle.BATTERY -> drawBattery(bars, fx, palette)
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

// ---------------------------------------------------------------- estilos 1.2.6

/** Espiral: el espectro enroscado en dos vueltas alrededor de la carátula, girando despacio. */
private fun DrawScope.drawSpiral(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val n = 96
    val turns = 2f
    val width = 2.6.dp.toPx()
    for (i in 0 until n) {
        val t = i.toFloat() / n
        val a = t * turns * 2 * PI.toFloat() + fx.timeSec * 0.35f
        val v = sample(bars, (t * (bars.size - 1)).toInt(), bars.size) / 255f
        val r0 = g.r + 6f + t * g.maxLen * 0.45f
        val r1 = r0 + 3f + v * g.maxLen * 0.5f
        val col = palette.positionColor(t)
        val s = Offset(g.c.x + cos(a) * r0, g.c.y + sin(a) * r0)
        val e = Offset(g.c.x + cos(a) * r1, g.c.y + sin(a) * r1)
        drawLine(col.copy(alpha = 0.25f), s, e, strokeWidth = width * 2.2f, cap = StrokeCap.Round)
        drawLine(col, s, e, strokeWidth = width, cap = StrokeCap.Round)
    }
}

/** Anillos: círculos concéntricos que laten, cada uno con una banda del espectro (graves adentro). */
private fun DrawScope.drawRings(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val count = 6
    val band = bars.size / count
    for (k in 0 until count) {
        var e = 0f
        for (i in k * band until (k + 1) * band) e += bars[i]
        e = e / band / 255f
        val base = g.r + 6f + (k + 0.5f) * g.maxLen / count
        val r = base + e * g.maxLen / count * 0.9f
        val col = palette.positionColor(k / (count - 1f))
        drawCircle(col.copy(alpha = 0.15f + 0.25f * e), r, g.c, style = Stroke((6 + 10 * e).dp.toPx()))
        drawCircle(col.copy(alpha = 0.5f + 0.5f * e), r, g.c, style = Stroke((1.5f + 2.5f * e).dp.toPx()))
    }
}

/** Estallido: rayos finos que salen disparados del centro, más largos con los golpes de bajo. */
private fun DrawScope.drawStarburst(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val rays = 72
    for (i in 0 until rays) {
        val a = (i.toFloat() / rays) * 2 * PI.toFloat() + fx.timeSec * 0.15f
        val v = sample(bars, if (i < rays / 2) i else rays - 1 - i, rays / 2) / 255f
        val len = (v * (if (i % 2 == 0) 1f else 0.6f) + fx.beat * 0.15f).coerceAtMost(1f) * g.maxLen
        val r0 = g.r + 4f
        val col = palette.barColor((v * 255).toInt())
        val s = Offset(g.c.x + cos(a) * r0, g.c.y + sin(a) * r0)
        val e = Offset(g.c.x + cos(a) * (r0 + len), g.c.y + sin(a) * (r0 + len))
        drawLine(col.copy(alpha = 0.3f), s, e, strokeWidth = 3.5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(col, s, e, strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
    }
    if (fx.beat > 0f) drawCircle(palette.barColor(255).copy(alpha = 0.18f * fx.beat), g.r + g.maxLen * 0.2f, g.c)
}

/** Pétalos: una flor que se abre con la música, cada pétalo es una banda del espectro. */
private fun DrawScope.drawPetals(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val count = 12
    for (layer in 0..1) for (k in 0 until count) {
        val idx = if (k < count / 2) k else count - 1 - k
        val v = sample(bars, idx, count / 2) / 255f
        val deg = k * 360f / count + fx.timeSec * 6f + layer * (180f / count)
        val len = g.maxLen * (0.35f + 0.65f * v) * (if (layer == 0) 1f else 0.6f)
        val w = (2 * PI.toFloat() * g.r / count) * (if (layer == 0) 0.55f else 0.4f)
        val col = palette.positionColor(if (layer == 0) 0.25f + 0.75f * v else 0.9f)
        rotate(deg, g.c) {
            drawOval(
                col.copy(alpha = if (layer == 0) 0.55f else 0.75f),
                topLeft = Offset(g.c.x - w / 2, g.c.y - g.r - 2f - len),
                size = Size(w, len + 6f),
            )
        }
    }
}

/** Montaña: el espectro como una cordillera rellena, con la cresta iluminada. */
private fun DrawScope.drawMountain(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val n = 48
    val pts = List(n) { i ->
        val v = sample(bars, i, n) / 255f
        Offset(i * size.width / (n - 1), size.height - 2f - v * size.height * 0.9f)
    }
    val ridge = smoothPath(pts, closed = false)
    val area = Path().apply { addPath(ridge); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
    val colors = listOf(palette.positionColor(0f), palette.positionColor(0.5f), palette.positionColor(1f))
    drawPath(area, Brush.horizontalGradient(colors.map { it.copy(alpha = 0.55f) }))
    drawPath(area, Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f))))
    drawPath(ridge, Brush.horizontalGradient(colors), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawMountainRing(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val n = 64
    val pts = List(n) { i ->
        val t = i.toFloat() / n
        val a = t * 2 * PI.toFloat() - PI.toFloat() / 2
        val idx = if (t < 0.5f) t * 2 else (1 - t) * 2
        val v = sample(bars, (idx * (bars.size - 1)).toInt(), bars.size) / 255f
        val rr = g.r + 4f + v * g.maxLen * 0.95f
        Offset(g.c.x + cos(a) * rr, g.c.y + sin(a) * rr)
    }
    val path = smoothPath(pts, closed = true)
    drawPath(path, Brush.radialGradient(listOf(palette.positionColor(0f).copy(alpha = 0.7f), palette.positionColor(1f).copy(alpha = 0.35f)), g.c, g.r + g.maxLen))
    drawPath(path, palette.positionColor(1f), style = Stroke(2.dp.toPx()))
}

/** Matriz de puntos: como un panel de LEDs redondos, con los apagados apenas visibles. */
private fun DrawScope.drawDotMatrix(bars: FloatArray, palette: VisualizerPalette) {
    val cols = 24
    val rows = 12
    val cw = size.width / cols
    val rh = size.height / rows
    val r = min(cw, rh) * 0.36f
    val off = Color.White.copy(alpha = 0.06f)
    for (i in 0 until cols) {
        val lit = (sample(bars, i, cols) / 255f * rows).roundToInt()
        for (j in 0 until rows) {
            val c = Offset(i * cw + cw / 2, size.height - j * rh - rh / 2)
            if (j < lit) {
                val col = palette.positionColor(j / (rows - 1f))
                drawCircle(col.copy(alpha = 0.25f), r * 1.6f, c)
                drawCircle(col, r, c)
            } else drawCircle(off, r, c)
        }
    }
}

private fun DrawScope.drawDotMatrixRing(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val rays = 36
    val rows = 8
    val step = g.maxLen / rows
    val dot = min(step * 0.32f, (PI.toFloat() * g.r / rays) * 0.7f)
    val off = Color.White.copy(alpha = 0.06f)
    for (i in 0 until rays) {
        val a = (i.toFloat() / rays) * 2 * PI.toFloat() - PI.toFloat() / 2
        val lit = (sample(bars, if (i < rays / 2) i else rays - 1 - i, rays / 2) / 255f * rows).roundToInt()
        for (j in 0 until rows) {
            val rr = g.r + 8f + j * step + step / 2
            val c = Offset(g.c.x + cos(a) * rr, g.c.y + sin(a) * rr)
            if (j < lit) drawCircle(palette.positionColor(j / (rows - 1f)), dot, c) else drawCircle(off, dot, c)
        }
    }
}

/** Doble onda: dos ondas entrelazadas que se cruzan, una por cada extremo de la paleta. */
private fun DrawScope.drawDoubleWave(wave: FloatArray, bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val mid = size.height / 2
    val energy = bars.average().toFloat() / 255f
    val n = 64
    for (k in 0..1) {
        val pts = List(n) { i ->
            val t = i.toFloat() / (n - 1)
            val w = wave[(t * (wave.size - 1)).toInt()].coerceIn(-1f, 1f)
            val swing = sin(t * 2 * PI.toFloat() * 1.5f + fx.timeSec * (if (k == 0) 2f else -2.6f))
            val y = mid + (w * 0.5f + swing * (0.2f + 0.5f * energy)) * mid * 0.85f * (if (k == 0) 1f else -1f)
            Offset(t * size.width, y)
        }
        val path = smoothPath(pts, closed = false)
        val col = palette.positionColor(if (k == 0) 0.15f else 0.95f)
        drawPath(path, col.copy(alpha = 0.25f), style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path, col, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawDoubleWaveRing(wave: FloatArray, bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val energy = bars.average().toFloat() / 255f
    val base = g.r + 8.dp.toPx() + g.maxLen * 0.3f
    val n = 90
    for (k in 0..1) {
        val pts = List(n) { i ->
            val t = i.toFloat() / n
            val a = t * 2 * PI.toFloat() - PI.toFloat() / 2
            val w = wave[(t * (wave.size - 1)).toInt()].coerceIn(-1f, 1f)
            val swing = sin(a * 4 + fx.timeSec * (if (k == 0) 1.5f else -1.9f))
            val rr = base + (w * 0.4f + swing * (0.25f + 0.4f * energy)) * g.maxLen * 0.5f * (if (k == 0) 1f else -1f)
            Offset(g.c.x + cos(a) * rr, g.c.y + sin(a) * rr)
        }
        val path = smoothPath(pts, closed = true)
        val col = palette.positionColor(if (k == 0) 0.15f else 0.95f)
        drawPath(path, col.copy(alpha = 0.25f), style = Stroke(7.dp.toPx()))
        drawPath(path, col, style = Stroke(2.dp.toPx()))
    }
}

/** Bloques 3D: columnas con tapa y costado iluminados, como cubos apilados. */
private fun DrawScope.drawBlocks3d(bars: FloatArray, palette: VisualizerPalette) {
    val cols = 16
    val depth = min(size.width / cols * 0.35f, 10.dp.toPx())
    val w = size.width / cols - depth - 3f
    for (i in 0 until cols) {
        val v = sample(bars, i, cols) / 255f
        val h = v * (size.height - depth - 4f)
        val x = i * (size.width / cols) + 1f
        val top = size.height - h
        val front = palette.positionColor(v)
        drawRect(front, Offset(x, top), Size(w, h))
        val lid = Path().apply { moveTo(x, top); lineTo(x + depth, top - depth); lineTo(x + w + depth, top - depth); lineTo(x + w, top); close() }
        drawPath(lid, lerp(front, Color.White, 0.45f))
        val side = Path().apply { moveTo(x + w, top); lineTo(x + w + depth, top - depth); lineTo(x + w + depth, size.height - depth); lineTo(x + w, size.height); close() }
        drawPath(side, lerp(front, Color.Black, 0.4f))
    }
}

private fun DrawScope.drawBlocksRing(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val rays = 32
    val width = (2 * PI.toFloat() * g.r / rays) * 0.62f
    for (i in 0 until rays) {
        val a = (i.toFloat() / rays) * 2 * PI.toFloat() - PI.toFloat() / 2
        val v = sample(bars, if (i < rays / 2) i else rays - 1 - i, rays / 2) / 255f
        val r0 = g.r + 6f
        val r1 = r0 + 4f + v * g.maxLen
        val dx = cos(a); val dy = sin(a)
        val col = palette.positionColor(v)
        // costado (sombra corrida) + frente + tapa clara
        val shift = Offset(-dy, dx) * (width * 0.35f)
        drawLine(lerp(col, Color.Black, 0.45f), Offset(g.c.x + dx * r0, g.c.y + dy * r0) + shift, Offset(g.c.x + dx * r1, g.c.y + dy * r1) + shift, strokeWidth = width)
        drawLine(col, Offset(g.c.x + dx * r0, g.c.y + dy * r0), Offset(g.c.x + dx * r1, g.c.y + dy * r1), strokeWidth = width)
        drawLine(lerp(col, Color.White, 0.5f), Offset(g.c.x + dx * (r1 - 3f), g.c.y + dy * (r1 - 3f)), Offset(g.c.x + dx * r1, g.c.y + dy * r1), strokeWidth = width)
    }
}

/** Curva suave (cuadráticas por los puntos medios) a través de [pts]. */
private fun smoothPath(pts: List<Offset>, closed: Boolean): Path = Path().apply {
    if (pts.isEmpty()) return@apply
    if (closed) {
        val n = pts.size
        val m0 = (pts[n - 1] + pts[0]) / 2f
        moveTo(m0.x, m0.y)
        for (i in 0 until n) {
            val p = pts[i]; val q = pts[(i + 1) % n]
            val m = (p + q) / 2f
            quadraticTo(p.x, p.y, m.x, m.y)
        }
        close()
    } else {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size - 1) {
            val m = (pts[i] + pts[i + 1]) / 2f
            quadraticTo(pts[i].x, pts[i].y, m.x, m.y)
        }
        lineTo(pts.last().x, pts.last().y)
    }
}

/**
 * Batería: rayos eléctricos en espejo que salen del centro y chispean con los agudos;
 * el núcleo brilla con los graves. Los rayos cambian de forma ~20 veces por segundo.
 */
private fun DrawScope.drawBattery(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val c = Offset(size.width / 2, size.height / 2)
    val (bass, treble) = bassTreble(bars)
    val tick = (fx.timeSec * 20).toInt()
    val segs = 12
    for (side in intArrayOf(-1, 1)) for (k in 0 until 3) {
        val rnd = Random(tick * 131 + k * 17 + side)
        val path = Path().apply { moveTo(c.x, c.y) }
        for (i in 1..segs) {
            val t = i.toFloat() / segs
            val x = c.x + side * t * size.width / 2
            val jitter = (rnd.nextFloat() - 0.5f) * size.height * (0.15f + 0.7f * treble) * (1f - t * 0.6f)
            val y = c.y + jitter + sin(fx.timeSec * 3 + k + i) * size.height * 0.06f
            path.lineTo(x, y)
        }
        drawBolt(path, palette.positionColor(k / 2f), bass)
    }
    drawCore(c, min(size.width, size.height) * (0.06f + 0.1f * bass), palette, bass)
}

private fun DrawScope.drawBatteryRing(bars: FloatArray, fx: FxState, palette: VisualizerPalette) {
    val g = ring(fx)
    val (bass, treble) = bassTreble(bars)
    val tick = (fx.timeSec * 20).toInt()
    val bolts = 10
    val segs = 8
    for (b in 0 until bolts) {
        val rnd = Random(tick * 97 + b)
        val v = sample(bars, if (b < bolts / 2) b else bolts - 1 - b, bolts / 2) / 255f
        val a0 = (b.toFloat() / bolts) * 2 * PI.toFloat() + fx.timeSec * 0.4f
        val len = g.maxLen * (0.35f + 0.65f * v)
        val path = Path()
        for (i in 0..segs) {
            val t = i.toFloat() / segs
            val a = a0 + (rnd.nextFloat() - 0.5f) * (0.08f + 0.35f * treble) * t
            val rr = g.r + 4f + t * len
            val p = Offset(g.c.x + cos(a) * rr, g.c.y + sin(a) * rr)
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        drawBolt(path, palette.positionColor(b.toFloat() / (bolts - 1)), bass)
    }
    drawCircle(palette.positionColor(0.8f).copy(alpha = 0.35f + 0.4f * bass), g.r + 3f, g.c, style = Stroke((2 + 3 * bass).dp.toPx()))
}

/** Un rayo: halo ancho de color + núcleo fino casi blanco. */
private fun DrawScope.drawBolt(path: Path, color: Color, bass: Float) {
    drawPath(path, color.copy(alpha = 0.18f), style = Stroke((7 + 6 * bass).dp.toPx(), cap = StrokeCap.Round))
    drawPath(path, color.copy(alpha = 0.6f), style = Stroke((2.5f + 2 * bass).dp.toPx(), cap = StrokeCap.Round))
    drawPath(path, lerp(color, Color.White, 0.7f), style = Stroke(1.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawCore(c: Offset, r: Float, palette: VisualizerPalette, bass: Float) {
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f), palette.positionColor(0.6f).copy(alpha = 0.5f), Color.Transparent), c, r * 2.5f), r * 2.5f, c)
    drawCircle(palette.positionColor(0.9f).copy(alpha = 0.3f + 0.5f * bass), r * 0.6f, c)
}

/** Energía de graves y agudos (0..1). */
private fun bassTreble(bars: FloatArray): Pair<Float, Float> {
    var b = 0f; var h = 0f
    for (i in 0 until 6) b += bars[i]
    for (i in bars.size / 2 until bars.size) h += bars[i]
    return (b / (6 * 255f)) to (h / ((bars.size - bars.size / 2) * 255f) * 1.6f).coerceAtMost(1f)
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
