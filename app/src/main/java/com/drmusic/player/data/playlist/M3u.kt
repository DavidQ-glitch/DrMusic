package com.drmusic.player.data.playlist

import com.drmusic.player.domain.Song

/** Lectura/escritura de playlists .m3u (formato extendido). */
object M3u {
    private val BOM = 0xFEFF.toChar().toString() // marca de orden de bytes al inicio de algunos .m3u

    fun write(songs: List<Song>): String = buildString {
        append("#EXTM3U\n")
        songs.forEach { s ->
            append("#EXTINF:").append(s.durationMs / 1000).append(',').append(s.artist).append(" - ").append(s.title).append('\n')
            append(s.path.ifEmpty { s.fileName }).append('\n')
        }
    }

    data class Entry(val location: String, val title: String?)

    fun parse(text: String): List<Entry> {
        val out = mutableListOf<Entry>()
        var pendingTitle: String? = null
        text.lineSequence().map { it.trim().removePrefix(BOM) }.forEach { line ->
            when {
                line.isEmpty() -> {}
                line.startsWith("#EXTINF", ignoreCase = true) -> pendingTitle = line.substringAfter(',', "").trim().ifEmpty { null }
                line.startsWith("#") -> {}
                else -> { out += Entry(line.replace('\\', '/'), pendingTitle); pendingTitle = null }
            }
        }
        return out
    }

    /**
     * Empareja las entradas con la biblioteca: 1) ruta exacta, 2) nombre de archivo,
     * 3) "Artista - Título" de #EXTINF. Devuelve las canciones encontradas en orden.
     */
    fun match(entries: List<Entry>, library: List<Song>): List<Song> {
        val byPath = library.filter { it.path.isNotEmpty() }.associateBy { it.path.lowercase() }
        val byName = library.filter { it.fileName.isNotEmpty() }.groupBy { it.fileName.lowercase() }
        val byTag = library.associateBy { "${it.artist} - ${it.title}".lowercase() }
        return entries.mapNotNull { e ->
            val loc = e.location.lowercase()
            byPath[loc]
                ?: byName[loc.substringAfterLast('/')]?.firstOrNull()
                ?: e.title?.let { byTag[it.lowercase()] }
        }
    }
}
