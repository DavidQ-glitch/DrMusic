package com.drmusic.player.audiofx

import kotlinx.serialization.Serializable
import kotlin.math.ln
import kotlin.math.roundToInt

/** Preset definido en dB sobre frecuencias de referencia; se adapta a las bandas reales del dispositivo. */
data class BuiltInPreset(val id: String, val nameRes: Int, val points: List<Pair<Float, Float>>)

/** Preset guardado por el usuario (niveles en milibelios, uno por banda del dispositivo). */
@Serializable
data class UserPreset(val name: String, val levelsMb: List<Int>)

object EqPresets {
    const val FLAT = "flat"

    private fun p(vararg dbAtHz: Pair<Float, Float>) = dbAtHz.toList()

    val builtIn: List<BuiltInPreset> = listOf(
        BuiltInPreset(FLAT, com.drmusic.player.R.string.eq_flat, p(60f to 0f, 14000f to 0f)),
        BuiltInPreset("rock", com.drmusic.player.R.string.eq_rock, p(60f to 5f, 230f to 3f, 910f to -1f, 3600f to 3f, 14000f to 5f)),
        BuiltInPreset("pop", com.drmusic.player.R.string.eq_pop, p(60f to -1f, 230f to 2f, 910f to 4f, 3600f to 2f, 14000f to -1f)),
        BuiltInPreset("jazz", com.drmusic.player.R.string.eq_jazz, p(60f to 3f, 230f to 2f, 910f to -1f, 3600f to 2f, 14000f to 4f)),
        BuiltInPreset("classical", com.drmusic.player.R.string.eq_classical, p(60f to 4f, 230f to 2f, 910f to 0f, 3600f to 2f, 14000f to 4f)),
        BuiltInPreset("electronic", com.drmusic.player.R.string.eq_electronic, p(60f to 6f, 230f to 3f, 910f to 0f, 3600f to 2f, 14000f to 5f)),
        BuiltInPreset("hiphop", com.drmusic.player.R.string.eq_hiphop, p(60f to 6f, 230f to 4f, 910f to 0f, 3600f to 1f, 14000f to 2f)),
        BuiltInPreset("vocal", com.drmusic.player.R.string.eq_vocal, p(60f to -2f, 230f to 0f, 910f to 4f, 3600f to 4f, 14000f to 1f)),
        BuiltInPreset("bass", com.drmusic.player.R.string.eq_bass_plus, p(60f to 8f, 230f to 5f, 910f to 1f, 3600f to 0f, 14000f to 0f)),
    )

    /**
     * Interpola (en escala logarítmica de frecuencia) los puntos del preset a las
     * frecuencias centrales del dispositivo y devuelve milibelios dentro de [minMb]..[maxMb].
     */
    fun levelsFor(points: List<Pair<Float, Float>>, centersHz: List<Float>, minMb: Int, maxMb: Int): List<Int> {
        val sorted = points.sortedBy { it.first }
        return centersHz.map { f ->
            val db = when {
                f <= sorted.first().first -> sorted.first().second
                f >= sorted.last().first -> sorted.last().second
                else -> {
                    val i = sorted.indexOfLast { it.first <= f }
                    val (f0, d0) = sorted[i]
                    val (f1, d1) = sorted[i + 1]
                    val t = (ln(f) - ln(f0)) / (ln(f1) - ln(f0))
                    d0 + (d1 - d0) * t
                }
            }
            (db * 100).roundToInt().coerceIn(minMb, maxMb)
        }
    }
}
