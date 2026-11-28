package com.drmusic.player.visualizer

import androidx.media3.common.util.UnstableApi
import javax.inject.Inject
import javax.inject.Singleton

/** Calcula barras y forma de onda a partir del último PCM del [AudioTap]. Una llamada por frame. */
@androidx.annotation.OptIn(UnstableApi::class)
@Singleton
class VisualizerEngine @Inject constructor(private val tap: AudioTap) {
    private val fft = Fft(FFT_SIZE)
    private val mapper = SpectrumMapper(FFT_SIZE, BARS)
    private val samples = FloatArray(FFT_SIZE)
    private val mags = FloatArray(FFT_SIZE / 2)

    val bars = FloatArray(BARS)

    fun acquire() = tap.acquire()
    fun release() = tap.release()

    /** true cuando las barras ya cayeron a cero (se puede dejar de dibujar). */
    fun isSilent(): Boolean = bars.all { it < 0.5f }
    val wave = FloatArray(WAVE_POINTS)

    /** Actualiza [bars] y [wave]. [isPlaying] evita que el último buffer quede "congelado" al pausar. */
    fun update(isPlaying: Boolean) {
        val fresh = System.nanoTime() - tap.lastWriteNanos < STALE_NANOS
        if (isPlaying && fresh) {
            tap.snapshot(samples)
            fft.magnitudes(samples, mags)
            mapper.map(mags, tap.sampleRate, bars)
            val step = FFT_SIZE / WAVE_POINTS
            for (i in 0 until WAVE_POINTS) wave[i] = samples[i * step]
        } else {
            mapper.decay(bars)
            for (i in wave.indices) wave[i] *= 0.85f
        }
    }

    companion object {
        const val FFT_SIZE = 2048
        const val BARS = 64
        const val WAVE_POINTS = 256
        private const val STALE_NANOS = 250_000_000L
    }
}
