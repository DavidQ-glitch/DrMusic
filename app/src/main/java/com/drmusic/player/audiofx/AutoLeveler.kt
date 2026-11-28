package com.drmusic.player.audiofx

/**
 * Nivelador automático: sube las canciones que suenan bajo hacia un nivel objetivo.
 * Nunca baja por debajo de 0 dB de ganancia (no atenúa las fuertes) y cambia
 * despacio para que no se note "bombeo" de volumen.
 *
 * Calidad primero: la ganancia nunca empuja los picos de la canción por encima de
 * [CEILING_DB]. Una canción "baja" por volumen medio (RMS) puede tener picos casi al
 * máximo (grabaciones dinámicas); subirla solo por su RMS saturaba el limitador de
 * LoudnessEnhancer y se oía distorsión, sobre todo por Bluetooth (los códecs SBC/AAC
 * recortan con señales pegadas a 0 dBFS).
 */
object AutoLeveler {
    /** Nivel RMS objetivo, en dBFS. */
    const val TARGET_DB = -16f
    /** Ganancia automática máxima. */
    const val MAX_GAIN_DB = 12f
    /** Techo de picos tras la ganancia: deja margen para el códec Bluetooth y picos entre muestras. */
    const val CEILING_DB = -1f
    /** Por debajo de esto se considera silencio o fundido: no se sube la ganancia. */
    const val SILENCE_DB = -50f
    private const val UP_STEP_DB = 0.75f
    private const val DOWN_STEP_DB = 2f

    /** Ganancia máxima (dB) que admite una señal con picos en [peakDb] sin pasar del techo. */
    fun headroomDb(peakDb: Float): Float = (CEILING_DB - peakDb).coerceAtLeast(0f)

    /**
     * Nueva ganancia en dB a partir de la actual y del nivel medido de la canción.
     * [manualGainDb] es el "Volumen extra" que ya suma el usuario: el nivelador solo
     * usa el margen que quede.
     */
    fun next(currentGainDb: Float, rmsDb: Float, peakDb: Float, manualGainDb: Float = 0f): Float {
        val limit = (headroomDb(peakDb) - manualGainDb).coerceIn(0f, MAX_GAIN_DB)
        // Si los picos ya no caben, se baja de inmediato: la distorsión se oye al instante
        if (currentGainDb > limit) return limit
        if (rmsDb < SILENCE_DB) return currentGainDb
        val desired = (TARGET_DB - rmsDb).coerceIn(0f, limit)
        val delta = (desired - currentGainDb).coerceIn(-DOWN_STEP_DB, UP_STEP_DB)
        return (currentGainDb + delta).coerceIn(0f, limit)
    }

    /**
     * Ganancia total (dB) que se pide a LoudnessEnhancer. Con [protect] se recorta al
     * margen de picos para no forzar su limitador (que es lo que distorsiona).
     */
    fun totalGainDb(manualGainDb: Float, autoGainDb: Float, peakDb: Float, protect: Boolean, maxDb: Float): Float {
        val total = (manualGainDb + autoGainDb).coerceIn(0f, maxDb)
        return if (protect) total.coerceAtMost(headroomDb(peakDb)) else total
    }

    /** dB estimados que suma el refuerzo de graves en su máximo (1000). Varía según el teléfono. */
    const val BASS_BOOST_MAX_DB = 6f

    /**
     * Pre-atenuación (dB, ≤ 0) antes del ecualizador para que sus refuerzos no saturen:
     * compensa la banda más alta y el refuerzo de graves. Sin ecualizador, 0 (bit a bit).
     */
    fun eqPreampDb(enabled: Boolean, bandLevelsMb: List<Int>, bassBoost: Int): Float {
        if (!enabled) return 0f
        val maxBandDb = (bandLevelsMb.maxOrNull() ?: 0).coerceAtLeast(0) / 100f
        val bassDb = bassBoost.coerceIn(0, 1000) / 1000f * BASS_BOOST_MAX_DB
        return -(maxBandDb + bassDb).coerceAtMost(MAX_PREAMP_CUT_DB)
    }

    private const val MAX_PREAMP_CUT_DB = 18f
}
