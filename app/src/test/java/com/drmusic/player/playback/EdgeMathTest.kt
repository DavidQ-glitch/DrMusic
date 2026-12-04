package com.drmusic.player.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeMathTest {

    private fun levels(vararg parts: Pair<Int, Float>): FloatArray =
        parts.flatMap { (ms, db) -> List(ms / EdgeMath.WINDOW_MS) { db } }.toFloatArray()

    @Test
    fun `encuentra donde termina la musica antes del silencio final`() {
        // 10 s de música y 5 s de silencio, analizados desde el segundo 200
        val db = levels(10_000 to -14f, 5_000 to -70f)
        assertEquals(210_000L, EdgeMath.lastSoundEndMs(db, offsetMs = 200_000))
    }

    @Test
    fun `un final apagado cuenta como silencio`() {
        val db = levels(8_000 to -14f, 4_000 to -48f)
        assertEquals(8_000L, EdgeMath.lastSoundEndMs(db, 0))
    }

    @Test
    fun `saltea el silencio del comienzo pero no mas de 3 segundos`() {
        assertEquals(1_500L, EdgeMath.firstSoundMs(levels(1_500 to -80f, 4_000 to -20f)))
        assertEquals(3_000L, EdgeMath.firstSoundMs(levels(5_000 to -80f, 1_000 to -20f)))
    }

    @Test
    fun `una intro suave no se saltea`() {
        assertEquals(0L, EdgeMath.firstSoundMs(levels(3_000 to -45f, 3_000 to -15f)))
    }

    @Test
    fun `nivel del comienzo y del final de la musica`() {
        val s = EdgeMath.start(levels(1_000 to -80f, 5_000 to -20f))
        assertEquals(1_000L, s.contentStartMs)
        assertEquals(-20f, s.levelDb, 0.1f)
        val e = EdgeMath.end(levels(10_000 to -12f, 3_000 to -80f), offsetMs = 0, mixMs = 4_000, fallbackEndMs = 13_000)
        assertEquals(10_000L, e.contentEndMs)
        assertEquals(-12f, e.levelDb, 0.1f)
    }

    @Test
    fun `todo silencio usa el final del archivo`() {
        val e = EdgeMath.end(levels(5_000 to -90f), 0, 3_000, fallbackEndMs = 5_000)
        assertEquals(5_000L, e.contentEndMs)
        assertTrue(e.levelDb < -50f)
    }
}
