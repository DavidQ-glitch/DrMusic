package com.drmusic.player.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class CrossfadeDelayTest {

    @Test
    fun `lejos del final duerme hasta 5 segundos`() {
        assertEquals(5000L, QueueOps.crossfadeCheckDelay(positionMs = 10_000, durationMs = 240_000, crossfadeMs = 6_000))
    }

    @Test
    fun `cerca del fundido revisa seguido`() {
        assertEquals(100L, QueueOps.crossfadeCheckDelay(positionMs = 233_950, durationMs = 240_000, crossfadeMs = 6_000))
        assertEquals(1000L, QueueOps.crossfadeCheckDelay(positionMs = 232_000, durationMs = 240_000, crossfadeMs = 6_000))
    }

    @Test
    fun `sin duracion conocida espera un segundo`() {
        assertEquals(1000L, QueueOps.crossfadeCheckDelay(0, 0, 6_000))
    }
}
