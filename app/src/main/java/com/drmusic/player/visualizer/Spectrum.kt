package com.drmusic.player.visualizer

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** FFT radix-2 in situ (n potencia de 2). */
class Fft(val n: Int) {
    init { require(n > 0 && n and (n - 1) == 0) { "n debe ser potencia de 2" } }

    private val cosT = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
    private val sinT = FloatArray(n / 2) { sin(2 * PI * it / n).toFloat() }
    private val rev = IntArray(n).also { r ->
        val bits = Integer.numberOfTrailingZeros(n)
        for (i in 0 until n) r[i] = Integer.reverse(i) ushr (32 - bits)
    }
    private val window = FloatArray(n) { (0.5 - 0.5 * cos(2 * PI * it / (n - 1))).toFloat() } // Hann
    private val re = FloatArray(n)
    private val im = FloatArray(n)

    /** Magnitudes normalizadas (|X|/n) de los n/2 bins para [samples] (tamaño n). */
    fun magnitudes(samples: FloatArray, out: FloatArray) {
        for (i in 0 until n) { re[rev[i]] = samples[i] * window[i]; im[rev[i]] = 0f }
        var size = 2
        while (size <= n) {
            val half = size / 2
            val step = n / size
            var start = 0
            while (start < n) {
                var k = 0
                for (j in start until start + half) {
                    val c = cosT[k]; val s = sinT[k]
                    val l = j + half
                    val tr = re[l] * c + im[l] * s
                    val ti = -re[l] * s + im[l] * c
                    re[l] = re[j] - tr; im[l] = im[j] - ti
                    re[j] += tr; im[j] += ti
                    k += step
                }
                start += size
            }
            size *= 2
        }
        val inv = 1f / n
        for (k in 0 until n / 2) out[k] = sqrt(re[k] * re[k] + im[k] * im[k]) * inv
    }
}

/**
 * Convierte magnitudes FFT en [bars] barras 0..255, al estilo de getByteFrequencyData
 * de Web Audio (escala dB entre [minDb] y [maxDb]), con bandas logarítmicas,
 * suavizado temporal y caída gradual.
 */
class SpectrumMapper(
    private val fftSize: Int,
    val bars: Int = 64,
    private val minHz: Float = 40f,
    private val maxHz: Float = 16_000f,
    private val minDb: Float = -100f,
    private val maxDb: Float = -30f,
    private val smoothing: Float = 0.8f,      // como smoothingTimeConstant de Web Audio
    private val fallPerFrame: Float = 6f,     // caída máxima por frame (unidades 0..255)
) {
    private val smoothed = FloatArray(bars)
    private val shown = FloatArray(bars)
    private var lastRate = -1
    private var bandStart = IntArray(bars)
    private var bandEnd = IntArray(bars)

    private fun buildBands(sampleRate: Int) {
        lastRate = sampleRate
        val binHz = sampleRate.toFloat() / fftSize
        val nyquistBin = fftSize / 2 - 1
        val ratio = (maxHz / minHz)
        for (b in 0 until bars) {
            val f0 = minHz * ratio.pow(b.toFloat() / bars)
            val f1 = minHz * ratio.pow((b + 1).toFloat() / bars)
            val s = (f0 / binHz).toInt().coerceIn(1, nyquistBin)
            val e = (f1 / binHz).toInt().coerceIn(s, nyquistBin)
            bandStart[b] = s
            bandEnd[b] = e
        }
    }

    /** Frecuencia central aproximada de la barra [b] (Hz). */
    fun centerHz(b: Int): Float {
        val ratio = maxHz / minHz
        return minHz * ratio.pow((b + 0.5f) / bars)
    }

    /** Procesa un frame. [mags] tiene fftSize/2 valores. Escribe 0..255 en [out]. */
    fun map(mags: FloatArray, sampleRate: Int, out: FloatArray) {
        if (sampleRate != lastRate) buildBands(sampleRate)
        for (b in 0 until bars) {
            var peak = 0f
            for (k in bandStart[b]..bandEnd[b]) peak = max(peak, mags[k])
            smoothed[b] = smoothing * smoothed[b] + (1 - smoothing) * peak
            val db = if (smoothed[b] <= 1e-9f) minDb else 20f * log10(smoothed[b])
            val v = ((db - minDb) / (maxDb - minDb) * 255f).coerceIn(0f, 255f)
            shown[b] = if (v >= shown[b]) v else max(v, shown[b] - fallPerFrame)
            out[b] = shown[b]
        }
    }

    /** Sin audio: las barras bajan suavemente hasta cero. */
    fun decay(out: FloatArray) {
        for (b in 0 until bars) {
            smoothed[b] *= smoothing
            shown[b] = max(0f, shown[b] - fallPerFrame)
            out[b] = shown[b]
        }
    }
}
