package com.drmusic.player.domain

data class RankedSong(val song: Song, val plays: Int)
data class RankedArtist(val name: String, val plays: Int, val cover: Song)

/** Cálculos de "Tu resumen" (puros, testeables). */
object SummaryOps {

    /** Top de canciones por reproducciones (ignora archivos que ya no están). */
    fun topSongs(counts: List<Pair<String, Int>>, library: List<Song>, limit: Int = 10): List<RankedSong> {
        val byId = library.associateBy { it.mediaId }
        return counts.mapNotNull { (id, n) -> byId[id]?.let { RankedSong(it, n) } }
            .sortedByDescending { it.plays }
            .take(limit)
    }

    /** Top de artistas sumando las reproducciones de todas sus canciones. */
    fun topArtists(counts: List<Pair<String, Int>>, library: List<Song>, limit: Int = 10): List<RankedArtist> {
        val byId = library.associateBy { it.mediaId }
        val totals = LinkedHashMap<String, Pair<Int, Song>>()
        counts.forEach { (id, n) ->
            val s = byId[id] ?: return@forEach
            val prev = totals[s.artist]
            totals[s.artist] = (prev?.first ?: 0) + n to (prev?.second ?: s)
        }
        return totals.map { (name, v) -> RankedArtist(name, v.first, v.second) }
            .sortedByDescending { it.plays }
            .take(limit)
    }

    /** Horas y minutos de un total en milisegundos. */
    fun formatHours(totalMs: Long): Pair<Long, Long> {
        val minutes = totalMs / 60_000
        return minutes / 60 to minutes % 60
    }
}
