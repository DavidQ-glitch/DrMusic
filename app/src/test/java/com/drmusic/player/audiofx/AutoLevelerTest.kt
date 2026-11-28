package com.drmusic.player.audiofx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoLevelerTest {

    /** Simula varios ticks seguidos con el mismo nivel medido. */
    private fun settle(rmsDb: Float, peakDb: Float = -30f, start: Float = 0f, manualDb: Float = 0f, ticks: Int = 100): Float {
        var g = start
        repeat(ticks) { g = AutoLeveler.next(g, rmsDb, peakDb, manualDb) }
        return g
    }

    @Test
    fun `una cancion baja sube hasta el nivel objetivo`() {
        assertEquals(10f, settle(-26f), 0.01f) // -26 dB → +10 dB para llegar a -16
    }

    @Test
    fun `no sube mas que el maximo aunque la cancion sea muy baja`() {
        assertEquals(AutoLeveler.MAX_GAIN_DB, settle(-45f, peakDb = -40f), 0.01f)
    }

    @Test
    fun `una cancion fuerte no se atenua`() {
        assertEquals(0f, settle(-8f, peakDb = -0.1f), 0.01f)
    }

    @Test
    fun `sube despacio y baja mas rapido`() {
        assertEquals(0.75f, AutoLeveler.next(0f, -30f, -30f), 0.001f)
        assertEquals(8f, AutoLeveler.next(10f, -8f, -30f), 0.001f)
    }

    @Test
    fun `en silencio o fundido mantiene la ganancia`() {
        assertEquals(6f, AutoLeveler.next(6f, -70f, -40f), 0.001f)
        assertTrue(settle(-70f, peakDb = -40f, start = 4f) == 4f)
    }

    @Test
    fun `cancion baja con picos altos no sube hasta saturar`() {
        // RMS -26 pediría +10 dB, pero con picos en -4 dBFS solo caben 3 dB hasta el techo de -1
        assertEquals(3f, settle(-26f, peakDb = -4f), 0.01f)
    }

    @Test
    fun `si llega un pico fuerte la ganancia baja de inmediato`() {
        assertEquals(2f, AutoLeveler.next(10f, -26f, -3f), 0.001f)
    }

    @Test
    fun `el volumen extra manual consume el margen del nivelador`() {
        // Margen 10 dB (picos -11), el usuario ya suma 6 → el nivelador solo puede 4
        assertEquals(4f, settle(-30f, peakDb = -11f, manualDb = 6f), 0.01f)
    }

    @Test
    fun `la ganancia total respeta el margen solo si se prioriza la calidad`() {
        assertEquals(2f, AutoLeveler.totalGainDb(10f, 0f, -3f, protect = true, maxDb = 18f), 0.001f)
        assertEquals(10f, AutoLeveler.totalGainDb(10f, 0f, -3f, protect = false, maxDb = 18f), 0.001f)
        assertEquals(0f, AutoLeveler.totalGainDb(10f, 0f, 0f, protect = true, maxDb = 18f), 0.001f)
    }

    @Test
    fun `el preamplificador compensa los refuerzos del ecualizador`() {
        assertEquals(0f, AutoLeveler.eqPreampDb(false, listOf(600, 300), 1000), 0.001f)
        assertEquals(0f, AutoLeveler.eqPreampDb(true, listOf(-300, 0, -200), 0), 0.001f)
        assertEquals(-6f, AutoLeveler.eqPreampDb(true, listOf(600, 300, -200), 0), 0.001f)
        assertEquals(-9f, AutoLeveler.eqPreampDb(true, listOf(600), 500), 0.001f)
    }
}
