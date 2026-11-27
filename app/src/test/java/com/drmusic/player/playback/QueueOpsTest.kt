package com.drmusic.player.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QueueOpsTest {

    @Test
    fun `mezclar deja el actual primero y conserva todos los elementos`() {
        val items = (1..20).toList()
        val out = QueueOps.shuffleKeepingCurrent(items, 7, Random(42))
        assertEquals(8, out.first())
        assertEquals(items.toSet(), out.toSet())
        assertEquals(items.size, out.size)
    }

    @Test
    fun `mezclar lista vacia o indice fuera de rango no falla`() {
        assertEquals(emptyList<Int>(), QueueOps.shuffleKeepingCurrent(emptyList<Int>(), 0))
        assertEquals(3, QueueOps.shuffleKeepingCurrent(listOf(1, 2, 3), 99, Random(1)).first())
    }

    @Test
    fun `reproducir a continuacion inserta tras el actual`() {
        assertEquals(0, QueueOps.insertNextIndex(-1, 0))
        assertEquals(3, QueueOps.insertNextIndex(2, 5))
        assertEquals(5, QueueOps.insertNextIndex(4, 5))
    }

    @Test
    fun `indice actual tras mover`() {
        assertEquals(4, QueueOps.currentAfterMove(current = 2, from = 2, to = 4)) // se mueve el actual
        assertEquals(1, QueueOps.currentAfterMove(current = 2, from = 0, to = 3)) // de antes a después
        assertEquals(3, QueueOps.currentAfterMove(current = 2, from = 4, to = 1)) // de después a antes
        assertEquals(2, QueueOps.currentAfterMove(current = 2, from = 3, to = 5)) // no lo cruza
    }

    @Test
    fun `indice actual tras quitar`() {
        assertEquals(1, QueueOps.currentAfterRemove(current = 2, removed = 0, newSize = 4))
        assertEquals(2, QueueOps.currentAfterRemove(current = 2, removed = 3, newSize = 4))
        assertEquals(2, QueueOps.currentAfterRemove(current = 3, removed = 3, newSize = 3)) // era el último
        assertEquals(-1, QueueOps.currentAfterRemove(current = 0, removed = 0, newSize = 0))
    }

    @Test
    fun `mover reordena y es seguro con indices invalidos`() {
        assertEquals(listOf("b", "c", "a"), QueueOps.move(listOf("a", "b", "c"), 0, 2))
        assertEquals(listOf("a", "b"), QueueOps.move(listOf("a", "b"), 0, 5))
    }

    @Test
    fun `crossfade empieza solo dentro de la ventana final`() {
        assertTrue(QueueOps.shouldStartCrossfade(175_000, 180_000, 6_000, hasNext = true, repeatOne = false))
        assertFalse(QueueOps.shouldStartCrossfade(100_000, 180_000, 6_000, hasNext = true, repeatOne = false))
        assertFalse(QueueOps.shouldStartCrossfade(175_000, 180_000, 6_000, hasNext = false, repeatOne = false))
        assertFalse(QueueOps.shouldStartCrossfade(175_000, 180_000, 6_000, hasNext = true, repeatOne = true))
        assertFalse(QueueOps.shouldStartCrossfade(175_000, 180_000, 0, hasNext = true, repeatOne = false))
        assertFalse(QueueOps.shouldStartCrossfade(8_000, 10_000, 6_000, hasNext = true, repeatOne = false)) // muy corta
    }
}
