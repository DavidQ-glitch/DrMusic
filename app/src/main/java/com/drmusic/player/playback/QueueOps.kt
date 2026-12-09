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

    /** Cuánto antes de la mezcla se empieza a preparar la cola de la canción que termina. */
    const val MIX_LEAD_MS = 4_000L

    /** La cola se pone a sonar (en silencio) este tiempo antes del relevo: lo que tarda en arrancar el audio. */
    const val MIX_AUX_LATENCY_MS = 150L

    /** Si la cola no empieza a sonar en este tiempo, no se mezcla y la canción termina normal. */
    const val MIX_START_TIMEOUT_MS = 900L

    /** Duración de la mezcla permitida en Ajustes ("Enganchar temas"). */
    val MIX_RANGE_SEC = 1..5


    /**
     * Volumen de la canción que sale y de la que entra en el instante [t] (0..1) de la mezcla.
     * Curva de potencia constante (coseno/seno con el mismo ángulo): las dos juntas suenan
     * siempre al mismo volumen total, sin bajón a mitad de la mezcla.
     * La nivelación (si una canción es más fuerte) se aplica de a poco y solo hacia abajo,
     * así ningún volumen va para atrás.
     */
    fun mixVolumes(t: Float, outGain: Float, inGain: Float): Pair<Float, Float> {
        // Ángulo lineal: el cruce se reparte parejo en toda la mezcla (sin tramo apurado en el medio)
        val x = t.coerceIn(0f, 1f)
        val a = x * Math.PI / 2
        val out = kotlin.math.cos(a).toFloat() * (1f + (outGain - 1f) * x)
        val inn = kotlin.math.sin(a).toFloat() * (inGain + (1f - inGain) * x)
        return out.coerceIn(0f, 1f) to inn.coerceIn(0f, 1f)
    }

    /** Volumen total percibido (potencia) de la mezcla en el instante [t], sin nivelación. */
    fun mixPower(t: Float): Float {
        val (o, i) = mixVolumes(t, 1f, 1f)
        return o * o + i * i
    }

    /**
     * Ajuste para que las dos canciones suenen parejas (rock vs. clásica): se baja la más fuerte
     * hacia el nivel de la otra. Devuelve (ganancia de la que sale, ganancia de la que entra).
     */
    fun mixLevelGains(outDb: Float, inDb: Float): Pair<Float, Float> {
        if (outDb < SILENCE_DB || inDb < SILENCE_DB) return 1f to 1f // silencio: nada que igualar
        val diff = inDb - outDb
        // Solo se suaviza la que entra si es más fuerte; la que sale nunca se apura (sonaba cortada)
        if (diff <= 0) return 1f to 1f
        val g = Math.pow(10.0, -diff / 20.0).toFloat().coerceAtLeast(MIN_MIX_GAIN)
        return 1f to g
    }

    private const val SILENCE_DB = -50f
    private const val MIN_MIX_GAIN = 0.55f

    /** ¿Hay que empezar el crossfade ya? */
    fun shouldStartCrossfade(positionMs: Long, durationMs: Long, crossfadeMs: Long, hasNext: Boolean, repeatOne: Boolean): Boolean {
        if (crossfadeMs <= 0 || !hasNext || repeatOne || durationMs <= 0) return false
        if (durationMs < crossfadeMs * 2) return false // canciones muy cortas: sin crossfade
        val remaining = durationMs - positionMs
        return remaining in 1..crossfadeMs
    }

    // ---------------------------------------------------------------- errores de reproducción

    enum class ErrorAction { RETRY, SKIP, GIVE_UP }

    /** Errores seguidos (dentro de [ERROR_WINDOW_MS]) antes de dejar de reintentar solo. */
    const val MAX_ERROR_RETRIES = 6
    const val ERROR_WINDOW_MS = 60_000L

    /**
     * Qué hacer ante un error del reproductor (códigos de PlaybackException).
     * - Problema del archivo (lectura, formato, decodificación): pasar a la siguiente.
     * - Problema de la salida de audio (Bluetooth que se reconecta, etc.) u otro: reintentar
     *   en el mismo punto.
     * Tras muchos errores seguidos se rinde y queda en pausa, para no entrar en un bucle.
     */
    fun errorAction(errorCode: Int, recentErrors: Int, hasNext: Boolean): ErrorAction {
        if (recentErrors > MAX_ERROR_RETRIES) return ErrorAction.GIVE_UP
        val decoderInit = errorCode == 4001 // falta de recursos del decodificador: suele ser pasajero
        val fileProblem = errorCode in 2000..4999 && !decoderInit
        return when {
            !fileProblem -> ErrorAction.RETRY
            hasNext -> ErrorAction.SKIP
            else -> ErrorAction.GIVE_UP
        }
    }

    /** Espera antes de reintentar: crece con cada error seguido (1 s, 2 s, 3 s...). */
    fun errorRetryDelayMs(recentErrors: Int): Long = 1_000L * recentErrors.coerceIn(1, MAX_ERROR_RETRIES)
}
