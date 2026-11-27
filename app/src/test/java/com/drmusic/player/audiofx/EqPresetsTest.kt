package com.drmusic.player.audiofx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqPresetsTest {

    private val fiveBand = listOf(60f, 230f, 910f, 3600f, 14000f)
    private val tenBand = listOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

    @Test
    fun `en 5 bandas coincide con los puntos de referencia`() {
        val rock = EqPresets.builtIn.first { it.id == "rock" }
        assertEquals(listOf(500, 300, -100, 300, 500), EqPresets.levelsFor(rock.points, fiveBand, -1500, 1500))
    }

    @Test
    fun `se adapta a 10 bandas interpolando y extrapolando plano`() {
        val bass = EqPresets.builtIn.first { it.id == "bass" }
        val levels = EqPresets.levelsFor(bass.points, tenBand, -1500, 1500)
        assertEquals(10, levels.size)
        assertEquals(800, levels[0]) // por debajo de 60 Hz se mantiene el primer punto
        assertTrue(levels[2] in 500..800) // 125 Hz entre 60 (8 dB) y 230 (5 dB)
        assertEquals(0, levels[9])
    }

    @Test
    fun `respeta el rango del dispositivo`() {
        val bass = EqPresets.builtIn.first { it.id == "bass" }
        assertEquals(600, EqPresets.levelsFor(bass.points, listOf(60f), -600, 600).single())
    }

    @Test
    fun `plano es cero en cualquier banda`() {
        val flat = EqPresets.builtIn.first { it.id == EqPresets.FLAT }
        assertTrue(EqPresets.levelsFor(flat.points, tenBand, -1500, 1500).all { it == 0 })
    }
}
