package com.drmusic.player.playback

import kotlin.random.Random

/** Lógica pura de la cola (testeable). */
object QueueOps {

    /** Mezcla dejando el elemento actual en la posición 0. */
    fun <T> shuffleKeepingCurrent(items: List<T>, currentIndex: Int, random: Random = Random.Default): List<T> {
        if (items.isEmpty()) return items
        val idx = currentIndex.coerceIn(0, items.lastIndex)
        val current = items[idx]
        val rest = items.toMutableList().apply { removeAt(idx) }.shuffled(random)
        return listOf(current) + rest
    }

    /** Índice donde insertar "reproducir a continuación". */
    fun insertNextIndex(currentIndex: Int, size: Int): Int =
        if (size == 0 || currentIndex < 0) 0 else (currentIndex + 1).coerceAtMost(size)

    /** Nuevo índice del elemento actual tras mover `from` → `to`. */
    fun currentAfterMove(current: Int, from: Int, to: Int): Int = when {
        current == from -> to
        from < current && to >= current -> current - 1
        from > current && to <= current -> current + 1
        else -> current
    }

    /** Nuevo índice del elemento actual tras quitar `removed` (si se quita el actual, queda en el mismo índice). */
    fun currentAfterRemove(current: Int, removed: Int, newSize: Int): Int = when {
        newSize == 0 -> -1
        removed < current -> current - 1
        else -> current.coerceAtMost(newSize - 1)
    }

    fun <T> move(items: List<T>, from: Int, to: Int): List<T> {
        if (from == to || from !in items.indices || to !in items.indices) return items
        return items.toMutableList().apply { add(to, removeAt(from)) }
    }

    /**
     * Cuánto esperar hasta la próxima revisión del crossfade: lejos del final duerme mucho
     * (hasta 5 s), cerca del momento del fundido revisa seguido (cada 0,1 s).
     */
    fun crossfadeCheckDelay(positionMs: Long, durationMs: Long, crossfadeMs: Long): Long {
        if (durationMs <= 0) return 1000
        val untilFade = durationMs - positionMs - crossfadeMs
        return (untilFade / 2).coerceIn(100, 5000)
    }

    /** ¿Hay que empezar el crossfade ya? */
    fun shouldStartCrossfade(positionMs: Long, durationMs: Long, crossfadeMs: Long, hasNext: Boolean, repeatOne: Boolean): Boolean {
        if (crossfadeMs <= 0 || !hasNext || repeatOne || durationMs <= 0) return false
        if (durationMs < crossfadeMs * 2) return false // canciones muy cortas: sin crossfade
        val remaining = durationMs - positionMs
        return remaining in 1..crossfadeMs
    }
}
