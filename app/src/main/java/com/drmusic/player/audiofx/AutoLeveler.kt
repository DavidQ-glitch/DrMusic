package com.drmusic.player.audiofx

/**
 * Nivelador automático: sube las canciones que suenan bajo hacia un nivel objetivo.
 * Nunca baja por debajo de 0 dB de ganancia (no atenúa las fuertes) y cambia
 * despacio para que no se note "bombeo" de volumen.
 */
object AutoLeveler {
    /** Nivel RMS objetivo, en dBFS. */
    const val TARGET_DB = -16f
    /** Ganancia automática máxima. */
    const val MAX_GAIN_DB = 12f
    /** Por debajo de esto se considera silencio o fundido: no se toca la ganancia. */
    const val SILENCE_DB = -50f
    private const val UP_STEP_DB = 0.75f
    private const val DOWN_STEP_DB = 2f

    /** Nueva ganancia en dB a partir de la actual y del nivel medido de la canción. */
    fun next(currentGainDb: Float, rmsDb: Float): Float {
        if (rmsDb < SILENCE_DB) return currentGainDb
        val desired = (TARGET_DB - rmsDb).coerceIn(0f, MAX_GAIN_DB)
        val delta = (desired - currentGainDb).coerceIn(-DOWN_STEP_DB, UP_STEP_DB)
        return (currentGainDb + delta).coerceIn(0f, MAX_GAIN_DB)
    }
}
