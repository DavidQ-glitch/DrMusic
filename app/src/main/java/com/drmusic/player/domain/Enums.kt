package com.drmusic.player.domain

enum class SongSort { TITLE, ARTIST, DATE_ADDED, DURATION }

enum class VisualizerStyle { BARS, MIRROR, CIRCLE, WAVE }

fun <T : Enum<T>> enumOrDefault(values: Array<T>, name: String?, default: T): T =
    values.firstOrNull { it.name == name } ?: default
