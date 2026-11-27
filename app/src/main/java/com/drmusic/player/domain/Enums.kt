package com.drmusic.player.domain

enum class SongSort { TITLE, ARTIST, DATE_ADDED, DURATION }

enum class VisualizerStyle {
    BARS, MIRROR, CIRCLE, WAVE,
    NEON_PEAKS, RADIAL, LED, AURORA, PARTICLES, CENTER_MIRROR,
}

/** Cómo se ve la base de la pantalla (mini-reproductor + botones de Android). */
enum class BottomBarStyle { SOLID, FADE, INTEGRATED, GLASS }

fun <T : Enum<T>> enumOrDefault(values: Array<T>, name: String?, default: T): T =
    values.firstOrNull { it.name == name } ?: default
