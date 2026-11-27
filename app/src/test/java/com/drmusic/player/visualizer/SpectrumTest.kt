package com.drmusic.player.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.sin

class SpectrumTest {

    private val n = 2048
    private val rate = 44_100

    private fun sine(hz: Double, amp: Float = 0.5f) = FloatArray(n) { (amp * sin(2 * PI * hz * it / rate)).toFloat() }

    private fun barsFor(samples: FloatArray, frames: Int = 30): FloatArray {
        val fft = Fft(n)
        val mapper = SpectrumMapper(n, 64)
        val mags = FloatArray(n / 2)
        val out = FloatArray(64)
        repeat(frames) { fft.magnitudes(samples, mags); mapper.map(mags, rate, out) }
        return out
    }

    @Test
    fun `fft ubica un seno en su bin`() {
        val mags = FloatArray(n / 2)
        Fft(n).magnitudes(sine(1000.0), mags)
        val peakBin = mags.indices.maxBy { mags[it] }
        assertEquals((1000.0 * n / rate).toInt().toFloat(), peakBin.toFloat(), 1f)
    }

    @Test
    fun `produce 64 barras en rango 0-255`() {
        val out = barsFor(sine(440.0))
        assertEquals(64, out.size)
        assertTrue(out.all { it in 0f..255f })
    }

    @Test
    fun `un seno de 1 kHz enciende la barra de 1 kHz`() {
        val mapper = SpectrumMapper(n, 64)
        val out = barsFor(sine(1000.0))
        val peak = out.indices.maxBy { out[it] }
        // la barra pico debe estar a menos de una barra (en escala log) de 1 kHz
        val octavesOff = abs(log2(mapper.centerHz(peak) / 1000f))
        assertTrue("pico en ${mapper.centerHz(peak)} Hz", octavesOff < 0.15f)
        assertTrue(out[peak] > 200f)
    }

    @Test
    fun `silencio da barras en cero y la caida es gradual`() {
        assertTrue(barsFor(FloatArray(n)).all { it == 0f })

        val fft = Fft(n)
        val mapper = SpectrumMapper(n, 64, fallPerFrame = 6f)
        val mags = FloatArray(n / 2)
        val out = FloatArray(64)
        repeat(30) { fft.magnitudes(sine(1000.0), mags); mapper.map(mags, rate, out) }
        val before = out.max()
        mapper.decay(out)
        val after = out.max()
        assertEquals(before - 6f, after, 0.01f) // baja como máximo 6 por frame
    }
}
