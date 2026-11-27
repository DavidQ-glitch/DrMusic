package com.drmusic.player.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GreetingTest {

    @Test
    fun `dos dias seguidos nunca repiten saludo`() {
        for (count in listOf(2, 7, 14, 21, 30)) {
            for (day in 0L until 400L) assertNotEquals("n=$count dia=$day", Greeting.indexFor(day, count), Greeting.indexFor(day + 1, count))
        }
    }

    @Test
    fun `recorre todas las frases antes de repetir`() {
        val seen = (0L until 21L).map { Greeting.indexFor(it, 21) }.toSet()
        assertEquals(21, seen.size)
    }

    @Test
    fun `el mismo dia da siempre el mismo saludo y usa el nombre`() {
        val named = listOf("Hola, %1\$s", "Bienvenido, %1\$s. Tu música te espera")
        val plain = listOf("Hola", "Tu música te espera")
        val day = LocalDate.of(2026, 11, 27)
        val a = Greeting.pick(named, plain, "David", day)
        assertEquals(a, Greeting.pick(named, plain, "David", day))
        assertTrue(a.contains("David"))
        assertTrue(Greeting.pick(named, plain, "  ", day) in plain)
    }
}
