package com.drmusic.player.audiofx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoLevelerTest {

    /** Simula varios ticks seguidos con el mismo nivel medido. */
    private fun settle(rmsDb: Float, start: Float = 0f, ticks: Int = 100): Float {
        var g = start
        repeat(ticks) { g = AutoLeveler.next(g, rmsDb) }
        return g
    }

    @Test
    fun `una cancion baja sube hasta el nivel objetivo`() {
        assertEquals(10f, settle(-26f), 0.01f) // -26 dB → +10 dB para llegar a -16
    }

    @Test
    fun `no sube mas que el maximo aunque la cancion sea muy baja`() {
        assertEquals(AutoLeveler.MAX_GAIN_DB, settle(-45f), 0.01f)
    }

    @Test
    fun `una cancion fuerte no se atenua`() {
        assertEquals(0f, settle(-8f), 0.01f)
    }

    @Test
    fun `sube despacio y baja mas rapido`() {
        assertEquals(0.75f, AutoLeveler.next(0f, -30f), 0.001f)
        assertEquals(8f, AutoLeveler.next(10f, -8f), 0.001f)
    }

    @Test
    fun `en silencio o fundido mantiene la ganancia`() {
        assertEquals(6f, AutoLeveler.next(6f, -70f), 0.001f)
        assertTrue(settle(-70f, start = 4f) == 4f)
    }
}
