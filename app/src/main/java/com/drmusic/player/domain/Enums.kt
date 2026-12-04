package com.drmusic.player.domain

enum class SongSort { TITLE, ARTIST, DATE_ADDED, DURATION }

enum class VisualizerStyle {
    BARS, MIRROR, CIRCLE, WAVE,
    NEON_PEAKS, RADIAL, LED, AURORA, PARTICLES, CENTER_MIRROR,
    SPIRAL, RINGS, MOUNTAIN, DOT_MATRIX, STARBURST, DOUBLE_WAVE, BLOCKS_3D, PETALS, BATTERY;

    /** Estilos redondos: solo lucen alrededor de la carátula. */
    val isCircular: Boolean
        get() = this == RADIAL || this == CIRCLE || this == SPIRAL || this == RINGS || this == STARBURST || this == PETALS
}

/** Dónde se dibuja el visualizador respecto de la carátula. */
enum class VisualizerLayout {
    /** A · barras sin caja, debajo de la carátula, con reflejo. */
    FLOATING,
    /** B · carátula redonda con el espectro alrededor. */
    AROUND_ART,
    /** C · el espectro sube desde el borde inferior de la carátula. */
    ON_ART,
    /** D · barras gigantes y suaves detrás, la carátula encima. */
    LIVE_BACKGROUND,
}

/** Cómo se ve la base de la pantalla (mini-reproductor + botones de Android). */
enum class BottomBarStyle { SOLID, FADE, INTEGRATED, GLASS }

fun <T : Enum<T>> enumOrDefault(values: Array<T>, name: String?, default: T): T =
    values.firstOrNull { it.name == name } ?: default
