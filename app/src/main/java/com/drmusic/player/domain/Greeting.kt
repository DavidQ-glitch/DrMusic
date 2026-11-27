package com.drmusic.player.domain

import java.time.LocalDate

/**
 * Elige el saludo del día. El mismo día siempre da el mismo saludo, y dos días
 * seguidos nunca repiten. Con nombre usa las frases personalizadas; sin nombre, las genéricas.
 */
object Greeting {

    /** Índice del saludo para [epochDay] entre [count] frases. Días consecutivos dan índices distintos. */
    fun indexFor(epochDay: Long, count: Int): Int {
        require(count > 0)
        // Paso coprimo con la cantidad de frases: recorre todas antes de repetir y nunca repite seguido
        var step = 7
        while (gcd(step, count) != 1) step++
        return ((epochDay % count + count) % count * step % count).toInt()
    }

    fun pick(templatesWithName: List<String>, templatesPlain: List<String>, name: String, today: LocalDate = LocalDate.now()): String {
        val day = today.toEpochDay()
        return if (name.isBlank()) templatesPlain[indexFor(day, templatesPlain.size)]
        else templatesWithName[indexFor(day, templatesWithName.size)].format(name.trim())
    }

    private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
}
