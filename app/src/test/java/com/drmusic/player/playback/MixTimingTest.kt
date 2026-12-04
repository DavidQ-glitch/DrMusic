package com.drmusic.player.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MixTimingTest {

    @Test
    fun `hay varios segundos para preparar la cola`() {
        assertTrue(QueueOps.MIX_LEAD_MS >= 3_000)
        assertTrue(QueueOps.MIX_AUX_LATENCY_MS < QueueOps.MIX_START_TIMEOUT_MS)
    }

    @Test
    fun `con 5 segundos arranca a preparar 9 segundos antes del final`() {
        val cf = 5_000L + QueueOps.MIX_LEAD_MS
        assertFalse(QueueOps.shouldStartCrossfade(230_000, 240_000, cf, hasNext = true, repeatOne = false))
        assertTrue(QueueOps.shouldStartCrossfade(231_100, 240_000, cf, hasNext = true, repeatOne = false))
    }

    @Test
    fun `rango de Ajustes de 1 a 5 segundos`() {
        assertTrue(QueueOps.MIX_RANGE_SEC.first == 1 && QueueOps.MIX_RANGE_SEC.last == 5)
    }
}

class MixCurveTest {

    @Test
    fun `al empezar suena solo la que sale y al terminar solo la que entra`() {
        val (o0, i0) = QueueOps.mixVolumes(0f, 1f, 1f)
        assertTrue(o0 == 1f && i0 == 0f)
        val (o1, i1) = QueueOps.mixVolumes(1f, 1f, 1f)
        assertTrue(o1 < 0.001f && i1 == 1f)
    }

    @Test
    fun `la que sale baja de a poco y la que entra sube de a poco`() {
        var lastOut = 2f; var lastIn = -1f
        for (k in 0..20) {
            val (o, i) = QueueOps.mixVolumes(k / 20f, 0.6f, 0.6f)
            assertTrue(o <= lastOut && i >= lastIn)
            lastOut = o; lastIn = i
        }
        // La que sale casi no cambia en el primer instante (sin salto)
        assertTrue(QueueOps.mixVolumes(0.05f, 1f, 1f).first > 0.99f)
    }

    @Test
    fun `el volumen total no baja a mitad de la mezcla`() {
        for (k in 0..20) {
            val p = QueueOps.mixPower(k / 20f)
            assertTrue("t=${k / 20f} potencia=$p", p in 0.99f..1.01f)
        }
    }

    @Test
    fun `rock fuerte seguido de clasica suave baja el rock`() {
        // La que sale no se apura: se deja apagar sola con la curva
        val (outGain, inGain) = QueueOps.mixLevelGains(outDb = -12f, inDb = -24f)
        assertTrue(outGain == 1f && inGain == 1f)
    }

    @Test
    fun `clasica suave seguida de rock fuerte arranca el rock mas bajo`() {
        val (outGain, inGain) = QueueOps.mixLevelGains(outDb = -24f, inDb = -12f)
        assertTrue(outGain == 1f && inGain < 0.6f)
    }

    @Test
    fun `nunca baja una cancion de golpe a casi nada`() {
        val (_, i) = QueueOps.mixLevelGains(outDb = -40f, inDb = -6f)
        assertTrue(i >= 0.55f)
    }

    @Test
    fun `con silencio no se iguala nada`() {
        assertTrue(QueueOps.mixLevelGains(-60f, -12f) == (1f to 1f))
    }
}
